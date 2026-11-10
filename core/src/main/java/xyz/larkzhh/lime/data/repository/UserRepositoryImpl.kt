package xyz.larkzhh.lime.data.repository

import android.content.Context
import android.net.Uri
import android.util.Log
import com.google.gson.Gson
import com.tencent.mmkv.MMKV
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.RequestBody.Companion.toRequestBody
import xyz.larkzhh.lime.data.im.ImManager
import xyz.larkzhh.lime.data.local.TokenStorage
import xyz.larkzhh.lime.data.local.AccountSession
import xyz.larkzhh.lime.data.network.user.UserApi
import xyz.larkzhh.lime.data.network.model.UpdateProfileRequest
import xyz.larkzhh.lime.data.network.model.UserData
import xyz.larkzhh.lime.domain.repository.UserRepository
import xyz.larkzhh.lime.util.cache.LruCache
import javax.inject.Inject
import javax.inject.Singleton

/**
 * 用户数据仓库实现（用户资料缓存按账号分片：`cached_user_data_{userId}`）
 */
@Singleton
class UserRepositoryImpl @Inject constructor(
    private val apiService: UserApi,
    @param:ApplicationContext private val context: Context,
    private val imManager: ImManager,
    private val tokenStorage: TokenStorage,
    private val mmkv: MMKV,
    private val gson: Gson,
) : UserRepository {

    private val userByIdCache = LruCache<Pair<AccountSession, Long>, UserData>(maxSize = 50)

    private val _userFlow = MutableStateFlow<UserData?>(loadFromCache())
    override val userFlow: StateFlow<UserData?> = _userFlow.asStateFlow()

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    /// 号切换时换内存用户
    init {
        scope.launch {
            tokenStorage.sessions.changes.collect {
                synchronized(tokenStorage) {
                    userByIdCache.evictAll()
                    _userFlow.value = loadFromCache()
                }
            }
        }
    }

    /// 当前账号的缓存 key
    private fun userKey(): String {
        val uid = tokenStorage.sessions.capture().userId
        return if (uid != null) "${KEY_USER_PREFIX}_$uid" else KEY_USER_PREFIX
    }

    /// 加载当前账号缓存
    private fun loadFromCache(): UserData? {
        val json = mmkv.decodeString(userKey()) ?: return null
        return runCatching { gson.fromJson(json, UserData::class.java) }.getOrNull()
    }

    /// 更新用户数据
    override fun updateUser(user: UserData) {
        val session = tokenStorage.sessions.capture()
        synchronized(tokenStorage) {
            if (session.userId != user.id) return
            mmkv.encode(userKey(), gson.toJson(user))
            if (tokenStorage.sessions.isCurrent(session)) _userFlow.value = user
        }
    }

    /// 网络刷新
    override suspend fun refreshUser(): Result<UserData> = tokenStorage.sessions.withSession {
        runCatching {
            val response = apiService.getMe()
            val data = response.data
            check(response.code == 200 && data != null) { response.message }
            updateUser(data)
            data
        }
    }

    /// 获取指定用户公开资料
    override suspend fun getUserById(userId: Long): Result<UserData> = tokenStorage.sessions.withSession {
        runCatching {
            val response = apiService.getUserById(userId)
            val data = response.data
            check(response.code == 200 && data != null) { response.message }
            userByIdCache[tokenStorage.sessions.capture() to userId] = data
            data
        }
    }

    /// 获取指定用户公开资料
    override suspend fun getUserByHandle(handle: String): Result<UserData> = tokenStorage.sessions.withSession {
        runCatching {
            val response = apiService.getUserByHandle(handle)
            val data = response.data
            check(response.code == 200 && data != null) { response.message }
            userByIdCache[tokenStorage.sessions.capture() to data.id] = data
            data
        }
    }

    /// 获取指定用户公开资料
    override suspend fun getUserByUid(uid: String): Result<UserData> = tokenStorage.sessions.withSession {
        runCatching {
            val response = apiService.getUserByUid(uid)
            val data = response.data
            check(response.code == 200 && data != null) { response.message }
            userByIdCache[tokenStorage.sessions.capture() to data.id] = data
            data
        }
    }

    /// 同步读取指定用户已缓存的信息
    override fun getCachedUserById(userId: Long): UserData? = userByIdCache[tokenStorage.sessions.capture() to userId]

    /// 上传头像。本地缓存
    override suspend fun uploadAvatar(uri: Uri): Result<UserData> = tokenStorage.sessions.withSession {
        val part = runCatching { uriToMultipart(uri, "file") }
            .getOrElse { return@withSession Result.failure(it) }
        return@withSession runCatching {
            val response = apiService.uploadAvatar(part)
            val data = response.data
            check(response.code == 200 && data != null) { response.message }
            updateUser(data)
            syncImProfile(data)
            data
        }
    }

    /// 互关好友列表
    override suspend fun getMutualFriends(): Result<List<UserData>> = tokenStorage.sessions.withSession {
        runCatching {
            val response = apiService.getMutualFriends()
            val data = response.data
            check(response.code == 200 && data != null) { response.message }
            data
        }
    }

    /// 上传群头像
    override suspend fun uploadGroupAvatar(uri: Uri): Result<String> = tokenStorage.sessions.withSession {
        val part = runCatching { uriToMultipart(uri, "file") }
            .getOrElse { return@withSession Result.failure(it) }
        return@withSession runCatching {
            val response = apiService.uploadGroupAvatar(part)
            val data = response.data
            check(response.code == 200 && data != null) { response.message }
            data
        }
    }

    /// 上传背景图，本地缓存
    override suspend fun uploadBackground(uri: Uri): Result<UserData> = tokenStorage.sessions.withSession {
        val part = runCatching { uriToMultipart(uri, "file") }
            .getOrElse { return@withSession Result.failure(it) }
        return@withSession runCatching {
            val response = apiService.uploadBackground(part)
            val data = response.data
            check(response.code == 200 && data != null) { response.message }
            updateUser(data)
            data
        }
    }

    /// 更新个人资，本地缓存
    override suspend fun updateProfile(
        nickname: String?,
        bio: String?,
        gender: Int,
        birthday: String?,
        region: String?,
    ): Result<UserData> = tokenStorage.sessions.withSession {
        runCatching {
            val request = UpdateProfileRequest(nickname, bio, gender, birthday, region)
            val response = apiService.updateMe(request)
            val data = response.data
            check(response.code == 200 && data != null) { response.message }
            updateUser(data)
            syncImProfile(data)
            data
        }
    }

    /// 设置点赞、收藏列表隐私
    override suspend fun updatePrivacy(likePrivate: Boolean, favPrivate: Boolean): Result<UserData> = tokenStorage.sessions.withSession {
        runCatching {
            val request = UpdateProfileRequest(likePrivate = likePrivate, favPrivate = favPrivate)
            val response = apiService.updateMe(request)
            val data = response.data
            check(response.code == 200 && data != null) { response.message }
            updateUser(data)
            data
        }
    }

    /// 修改密码，清空当前账号的缓存用户资料
    override fun clearUser() {
        synchronized(tokenStorage) {
            mmkv.removeValueForKey(userKey())
            if (tokenStorage.sessions.isCurrent(tokenStorage.sessions.capture())) _userFlow.value = null
        }
    }

    /// 清空当前登录态。退出登录用
    override fun clearActiveSession() {
        synchronized(tokenStorage) {
            if (tokenStorage.currentUserId == null) _userFlow.value = null
        }
    }

    /// 资料变更后同步昵称、头像到 IM
    private suspend fun syncImProfile(user: UserData) {
        tokenStorage.sessions.checkCurrent(tokenStorage.sessions.capture())
        if (imManager.getLoginUser() == null) return
        runCatching {
            imManager.updateSelfProfile(user.nickname, user.avatar)
        }.onFailure { e ->
            Log.w(TAG, "syncImProfile failed", e)
        }
    }

    /// 读取图片字节并组装 MultipartBody.Part
    private fun uriToMultipart(uri: Uri, partName: String): MultipartBody.Part {
        val bytes = context.contentResolver.openInputStream(uri)?.readBytes()
            ?: throw IllegalArgumentException("无法读取图片")
        val mimeType = context.contentResolver.getType(uri) ?: "image/jpeg"
        val ext = when (mimeType) {
            "image/png" -> "png"
            "image/webp" -> "webp"
            "image/gif" -> "gif"
            else -> "jpg"
        }
        val body = bytes.toRequestBody(mimeType.toMediaType())
        return MultipartBody.Part.createFormData(partName, "upload.$ext", body)
    }

    private companion object {
        const val KEY_USER_PREFIX = "cached_user_data"
        const val TAG = "UserRepositoryImpl"
    }
}
