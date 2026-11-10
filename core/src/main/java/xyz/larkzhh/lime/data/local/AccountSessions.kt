package xyz.larkzhh.lime.data.local

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.asContextElement
import kotlinx.coroutines.cancel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** 同一账号退出后再次登录属于不同会话，刷新 Token 不更换会话 */
data class AccountSession(val userId: Long?, val generation: Long)

class AccountChangedException : CancellationException("账号已切换")

/** 将异步工作、本地读写以及创建网络 Call 的过程绑定到发起时的账号 */
class AccountSessions(initialUserId: Long?) {
    private val state = MutableStateFlow(AccountSession(initialUserId, 0))
    private val bound = ThreadLocal<AccountSession?>()
    val changes = state.asStateFlow()
    val current: AccountSession get() = state.value

    fun capture(): AccountSession = bound.get() ?: current
    fun isCurrent(session: AccountSession): Boolean = current == session

    fun checkCurrent(session: AccountSession) {
        if (!isCurrent(session)) throw AccountChangedException()
    }

    /** 页面上的多次仓库调用必须属于同一账号，切换后停止旧页面工作 */
    fun scope(parent: CoroutineScope): CoroutineScope {
        val session = capture()
        val scope = CoroutineScope(parent.coroutineContext +
            SupervisorJob(parent.coroutineContext[Job]) + bound.asContextElement(session))
        scope.launch(start = CoroutineStart.UNDISPATCHED) {
            changes.first { it != session }
            scope.cancel(AccountChangedException())
        }
        return scope
    }

    @Synchronized
    fun changeUser(userId: Long?) {
        if (current.userId != userId) state.value = AccountSession(userId, current.generation + 1)
    }

    suspend fun <T> withSession(session: AccountSession = capture(), block: suspend () -> T): T {
        checkCurrent(session)
        return withContext(bound.asContextElement(session)) {
            coroutineScope {
                val owner = this
                val watcher = launch(start = CoroutineStart.UNDISPATCHED) {
                    changes.first { it != session }
                    owner.cancel(AccountChangedException())
                }
                try {
                    checkCurrent(session)
                    val result = block()
                    checkCurrent(session)
                    result
                } finally {
                    watcher.cancel()
                }
            }
        }
    }
}
