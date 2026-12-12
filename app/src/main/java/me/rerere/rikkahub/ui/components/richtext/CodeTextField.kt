package me.rerere.rikkahub.ui.components.richtext

import androidx.compose.foundation.text.input.OutputTransformation
import androidx.compose.foundation.text.input.TextFieldBuffer
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.TextFieldLabelScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import me.rerere.bettertext.highlight.CodeHighlighter
import me.rerere.bettertext.highlight.LocalCodeHighlighter
import me.rerere.bettertext.highlight.MAX_HIGHLIGHTED_LENGTH
import me.rerere.bettertext.highlight.buildHighlightText
import me.rerere.rikkahub.ui.components.ui.rememberSyncedTextFieldState
import me.rerere.rikkahub.ui.context.LocalSettings
import me.rerere.rikkahub.ui.theme.AtomOneDarkPalette
import me.rerere.rikkahub.ui.theme.AtomOneLightPalette
import me.rerere.rikkahub.ui.theme.JetbrainsMono
import me.rerere.rikkahub.ui.theme.LocalDarkMode
import me.rerere.rikkahub.ui.theme.codeFontFeatureSettings

/**
 * 给可编辑的代码输入框加语法高亮。
 *
 * 只往缓冲区里加样式，不改动文本内容，因此光标位置与选区都不需要额外映射。
 * 超过 [MAX_HIGHLIGHTED_LENGTH] 的文本不高亮：高亮在主线程上随每次输入执行，长脚本产生上万
 * 个 span 后排版慢到足以让应用卡死。
 */
data class HighlightCodeOutputTransformation(
    val language: String,
    val highlighter: CodeHighlighter,
    val darkMode: Boolean,
) : OutputTransformation {
    override fun TextFieldBuffer.transformOutput() {
        if (length == 0 || length > MAX_HIGHLIGHTED_LENGTH) return
        val palette = if (darkMode) AtomOneDarkPalette else AtomOneLightPalette
        val highlighted = try {
            buildAnnotatedString {
                highlighter.highlight(asCharSequence().toString(), language).forEach {
                    buildHighlightText(it, palette)
                }
            }
        } catch (e: Exception) {
            return
        }
        // token 恰好覆盖整段文本，万一没有就不加超出末尾的样式
        highlighted.spanStyles.forEach { range ->
            if (range.end <= length) addStyle(range.item, range.start, range.end)
        }
    }
}

/**
 * 以 [language] 编辑 [value] 的代码输入框：带语法高亮、等宽字体，连字跟随设置。
 *
 * [onValueChange] 需要立即更新 [value]（例如写进 state）：与最后一次回写的文本不同的 [value]
 * 会被当成来自别处的改动，替换输入框里的文本。
 */
@Composable
fun CodeTextField(
    value: String,
    onValueChange: (String) -> Unit,
    language: String,
    modifier: Modifier = Modifier,
    label: @Composable (TextFieldLabelScope.() -> Unit)? = null,
    placeholder: @Composable (() -> Unit)? = null,
    supportingText: @Composable (() -> Unit)? = null,
    isError: Boolean = false,
    lineLimits: TextFieldLineLimits = TextFieldLineLimits.MultiLine(),
    textStyle: TextStyle = LocalTextStyle.current,
) {
    val state = rememberSyncedTextFieldState(value, onValueChange)
    val highlighter = LocalCodeHighlighter.current
    val darkMode = LocalDarkMode.current
    val codeLigatures = LocalSettings.current.displaySetting.enableCodeLigatures
    val outputTransformation = remember(language, highlighter, darkMode) {
        HighlightCodeOutputTransformation(language, highlighter, darkMode)
    }

    OutlinedTextField(
        state = state,
        modifier = modifier,
        label = label,
        placeholder = placeholder,
        supportingText = supportingText,
        isError = isError,
        outputTransformation = outputTransformation,
        lineLimits = lineLimits,
        textStyle = textStyle.merge(
            fontFamily = JetbrainsMono,
            fontFeatureSettings = codeLigatures.codeFontFeatureSettings,
        ),
    )
}
