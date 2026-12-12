package me.rerere.rikkahub.ui.pages.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import me.rerere.rikkahub.R
import me.rerere.rikkahub.data.datastore.Settings
import me.rerere.rikkahub.data.model.Assistant
import me.rerere.rikkahub.ui.components.ai.AssistantListItemContent
import me.rerere.rikkahub.ui.components.ui.AppBottomSheet
import me.rerere.rikkahub.ui.components.ui.BottomSheetColumn
import me.rerere.rikkahub.ui.components.ui.BottomSheetTitle
import me.rerere.rikkahub.ui.components.ui.OutlinedItemCard

/**
 * IM 模式新建会话前选择助手：首页的会话不按助手区分，直接沿用「当前助手」用户看不出会用哪个，所以每次都问一下。
 * 助手按用户自己排好的顺序显示，不把当前助手提前。
 */
@Composable
fun NewChatAssistantSheet(
    settings: Settings,
    onSelect: (Assistant) -> Unit,
    onDismiss: () -> Unit,
) {
    var selectedTagIds by remember { mutableStateOf(emptyList<String>()) }
    val assistants = remember(settings.assistants, selectedTagIds) {
        settings.assistants.filterByTags(selectedTagIds)
    }
    val defaultAssistantName = stringResource(R.string.assistant_page_default_assistant)

    AppBottomSheet(onDismissRequest = onDismiss) {
        BottomSheetColumn {
            BottomSheetTitle(
                text = stringResource(R.string.home_page_choose_assistant),
                modifier = Modifier.padding(bottom = 8.dp),
            )
            if (settings.assistantTags.isNotEmpty()) {
                AssistantTagFilter(
                    settings = settings,
                    selectedTagIds = selectedTagIds,
                    onChange = { selectedTagIds = it },
                    contentPadding = PaddingValues(bottom = 8.dp),
                )
                Spacer(Modifier.height(8.dp))
            }
            LazyColumn(
                modifier = Modifier.weight(1f, fill = false),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(assistants, key = { it.id }) { assistant ->
                    OutlinedItemCard(
                        onClick = { onSelect(assistant) },
                        modifier = Modifier.animateItem(),
                    ) {
                        AssistantListItemContent(
                            assistant = assistant,
                            displayName = assistant.name.ifBlank { defaultAssistantName },
                        )
                    }
                }
            }
        }
    }
}
