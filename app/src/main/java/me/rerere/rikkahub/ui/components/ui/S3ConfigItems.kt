package me.rerere.rikkahub.ui.components.ui

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import me.rerere.rikkahub.R
import me.rerere.rikkahub.data.sync.s3.S3Config

/**
 * S3 连接信息的表单项，备份和媒体上传的配置共用。
 */
fun CardGroupScope.s3ConnectionItems(
    config: S3Config,
    onUpdate: (S3Config) -> Unit,
) {
    item(
        headlineContent = {},
        supportingContent = {
            OutlinedTextField(
                modifier = Modifier.fillMaxWidth(),
                value = config.endpoint,
                onValueChange = { onUpdate(config.copy(endpoint = it.trim())) },
                label = { Text(stringResource(R.string.backup_page_s3_endpoint)) },
                placeholder = { Text("https://s3.amazonaws.com") },
                singleLine = true
            )
        },
    )
    item(
        headlineContent = {},
        supportingContent = {
            OutlinedTextField(
                modifier = Modifier.fillMaxWidth(),
                value = config.accessKeyId,
                onValueChange = { onUpdate(config.copy(accessKeyId = it.trim())) },
                label = { Text(stringResource(R.string.backup_page_s3_access_key_id)) },
                singleLine = true
            )
        },
    )
    item(
        headlineContent = {},
        supportingContent = {
            SecretTextField(
                modifier = Modifier.fillMaxWidth(),
                value = config.secretAccessKey,
                onValueChange = { onUpdate(config.copy(secretAccessKey = it.trim())) },
                label = { Text(stringResource(R.string.backup_page_s3_secret_access_key)) },
            )
        },
    )
    item(
        headlineContent = {},
        supportingContent = {
            OutlinedTextField(
                modifier = Modifier.fillMaxWidth(),
                value = config.bucket,
                onValueChange = { onUpdate(config.copy(bucket = it.trim())) },
                label = { Text(stringResource(R.string.backup_page_s3_bucket)) },
                placeholder = { Text("my-bucket") },
                singleLine = true
            )
        },
    )
    switchItem(
        checked = config.pathStyle,
        onCheckedChange = { onUpdate(config.copy(pathStyle = it)) },
        supportingContent = { Text(stringResource(R.string.backup_page_s3_path_style_desc)) },
        headlineContent = { Text(stringResource(R.string.backup_page_s3_path_style)) },
    )
    item(
        headlineContent = {},
        supportingContent = {
            OutlinedTextField(
                modifier = Modifier.fillMaxWidth(),
                value = config.region,
                onValueChange = { onUpdate(config.copy(region = it.trim())) },
                label = { Text(stringResource(R.string.backup_page_s3_region)) },
                placeholder = { Text("auto") },
                singleLine = true
            )
        },
    )
}
