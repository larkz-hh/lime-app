package xyz.larkzhh.lime.data.local

import android.content.Context
import androidx.room.Room
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/** 进程内每个账号只打开一个 Room 实例；退出保留数据，游客使用独立默认库 */
@Singleton
class UserDatabases @Inject constructor(
    @ApplicationContext private val context: Context,
    private val tokenStorage: TokenStorage,
) {
    private val lock = Any()
    private val instances = mutableMapOf<Long?, UserDatabase>()

    fun databaseFor(userId: Long?): UserDatabase = synchronized(lock) {
        instances.getOrPut(userId) {
            val name = if (userId == null) "lime.db" else "lime_$userId.db"
            Room.databaseBuilder(context, UserDatabase::class.java, name)
                .addCallback(LegacyDatabaseImporter(context, userId))
                // 后续版本须提供 Migration，禁止升级时静默删除聊天数据
                .build()
        }
    }

    private fun currentDatabase() = databaseFor(tokenStorage.sessions.capture().userId)

    fun chatDao() = currentDatabase().chatDao()
    fun feedDao() = currentDatabase().feedDao()
    fun noteCacheDao() = currentDatabase().noteCacheDao()
    fun notificationDao() = currentDatabase().notificationDao()
    fun notificationDaoFor(uid: Long?) = databaseFor(uid).notificationDao()

    /** 包括尚未打开的新库和旧分库；清理前先导入，避免下次启动恢复旧缓存。 */
    private fun storedAccounts(): Set<Long?> = synchronized(lock) {
        buildSet {
            addAll(instances.keys)
            context.databaseList().forEach { name ->
                val match = DATABASE_NAME.matchEntire(name) ?: return@forEach
                add(match.groupValues[1].takeIf { it.isNotEmpty() }?.toLong())
            }
        }
    }

    suspend fun recoverableCacheBytes(): Long =
        storedAccounts().sumOf { databaseFor(it).cacheDao().recoverableCacheBytes() }

    suspend fun clearRecoverableCaches() {
        storedAccounts().forEach { databaseFor(it).cacheDao().clearRecoverableCaches() }
    }

    /** 仅在所有使用者停止后调用，清缓存无需关闭数据库 */
    fun closeAll() = synchronized(lock) {
        instances.values.forEach { it.close() }
        instances.clear()
    }

    private companion object {
        val DATABASE_NAME = Regex("lime(?:_chat|_feed|_note_cache|_notification)?(?:_([0-9]+))?\\.db")
    }
}
