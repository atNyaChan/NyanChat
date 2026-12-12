package me.rerere.rikkahub.ui.components.ui

import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.OutputTransformation
import androidx.compose.foundation.text.input.TextFieldBuffer
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextObfuscationMode
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.OutlinedSecureTextField
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.TextFieldLabelScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.KeyboardType
import me.rerere.hugeicons.HugeIcons
import me.rerere.hugeicons.stroke.View
import me.rerere.hugeicons.stroke.ViewOff

/**
 * 口令/密钥输入框：默认遮蔽内容，右侧图标可临时显示明文。
 *
 * 单行用安全输入框（`OutlinedSecureTextField`，系统按密码输入处理）；需要换行的多行密钥
 * （如 RSA 私钥）改用普通多行输入框加 [ObscureTextOutputTransformation] 遮蔽显示内容，
 * 因为安全输入框只能单行。
 */
@Composable
fun SecretTextField(
    value: String,
    onValueChange: (String) -> Unit,
    label: @Composable (TextFieldLabelScope.() -> Unit)? = null,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    placeholder: @Composable (() -> Unit)? = null,
    supportingText: @Composable (() -> Unit)? = null,
    textStyle: TextStyle = LocalTextStyle.current,
    keyboardOptions: KeyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
    singleLine: Boolean = true,
    minLines: Int = 1,
    maxLines: Int = Int.MAX_VALUE,
) {
    var visible by remember { mutableStateOf(false) }
    val state = rememberSyncedTextFieldState(value, onValueChange)
    val trailingIcon: @Composable () -> Unit = {
        IconButton(onClick = { visible = !visible }) {
            Icon(
                imageVector = if (visible) HugeIcons.ViewOff else HugeIcons.View,
                contentDescription = null,
            )
        }
    }
    if (singleLine) {
        OutlinedSecureTextField(
            state = state,
            modifier = modifier,
            enabled = enabled,
            label = label,
            placeholder = placeholder,
            supportingText = supportingText,
            textStyle = textStyle,
            keyboardOptions = keyboardOptions,
            textObfuscationMode = if (visible) TextObfuscationMode.Visible else TextObfuscationMode.Hidden,
            trailingIcon = trailingIcon,
        )
    } else {
        OutlinedTextField(
            state = state,
            modifier = modifier,
            enabled = enabled,
            label = label,
            placeholder = placeholder,
            supportingText = supportingText,
            textStyle = textStyle,
            keyboardOptions = keyboardOptions,
            lineLimits = TextFieldLineLimits.MultiLine(
                minHeightInLines = minLines,
                maxHeightInLines = maxLines,
            ),
            outputTransformation = if (visible) null else ObscureTextOutputTransformation,
            trailingIcon = trailingIcon,
        )
    }
}

/**
 * 多行口令/密钥输入框的遮蔽变换：把缓冲区的每个字符都换成遮罩字符。
 *
 * 安全输入框只能单行，需要换行的私钥一类只能留在普通多行输入框里，用这个输出变换遮蔽显示内容。
 * 等长替换，光标位置与选区不需要额外的位置映射。
 */
object ObscureTextOutputTransformation : OutputTransformation {
    private const val MASK = "•"

    override fun TextFieldBuffer.transformOutput() {
        if (length == 0) return
        replace(0, length, MASK.repeat(length))
    }
}
