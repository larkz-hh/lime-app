package xyz.larkzhh.lime.data.repository

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import xyz.larkzhh.lime.data.network.user.UserApi
import xyz.larkzhh.lime.data.network.model.FollowListResponse
import xyz.larkzhh.lime.domain.model.FollowRelation
import xyz.larkzhh.lime.domain.repository.FollowRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import xyz.larkzhh.lime.data.local.TokenStorage
import javax.inject.Inject
import javax.inject.Singleton

/**
 * 关注仓库实现
 */
@Singleton
class FollowRepositoryImpl @Inject constructor(
    private val apiService: UserApi,
    private val tokenStorage: TokenStorage,
) : FollowRepository {

    private val _relations = MutableStateFlow<Map<Long, FollowRelation>>(emptyMap())
    override val relations: StateFlow<Map<Long, FollowRelation>> = _relations.asStateFlow()

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var relationOwner = tokenStorage.sessions.current

    private fun resetOwnerIfNeeded() {
        if (relationOwner != tokenStorage.sessions.current) {
            relationOwner = tokenStorage.sessions.current
            _relations.value = emptyMap()
        }
    }

    init {
        scope.launch {
            tokenStorage.sessions.changes.collect {
                synchronized(tokenStorage) { resetOwnerIfNeeded() }
            }
        }
    }

    /// 写入、更新用户关注关系
    override fun updateRelation(userId: Long, relation: FollowRelation?) {
        synchronized(tokenStorage) {
            if (!tokenStorage.sessions.isCurrent(tokenStorage.sessions.capture())) return
            resetOwnerIfNeeded()
            _relations.update { current ->
                if (relation == null) current - userId else current + (userId to relation)
            }
        }
    }

    /// 关注用户
    override suspend fun follow(userId: Long): Result<Unit> = tokenStorage.sessions.withSession {
        runCatching {
            val response = apiService.followUser(userId)
            check(response.code == 200) { response.message }
            val prev = _relations.value[userId]
            updateRelation(userId, FollowRelation(true, prev?.followedBack ?: false))
        }
    }

    /// 取消关注
    override suspend fun unfollow(userId: Long): Result<Unit> = tokenStorage.sessions.withSession {
        runCatching {
            val response = apiService.unfollowUser(userId)
            check(response.code == 200) { response.message }
            val prev = _relations.value[userId]
            updateRelation(userId, FollowRelation(false, prev?.followedBack ?: false))
        }
    }

    /// 获取关注列表
    override suspend fun getFollowing(userId: Long, cursor: Long?, size: Int): Result<FollowListResponse> =
        runCatching {
            val response = apiService.getFollowing(userId, cursor, size)
            val data = response.data
            check(response.code == 200 && data != null) { response.message }
            data
        }

    /// 获取粉丝列表
    override suspend fun getFollowers(userId: Long, cursor: Long?, size: Int): Result<FollowListResponse> =
        runCatching {
            val response = apiService.getFollowers(userId, cursor, size)
            val data = response.data
            check(response.code == 200 && data != null) { response.message }
            data
        }
}
