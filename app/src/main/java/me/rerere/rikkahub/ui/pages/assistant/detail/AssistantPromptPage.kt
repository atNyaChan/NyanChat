package me.rerere.rikkahub.ui.pages.assistant.detail

import me.rerere.hugeicons.HugeIcons
import me.rerere.hugeicons.stroke.Add01
import me.rerere.hugeicons.stroke.ArrowDown01
import me.rerere.hugeicons.stroke.ArrowRight01
import me.rerere.hugeicons.stroke.Delete01
import me.rerere.hugeicons.stroke.Refresh03
import me.rerere.hugeicons.stroke.Tick01
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.BasicAlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LargeFlexibleTopAppBar
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.fastForEach
import androidx.compose.ui.util.fastForEachIndexed
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import me.rerere.ai.core.MessageRole
import me.rerere.ai.provider.Model
import me.rerere.ai.ui.UIMessage
import me.rerere.ai.ui.UIMessagePart
import me.rerere.rikkahub.R
import me.rerere.rikkahub.Screen
import me.rerere.rikkahub.data.ai.transformers.DefaultPlaceholderProvider
import me.rerere.rikkahub.data.ai.transformers.TemplateTransformer
import me.rerere.rikkahub.data.ai.transformers.TransformerContext
import me.rerere.rikkahub.data.datastore.Settings
import me.rerere.rikkahub.data.model.Assistant
import me.rerere.rikkahub.data.model.AssistantAffectScope
import me.rerere.rikkahub.data.model.AssistantRegex
import me.rerere.rikkahub.data.model.Conversation
import me.rerere.rikkahub.data.model.ConversationSettingsMode
import me.rerere.rikkahub.data.model.toMessageNode
import me.rerere.rikkahub.ui.components.message.ChatMessage
import me.rerere.rikkahub.ui.components.nav.BackButton
import me.rerere.rikkahub.ui.components.ui.CardGroup
import me.rerere.rikkahub.ui.components.ui.ConnectedChoiceButtons
import me.rerere.rikkahub.ui.components.ui.ConnectedChoiceLabel
import me.rerere.rikkahub.ui.components.ui.OutlinedItemCard
import me.rerere.rikkahub.ui.components.ui.switchItem
import me.rerere.rikkahub.ui.components.ui.rememberCardGroupItemShape
import me.rerere.rikkahub.ui.components.ui.ExtensionSelector
import me.rerere.rikkahub.ui.components.ui.Select
import me.rerere.rikkahub.ui.components.ui.Tag
import me.rerere.rikkahub.ui.components.ui.TextArea
import me.rerere.rikkahub.ui.components.ui.DeleteConfirmDialog
import me.rerere.rikkahub.ui.context.LocalNavController
import me.rerere.rikkahub.ui.context.LocalSettings
import me.rerere.rikkahub.ui.theme.ChatFontProvider
import me.rerere.rikkahub.ui.theme.CustomColors
import me.rerere.rikkahub.ui.theme.JetbrainsMono
import me.rerere.rikkahub.ui.theme.codeFontFeatureSettings
import me.rerere.rikkahub.ui.theme.rememberScreenEdgeCornerShape
import me.rerere.rikkahub.utils.UiState
import me.rerere.rikkahub.utils.insertAtCursor
import me.rerere.rikkahub.utils.onError
import me.rerere.rikkahub.utils.onSuccess
import org.koin.androidx.compose.koinViewModel
import org.koin.compose.koinInject
import org.koin.core.parameter.parametersOf
import sh.calvin.reorderable.ReorderableColumn
import kotlin.uuid.Uuid

@Composable
fun AssistantPromptPage(id: String) {
    val vm: AssistantDetailVM = koinViewModel(
        parameters = {
            parametersOf(id)
        }
    )
    val assistant by vm.assistant.collectAsStateWithLifecycle()
    val settings by vm.settings.collectAsStateWithLifecycle()
    val conversations by vm.conversations.collectAsStateWithLifecycle()
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()

    Scaffold(
        topBar = {
            LargeFlexibleTopAppBar(
                title = {
                    Text(stringResource(R.string.assistant_page_tab_prompt))
                },
                navigationIcon = {
                    BackButton()
                },
                scrollBehavior = scrollBehavior,
                colors = CustomColors.topBarColors,
            )
        },
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        containerColor = CustomColors.topBarColors.containerColor,
    ) { innerPadding ->
        AssistantPromptContent(
            innerPadding = innerPadding,
            assistant = assistant,
            settings = settings,
            conversations = conversations,
            onUpdate = { vm.update(it) },
            onConversationSettingsModeChange = vm::updateConversationSettingsMode,
            onConversationIndependentChange = vm::setConversationIndependent,
            onAllConversationsIndependentChange = vm::setAllConversationsIndependent,
        )
    }
}

@Composable
private fun AssistantPromptContent(
    innerPadding: PaddingValues,
    assistant: Assistant,
    settings: Settings,
    conversations: List<Conversation>,
    onUpdate: (Assistant) -> Unit,
    onConversationSettingsModeChange: (ConversationSettingsMode) -> Unit,
    onConversationIndependentChange: (Uuid, Boolean) -> Unit,
    onAllConversationsIndependentChange: (Boolean) -> Unit,
) {
    val context = LocalContext.current
    val navController = LocalNavController.current
    val templateTransformer = koinInject<TemplateTransformer>()
    var pendingPresetDeleteIndex by remember { mutableStateOf<Int?>(null) }
    var pendingRegexDeleteIndex by remember { mutableStateOf<Int?>(null) }
    var expandedRegexIds by remember { mutableStateOf(emptySet<Uuid>()) }
    var showConversationSettingsDialog by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(innerPadding)
            .consumeWindowInsets(innerPadding)
            .imePadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp)
            .padding(top = 8.dp)
            .padding(bottom = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        CardGroup {
            item(
                headlineContent = {},
                supportingContent = {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        // 不使用 rememberTextFieldState：它会把整段文本和撤销历史写进 saved state，
                        // 提示词过大时切后台会触发 TransactionTooLargeException。
                        // 内容已通过 onUpdate 持久化，无需再走 saved state。
                        val systemPromptValue = remember {
                            TextFieldState(initialText = assistant.systemPrompt)
                        }
                        LaunchedEffect(Unit) {
                            snapshotFlow { systemPromptValue.text }.collect {
                                onUpdate(
                                    assistant.copy(
                                        systemPrompt = it.toString()
                                    )
                                )
                            }
                        }

                        TextArea(
                            state = systemPromptValue,
                            label = stringResource(R.string.assistant_page_system_prompt),
                            minLines = 3,
                            maxLines = 10,
                            collapsible = true,
                        )

                        Column {
                            Text(
                                text = stringResource(R.string.assistant_page_available_variables),
                                style = MaterialTheme.typography.labelSmall
                            )
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(2.dp),
                                verticalArrangement = Arrangement.spacedBy(2.dp),
                            ) {
                                DefaultPlaceholderProvider.placeholders.forEach { (k, info) ->
                                    Tag(
                                        onClick = {
                                            systemPromptValue.insertAtCursor("{{$k}}")
                                        }
                                    ) {
                                        info.displayName()
                                        Text(": {{$k}}")
                                    }
                                }
                            }
                        }
                    }
                },
            )
            switchItem(
                checked = assistant.allowConversationSystemPrompt,
                onCheckedChange = {
                    onUpdate(
                        assistant.copy(
                            allowConversationSystemPrompt = it
                        )
                    )
                },
                supportingContent = {
                    Text(stringResource(R.string.assistant_page_allow_conversation_system_prompt_desc))
                },
                headlineContent = {
                    Text(stringResource(R.string.assistant_page_allow_conversation_system_prompt))
                },
            )
            item(
                onClick = if (assistant.conversationSettingsMode == ConversationSettingsMode.PER_CONVERSATION) {
                    { showConversationSettingsDialog = true }
                } else null,
                headlineContent = {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            Text(stringResource(R.string.chat_page_use_independent_conversation_settings))
                            Text(
                                text = stringResource(R.string.assistant_page_use_independent_conversation_settings_desc),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        if (assistant.conversationSettingsMode == ConversationSettingsMode.PER_CONVERSATION) {
                            Icon(HugeIcons.ArrowRight01, null)
                        }
                    }
                },
                supportingContent = {
                    ConnectedChoiceButtons(
                        options = ConversationSettingsMode.entries,
                        selected = assistant.conversationSettingsMode,
                        onSelect = onConversationSettingsModeChange,
                        modifier = Modifier.padding(top = 8.dp),
                    ) { mode, selected ->
                        ConnectedChoiceLabel(
                            text = stringResource(
                                when (mode) {
                                    ConversationSettingsMode.OFF -> R.string.common_off
                                    ConversationSettingsMode.PER_CONVERSATION ->
                                        R.string.assistant_page_use_independent_conversation_settings_per_conversation
                                    ConversationSettingsMode.ON -> R.string.common_on
                                }
                            ),
                            selected = selected,
                        )
                    }
                },
            )
        }

        Card(
            colors = CustomColors.cardColorsOnSurfaceContainer,
            shape = rememberScreenEdgeCornerShape(),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(420.dp)
                    .padding(8.dp),
            ) {
                Text(
                    text = stringResource(R.string.assistant_page_tab_extensions),
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                )
                ExtensionSelector(
                    modifier = Modifier.weight(1f),
                    assistant = assistant,
                    settings = settings,
                    onUpdate = onUpdate,
                    onNavigateToQuickMessages = {
                        navController.navigate(Screen.QuickMessages)
                    },
                    onNavigateToModeInjections = {
                        navController.navigate(Screen.ModeInjections)
                    },
                    onNavigateToLorebooks = {
                        navController.navigate(Screen.Lorebooks)
                    },
                    onNavigateToSkills = {
                        navController.navigate(Screen.Skills)
                    },
                )
            }
        }

        val messageTemplateSection: @Composable () -> Unit = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.assistant_page_message_template_desc))
                Text(buildAnnotatedString {
                    append(stringResource(R.string.assistant_page_template_variables_label))
                    append(" ")
                    append(stringResource(R.string.assistant_page_template_variable_role))
                    append(": ")
                    withStyle(SpanStyle(color = MaterialTheme.colorScheme.primary)) {
                        append("{{ role }}")
                    }
                    append(", ")
                    append(stringResource(R.string.assistant_page_template_variable_message))
                    append(": ")
                    withStyle(SpanStyle(color = MaterialTheme.colorScheme.primary)) {
                        append("{{ message }}")
                    }
                    append(", ")
                    append(stringResource(R.string.assistant_page_template_variable_time))
                    append(": ")
                    withStyle(SpanStyle(color = MaterialTheme.colorScheme.primary)) {
                        append("{{ time }}")
                    }
                    append(", ")
                    append(stringResource(R.string.assistant_page_template_variable_date))
                    append(": ")
                    withStyle(SpanStyle(color = MaterialTheme.colorScheme.primary)) {
                        append("{{ date }}")
                    }
                })
                val missingMessage = "{{ message }}" !in assistant.messageTemplate
                OutlinedTextField(
                    value = assistant.messageTemplate,
                    onValueChange = { onUpdate(assistant.copy(messageTemplate = it)) },
                    modifier = Modifier.fillMaxWidth(),
                    minLines = 3,
                    maxLines = 15,
                    isError = missingMessage,
                    supportingText = if (missingMessage) {
                        { Text(stringResource(R.string.assistant_page_message_template_missing_message)) }
                    } else null,
                    textStyle = LocalTextStyle.current.copy(
                        fontSize = 12.sp,
                        fontFamily = JetbrainsMono,
                        fontFeatureSettings = LocalSettings.current.displaySetting.enableCodeLigatures.codeFontFeatureSettings,
                        lineHeight = 16.sp
                    ),
                    trailingIcon = {
                        IconButton(
                            onClick = {
                                onUpdate(assistant.copy(messageTemplate = "{{ message }}"))
                            },
                            enabled = assistant.messageTemplate != "{{ message }}",
                        ) {
                            Icon(
                                imageVector = HugeIcons.Refresh03,
                                contentDescription = null,
                            )
                        }
                    },
                )
                Column(
                    modifier = Modifier
                        .clip(MaterialTheme.shapes.large)
                        .background(MaterialTheme.colorScheme.background)
                        .padding(8.dp)
                        .fillMaxWidth()
                ) {
                Text(
                    text = stringResource(R.string.assistant_page_template_preview),
                    style = MaterialTheme.typography.titleSmall
                )
                val rawMessages = listOf(
                    UIMessage.user("Hello"),
                    UIMessage.assistant("Hello! How can I help you?"),
                )
                val preview by produceState<UiState<List<UIMessage>>>(
                    UiState.Success(rawMessages),
                    assistant
                ) {
                    value = runCatching {
                        UiState.Success(
                            templateTransformer.transform(
                                ctx = TransformerContext(
                                    context = context,
                                    model = Model(modelId = "gpt-4o", displayName = "GPT-4o"),
                                    assistant = assistant,
                                    settings = settings
                                ),
                                messages = rawMessages
                            )
                        )
                    }.getOrElse {
                        UiState.Error(it)
                    }
                }
                preview.onError {
                    Text(
                        text = it.message ?: it.javaClass.name,
                        color = MaterialTheme.colorScheme.error
                    )
                }
                preview.onSuccess {
                    ChatFontProvider(displaySetting = settings.displaySetting) {
                        it.fastForEach { message ->
                            ChatMessage(
                                node = message.toMessageNode(),
                                onFork = {},
                                onRegenerate = {},
                                onEdit = {},
                                onShare = {},
                                onDelete = {},
                                onUpdate = { _, _ -> },
                                lastMessage = false,
                                showNerdLine = true,
                            )
                        }
                    }
                }
                }
            }
        }

        val addPresetMessage = {
            val lastRole = assistant.presetMessages.lastOrNull()?.role ?: MessageRole.ASSISTANT
            val nextRole = when (lastRole) {
                MessageRole.USER -> MessageRole.ASSISTANT
                MessageRole.ASSISTANT -> MessageRole.USER
                else -> MessageRole.USER
            }
            onUpdate(
                assistant.copy(
                    presetMessages = assistant.presetMessages + UIMessage(
                        role = nextRole,
                        parts = listOf(UIMessagePart.Text(""))
                    )
                )
            )
        }

        CardGroup {
            item(
                // 整卡可点击：点击标题任意位置即可添加预设消息
                onClick = addPresetMessage,
                headlineContent = {
                    Text(stringResource(R.string.assistant_page_preset_messages))
                },
                supportingContent = {
                    Text(stringResource(R.string.assistant_page_preset_messages_desc))
                },
                trailingContent = {
                    IconButton(
                        onClick = addPresetMessage,
                        modifier = Modifier.size(32.dp),
                    ) {
                        Icon(HugeIcons.Add01, null)
                    }
                },
            )
            assistant.presetMessages.fastForEachIndexed { index, presetMessage ->
                item(
                    headlineContent = {},
                    supportingContent = {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Select(
                                options = listOf(MessageRole.USER, MessageRole.ASSISTANT),
                                selectedOption = presetMessage.role,
                                onOptionSelected = { role ->
                                    onUpdate(
                                        assistant.copy(
                                            presetMessages =
                                                assistant.presetMessages.mapIndexed { i, msg ->
                                                    if (i == index) msg.copy(role = role) else msg
                                                }
                                        )
                                    )
                                },
                                modifier = Modifier.width(160.dp)
                            )
                            OutlinedTextField(
                                value = presetMessage.toText(),
                                onValueChange = { text ->
                                    onUpdate(
                                        assistant.copy(
                                            presetMessages =
                                                assistant.presetMessages.mapIndexed { i, msg ->
                                                    if (i == index) {
                                                        msg.copy(parts = listOf(UIMessagePart.Text(text)))
                                                    } else {
                                                        msg
                                                    }
                                                }
                                        )
                                    )
                                },
                                modifier = Modifier.fillMaxWidth(),
                                maxLines = 6
                            )
                        }
                    },
                    trailingContent = {
                        IconButton(onClick = { pendingPresetDeleteIndex = index }) {
                            Icon(HugeIcons.Delete01, null)
                        }
                    },
                )
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            val addRegex = {
                val regexId = Uuid.random()
                expandedRegexIds = expandedRegexIds + regexId
                onUpdate(
                    assistant.copy(
                        regexes = assistant.regexes + AssistantRegex(id = regexId)
                    )
                )
            }
            CardGroup(continueToNext = assistant.regexes.isNotEmpty()) {
                item(
                    // 整卡可点击：点击标题任意位置即可添加正则
                    onClick = addRegex,
                    headlineContent = {
                        Text(stringResource(R.string.assistant_page_regex_title))
                    },
                    supportingContent = {
                        Text(stringResource(R.string.assistant_page_regex_desc))
                    },
                    trailingContent = {
                        IconButton(
                            onClick = addRegex,
                            modifier = Modifier.size(32.dp),
                        ) {
                            Icon(HugeIcons.Add01, null)
                        }
                    },
                )
            }
            val haptic = LocalHapticFeedback.current
            ReorderableColumn(
                list = assistant.regexes,
                onSettle = { fromIndex, toIndex ->
                    val regexes = assistant.regexes.toMutableList().apply {
                        add(toIndex, removeAt(fromIndex))
                    }
                    onUpdate(assistant.copy(regexes = regexes))
                },
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) { index, regex, isDragging ->
                key(regex.id) {
                    ReorderableItem(modifier = Modifier.fillMaxWidth()) {
                        AssistantRegexCard(
                            regex = regex,
                            onUpdate = onUpdate,
                            assistant = assistant,
                            index = index,
                            onRequestDelete = {
                                pendingRegexDeleteIndex = index
                            },
                            expanded = regex.id in expandedRegexIds,
                            onExpandedChange = { expanded ->
                                expandedRegexIds = if (expanded) {
                                    expandedRegexIds + regex.id
                                } else {
                                    expandedRegexIds - regex.id
                                }
                            },
                            shape = rememberCardGroupItemShape(
                                isFirst = false,
                                isLast = index == assistant.regexes.lastIndex,
                            ),
                            modifier = Modifier.scale(
                                if (isDragging) 0.95f else 1f
                            ).longPressDraggableHandle(
                                enabled = regex.id !in expandedRegexIds && assistant.regexes.size > 1,
                                onDragStarted = {
                                    haptic.performHapticFeedback(
                                        HapticFeedbackType.GestureThresholdActivate
                                    )
                                },
                                onDragStopped = {
                                    haptic.performHapticFeedback(
                                        HapticFeedbackType.GestureEnd
                                    )
                                },
                            ),
                        )
                    }
                }
            }
        }

        CardGroup {
            item(
                headlineContent = {
                    Text(stringResource(R.string.assistant_page_message_template))
                },
                supportingContent = { messageTemplateSection() },
            )
        }
    }

    if (showConversationSettingsDialog) {
        ConversationSettingsDialog(
            conversations = conversations,
            onSetConversationIndependent = onConversationIndependentChange,
            onSetAllConversationsIndependent = onAllConversationsIndependentChange,
            onDismiss = { showConversationSettingsDialog = false },
        )
    }

    DeleteConfirmDialog(
        show = pendingPresetDeleteIndex != null,
        type = stringResource(R.string.delete_type_preset_message),
        onConfirm = {
            pendingPresetDeleteIndex?.let { index ->
                onUpdate(
                    assistant.copy(
                        presetMessages = assistant.presetMessages.filterIndexed { i, _ -> i != index }
                    )
                )
            }
            pendingPresetDeleteIndex = null
        },
        onDismiss = { pendingPresetDeleteIndex = null },
    )
    DeleteConfirmDialog(
        show = pendingRegexDeleteIndex != null,
        type = stringResource(R.string.delete_type_regex),
        onConfirm = {
            pendingRegexDeleteIndex?.let { index ->
                onUpdate(
                    assistant.copy(
                        regexes = assistant.regexes.filterIndexed { i, _ -> i != index }
                    )
                )
            }
            pendingRegexDeleteIndex = null
        },
        onDismiss = { pendingRegexDeleteIndex = null },
    )
}

@Composable
private fun ConversationSettingsDialog(
    conversations: List<Conversation>,
    onSetConversationIndependent: (Uuid, Boolean) -> Unit,
    onSetAllConversationsIndependent: (Boolean) -> Unit,
    onDismiss: () -> Unit,
) {
    val independent = conversations.filter { it.config?.followAssistant != true }
    val following = conversations.filter { it.config?.followAssistant == true }
    val maxHeight = LocalWindowInfo.current.containerDpSize.height * 0.8f

    BasicAlertDialog(onDismissRequest = onDismiss) {
        Surface(
            shape = rememberScreenEdgeCornerShape(),
            color = MaterialTheme.colorScheme.surface,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = maxHeight)
                    .padding(
                        start = 24.dp,
                        top = 24.dp,
                        end = 24.dp,
                        bottom = 16.dp,
                    ),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = stringResource(R.string.assistant_page_conversation_independent_settings_dialog_title),
                    style = MaterialTheme.typography.headlineSmall,
                )
                CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides 0.dp) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        TextButton(
                            onClick = { onSetAllConversationsIndependent(false) },
                            modifier = Modifier.heightIn(min = 32.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                        ) {
                            Text(stringResource(R.string.common_disable_all))
                        }
                        TextButton(
                            onClick = { onSetAllConversationsIndependent(true) },
                            modifier = Modifier.heightIn(min = 32.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                        ) {
                            Text(stringResource(R.string.common_enable_all))
                        }
                    }
                }
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f, fill = false)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    independent.forEach { conversation ->
                        ConversationSettingsItem(
                            conversation = conversation,
                            independent = true,
                            onSetConversationIndependent = onSetConversationIndependent,
                        )
                    }
                    if (independent.isNotEmpty() && following.isNotEmpty()) {
                        HorizontalDivider()
                    }
                    following.forEach { conversation ->
                        ConversationSettingsItem(
                            conversation = conversation,
                            independent = false,
                            onSetConversationIndependent = onSetConversationIndependent,
                        )
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                ) {
                    TextButton(onClick = onDismiss) {
                        Text(stringResource(R.string.common_ok))
                    }
                }
            }
        }
    }
}

@Composable
private fun ConversationSettingsItem(
    conversation: Conversation,
    independent: Boolean,
    onSetConversationIndependent: (Uuid, Boolean) -> Unit,
) {
    OutlinedItemCard(
        onClick = { onSetConversationIndependent(conversation.id, !independent) },
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = conversation.title.ifBlank { stringResource(R.string.conversation_untitled) },
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Switch(
                checked = independent,
                onCheckedChange = { onSetConversationIndependent(conversation.id, it) },
            )
        }
    }
}

@Composable
private fun AssistantRegexCard(
    regex: AssistantRegex,
    onUpdate: (Assistant) -> Unit,
    assistant: Assistant,
    index: Int,
    onRequestDelete: () -> Unit,
    expanded: Boolean,
    onExpandedChange: (Boolean) -> Unit,
    shape: Shape = MaterialTheme.shapes.extraSmall,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = shape,
        color = CustomColors.listItemColors.containerColor,
    ) {
        Column(
            modifier = Modifier
                .padding(horizontal = 8.dp, vertical = 8.dp)
                .animateContentSize(MaterialTheme.motionScheme.defaultSpatialSpec()),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier
                    .clip(MaterialTheme.shapes.large)
                    .clickable { onExpandedChange(!expanded) }
                    .padding(start = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val arrowRotation by animateFloatAsState(
                    targetValue = if (expanded) 180f else 0f,
                    animationSpec = MaterialTheme.motionScheme.fastSpatialSpec(),
                )
                Icon(
                    imageVector = HugeIcons.ArrowDown01,
                    contentDescription = null,
                    modifier = Modifier
                        .padding(end = 12.dp)
                        .rotate(arrowRotation),
                )
                Text(
                    text = regex.name.ifBlank { stringResource(R.string.assistant_page_regex_untitled) },
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Switch(
                    checked = regex.enabled,
                    onCheckedChange = { enabled ->
                        onUpdate(
                            assistant.copy(
                                regexes = assistant.regexes.mapIndexed { i, reg ->
                                    if (i == index) {
                                        reg.copy(enabled = enabled)
                                    } else {
                                        reg
                                    }
                                }
                            )
                        )
                    },
                    modifier = Modifier.padding(start = 8.dp)
                )
                IconButton(onClick = onRequestDelete) {
                    Icon(
                        imageVector = HugeIcons.Delete01,
                        contentDescription = stringResource(R.string.common_delete),
                        tint = MaterialTheme.colorScheme.primary,
                    )
                }
            }
            if (expanded) {
                Column(
                    modifier = Modifier.padding(start = 8.dp, end = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedTextField(
                        value = regex.name,
                        onValueChange = { name ->
                            onUpdate(
                                assistant.copy(
                                    regexes = assistant.regexes.mapIndexed { i, reg ->
                                        if (i == index) {
                                            reg.copy(name = name)
                                        } else {
                                            reg
                                        }
                                    }
                                )
                            )
                        },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text(stringResource(R.string.assistant_page_regex_name)) }
                    )

                    OutlinedTextField(
                        value = regex.findRegex,
                        onValueChange = { findRegex ->
                            onUpdate(
                                assistant.copy(
                                    regexes = assistant.regexes.mapIndexed { i, reg ->
                                        if (i == index) {
                                            reg.copy(findRegex = findRegex.trim())
                                        } else {
                                            reg
                                        }
                                    }
                                )
                            )
                        },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text(stringResource(R.string.assistant_page_regex_find_regex)) },
                        placeholder = { Text("e.g., \\b\\w+@\\w+\\.\\w+\\b") },
                    )

                    OutlinedTextField(
                        value = regex.replaceString,
                        onValueChange = { replaceString ->
                            onUpdate(
                                assistant.copy(
                                    regexes = assistant.regexes.mapIndexed { i, reg ->
                                        if (i == index) {
                                            reg.copy(replaceString = replaceString)
                                        } else {
                                            reg
                                        }
                                    }
                                )
                            )
                        },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text(stringResource(R.string.assistant_page_regex_replace_string)) },
                        placeholder = { Text("e.g., [EMAIL]") }
                    )

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.assistant_page_regex_visual_only),
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.weight(1f)
                        )
                        Switch(
                            checked = regex.visualOnly,
                            onCheckedChange = { visualOnly ->
                                onUpdate(
                                    assistant.copy(
                                        regexes = assistant.regexes.mapIndexed { i, reg ->
                                            if (i == index) {
                                                reg.copy(visualOnly = visualOnly)
                                            } else {
                                                reg
                                            }
                                        }
                                    )
                                )
                            }
                        )
                    }

                    Text(
                        text = stringResource(R.string.assistant_page_regex_affecting_scopes),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 4.dp)
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        AssistantAffectScope.entries.forEach { scope ->
                            val selected = scope in regex.affectingScope
                            FilterChip(
                                selected = selected,
                                onClick = {
                                    val newScopes = if (selected) {
                                        regex.affectingScope - scope
                                    } else {
                                        regex.affectingScope + scope
                                    }
                                    onUpdate(
                                        assistant.copy(
                                            regexes = assistant.regexes.mapIndexed { i, reg ->
                                                if (i == index) {
                                                    reg.copy(affectingScope = newScopes)
                                                } else {
                                                    reg
                                                }
                                            }
                                        )
                                    )
                                },
                                label = {
                                    Text(scope.name.lowercase().replaceFirstChar { it.uppercase() })
                                },
                                leadingIcon = if (selected) {
                                    {
                                        Icon(
                                            imageVector = HugeIcons.Tick01,
                                            contentDescription = null,
                                            modifier = Modifier.size(FilterChipDefaults.IconSize),
                                        )
                                    }
                                } else null,
                            )
                        }
                    }
                }
            }
        }
    }
}
