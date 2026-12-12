package me.rerere.rikkahub.ui.components.message

import android.content.ClipData
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import me.rerere.ai.provider.Model
import me.rerere.ai.ui.UIMessagePart
import me.rerere.hugeicons.HugeIcons
import me.rerere.hugeicons.stroke.Copy01
import me.rerere.hugeicons.stroke.Idea01
import me.rerere.hugeicons.stroke.Message01
import me.rerere.rikkahub.R
import me.rerere.rikkahub.data.datastore.ChainOfThoughtStyle
import me.rerere.rikkahub.data.model.Assistant
import me.rerere.rikkahub.data.model.AssistantAffectScope
import me.rerere.rikkahub.data.model.replaceRegexes
import me.rerere.rikkahub.ui.components.richtext.MarkdownBlock
import me.rerere.rikkahub.ui.components.richtext.SelectableContent
import me.rerere.rikkahub.ui.components.ui.ChainOfThoughtScope
import me.rerere.rikkahub.ui.components.ui.stepIconTint
import me.rerere.rikkahub.ui.components.ui.stepLabelColor
import me.rerere.rikkahub.ui.components.ui.stepLabelTextStyle
import me.rerere.rikkahub.ui.context.LocalSettings
import me.rerere.rikkahub.ui.modifier.shimmer
import me.rerere.rikkahub.utils.extractThinkingTitle
import me.rerere.rikkahub.utils.wordCount
import kotlin.time.Clock
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds
import kotlin.time.DurationUnit

enum class ReasoningCardState(val expanded: Boolean) {
    Collapsed(false),
    Preview(true),
    Expanded(true),
}

@Stable
private class ReasoningState(
    val scrollState: ScrollState,
    val expandState: MutableState<ReasoningCardState>,
    initialDuration: Duration,
) {
    var duration by mutableStateOf(initialDuration)

    fun onExpandedChange(nextExpanded: Boolean, loading: Boolean, defaultState: ReasoningCardState) {
        expandState.value = if (loading && defaultState != ReasoningCardState.Collapsed) {
            if (nextExpanded) ReasoningCardState.Expanded else ReasoningCardState.Preview
        } else {
            if (nextExpanded) ReasoningCardState.Expanded else ReasoningCardState.Collapsed
        }
    }
}

@Composable
private fun rememberReasoningState(
    reasoning: UIMessagePart.Reasoning,
    previewWhileLoading: Boolean,
): Pair<ReasoningState, Boolean> {
    val settings = LocalSettings.current
    val loading = reasoning.finishedAt == null
    val scrollState = rememberScrollState()
    val defaultState = when {
        !settings.displaySetting.showThinkingContent -> ReasoningCardState.Collapsed
        settings.displaySetting.showThinkingContentPreview -> ReasoningCardState.Preview
        else -> ReasoningCardState.Expanded
    }

    // 展开状态用 rememberSaveable 记住，思考块滚出屏幕被回收后再滚回来不会重置
    val expandState = rememberSaveable(reasoning.createdAt) {
        mutableStateOf(ReasoningCardState.Collapsed)
    }
    // 标记是否已处理过「生成结束」的展开/自动折叠，避免滚动回收重建后再次触发自动折叠
    var finishedHandled by rememberSaveable(reasoning.createdAt) { mutableStateOf(false) }

    val state = remember(reasoning.createdAt) {
        ReasoningState(
            scrollState = scrollState,
            expandState = expandState,
            initialDuration = reasoning.finishedAt?.let { it - reasoning.createdAt }
                ?: (Clock.System.now() - reasoning.createdAt)
        )
    }

    LaunchedEffect(reasoning.reasoning, loading) {
        if (loading) {
            if (!state.expandState.value.expanded && defaultState != ReasoningCardState.Collapsed && previewWhileLoading)
                state.expandState.value = defaultState
            scrollState.animateScrollTo(scrollState.maxValue)
        } else if (!finishedHandled) {
            finishedHandled = true
            if (state.expandState.value.expanded) {
                state.expandState.value = if (settings.displaySetting.autoCloseThinking)
                    ReasoningCardState.Collapsed
                else
                    ReasoningCardState.Expanded
            }
        }
    }

    LaunchedEffect(loading) {
        if (loading) {
            while (isActive) {
                state.duration = (reasoning.finishedAt ?: Clock.System.now()) - reasoning.createdAt
                delay(50)
            }
        }
    }

    return state to loading
}

@Composable
private fun ReasoningContent(
    reasoning: UIMessagePart.Reasoning,
    assistant: Assistant?,
    expandState: ReasoningCardState,
    scrollState: ScrollState,
    fadeHeight: Float,
    loading: Boolean,
) {
    val isPreview = expandState == ReasoningCardState.Preview
    val fontSizeRatio = LocalSettings.current.displaySetting.fontSizeRatio
    val bodySmall = MaterialTheme.typography.bodySmall
    val reasoningTextStyle = bodySmall.copy(
        fontSize = bodySmall.fontSize * fontSizeRatio,
        lineHeight = bodySmall.lineHeight * fontSizeRatio,
        fontFamily = LocalTextStyle.current.fontFamily,
    )
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .let { contentModifier ->
                if (isPreview) {
                    contentModifier
                        .graphicsLayer { alpha = 0.99f }
                        .drawWithCache {
                            val brush = Brush.verticalGradient(
                                startY = 0f,
                                endY = size.height,
                                colorStops = arrayOf(
                                    0.0f to Color.Transparent,
                                    (fadeHeight / size.height) to Color.Black,
                                    (1 - fadeHeight / size.height) to Color.Black,
                                    1.0f to Color.Transparent
                                )
                            )
                            onDrawWithContent {
                                drawContent()
                                drawRect(
                                    brush = brush,
                                    size = Size(size.width, size.height),
                                    blendMode = BlendMode.DstIn,
                                )
                            }
                        }
                        .heightIn(max = 100.dp)
                        .verticalScroll(scrollState)
                } else {
                    contentModifier
                }
            }
    ) {
        val reasoningContent = @Composable {
            MarkdownBlock(
                content = reasoning.reasoning.replaceRegexes(
                    assistant = assistant,
                    scope = AssistantAffectScope.ASSISTANT,
                    visual = true,
                ).trimEnd(),
                style = reasoningTextStyle,
                streaming = loading,
                modifier = Modifier.fillMaxSize(),
            )
        }
        // Markdown 由 BetterText 渲染，要用它自己的选择容器；生成中也可以选择
        SelectableContent {
            reasoningContent()
        }
    }
}

@Composable
fun ChainOfThoughtScope.ChatMessageReasoningStep(
    reasoning: UIMessagePart.Reasoning,
    model: Model?,
    assistant: Assistant?,
    messageEdited: Boolean,
    fadeHeight: Float = 64f,
    collapsedAdaptiveWidth: Boolean = false,
) {
    // 文本样式默认收起，生成中也不自动展开预览
    val previewWhileLoading = style == ChainOfThoughtStyle.CARD
    val (state, loading) = rememberReasoningState(
        reasoning = reasoning,
        previewWhileLoading = previewWhileLoading,
    )
    val thinkingTitle = reasoning.reasoning.extractThinkingTitle()
    val showThinkingTitle = loading && thinkingTitle != null
    val chatFontFamily = LocalTextStyle.current.fontFamily
    val clipboard = LocalClipboard.current
    val settings = LocalSettings.current
    val defaultState = if (!settings.displaySetting.showThinkingContent) {
        ReasoningCardState.Collapsed
    } else if (settings.displaySetting.showThinkingContentPreview) {
        ReasoningCardState.Preview
    } else {
        ReasoningCardState.Expanded
    }
    val scope = rememberCoroutineScope()
    val reasoningStatsColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f)
    val latestReasoning by rememberUpdatedState(reasoning.reasoning)
    val wordCount by produceState(
        initialValue = reasoning.reasoning.wordCount(),
        key1 = reasoning.createdAt,
        key2 = loading,
    ) {
        if (loading) {
            while (isActive) {
                val text = latestReasoning
                value = text.wordCount()
                delay(100)
            }
        } else {
            val text = latestReasoning
            value = text.wordCount()
        }
    }

    val expanded = state.expandState.value.expanded
    // 标题右侧的计时与（展开后的）词数/复制按钮；两者都没有时不给 extra，
    // 否则文本样式下「思考了 N 秒」和箭头之间会多出一段空白
    val showDurationBadge = showThinkingTitle && state.duration > 0.seconds

    ControlledChainOfThoughtStep(
        expanded = state.expandState.value == ReasoningCardState.Expanded,
        // 不预览时，生成中收起就直接收起，而不是退回预览
        onExpandedChange = { state.onExpandedChange(it, loading && previewWhileLoading, defaultState) },
        icon = {
            Icon(
                imageVector = HugeIcons.Idea01,
                contentDescription = null,
                modifier = Modifier.size(16.dp),
                tint = stepIconTint(cardTint = MaterialTheme.colorScheme.secondary),
            )
        },
        label = {
            if (showThinkingTitle) {
                ReasoningTitle(
                    title = thinkingTitle,
                    style = stepLabelTextStyle.copy(fontFamily = chatFontFamily),
                    color = stepLabelColor(),
                )
            } else if (messageEdited && !loading && state.duration <= Duration.ZERO) {
                Text(
                    text = stringResource(R.string.reasoning_title),
                    style = stepLabelTextStyle.copy(fontFamily = chatFontFamily),
                    color = stepLabelColor(),
                )
            } else {
                Text(
                    text = stringResource(
                        R.string.deep_thinking_seconds,
                        state.duration.toDouble(DurationUnit.SECONDS).toFloat()
                    ),
                    style = stepLabelTextStyle.copy(fontFamily = chatFontFamily),
                    color = stepLabelColor(),
                    modifier = Modifier.shimmer(isLoading = loading),
                )
            }
        },
        extra = if (showDurationBadge || expanded) {
            {
                Row(
                    modifier = Modifier.padding(end = 4.dp),
                    horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(6.dp),
                    verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
                ) {
                    if (showDurationBadge) {
                        Text(
                            text = state.duration.toString(DurationUnit.SECONDS, 1),
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = chatFontFamily),
                            color = stepLabelColor(),
                            modifier = Modifier.shimmer(isLoading = loading),
                        )
                    }
                    if (expanded) {
                        if (settings.displaySetting.showTokenUsage) ProvideTextStyle(
                            MaterialTheme.typography.labelSmall.copy(
                                color = reasoningStatsColor,
                                fontFamily = chatFontFamily,
                            )
                        ) {
                            ExpandableCountStatsItem(
                                value = wordCount,
                                suffix = " word",
                                icon = {
                                    Icon(
                                        imageVector = HugeIcons.Message01,
                                        contentDescription = "Words",
                                        modifier = Modifier.size(12.dp),
                                        tint = reasoningStatsColor,
                                    )
                                },
                            )
                        }
                        Icon(
                            imageVector = HugeIcons.Copy01,
                            contentDescription = stringResource(R.string.copy),
                            tint = reasoningStatsColor,
                            modifier = Modifier
                                .clip(CircleShape)
                                .clickable {
                                    scope.launch {
                                        clipboard.setClipEntry(
                                            ClipEntry(ClipData.newPlainText("reasoning.md", reasoning.reasoning))
                                        )
                                    }
                                }
                                .padding(4.dp)
                                .size(14.dp),
                        )
                    }
                }
            }
        } else {
            null
        },
        collapsedAdaptiveWidth = collapsedAdaptiveWidth,
        contentVisible = state.expandState.value != ReasoningCardState.Collapsed,
        content = {
            ReasoningContent(
                reasoning = reasoning,
                assistant = assistant,
                expandState = state.expandState.value,
                scrollState = state.scrollState,
                fadeHeight = fadeHeight,
                loading = loading,
            )
        },
    )
}


@Composable
private fun ReasoningTitle(title: String, style: TextStyle, color: Color) {
    AnimatedContent(
        targetState = title,
        transitionSpec = {
            (slideInVertically { height -> height } + fadeIn()).togetherWith(
                slideOutVertically { height -> -height } + fadeOut()
            )
        }
    ) {
        Text(
            text = it,
            style = style,
            color = color,
            modifier = Modifier
                .padding(horizontal = 4.dp)
                .shimmer(true),
        )
    }
}
