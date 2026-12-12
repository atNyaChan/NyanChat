package me.rerere.rikkahub.ui.pages.chat

import android.app.Application
import android.net.Uri
import android.os.SystemClock
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.core.net.toFile
import androidx.core.net.toUri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.datetime.toJavaLocalDateTime
import me.rerere.ai.provider.BuiltInTools
import me.rerere.ai.provider.Model
import me.rerere.ai.ui.UIMessage
import me.rerere.ai.ui.UIMessagePart
import me.rerere.ai.ui.isEmptyInputMessage
import me.rerere.rikkahub.AppScope
import me.rerere.rikkahub.R
import me.rerere.rikkahub.data.datastore.Settings
import me.rerere.rikkahub.data.datastore.SettingsStore
import me.rerere.rikkahub.data.files.ChatDraftStore
import me.rerere.rikkahub.data.files.FilesManager
import me.rerere.rikkahub.data.model.Assistant
import me.rerere.rikkahub.data.model.Avatar
import me.rerere.rikkahub.data.model.ChatDraft
import me.rerere.rikkahub.data.model.Conversation
import me.rerere.rikkahub.data.model.MessageNode
import me.rerere.rikkahub.data.model.NodeFavoriteTarget
import me.rerere.rikkahub.data.model.getAssistantOf
import me.rerere.rikkahub.data.model.getChatModelOf
import me.rerere.rikkahub.data.repository.ConversationRepository
import me.rerere.rikkahub.data.repository.FavoriteRepository
import me.rerere.rikkahub.service.BackgroundShellManager
import me.rerere.rikkahub.service.BackgroundShellTask
import me.rerere.rikkahub.service.ChatError
import me.rerere.rikkahub.service.ChatErrorSolution
import me.rerere.rikkahub.service.ChatService
import me.rerere.rikkahub.service.SessionActivity
import me.rerere.rikkahub.service.RequestContextStats
import me.rerere.rikkahub.ui.components.message.StreamingStatsSnapshot
import me.rerere.rikkahub.ui.hooks.ChatInputState
import me.rerere.rikkahub.ui.hooks.writeStringPreference
import me.rerere.rikkahub.web.ApiException
import java.time.Duration
import java.time.LocalDateTime
import java.util.Locale
import kotlin.time.Duration.Companion.milliseconds
import kotlin.uuid.Uuid

private const val TAG = "ChatVM"
private const val DRAFT_SAVE_DEBOUNCE_MS = 300L

// 生成中统计快照的推送间隔
private val STATS_SAMPLE_INTERVAL = 100.milliseconds

class ChatVM(
    id: String,
    // 会话还不存在时用这个助手新建，为空则用当前助手
    private val assistantId: String?,
    private val context: Application,
    private val settingsStore: SettingsStore,
    private val conversationRepo: ConversationRepository,
    private val chatService: ChatService,
    private val filesManager: FilesManager,
    private val favoriteRepository: FavoriteRepository,
    private val backgroundShellManager: BackgroundShellManager,
    private val draftStore: ChatDraftStore,
    private val appScope: AppScope,
) : ViewModel() {
    private val _conversationId: Uuid = Uuid.parse(id)
    val conversation: StateFlow<Conversation> = chatService.getConversationFlow(_conversationId)
    var chatListInitialized by mutableStateOf(false) // 聊天列表是否已经滚动到底部

    // 聊天输入状态 - 保存在 ViewModel 中避免 TransactionTooLargeException
    val inputState = ChatInputState()

    // 草稿恢复完成前不保存，否则空输入框会覆盖掉磁盘上的草稿；值为是否恢复出了草稿
    private val draftRestored = CompletableDeferred<Boolean>()
    private var savedDraft = ChatDraft()
    private var incomingContentHandled = false

    val voiceSession = VoiceSessionController(viewModelScope, context::getString) {
        chatService.enqueueVoiceMessage(_conversationId, it)
    }

    // 异步任务 (从ChatService获取，响应式)
    val conversationJob: StateFlow<Job?> =
        chatService
            .getGenerationJobStateFlow(_conversationId)
            .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    val sessionActivity: StateFlow<SessionActivity?> =
        chatService
            .getActivityFlow(_conversationId)
            .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    val processingStatus: StateFlow<String?> =
        chatService
            .getProcessingStatusFlow(_conversationId)

    // 当前正在生成的助手消息 id（多轮工具调用期间保持不变，手动编辑的消息不会命中）
    val generatingMessageId: StateFlow<Uuid?> =
        chatService
            .getGeneratingMessageIdFlow(_conversationId)
            .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    /**
     * 生成中的统计快照，固定每 0.1s 推送一次。
     *
     * 流式回复时每个 chunk 都会产生一条新的 [UIMessage]，统计信息不应该跟着每个 chunk 重算／重排；
     * 而 `generationTimeMs` 只在收到 chunk 时才重算，两次 chunk 之间会冻住，所以这里在后台线程按
     * 固定节奏把「消息 + 按时钟外推的生成耗时 + 墙钟耗时」打包推送，界面只负责渲染。
     * 不能用 `Flow.sample`：它的定时器跟着收集者（主线程）走，流式渲染压满主线程会丢掉错过的周期。
     * 生成结束后发 null，界面回退到使用最终消息。
     */
    val streamingStats: StateFlow<StreamingStatsSnapshot?> = run {
        val output = MutableStateFlow<StreamingStatsSnapshot?>(null)
        // 生成中消息 + 它最近一次变化（chunk 到达）的时刻；成对读写，避免两个协程之间共享可变字段
        val latest = MutableStateFlow<Pair<UIMessage?, Long>>(null to 0L)
        viewModelScope.launch(Dispatchers.Default) {
            launch {
                combine(conversation, generatingMessageId, conversationJob) { conversation, generatingId, job ->
                    // 只在确实有生成任务时给快照；生成结束立即发 null，界面切回最终消息
                    if (job == null) {
                        null
                    } else {
                        // generatingMessageId 在占位消息被正式回复替换的瞬间可能还没对齐，
                        // 对不上时退回最后一条消息，由调用方按消息 id 过滤
                        conversation.messageNodes
                            .firstOrNull { it.currentMessage.id == generatingId }
                            ?.currentMessage
                            ?: conversation.messageNodes.lastOrNull()?.currentMessage
                    }
                }.collect { message ->
                    // 同一个消息对象重复发射不算内容变化，否则外推的生成耗时会一直被打回原值
                    if (latest.value.first !== message) {
                        latest.value = message to SystemClock.elapsedRealtime()
                    }
                }
            }
            while (isActive) {
                val (message, changedAt) = latest.value
                val now = SystemClock.elapsedRealtime()
                output.value = message?.let {
                    StreamingStatsSnapshot(
                        message = it,
                        // generationTimeMs 只统计到最近一个 chunk 为止，两次 chunk 之间按时钟继续走表
                        liveGenerationMillis = it.generationTimeMs?.let { millis ->
                            millis + (now - changedAt).coerceAtLeast(0)
                        },
                        elapsedMillis = Duration.between(
                            it.createdAt.toJavaLocalDateTime(),
                            LocalDateTime.now(),
                        ).toMillis().coerceAtLeast(0),
                    )
                }
                delay(STATS_SAMPLE_INTERVAL)
            }
        }
        output.asStateFlow()
    }

    val translatingMessageIds: StateFlow<Set<Uuid>> = chatService.translatingMessages
        .map { translating ->
            translating.asSequence()
                .filter { it.first == _conversationId }
                .map { it.second }
                .toSet()
        }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptySet())

    val conversationJobs = chatService
        .getConversationJobs()
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyMap())

    @OptIn(FlowPreview::class)
    private fun launchDraftSync() = viewModelScope.launch {
        chatService.initializeConversation(_conversationId, assistantId?.let { Uuid.parse(it) })
        draftRestored.complete(restoreDraft())
        launch {
            chatService.conversationDeletedFlow.collect { id ->
                if (id != _conversationId) return@collect
                // 草稿文件和附件已经随会话删掉了，这里只清内存
                savedDraft = ChatDraft()
                inputState.clearInput()
            }
        }
        snapshotFlow { inputState.toDraft() }
            .debounce(DRAFT_SAVE_DEBOUNCE_MS)
            .collect { saveDraft(it) }
    }

    init {
        // 添加对话引用
        chatService.addConversationReference(_conversationId)

        // 初始化对话，之后恢复并持续保存输入草稿
        launchDraftSync()

        // 记住对话ID, 方便下次启动恢复
        context.writeStringPreference("lastConversationId", _conversationId.toString())
    }

    override fun onCleared() {
        voiceSession.stop()
        flushDraft()
        super.onCleared()
        // 移除对话引用
        chatService.removeConversationReference(_conversationId)
    }

    /** 返回是否恢复出了草稿 */
    private suspend fun restoreDraft(): Boolean {
        val draft = draftStore.load(_conversationId) ?: return false
        if (!inputState.isEmpty() || inputState.isEditing()) return false
        val editingId = draft.editingMessageId
        // 被编辑的消息不在了或者内容已经变了（比如在网页端改过），按原内容合并会覆盖掉新内容
        val editingStale = editingId != null && conversation.value.getMessageNodeByMessageId(editingId)
            ?.messages?.firstOrNull { it.id == editingId }?.parts != draft.editingParts
        inputState.restoreDraft(if (editingStale) draft.withoutEditing() else draft)
        savedDraft = draft
        return true
    }

    /**
     * 分享/快捷方式带进来的文字和文件。每个 VM 只处理一次，避免旋转屏幕时重复填入；
     * 已经恢复出草稿时以草稿为准：页面重建后路由参数还在，但用户在草稿里可能已经改过了。
     */
    fun applyIncomingContent(files: List<Uri>, text: String?) {
        if (incomingContentHandled) return
        incomingContentHandled = true
        if (files.isEmpty() && text.isNullOrEmpty()) return
        viewModelScope.launch {
            if (draftRestored.await()) return@launch
            if (files.isNotEmpty()) {
                inputState.messageContent = withContext(Dispatchers.IO) { createIncomingParts(files) }
            }
            if (!text.isNullOrEmpty()) inputState.setMessageText(text)
        }
    }

    private fun createIncomingParts(files: List<Uri>): List<UIMessagePart> {
        // 每个来源文件各自查 MIME 并复制到输入框临时目录，两个列表一一对应，避免下标错位
        val parts = buildList {
            files.forEach { source ->
                val localUri = filesManager.createChatFilesByContents(listOf(source)).firstOrNull()
                    ?: return@forEach
                val localFile = runCatching { localUri.toFile() }.getOrNull()
                val type = filesManager.getFileMimeType(source)
                    ?: localFile?.let(filesManager::guessLocalFileMimeType)
                when {
                    type?.startsWith("image/") == true -> add(UIMessagePart.Image(url = localUri.toString()))
                    type?.startsWith("video/") == true -> add(UIMessagePart.Video(url = localUri.toString()))
                    type?.startsWith("audio/") == true -> add(UIMessagePart.Audio(url = localUri.toString()))
                }
            }
        }
        val dedupedUrls = filesManager.dedupeTempAttachments(
            candidates = parts.mapNotNull { part ->
                when (part) {
                    is UIMessagePart.Image -> part.url
                    is UIMessagePart.Video -> part.url
                    is UIMessagePart.Audio -> part.url
                    else -> null
                }
            }.map(Uri::parse),
            existingUrls = emptyList(),
        ).accepted.mapTo(mutableSetOf()) { it.toString() }
        return parts.filter { part ->
            val url = when (part) {
                is UIMessagePart.Image -> part.url
                is UIMessagePart.Video -> part.url
                is UIMessagePart.Audio -> part.url
                else -> null
            }
            url != null && url in dedupedUrls
        }
    }

    private suspend fun saveDraft(draft: ChatDraft) {
        if (draft == savedDraft) return
        draftStore.save(_conversationId, draft)
        savedDraft = draft
    }

    // viewModelScope 已经取消，防抖中还没写盘的改动放到 appScope 里写
    private fun flushDraft() {
        if (!draftRestored.isCompleted) return
        val draft = inputState.toDraft()
        // 草稿只服务本次运行，没落库的新会话离开后没有入口能回来了
        val reachable = chatService.isConversationPersisted(_conversationId)
        appScope.launch {
            if (reachable) {
                saveDraft(draft)
            } else {
                // 草稿和它的附件一起清掉
                draftStore.discard(_conversationId, draft)
            }
        }
    }

    // 用户设置
    val settings: StateFlow<Settings> =
        settingsStore.settingsFlow.stateIn(viewModelScope, SharingStarted.Eagerly, Settings.dummy())

    // 流式输出时会话每个 chunk 都在变，助手和模型只取决于下面这几个字段
    private val configuredConversation = conversation.distinctUntilChanged { old, new ->
        old.assistantId == new.assistantId && old.config == new.config &&
            old.modeInjectionIds == new.modeInjectionIds && old.lorebookIds == new.lorebookIds
    }

    // 会话视角下的助手：会话开始后，模型、思考级别、搜索等以会话上固定的配置为准
    val assistant: StateFlow<Assistant> = combine(settings, configuredConversation) { settings, conversation ->
        settings.getAssistantOf(conversation)
    }.stateIn(viewModelScope, SharingStarted.Eagerly, settings.value.getAssistantOf(conversation.value))

    // 当前模型
    val currentChatModel: StateFlow<Model?> = combine(settings, configuredConversation) { settings, conversation ->
        settings.getChatModelOf(conversation)
    }.stateIn(viewModelScope, SharingStarted.Lazily, settings.value.getChatModelOf(conversation.value))

    // 错误状态
    val errors: StateFlow<List<ChatError>> = chatService.errors

    fun dismissError(id: Uuid) = chatService.dismissError(id)

    fun clearAllErrors() = chatService.clearAllErrors()

    val messageQueue = chatService.getInboxFlow(_conversationId)

    fun removeQueuedMessage(id: Uuid) = chatService.removeInboxItem(_conversationId, id)

    fun beginEditQueuedMessage(id: Uuid) = chatService.beginEditQueuedMessage(_conversationId, id)

    fun finishEditQueuedMessage(id: Uuid, parts: List<UIMessagePart>?) =
        chatService.finishEditQueuedMessage(_conversationId, id, parts)

    fun resumeMessageQueue() = chatService.resumeInbox(_conversationId)

    // 这个会话启动的后台命令，按启动时间排序
    val backgroundTasks: StateFlow<List<BackgroundShellTask>> = backgroundShellManager.tasks
        .map { tasks -> tasks.values.filter { it.conversationId == _conversationId }.sortedBy { it.startedAt } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    suspend fun stopBackgroundTask(id: String) = backgroundShellManager.stop(id)

    // 生成完成
    val generationDoneFlow: SharedFlow<Uuid> = chatService.generationDoneFlow

    // MCP管理器
    val mcpManager = chatService.mcpManager

    // 更新设置
    fun updateSettings(fn: (Settings) -> Settings): Job {
        return viewModelScope.launch {
            var oldSettings: Settings? = null
            var newSettings: Settings? = null
            settingsStore.update { old ->
                fn(old).also { new ->
                    oldSettings = old
                    newSettings = new
                }
            }
            // 检查用户头像是否有变化，如果有则删除旧头像
            checkUserAvatarDelete(oldSettings ?: return@launch, newSettings ?: return@launch)
        }
    }

    // 检查用户头像删除
    private suspend fun checkUserAvatarDelete(oldSettings: Settings, newSettings: Settings) {
        val oldAvatar = oldSettings.displaySetting.userAvatar
        val newAvatar = newSettings.displaySetting.userAvatar

        if (oldAvatar is Avatar.Image && oldAvatar != newAvatar) {
            filesManager.deleteChatFiles(listOf(oldAvatar.url.toUri()))
        }
    }

    // 聊天页对助手的修改：新会话直接改助手，会话开始后只改当前会话
    fun updateAssistant(assistant: Assistant) {
        viewModelScope.launch {
            chatService.updateChatAssistant(_conversationId) { assistant }
        }
    }

    // 新会话开始前归入抽屉里选中的文件夹
    suspend fun updateDraftFolder(folderId: Uuid?) {
        chatService.updateDraftConversationFolder(_conversationId, folderId)
    }

    // 设置聊天模型
    fun setChatModel(model: Model) {
        viewModelScope.launch {
            chatService.updateChatAssistant(_conversationId) {
                it.copy(
                    chatModelId = model.id,
                    // 新模型不支持内置搜索时回退到本地搜索
                    useBuiltInSearch = it.useBuiltInSearch && BuiltInTools.Search in model.tools,
                )
            }
        }
    }

    // 切换搜索方式
    fun updateSearch(enableWebSearch: Boolean, builtInSearch: Boolean) {
        viewModelScope.launch {
            chatService.updateChatSearch(_conversationId, enableWebSearch, builtInSearch)
        }
    }

    // fork：切换当前会话是否跟随助手设置
    fun setFollowAssistant(follow: Boolean) {
        viewModelScope.launch {
            chatService.updateChatFollowAssistant(_conversationId, follow)
        }
    }

    /**
     * 处理消息发送
     *
     * @param content 消息内容
     * @param answer 是否触发消息生成，如果为false，则仅添加消息到消息列表中
     */
    fun handleMessageSend(content: List<UIMessagePart>,answer: Boolean = true) {
        if (content.isEmptyInputMessage()) return
        chatService.sendMessage(_conversationId, content, answer)
    }

    suspend fun estimateRequestContextStats(editingMessageId: Uuid? = null): RequestContextStats {
        return chatService.estimateRequestContextStats(_conversationId, editingMessageId)
    }

    fun handleMessageEdit(parts: List<UIMessagePart>, messageId: Uuid) {
        if (parts.isEmptyInputMessage()) return
        viewModelScope.launch {
            try {
                chatService.editMessage(_conversationId, messageId, parts)
            } catch (e: CancellationException) {
                throw e
            } catch (e: ApiException) {
                // 生成中编辑被 ChatService 拒绝，用错误卡片说明原因
                chatService.addError(
                    error = e,
                    conversationId = _conversationId,
                    title = context.getString(R.string.error_title_operation),
                )
            }
        }
    }

    fun handleCompressContext(additionalPrompt: String, keepRecentMessages: Int) {
        viewModelScope.launch {
            chatService.compressConversation(
                _conversationId,
                additionalPrompt,
                keepRecentMessages,
            ).onFailure {
                chatService.addError(
                    it,
                    _conversationId,
                    title = context.getString(R.string.error_title_compress_conversation),
                )
            }
        }
    }

    suspend fun forkMessage(message: UIMessage): Conversation {
        return chatService.forkConversationAtMessage(_conversationId, message.id)
    }

    fun deleteMessage(message: UIMessage) {
        viewModelScope.launch {
            try {
                chatService.deleteMessage(_conversationId, message)
            } catch (e: CancellationException) {
                throw e
            } catch (e: ApiException) {
                // 生成中删除被 ChatService 拒绝，用错误卡片说明原因
                chatService.addError(
                    error = e,
                    conversationId = _conversationId,
                    title = context.getString(R.string.error_title_operation),
                )
            }
        }
    }

    fun regenerateAtMessage(message: UIMessage) {
        chatService.regenerateAtMessage(_conversationId, message.id)
    }

    fun handleToolApproval(
        toolCallId: String,
        approved: Boolean,
        reason: String = ""
    ) {
        chatService.handleToolApproval(_conversationId, toolCallId, approved, reason)
    }

    fun handleToolAnswer(
        toolCallId: String,
        answer: String,
    ) {
        chatService.handleToolApproval(_conversationId, toolCallId, approved = true, answer = answer)
    }

    fun stopGeneration() {
        viewModelScope.launch {
            chatService.stopGeneration(_conversationId)
        }
    }

    fun updateTitle(title: String) {
        viewModelScope.launch {
            chatService.updateTitle(_conversationId, title)
        }
    }

    fun deleteConversation(conversation: Conversation): Job =
        viewModelScope.launch {
            chatService.deleteConversation(conversation.id)
        }

    fun updateConversationTitle(conversation: Conversation, title: String) {
        viewModelScope.launch {
            chatService.updateTitle(conversation.id, title)
        }
    }

    fun updatePinnedStatus(conversation: Conversation) {
        viewModelScope.launch {
            chatService.toggleConversationPinned(conversation.id)
        }
    }

    fun moveConversationToAssistant(
        conversation: Conversation,
        targetAssistantId: Uuid,
        targetFolderId: Uuid? = null,
    ) {
        viewModelScope.launch {
            chatService.moveConversationToAssistant(conversation.id, targetAssistantId, targetFolderId)
            if (conversation.id == _conversationId) {
                settingsStore.selectAssistant(targetAssistantId)
            }
        }
    }

    fun translateMessage(message: UIMessage, targetLanguage: Locale) {
        chatService.translateMessage(_conversationId, message, targetLanguage)
    }

    fun generateTitle(conversation: Conversation, force: Boolean = false) {
        viewModelScope.launch {
            chatService.generateTitle(conversation.id, force)
        }
    }

    fun generateTitleCandidate(conversation: Conversation, onResult: (String) -> Unit) {
        viewModelScope.launch {
            val full = conversationRepo.getConversationById(conversation.id) ?: return@launch
            runCatching {
                chatService.generateTitleCandidate(full)
            }.onSuccess(onResult).onFailure { error ->
                error.printStackTrace()
                chatService.addError(
                    error = error,
                    conversationId = _conversationId,
                    title = context.getString(R.string.error_title_generate_title),
                    solution = ChatErrorSolution.CheckFastModelSettings,
                )
            }
        }
    }

    fun clearTranslationField(messageId: Uuid) {
        viewModelScope.launch {
            chatService.clearTranslationField(_conversationId, messageId)
        }
    }

    fun cancelTranslation(messageId: Uuid) {
        viewModelScope.launch {
            chatService.cancelTranslation(_conversationId, messageId)
        }
    }

    fun updateConversationSystemPrompt(systemPrompt: String?) {
        viewModelScope.launch {
            chatService.updateConversationSystemPrompt(_conversationId, systemPrompt)
        }
    }

    fun moveConversationToFolder(folderId: Uuid?) {
        viewModelScope.launch {
            chatService.moveConversationToFolder(_conversationId, folderId)
        }
    }

    fun updateWorkspaceCwd(workspaceCwd: String?) {
        viewModelScope.launch {
            chatService.updateWorkspaceCwd(_conversationId, workspaceCwd)
        }
    }

    // fork：分支的排序/切换（ChatMessageBranch 的整条节点变换）
    fun updateConversationNode(nodeId: Uuid, update: (MessageNode) -> MessageNode) {
        viewModelScope.launch {
            chatService.updateMessageNode(_conversationId, nodeId, update)
        }
    }

    fun toggleMessageFavorite(node: MessageNode) {
        viewModelScope.launch {
            val currentlyFavorited = favoriteRepository.isNodeFavorited(_conversationId, node.id)
            if (currentlyFavorited) {
                favoriteRepository.removeNodeFavorite(_conversationId, node.id)
            } else {
                favoriteRepository.addNodeFavorite(
                    NodeFavoriteTarget(
                        conversationId = _conversationId,
                        conversationTitle = conversation.value.title,
                        nodeId = node.id,
                        node = node
                    )
                )
            }

            chatService.setNodeFavorite(_conversationId, node.id, favorite = !currentlyFavorited)
        }
    }

}
