package xyz.larkzhh.lime.data.network

import okhttp3.Call
import okhttp3.Request
import xyz.larkzhh.lime.data.local.AccountSession
import xyz.larkzhh.lime.data.local.AccountSessions

/** 在调用线程捕获账号，不能等到 OkHttp 调度线程执行时才读取当前账号 */
class AccountCallFactory(
    private val delegate: Call.Factory,
    private val sessions: AccountSessions,
) : Call.Factory {
    override fun newCall(request: Request): Call = delegate.newCall(
        request.newBuilder().tag(AccountSession::class.java, sessions.capture()).build(),
    )
}
