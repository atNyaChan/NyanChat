package me.rerere.rikkahub.ui.hooks

import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.platform.LocalDensity

/**
 * 键盘弹出时把列表往下滚一段，保证输入框上方的最后一条消息不会被挡住。
 *
 * [canScroll] 按键盘高度变化 delta 决定要不要跟着滚；不滚时高度照样记下，下次按新的差值算。
 * 聊天页在把某条用户消息置顶期间会关掉收起方向的滚动，否则键盘收起时的滚动会抢走滚动动画的半路，
 * 把锚点挤下去；弹出键盘（delta > 0）照常往上滚。
 */
@Composable
fun ImeLazyListAutoScroller(
    lazyListState: LazyListState,
    canScroll: (delta: Int) -> Boolean = { true },
) {
    val ime = WindowInsets.ime
    val localDensity = LocalDensity.current
    val currentCanScroll by rememberUpdatedState(canScroll)
    var imeHeigh by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) {
        snapshotFlow {
            ime.getBottom(localDensity)
        }.collect { keyboardHeight ->
            if (keyboardHeight > 0) {
                val delta = keyboardHeight - imeHeigh
                if (currentCanScroll(delta)) {
                    lazyListState.scrollBy(delta.toFloat())
                }
                imeHeigh = keyboardHeight
            }
        }
    }
}
