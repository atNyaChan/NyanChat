package me.rerere.rikkahub.data.remote

import okhttp3.Call
import okhttp3.OkHttpClient
import okhttp3.Request

/**
 * 按当前设置选择底层 OkHttpClient 的包装客户端。
 *
 * OkHttp 的协议列表在客户端创建后不可修改，因此预先构建普通客户端与仅允许 HTTP/1.1 的客户端，
 * 两者共享同一个 Dispatcher 与连接池，每次 newCall/newBuilder 时按设置选择，切换无需重启。
 * 基类只使用公开的无参构造（OkHttp 的 Builder 构造函数是 internal），实际请求始终交给两个底层客户端。
 */
class ProtocolSelectingOkHttpClient(
    private val defaultClient: OkHttpClient,
    private val http1Client: OkHttpClient,
    private val forceHttp1: () -> Boolean,
) : OkHttpClient() {
    override fun newCall(request: Request): Call = currentClient().newCall(request)

    override fun newBuilder(): OkHttpClient.Builder = currentClient().newBuilder()

    private fun currentClient(): OkHttpClient =
        if (forceHttp1()) http1Client else defaultClient
}
