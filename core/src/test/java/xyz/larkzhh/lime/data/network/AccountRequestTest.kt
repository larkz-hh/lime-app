package xyz.larkzhh.lime.data.network

import com.google.gson.Gson
import io.mockk.*
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import okhttp3.*
import okhttp3.Call
import org.junit.Assert.*
import org.junit.Test
import xyz.larkzhh.lime.data.local.AccountSession
import xyz.larkzhh.lime.data.local.AccountSessions
import xyz.larkzhh.lime.data.local.TokenStorage
import java.io.IOException

class AccountRequestTest {
    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    @Test fun cancellingStreamCancelsUnderlyingCall() = runTest {
        val call = mockk<Call>(relaxed = true)
        val job = launch { call.withCancellation { awaitCancellation() } }
        runCurrent()
        job.cancelAndJoin()
        verify(exactly = 1) { call.cancel() }
    }

    @Test fun callCapturesAccountBeforeOkHttpExecutesIt() = runTest {
        val sessions = AccountSessions(123)
        val delegate = mockk<Call.Factory>()
        val request = slot<Request>()
        every { delegate.newCall(capture(request)) } returns mockk()
        AccountCallFactory(delegate, sessions).newCall(Request.Builder().url("https://example.test/").build())
        sessions.changeUser(456)
        assertEquals(123L, request.captured.tag(AccountSession::class.java)?.userId)
    }

    @Test fun queuedRequestCannotUseNewAccountsToken() {
        val sessions = AccountSessions(123)
        val session = sessions.current
        sessions.changeUser(456)
        val tokens = mockk<TokenStorage>()
        every { tokens.sessions } returns sessions
        val chain = mockk<Interceptor.Chain>()
        every { chain.request() } returns Request.Builder().url("https://example.test/")
            .tag(AccountSession::class.java, session).build()
        assertThrows(IOException::class.java) { AuthInterceptor(tokens, "https://example.test/", Gson()).intercept(chain) }
        verify(exactly = 0) { chain.proceed(any()) }
        verify(exactly = 0) { tokens.accessToken }
    }

    @Test fun responseFromOldAccountIsClosedAndRejected() {
        val sessions = AccountSessions(123)
        val tokens = mockk<TokenStorage>()
        every { tokens.sessions } returns sessions
        every { tokens.isAccessTokenValid() } returns true
        every { tokens.accessToken } returns "token-a"
        val request = Request.Builder().url("https://example.test/")
            .tag(AccountSession::class.java, sessions.current).build()
        val body = mockk<ResponseBody>(relaxed = true)
        val response = Response.Builder().request(request).protocol(Protocol.HTTP_1_1)
            .code(200).message("OK").body(body).build()
        val chain = mockk<Interceptor.Chain>()
        every { chain.request() } returns request
        every { chain.proceed(any()) } answers {
            assertEquals("Bearer token-a", firstArg<Request>().header("Authorization"))
            sessions.changeUser(456)
            response
        }
        assertThrows(IOException::class.java) { AuthInterceptor(tokens, "https://example.test/", Gson()).intercept(chain) }
        verify { body.close() }
    }
}
