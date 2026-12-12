package me.rerere.rikkahub.ui.components.ui

import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import kotlinx.coroutines.delay

// 外部值与输入框内容不同时先等这么久，确认不是异步落盘的旧回执再写回输入框
private const val SYNC_DEBOUNCE_MILLIS = 200L

/**
 * 把外部的 String 状态接到基于 [TextFieldState] 的输入框上。
 *
 * 输入框内容变化时回写 [onValueChange]；外部值变化时再写回输入框。设置页里的 [onValueChange]
 * 往往异步落盘，回执比输入慢一拍，所以外部值与输入框内容不同时先等一小会儿，确认它一直不同
 * 才当作来自别处（切换编辑对象、重置、加载）的改动写进输入框，避免刚输入的字符被旧值覆盖。
 */
@Composable
fun rememberSyncedTextFieldState(
    value: String,
    onValueChange: (String) -> Unit,
): TextFieldState {
    val state = remember { TextFieldState(value) }
    val currentValue by rememberUpdatedState(value)
    val currentOnValueChange by rememberUpdatedState(onValueChange)

    LaunchedEffect(state) {
        snapshotFlow { state.text.toString() }.collect { text ->
            if (text != currentValue) currentOnValueChange(text)
        }
    }
    LaunchedEffect(state, value) {
        if (value != state.text.toString()) {
            delay(SYNC_DEBOUNCE_MILLIS)
            if (value != state.text.toString()) {
                state.setTextAndPlaceCursorAtEnd(value)
            }
        }
    }
    return state
}
