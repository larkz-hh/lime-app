package xyz.larkzhh.lime.di

import android.content.Context
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import com.google.gson.Gson
import okhttp3.Cache
import okhttp3.Call
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import xyz.larkzhh.lime.BuildConfig
import xyz.larkzhh.lime.data.network.AuthInterceptor
import xyz.larkzhh.lime.data.network.AccountCallFactory
import xyz.larkzhh.lime.data.local.TokenStorage
import xyz.larkzhh.lime.data.network.RetryInterceptor
import xyz.larkzhh.lime.data.network.ai.AiApi
import xyz.larkzhh.lime.data.network.auth.AuthApi
import xyz.larkzhh.lime.data.network.comment.CommentApi
import xyz.larkzhh.lime.data.network.danmaku.DanmakuApi
import xyz.larkzhh.lime.data.network.im.ImApi
import xyz.larkzhh.lime.data.network.notification.NotificationApi
import xyz.larkzhh.lime.data.network.note.NoteApi
import xyz.larkzhh.lime.data.network.search.SearchApi
import xyz.larkzhh.lime.data.network.user.UserApi
import java.io.File
import java.util.concurrent.TimeUnit
import javax.inject.Named
import javax.inject.Singleton

/**
 * 网络 DI 模块
 */
@Module
@InstallIn(SingletonComponent::class)
object NetworkModule {

    /// HTTP 磁盘缓存容量
    private const val HTTP_CACHE_SIZE = 50L * 1024 * 1024

    private const val CONNECT_TIMEOUT_SECONDS = 10L

    @Provides
    @Named("base_url")
    fun provideBaseUrl(): String = BuildConfig.API_BASE_URL

    @Provides
    @Named("speech_model_url")
    fun provideSpeechModelUrl(): String = BuildConfig.SPEECH_MODEL_URL

    @Provides
    @Singleton
    fun provideOkHttpClient(
        authInterceptor: AuthInterceptor,
        @ApplicationContext context: Context,
    ): OkHttpClient =
        OkHttpClient.Builder()
            .addInterceptor(authInterceptor)
            .addInterceptor(RetryInterceptor())// 幂等请求弱网自动重试
            .let { builder ->
                loggingInterceptor()?.let { builder.addInterceptor(it) } ?: builder
            }
            .cache(Cache(File(context.cacheDir, "http_cache"), HTTP_CACHE_SIZE))// HTTP 磁盘缓存
            .retryOnConnectionFailure(true)
            .connectTimeout(CONNECT_TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .writeTimeout(300, TimeUnit.SECONDS)
            .callTimeout(0, TimeUnit.SECONDS)// 不限制整体调用时长
            .build()

    /// SSE 流式请求客户端
    @Provides
    @Singleton
    @Named("sse")
    fun provideSseOkHttpClient(authInterceptor: AuthInterceptor, tokenStorage: TokenStorage): Call.Factory =
        AccountCallFactory(OkHttpClient.Builder()
            .addInterceptor(authInterceptor)
            .let { builder ->
                loggingInterceptor()?.let { builder.addInterceptor(it) } ?: builder
            }
            .connectTimeout(CONNECT_TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .readTimeout(120, TimeUnit.SECONDS)
            .writeTimeout(60, TimeUnit.SECONDS)
            .callTimeout(0, TimeUnit.SECONDS)
            .build(), tokenStorage.sessions)

    @Provides
    @Singleton
    fun provideRetrofit(okHttpClient: OkHttpClient, gson: Gson, tokenStorage: TokenStorage): Retrofit =
        Retrofit.Builder()
            .baseUrl(BuildConfig.API_BASE_URL)
            .callFactory(AccountCallFactory(okHttpClient, tokenStorage.sessions))
            .addConverterFactory(GsonConverterFactory.create(gson))
            .build()

    @Provides
    @Singleton
    fun provideAuthApi(retrofit: Retrofit): AuthApi =
        retrofit.create(AuthApi::class.java)

    @Provides
    @Singleton
    fun provideUserApi(retrofit: Retrofit): UserApi =
        retrofit.create(UserApi::class.java)

    @Provides
    @Singleton
    fun provideNoteApi(retrofit: Retrofit): NoteApi =
        retrofit.create(NoteApi::class.java)

    @Provides
    @Singleton
    fun provideCommentApi(retrofit: Retrofit): CommentApi =
        retrofit.create(CommentApi::class.java)

    @Provides
    @Singleton
    fun provideDanmakuApi(retrofit: Retrofit): DanmakuApi =
        retrofit.create(DanmakuApi::class.java)

    @Provides
    @Singleton
    fun provideSearchApi(retrofit: Retrofit): SearchApi =
        retrofit.create(SearchApi::class.java)

    @Provides
    @Singleton
    fun provideAiApi(retrofit: Retrofit): AiApi =
        retrofit.create(AiApi::class.java)

    @Provides
    @Singleton
    fun provideImApi(retrofit: Retrofit): ImApi =
        retrofit.create(ImApi::class.java)

    @Provides
    @Singleton
    fun provideNotificationApi(retrofit: Retrofit): NotificationApi =
        retrofit.create(NotificationApi::class.java)
}

/**
 * 网络日志拦截器
 */
private fun loggingInterceptor(): HttpLoggingInterceptor? =
    if (BuildConfig.DEBUG) {
        HttpLoggingInterceptor().apply {
            level = HttpLoggingInterceptor.Level.HEADERS
        }
    } else {
        null
    }
