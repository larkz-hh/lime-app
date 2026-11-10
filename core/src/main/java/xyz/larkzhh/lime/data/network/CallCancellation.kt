package xyz.larkzhh.lime.data.network

import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import okhttp3.Call

/** 取消协程时关闭 socket，让阻塞中的 SSE 读取立即结束，不等待读取超时 */
internal suspend fun <T> Call.withCancellation(block: suspend () -> T): T = coroutineScope {
    val call = this@withCancellation
    val cancellation = launch(Dispatchers.IO, start = CoroutineStart.UNDISPATCHED) {
        try {
            awaitCancellation()
        } finally {
            call.cancel()
        }
    }
    try {
        block()
    } finally {
        cancellation.cancel()
    }
}
