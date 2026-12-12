package me.rerere.ai.provider

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import me.rerere.ai.util.fetchBody
import me.rerere.ai.util.json
import me.rerere.ai.util.mergeCustomHeaders
import me.rerere.common.http.getByKey
import me.rerere.common.http.jsonArrayOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody

private val TEMPLATE_VARIABLE = Regex("""\{\{\s*(\w+)\s*\}\}""")

// 余额按币种返回的内置提供商（DeepSeek），只有它的 balance_infos 需要合并成 CNY+USD 显示
private const val CURRENCY_BALANCE_HOST = "api.deepseek.com"

/** 替换模板里的 `{{name}}`，引用了不存在的变量时报错 */
fun renderQuotaTemplate(template: String, variable: (String) -> String?): String =
    TEMPLATE_VARIABLE.replace(template) { match ->
        val name = match.groupValues[1]
        variable(name) ?: throw IllegalArgumentException("Unknown variable {{$name}}")
    }

/**
 * 执行 API Key 类提供商的自定义额度查询，没有开启时返回 null。
 *
 * 先放提供商级的自定义请求头，再写入查询配置的请求头，同名时以查询配置为准。
 */
internal suspend fun OkHttpClient.runQuotaQuery(
    setting: ProviderSetting.ApiKey,
    nextApiKey: () -> String,
): ProviderQuota.Balance? = withContext(Dispatchers.IO) {
    val query = setting.quotaQuery.takeIf { it.enabled } ?: return@withContext null
    // URL、请求头和请求体引用的是同一个 key
    val apiKey by lazy(nextApiKey)
    val render = { template: String ->
        renderQuotaTemplate(template) { name ->
            when (name) {
                QuotaQuery.VARIABLE_BASE_URL -> setting.baseUrl
                QuotaQuery.VARIABLE_API_KEY -> apiKey
                else -> null
            }
        }
    }
    val request = Request.Builder()
        .url(render(query.url.trim()))
        .headers(setting.mergeCustomHeaders())
        .apply {
            query.headers
                .filter { it.name.isNotBlank() }
                .forEach { header(it.name.trim(), render(it.value)) }
        }
        .apply {
            when (query.method) {
                QuotaQueryMethod.GET -> get()
                QuotaQueryMethod.POST -> post(render(query.body).toRequestBody("application/json".toMediaType()))
            }
        }
        .build()
    val body = json.parseToJsonElement(fetchBody(request)).jsonObject
    // 只有 DeepSeek 的余额按币种分开返回，显示为 x.xxCNY+x.xxUSD；
    // 同形状但只想取单个金额的提供商（如 MIMO 的 balance_infos[0].total_available）按 resultPath 原样取值
    if (setting.baseUrl.contains(CURRENCY_BALANCE_HOST, ignoreCase = true)) {
        body["balance_infos"]?.jsonArrayOrNull?.let { balanceInfos ->
            val balances = balanceInfos.associate { element ->
                val balance = element.jsonObject
                balance["currency"]?.jsonPrimitive?.content.orEmpty().uppercase() to
                    (balance["total_balance"]?.jsonPrimitive?.content?.toDoubleOrNull() ?: 0.0)
            }
            return@withContext ProviderQuota.Balance(
                listOf("CNY", "USD").joinToString("+") { currency ->
                    "%.2f%s".format(java.util.Locale.US, balances[currency] ?: 0.0, currency)
                }
            )
        }
    }
    val value = body.getByKey(query.resultPath)
    ProviderQuota.Balance(value.toDoubleOrNull()?.let { "%.2f".format(it) } ?: value)
}
