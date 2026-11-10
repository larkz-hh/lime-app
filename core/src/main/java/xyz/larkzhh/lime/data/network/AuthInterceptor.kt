package xyz.larkzhh.lime.data.network

import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import xyz.larkzhh.lime.data.local.AccountSession
import xyz.larkzhh.lime.data.local.TokenStorage
import xyz.larkzhh.lime.data.network.model.ApiResponse
import xyz.larkzhh.lime.data.network.model.RefreshTokenRequest
import xyz.larkzhh.lime.data.network.model.TokenData
import xyz.larkzhh.lime.domain.ForceLogoutBus
import java.io.IOException
import javax.inject.Inject
import javax.inject.Named
import javax.inject.Singleton

/** 请求与重试始终属于创建 Call 时的会话；旧刷新结果不得覆盖新账号凭证 */
@Singleton
class AuthInterceptor @Inject constructor(
    private val tokenStorage: TokenStorage,
    @param:Named("base_url") private val baseUrl: String,
    private val gson: Gson,
) : Interceptor {
    private val refreshClient by lazy { OkHttpClient() }

    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request()
        val session = request.tag(AccountSession::class.java) ?: tokenStorage.sessions.capture()
        checkSession(session)
        if (!tokenStorage.isAccessTokenValid() && !tokenStorage.refreshToken.isNullOrEmpty()) {
            refresh(session)
        }
        val authenticated = addAuthHeader(request, session)
        val response = chain.proceed(authenticated)
        checkResponseSession(response, session)
        if (response.code !in listOf(401, 403) || tokenStorage.refreshToken.isNullOrEmpty()) return response

        val refreshed = try {
            refresh(session, authenticated.header("Authorization"))
        } catch (e: IOException) {
            response.close()
            throw e
        }
        if (!refreshed) {
            checkResponseSession(response, session)
            return response
        }
        response.close()
        val retry = chain.proceed(addAuthHeader(request, session))
        checkResponseSession(retry, session)
        return retry
    }

    private fun checkSession(session: AccountSession) {
        if (!tokenStorage.sessions.isCurrent(session)) throw IOException("账号已切换，取消旧请求")
    }

    private fun checkResponseSession(response: Response, session: AccountSession) {
        if (!tokenStorage.sessions.isCurrent(session)) {
            response.close()
            throw IOException("账号已切换，丢弃旧响应")
        }
    }

    private fun addAuthHeader(request: Request, session: AccountSession): Request = synchronized(tokenStorage) {
        checkSession(session)
        val token = tokenStorage.accessToken ?: return@synchronized request
        request.newBuilder().header("Authorization", "Bearer $token").build()
    }

    @Synchronized
    private fun refresh(session: AccountSession, rejectedAuthorization: String? = null): Boolean {
        checkSession(session)
        if (tokenStorage.isAccessTokenValid() &&
            (rejectedAuthorization == null || rejectedAuthorization != "Bearer ${tokenStorage.accessToken}")) {
            return true
        }
        val refreshToken = synchronized(tokenStorage) {
            checkSession(session)
            tokenStorage.refreshToken
        } ?: return false
        val request = Request.Builder()
            .url("${baseUrl}api/auth/refresh")
            .post(gson.toJson(RefreshTokenRequest(refreshToken))
                .toRequestBody("application/json; charset=utf-8".toMediaType()))
            .build()
        return try {
            refreshClient.newCall(request).execute().use { response ->
                val body = response.body?.string()
                checkSession(session)
                if (response.isSuccessful && body != null) {
                    val type = object : TypeToken<ApiResponse<TokenData>>() {}.type
                    val result: ApiResponse<TokenData> = gson.fromJson(body, type)
                    val data = result.data
                    if (result.code == 200 && data != null) {
                        tokenStorage.saveTokensIfCurrent(session, data.accessToken, data.refreshToken,
                            data.expiresIn, expectedRefreshToken = refreshToken)
                    } else {
                        revoke(session, refreshToken)
                        false
                    }
                } else {
                    if (response.code in listOf(401, 403)) revoke(session, refreshToken)
                    false
                }
            }
        } catch (_: Exception) {
            false
        }
    }

    private fun revoke(session: AccountSession, refreshToken: String) = synchronized(tokenStorage) {
        if (tokenStorage.clearTokensIfCurrent(session, refreshToken)) ForceLogoutBus.emit()
    }
}
