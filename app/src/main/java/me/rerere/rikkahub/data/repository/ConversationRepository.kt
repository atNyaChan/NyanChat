package me.rerere.rikkahub.data.repository

import android.database.sqlite.SQLiteBlobTooBigException
import android.util.Log
import androidx.paging.Pager
import androidx.paging.PagingConfig
import androidx.paging.PagingData
import androidx.paging.PagingSource
import androidx.paging.map
import androidx.room.withTransaction
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.SerializationException
import me.rerere.ai.core.MessageRole
import me.rerere.ai.ui.UIMessage
import me.rerere.rikkahub.data.datastore.ConversationSortOrder
import me.rerere.rikkahub.data.db.AppDatabase
import me.rerere.rikkahub.data.db.dao.ConversationDAO
import me.rerere.rikkahub.data.db.dao.FavoriteDAO
import me.rerere.rikkahub.data.db.dao.MessageNodeDAO
import me.rerere.rikkahub.data.db.entity.ConversationEntity
import me.rerere.rikkahub.data.db.entity.MessageNodeEntity
import me.rerere.rikkahub.data.db.fts.MessageFtsManager
import me.rerere.rikkahub.data.db.fts.MessagePreviewKey
import me.rerere.rikkahub.data.db.fts.MessageSearchMode
import me.rerere.rikkahub.data.db.fts.MessageSearchRequest
import me.rerere.rikkahub.data.db.fts.MessageSearchResult
import me.rerere.rikkahub.data.db.fts.MessageSearchSort
import me.rerere.rikkahub.data.files.CommitInfo
import me.rerere.rikkahub.data.files.FilesManager
import me.rerere.rikkahub.data.files.LocalFileUrls
import me.rerere.rikkahub.data.files.withRuntimeLocalUrls
import me.rerere.rikkahub.data.files.withStoredLocalUrls
import me.rerere.rikkahub.data.model.Conversation
import me.rerere.rikkahub.data.model.MessageNode
import me.rerere.rikkahub.data.model.computePreview
import me.rerere.rikkahub.utils.JsonInstant
import me.rerere.rikkahub.utils.replaceLoneSurrogates
import me.rerere.rikkahub.utils.splitSqliteMergedSurrogates
import java.time.Instant
import kotlin.uuid.Uuid

class ConversationRepository(
    private val conversationDAO: ConversationDAO,
    private val messageNodeDAO: MessageNodeDAO,
    private val favoriteDAO: FavoriteDAO,
    private val database: AppDatabase,
    private val filesManager: FilesManager,
    private val messageFtsManager: MessageFtsManager,
) {
    companion object {
        private const val TAG = "ConversationRepository"
        private const val PAGE_SIZE = 20
        private const val INITIAL_LOAD_SIZE = 40
    }

    /** FTS 索引失败不能阻断附件索引等后续步骤；取消仍要正常向外传播。 */
    private suspend fun indexConversationFtsSafely(action: String, block: suspend () -> Unit) {
        try {
            block()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Failed to $action in FTS", e)
        }
    }

    /** 落盘形式消息 JSON 的唯一编码口：附件 url 一律折叠成相对 filesDir 的路径。 */
    private fun encodeMessages(messages: List<UIMessage>): String =
        JsonInstant.encodeToString(messages.withStoredLocalUrls(filesManager.filesDir))
            .replaceLoneSurrogates()

    /** [encodeMessages] 的逆操作：读出的相对路径展开成当前安装的绝对 url。 */
    private fun decodeMessages(json: String): List<UIMessage> =
        JsonInstant.decodeFromString<List<UIMessage>>(json).withRuntimeLocalUrls(filesManager.filesDir)

    suspend fun hasFileReference(fileUrl: String): Boolean =
        messageNodeDAO.hasFileReference(
            JsonInstant.encodeToString(LocalFileUrls.toStored(filesManager.filesDir, fileUrl))
        )

    suspend fun getRecentConversations(assistantId: Uuid, limit: Int = 10): List<Conversation> {
        return conversationDAO.getRecentConversationsOfAssistant(
            assistantId = assistantId.toString(),
            limit = limit
        ).map { entity ->
            val nodes = loadMessageNodes(entity.id)
            conversationEntityToConversation(entity, nodes)
        }
    }

    suspend fun getTitlesOfAssistant(assistantId: Uuid): Set<String> =
        conversationDAO.getTitlesOfAssistant(assistantId.toString()).toSet()

    fun getConversationsOfAssistant(assistantId: Uuid): Flow<List<Conversation>> {
        return conversationDAO
            .getConversationsOfAssistant(assistantId.toString())
            .map { flow ->
                flow.map { entity ->
                    // 列表视图不需要完整的 nodes，使用空列表
                    conversationEntityToConversation(entity, emptyList())
                }
            }
    }

    /** 不分助手、不分文件夹的全部会话，IM 模式的会话列表用 */
    fun getAllConversationsPaging(
        sortOrder: ConversationSortOrder = ConversationSortOrder.UPDATE_TIME,
    ): Flow<PagingData<Conversation>> = Pager(
        config = PagingConfig(
            pageSize = PAGE_SIZE,
            initialLoadSize = INITIAL_LOAD_SIZE,
            enablePlaceholders = false
        ),
        pagingSourceFactory = {
            conversationDAO.getAllPaging(sortByCreateTime = sortOrder == ConversationSortOrder.CREATE_TIME)
        }
    ).flow.map { pagingData ->
        pagingData.map { entity ->
            conversationSummaryToConversation(entity)
        }
    }

    fun getUnfiledConversationsOfAssistantPaging(assistantId: Uuid): Flow<PagingData<Conversation>> = Pager(
        config = PagingConfig(
            pageSize = PAGE_SIZE,
            initialLoadSize = INITIAL_LOAD_SIZE,
            enablePlaceholders = false
        ),
        pagingSourceFactory = { conversationDAO.getUnfiledConversationsOfAssistantPaging(assistantId.toString()) }
    ).flow.map { pagingData ->
        pagingData.map { entity ->
            conversationSummaryToConversation(entity)
        }
    }

    fun getUnfiledConversationsOfAssistant(
        assistantId: Uuid,
        sortOrder: ConversationSortOrder = ConversationSortOrder.UPDATE_TIME,
    ): Flow<List<Conversation>> {
        return conversationDAO.getUnfiledConversationsOfAssistant(
            assistantId.toString(),
            sortByCreateTime = sortOrder == ConversationSortOrder.CREATE_TIME,
        )
            .map { list -> list.map { conversationSummaryToConversation(it) } }
    }

    fun getConversationsOfFolder(
        folderId: Uuid,
        sortOrder: ConversationSortOrder = ConversationSortOrder.UPDATE_TIME,
    ): Flow<List<Conversation>> {
        return conversationDAO.getConversationsOfFolder(
            folderId.toString(),
            sortByCreateTime = sortOrder == ConversationSortOrder.CREATE_TIME,
        )
            .map { list -> list.map { conversationSummaryToConversation(it) } }
    }

    fun getConversationsOfFolderPaging(folderId: Uuid): Flow<PagingData<Conversation>> = Pager(
        config = PagingConfig(
            pageSize = PAGE_SIZE,
            initialLoadSize = INITIAL_LOAD_SIZE,
            enablePlaceholders = false
        ),
        pagingSourceFactory = { conversationDAO.getConversationsOfFolderPaging(folderId.toString()) }
    ).flow.map { pagingData ->
        pagingData.map { entity ->
            conversationSummaryToConversation(entity)
        }
    }

    suspend fun getConversationsOfAssistantPage(
        assistantId: Uuid,
        offset: Int,
        limit: Int,
    ): ConversationPageResult {
        val pagingSource = conversationDAO.getConversationsOfAssistantPaging(assistantId.toString())
        return try {
            when (
                val result = pagingSource.load(
                    PagingSource.LoadParams.Refresh(
                        key = if (offset == 0) null else offset,
                        loadSize = limit,
                        placeholdersEnabled = false
                    )
                )
            ) {
                is PagingSource.LoadResult.Page -> ConversationPageResult(
                    items = result.data.map { entity ->
                        conversationSummaryToConversation(entity)
                    },
                    nextOffset = result.nextKey
                )

                is PagingSource.LoadResult.Error -> throw result.throwable
                is PagingSource.LoadResult.Invalid -> ConversationPageResult(emptyList(), null)
            }
        } finally {
            pagingSource.invalidate()
        }
    }

    suspend fun searchConversationsOfAssistantPage(
        assistantId: Uuid,
        titleKeyword: String,
        offset: Int,
        limit: Int,
    ): ConversationPageResult {
        val pagingSource = conversationDAO.searchConversationsOfAssistantPaging(
            assistantId = assistantId.toString(),
            searchText = titleKeyword
        )
        return try {
            when (
                val result = pagingSource.load(
                    PagingSource.LoadParams.Refresh(
                        key = if (offset == 0) null else offset,
                        loadSize = limit,
                        placeholdersEnabled = false
                    )
                )
            ) {
                is PagingSource.LoadResult.Page -> ConversationPageResult(
                    items = result.data.map { entity ->
                        conversationSummaryToConversation(entity)
                    },
                    nextOffset = result.nextKey
                )

                is PagingSource.LoadResult.Error -> throw result.throwable
                is PagingSource.LoadResult.Invalid -> ConversationPageResult(emptyList(), null)
            }
        } finally {
            pagingSource.invalidate()
        }
    }

    suspend fun getUnfiledConversationsOfAssistantPage(
        assistantId: Uuid,
        offset: Int,
        limit: Int,
    ): ConversationPageResult = loadConversationPage(
        conversationDAO.getUnfiledConversationsOfAssistantPaging(assistantId.toString()),
        offset,
        limit,
    )

    suspend fun getConversationsOfFolderPage(
        folderId: Uuid,
        offset: Int,
        limit: Int,
    ): ConversationPageResult = loadConversationPage(
        conversationDAO.getConversationsOfFolderPaging(folderId.toString()),
        offset,
        limit,
    )

    private suspend fun loadConversationPage(
        pagingSource: PagingSource<Int, LightConversationEntity>,
        offset: Int,
        limit: Int,
    ): ConversationPageResult {
        return try {
            when (
                val result = pagingSource.load(
                    PagingSource.LoadParams.Refresh(
                        key = if (offset == 0) null else offset,
                        loadSize = limit,
                        placeholdersEnabled = false
                    )
                )
            ) {
                is PagingSource.LoadResult.Page -> ConversationPageResult(
                    items = result.data.map { entity ->
                        conversationSummaryToConversation(entity)
                    },
                    nextOffset = result.nextKey
                )

                is PagingSource.LoadResult.Error -> throw result.throwable
                is PagingSource.LoadResult.Invalid -> ConversationPageResult(emptyList(), null)
            }
        } finally {
            pagingSource.invalidate()
        }
    }

    fun searchConversations(titleKeyword: String): Flow<List<Conversation>> {
        return conversationDAO
            .searchConversations(titleKeyword)
            .map { flow ->
                flow.map { entity ->
                    conversationEntityToConversation(entity, emptyList())
                }
            }
    }

    fun searchConversationsPaging(titleKeyword: String): Flow<PagingData<Conversation>> = Pager(
        config = PagingConfig(
            pageSize = PAGE_SIZE,
            initialLoadSize = INITIAL_LOAD_SIZE,
            enablePlaceholders = false
        ),
        pagingSourceFactory = { conversationDAO.searchConversationsPaging(titleKeyword) }
    ).flow.map { pagingData ->
        pagingData.map { entity ->
            conversationSummaryToConversation(entity)
        }
    }

    fun searchConversationsOfAssistant(assistantId: Uuid, titleKeyword: String): Flow<List<Conversation>> {
        return conversationDAO
            .searchConversationsOfAssistant(assistantId.toString(), titleKeyword)
            .map { flow ->
                flow.map { entity ->
                    conversationEntityToConversation(entity, emptyList())
                }
            }
    }

    fun searchConversationsOfAssistantPaging(assistantId: Uuid, titleKeyword: String): Flow<PagingData<Conversation>> =
        Pager(
            config = PagingConfig(
                pageSize = PAGE_SIZE,
                initialLoadSize = INITIAL_LOAD_SIZE,
                enablePlaceholders = false
            ),
            pagingSourceFactory = {
                conversationDAO.searchConversationsOfAssistantPaging(
                    assistantId.toString(),
                    titleKeyword
                )
            }
        ).flow.map { pagingData ->
            pagingData.map { entity ->
                conversationSummaryToConversation(entity)
            }
        }

    suspend fun getConversationById(uuid: Uuid): Conversation? {
        val entity = conversationDAO.getConversationById(uuid.toString())
        return if (entity != null) {
            val nodes = loadMessageNodes(entity.id)
            conversationEntityToConversation(entity, nodes)
        } else {
            null
        }
    }

    suspend fun existsConversationById(uuid: Uuid): Boolean {
        return conversationDAO.existsById(uuid.toString())
    }

    fun countUnfiledOfAssistant(assistantId: Uuid): Flow<Int> {
        return conversationDAO.countUnfiledOfAssistant(assistantId.toString())
    }

    fun countOfFolder(folderId: Uuid): Flow<Int> {
        return conversationDAO.countOfFolder(folderId.toString())
    }

    suspend fun countConversationsOfAssistant(assistantId: Uuid): Int {
        return conversationDAO.countOfAssistant(assistantId.toString())
    }

    suspend fun countConversationsByAssistant(): Map<Uuid, Int> {
        return conversationDAO.countByAssistant().mapNotNull { row ->
            runCatching { Uuid.parse(row.assistantId) }.getOrNull()?.let { it to row.count }
        }.toMap()
    }

    suspend fun insertConversation(
        conversation: Conversation,
        commitInfos: Map<String, CommitInfo> = emptyMap(),
    ) {
        // 守卫：临时附件应在保存前由 commitConversationFiles 提交；漏到这里说明调用方有 bug，整段丢弃不落库
        val target = filesManager.stripUncommittedTemporaryAttachments(conversation)
        database.withTransaction {
            conversationDAO.insert(
                conversationToConversationEntity(target)
            )
            saveMessageNodes(target.id.toString(), target.messageNodes)
        }
        indexConversationFtsSafely("index conversation") {
            messageFtsManager.indexConversation(target)
        }
        runCatching { filesManager.updateAttachmentIndex(target, commitInfos) }
            .onFailure { Log.w(TAG, "Failed to update attachment index on insert", it) }
    }

    suspend fun updateConversation(
        conversation: Conversation,
        commitInfos: Map<String, CommitInfo> = emptyMap(),
    ) {
        // 守卫：临时附件应在保存前由 commitConversationFiles 提交；漏到这里说明调用方有 bug，整段丢弃不落库
        val target = filesManager.stripUncommittedTemporaryAttachments(conversation)
        database.withTransaction {
            conversationDAO.update(
                conversationToConversationEntity(target)
            )
            val conversationId = target.id.toString()
            val existing = messageNodeDAO.getNodeEntities(conversationId).associateBy { it.id }
            val newIds = target.messageNodes.map { it.id.toString() }.toSet()

            // 删除已移除的节点
            (existing.keys - newIds).forEach { id -> messageNodeDAO.deleteById(id) }

            // 只 upsert 真正有变更的节点，跳过未修改节点以减少数据库写入
            val changed = mutableListOf<MessageNodeEntity>()
            target.messageNodes.forEachIndexed { index, node ->
                val entity = MessageNodeEntity(
                    id = node.id.toString(),
                    conversationId = conversationId,
                    nodeIndex = index,
                    messages = encodeMessages(node.messages),
                    selectIndex = node.selectIndex,
                )
                val previous = existing[entity.id]
                if (
                    previous == null ||
                    previous.messages != entity.messages ||
                    previous.selectIndex != entity.selectIndex ||
                    previous.nodeIndex != index
                ) {
                    changed.add(entity)
                }
            }
            if (changed.isNotEmpty()) {
                messageNodeDAO.insertAll(changed)
            }
        }
        indexConversationFtsSafely("index conversation") {
            messageFtsManager.indexConversation(target)
        }
        runCatching { filesManager.updateAttachmentIndex(target, commitInfos) }
            .onFailure { Log.w(TAG, "Failed to update attachment index on update", it) }
    }

    suspend fun deleteConversation(conversation: Conversation) {
        // 获取完整的 Conversation（包含 messageNodes）以正确清理文件
        val fullConversation = if (conversation.messageNodes.isEmpty()) {
            getConversationById(conversation.id) ?: conversation
        } else {
            conversation
        }
        val conversationId = conversation.id.toString()
        indexConversationFtsSafely("delete conversation") {
            messageFtsManager.deleteConversation(conversationId)
        }
        database.withTransaction {
            // 收藏表和会话没有外键，要单独删
            favoriteDAO.deleteNodeFavoritesOfConversation(conversationId)
            // message_node 会通过 CASCADE 自动删除
            conversationDAO.delete(
                conversationToConversationEntity(conversation)
            )
        }
        runCatching { filesManager.removeConversationFromAttachmentIndex(conversation.id) }
            .onFailure { Log.w(TAG, "Failed to remove conversation from attachment index", it) }
        filesManager.deleteChatFiles(fullConversation.files)
    }

    /** 删除这些节点的收藏，节点从会话里移除后调用 */
    suspend fun deleteNodeFavorites(conversationId: Uuid, nodeIds: Collection<Uuid>) {
        nodeIds
            .map { NodeFavoriteAdapter.buildRefKey(conversationId.toString(), it.toString()) }
            .chunked(500)
            .forEach { favoriteDAO.deleteByRefKeys(it) }
    }

    suspend fun searchMessages(
        keyword: String,
        sort: MessageSearchSort = MessageSearchSort.RELEVANCE,
        mode: MessageSearchMode = MessageSearchMode.FUZZY,
        limit: Int = 50,
        offset: Int = 0,
        assistantId: Uuid? = null,
    ) = messageFtsManager.search(keyword, sort, mode, limit, offset, assistantId?.toString())

    suspend fun searchMessages(request: MessageSearchRequest): List<MessageSearchResult> =
        messageFtsManager.searchCombined(request)

    /** 只在 [assistantIds] 这些助手的对话里搜索 */
    suspend fun searchMessagesOfAssistants(keyword: String, assistantIds: Set<Uuid>) =
        messageFtsManager.searchOfAssistants(keyword, MessageSearchSort.RELEVANCE, assistantIds.map { it.toString() })

    /** 按 (会话, 消息节点, 消息) 定位消息, 返回搜索页同款预览数据。 */
    suspend fun getMessagePreviews(
        keys: List<MessagePreviewKey>,
    ): Map<MessagePreviewKey, MessageSearchResult> = messageFtsManager.getMessagePreviews(keys)

    suspend fun countMessagesByModel(modelId: Uuid, assistantId: Uuid? = null): Int =
        messageFtsManager.countByModel(modelId, assistantId?.toString())

    suspend fun getUsedMessageModelIds(assistantId: Uuid? = null): List<Uuid> =
        messageFtsManager.getUsedModelIds(assistantId?.toString())

    suspend fun rebuildAllIndexes() {
        messageFtsManager.rebuildAll()
    }

    suspend fun migrateMessageModelId(sourceModelId: Uuid, targetModelId: Uuid): Int {
        if (sourceModelId == targetModelId) return 0

        return database.withTransaction {
            var migratedMessageCount = 0
            conversationDAO.getAllIds().forEach { conversationId ->
                var offset = 0
                val pageSize = 64
                while (true) {
                    val page = messageNodeDAO.getNodesOfConversationPaged(conversationId, pageSize, offset)
                    if (page.isEmpty()) break
                    page.forEach { entity ->
                        val messages = decodeMessages(entity.messages)
                        var nodeChanged = false
                        val migratedMessages = messages.map { message ->
                            if (message.role == MessageRole.ASSISTANT && message.modelId == sourceModelId) {
                                nodeChanged = true
                                migratedMessageCount++
                                message.copy(modelId = targetModelId)
                            } else {
                                message
                            }
                        }
                        if (nodeChanged) {
                            messageNodeDAO.update(
                                entity.copy(messages = encodeMessages(migratedMessages))
                            )
                        }
                    }
                    offset += page.size
                }
            }
            migratedMessageCount
        }
    }

    /**
     * 扫描所有聊天，把每个聊天的排序时间（updateAt）修正为现存消息中最新的一条。
     */
    suspend fun recalculateConversationTimes() {
        conversationDAO.getAllIds().forEach { id ->
            val conversationId = runCatching { Uuid.parse(id) }.getOrNull() ?: return@forEach
            val conversation = getConversationById(conversationId) ?: return@forEach
            val newest = conversation.newestMessageTime ?: return@forEach
            if (newest != conversation.updateAt) {
                conversationDAO.update(conversationToConversationEntity(conversation.copy(updateAt = newest)))
            }
        }
    }

    fun conversationToConversationEntity(conversation: Conversation): ConversationEntity {
        require(conversation.messageNodes.none { it.messages.any { message -> message.hasBase64Part() } })
        return ConversationEntity(
            id = conversation.id.toString(),
            title = conversation.title,
            nodes = "[]", // nodes 现在存储在单独的表中
            createAt = conversation.createAt.toEpochMilli(),
            updateAt = conversation.updateAt.toEpochMilli(),
            assistantId = conversation.assistantId.toString(),
            chatSuggestions = JsonInstant.encodeToString(conversation.chatSuggestions).replaceLoneSurrogates(),
            isPinned = conversation.isPinned,
            customSystemPrompt = conversation.customSystemPrompt ?: "",
            modeInjectionIds = JsonInstant.encodeToString(conversation.modeInjectionIds),
            lorebookIds = JsonInstant.encodeToString(conversation.lorebookIds),
            workspaceCwd = conversation.workspaceCwd ?: "",
            folderId = conversation.folderId?.toString() ?: "",
            config = conversation.config?.let { JsonInstant.encodeToString(it).replaceLoneSurrogates() } ?: "",
            preview = conversation.computePreview().replaceLoneSurrogates(),
        )
    }

    fun conversationEntityToConversation(
        conversationEntity: ConversationEntity,
        messageNodes: List<MessageNode>
    ): Conversation {
        return Conversation(
            id = Uuid.parse(conversationEntity.id),
            title = conversationEntity.title,
            messageNodes = messageNodes.filter { it.messages.isNotEmpty() },
            createAt = Instant.ofEpochMilli(conversationEntity.createAt),
            updateAt = Instant.ofEpochMilli(conversationEntity.updateAt),
            assistantId = Uuid.parse(conversationEntity.assistantId),
            chatSuggestions = JsonInstant.decodeFromString(conversationEntity.chatSuggestions),
            isPinned = conversationEntity.isPinned,
            customSystemPrompt = conversationEntity.customSystemPrompt.ifEmpty { null },
            modeInjectionIds = JsonInstant.decodeFromString(conversationEntity.modeInjectionIds),
            lorebookIds = JsonInstant.decodeFromString(conversationEntity.lorebookIds),
            workspaceCwd = conversationEntity.workspaceCwd.ifEmpty { null },
            folderId = conversationEntity.folderId.ifEmpty { null }?.let { Uuid.parse(it) },
            config = conversationEntity.config.ifEmpty { null }?.let { JsonInstant.decodeFromString(it) },
            preview = conversationEntity.preview,
        )
    }

    fun getPinnedConversations(): Flow<List<Conversation>> {
        return conversationDAO
            .getPinnedConversations()
            .map { flow ->
                flow.map { entity ->
                    conversationEntityToConversation(entity, emptyList())
                }
            }
    }

    suspend fun updatePinStatus(conversationId: Uuid, isPinned: Boolean) {
        conversationDAO.updatePinStatus(
            id = conversationId.toString(),
            isPinned = isPinned,
        )
    }

    suspend fun updateConversationAssistant(conversationId: Uuid, assistantId: Uuid) {
        conversationDAO.updateAssistantId(conversationId.toString(), assistantId.toString())
    }

    /**
     * 只更新会话持有的配置（含注入绑定和工作目录），不重写消息节点。
     */
    suspend fun updateConversationConfig(conversation: Conversation) {
        conversationDAO.updateConfig(
            id = conversation.id.toString(),
            config = conversation.config?.let { JsonInstant.encodeToString(it).replaceLoneSurrogates() } ?: "",
            modeInjectionIds = JsonInstant.encodeToString(conversation.modeInjectionIds),
            lorebookIds = JsonInstant.encodeToString(conversation.lorebookIds),
            workspaceCwd = conversation.workspaceCwd ?: "",
        )
    }

    /**
     * 单列更新会话的文件夹归属，folderId 为 null 表示移出文件夹（未归类）。
     */
    suspend fun updateConversationFolderId(conversationId: Uuid, folderId: Uuid?) {
        conversationDAO.updateFolderId(
            id = conversationId.toString(),
            folderId = folderId?.toString() ?: ""
        )
    }

    suspend fun updateTitle(conversationId: Uuid, title: String) {
        conversationDAO.updateTitle(conversationId.toString(), title)
    }

    suspend fun updateCustomSystemPrompt(conversationId: Uuid, customSystemPrompt: String?) {
        conversationDAO.updateCustomSystemPrompt(conversationId.toString(), customSystemPrompt ?: "")
    }

    suspend fun updateChatSuggestions(conversationId: Uuid, chatSuggestions: List<String>) {
        conversationDAO.updateChatSuggestions(
            id = conversationId.toString(),
            chatSuggestions = JsonInstant.encodeToString(chatSuggestions).replaceLoneSurrogates(),
        )
    }

    private fun conversationSummaryToConversation(entity: LightConversationEntity): Conversation {
        return Conversation(
            id = Uuid.parse(entity.id),
            assistantId = Uuid.parse(entity.assistantId),
            title = entity.title,
            isPinned = entity.isPinned,
            createAt = Instant.ofEpochMilli(entity.createAt),
            updateAt = Instant.ofEpochMilli(entity.updateAt),
            messageNodes = emptyList(),
            folderId = entity.folderId.ifEmpty { null }?.let { Uuid.parse(it) },
            preview = entity.preview,
        )
    }

    private suspend fun loadMessageNodes(conversationId: String): List<MessageNode> {
        val favoriteNodeIds = favoriteDAO
            .getFavoriteNodeIdsOfConversation(conversationId)
            .mapNotNull { runCatching { Uuid.parse(it) }.getOrNull() }
            .toSet()

        return database.withTransaction {
            val nodes = mutableListOf<MessageNode>()
            var offset = 0
            val pageSize = 64
            while (true) {
                val page = try {
                    messageNodeDAO.getNodesOfConversationPaged(conversationId, pageSize, offset)
                } catch (e: SQLiteBlobTooBigException) {
                    e.printStackTrace()
                    offset += pageSize
                    continue
                } catch (e: CancellationException) {
                    // CancellationException 是 IllegalStateException 的子类，必须先重新抛出，否则取消后会在事务内无限循环
                    throw e
                } catch (e: IllegalStateException) {
                    e.printStackTrace()
                    offset += pageSize
                    continue
                }
                if (page.isEmpty()) break
                page.forEach { entity ->
                    val messages = decodeNodeMessages(entity) ?: return@forEach
                    val nodeId = Uuid.parse(entity.id)
                    nodes.add(
                        MessageNode(
                            id = nodeId,
                            messages = messages,
                            selectIndex = entity.selectIndex,
                            isFavorite = favoriteNodeIds.contains(nodeId)
                        )
                    )
                }
                offset += page.size
            }
            nodes
        }
    }

    private fun decodeNodeMessages(entity: MessageNodeEntity): List<UIMessage>? {
        try {
            return decodeMessages(entity.messages)
        } catch (e: SerializationException) {
            // 旧版本写入的落单代理字符可能吞掉了 JSON 里的引号或反斜杠，先尝试还原
            val repaired = entity.messages.splitSqliteMergedSurrogates()
            if (repaired != entity.messages) {
                try {
                    return decodeMessages(repaired).also {
                        Log.w(TAG, "decodeNodeMessages: repaired node ${entity.id}", e)
                    }
                } catch (_: SerializationException) {
                }
            }
            Log.e(TAG, "decodeNodeMessages: skip broken node ${entity.id}", e)
            return null
        }
    }

    private suspend fun saveMessageNodes(conversationId: String, nodes: List<MessageNode>) {
        val entities = nodes.mapIndexed { index, node ->
            MessageNodeEntity(
                id = node.id.toString(),
                conversationId = conversationId,
                nodeIndex = index,
                messages = encodeMessages(node.messages),
                selectIndex = node.selectIndex
            )
        }
        messageNodeDAO.insertAll(entities)
    }
}

/**
 * 轻量级的会话查询结果，不包含 nodes 和 suggestions 字段
 */
data class LightConversationEntity(
    val id: String,
    val assistantId: String,
    val title: String,
    val isPinned: Boolean,
    val createAt: Long,
    val updateAt: Long,
    val folderId: String = "",
    val preview: String = "",
)

data class ConversationPageResult(
    val items: List<Conversation>,
    val nextOffset: Int?,
)
