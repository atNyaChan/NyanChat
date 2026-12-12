package me.rerere.rikkahub.ui.components.ai

import android.os.SystemClock
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.input.InputTransformation
import androidx.compose.foundation.text.input.TextFieldBuffer
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import me.rerere.hugeicons.HugeIcons
import me.rerere.hugeicons.stroke.Add01
import me.rerere.hugeicons.stroke.Remove01
import me.rerere.rikkahub.R
import me.rerere.rikkahub.ui.components.ui.rememberSyncedTextFieldState

// 按住步进按钮超过这个时间开始连按，之后按间隔连按
private const val STEPPER_HOLD_DELAY_MILLIS = 400L
private const val STEPPER_REPEAT_INTERVAL_MILLIS = 60L

// 连按中松手时系统还会补一次点击，距上一次连按不到这个时间的点击直接丢掉
private const val STEPPER_CLICK_GUARD_MILLIS = STEPPER_REPEAT_INTERVAL_MILLIS * 3

@Composable
fun CompressContextDialog(
    onDismiss: () -> Unit,
    onConfirm: (additionalPrompt: String, keepRecentMessages: Int) -> Unit
) {
    var additionalPrompt by remember { mutableStateOf("") }
    // 默认全部压缩，请求前缀与对话一致，缓存命中最好
    var keepRecentText by remember { mutableStateOf("0") }
    val keepRecentState = rememberSyncedTextFieldState(keepRecentText) { keepRecentText = it }
    val keepRecentMessages = keepRecentText.toIntOrNull() ?: 0

    // 确认后压缩在对话里后台进行，弹窗直接关掉：聊天页显示压缩中，停止生成可以取消
    AlertDialog(
        containerColor = MaterialTheme.colorScheme.surface,
        onDismissRequest = onDismiss,
        title = {
            Text(stringResource(R.string.chat_page_compress_context_title))
        },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Text(stringResource(R.string.chat_page_compress_context_desc))

                // Additional context input
                OutlinedTextField(
                    value = additionalPrompt,
                    onValueChange = { additionalPrompt = it },
                    label = {
                        Text(stringResource(R.string.chat_page_compress_additional_prompt))
                    },
                    placeholder = {
                        Text(stringResource(R.string.chat_page_compress_additional_prompt_hint))
                    },
                    modifier = Modifier.fillMaxWidth(),
                    maxLines = 4,
                )

                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = stringResource(R.string.chat_page_compress_keep_recent),
                            style = MaterialTheme.typography.titleSmall,
                            modifier = Modifier.weight(1f),
                        )
                        StepperIconButton(
                            icon = HugeIcons.Remove01,
                            contentDescription = stringResource(R.string.compress_context_decrease),
                            enabled = keepRecentMessages > 0,
                            onStep = { keepRecentText = (keepRecentMessages - 1).toString() },
                        )
                        BasicTextField(
                            state = keepRecentState,
                            inputTransformation = KeepRecentInputTransformation,
                            lineLimits = TextFieldLineLimits.SingleLine,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            textStyle = MaterialTheme.typography.titleMediumEmphasized.copy(
                                color = MaterialTheme.colorScheme.onSurface,
                                textAlign = TextAlign.Center,
                            ),
                            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                            modifier = Modifier
                                .padding(horizontal = 4.dp)
                                .width(56.dp)
                                .background(
                                    color = MaterialTheme.colorScheme.surfaceContainerHighest,
                                    shape = RoundedCornerShape(12.dp),
                                )
                                .padding(vertical = 8.dp),
                        )
                        StepperIconButton(
                            icon = HugeIcons.Add01,
                            contentDescription = stringResource(R.string.compress_context_increase),
                            onStep = { keepRecentText = (keepRecentMessages + 1).toString() },
                        )
                    }
                    Text(
                        text = stringResource(R.string.chat_page_compress_keep_recent_desc),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                onConfirm(additionalPrompt, keepRecentMessages)
                onDismiss()
            }) {
                Text(stringResource(R.string.common_confirm_action))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.common_cancel))
            }
        }
    )
}

/** 步进器的 −/+ 按钮：单击走一步，按住超过 [STEPPER_HOLD_DELAY_MILLIS] 后开始连续增减 */
@Composable
private fun StepperIconButton(
    icon: ImageVector,
    contentDescription: String,
    enabled: Boolean = true,
    onStep: () -> Unit,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val currentOnStep by rememberUpdatedState(onStep)
    var lastRepeatAt by remember { mutableLongStateOf(0L) }

    // 按下不动时连按；松手（pressed 变 false）或按钮变为不可用时自动取消
    LaunchedEffect(pressed, enabled) {
        if (!pressed || !enabled) return@LaunchedEffect
        delay(STEPPER_HOLD_DELAY_MILLIS)
        while (true) {
            currentOnStep()
            lastRepeatAt = SystemClock.uptimeMillis()
            delay(STEPPER_REPEAT_INTERVAL_MILLIS)
        }
    }

    FilledTonalIconButton(
        onClick = {
            // 连按结束时松手还会走一次点击，这里跳过，避免多走一步
            if (SystemClock.uptimeMillis() - lastRepeatAt > STEPPER_CLICK_GUARD_MILLIS) currentOnStep()
        },
        enabled = enabled,
        interactionSource = interactionSource,
    ) {
        Icon(icon, contentDescription = contentDescription)
    }
}

// 保留最近消息数只能用数字：只接受数字、最多 4 位，去掉前导 0
private object KeepRecentInputTransformation : InputTransformation {
    private const val MAX_DIGITS = 4

    override fun TextFieldBuffer.transformInput() {
        val digits = asCharSequence().filter(Char::isDigit).take(MAX_DIGITS)
        val normalized = digits.trimStart('0').ifEmpty { digits.take(1) }
        if (asCharSequence().toString() != normalized) {
            replace(0, length, normalized)
            placeCursorBeforeCharAt(length)
        }
    }
}
