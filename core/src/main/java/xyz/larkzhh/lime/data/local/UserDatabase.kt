package xyz.larkzhh.lime.data.local

import androidx.room.Database
import androidx.room.Entity
import androidx.room.PrimaryKey
import androidx.room.RoomDatabase
import xyz.larkzhh.lime.data.local.ai.ChatDao
import xyz.larkzhh.lime.data.local.ai.ConversationEntity
import xyz.larkzhh.lime.data.local.ai.MessageEntity
import xyz.larkzhh.lime.data.local.feed.FeedCursorEntity
import xyz.larkzhh.lime.data.local.feed.FeedDao
import xyz.larkzhh.lime.data.local.feed.FeedItemEntity
import xyz.larkzhh.lime.data.local.note.CommentCacheEntity
import xyz.larkzhh.lime.data.local.note.NoteCacheDao
import xyz.larkzhh.lime.data.local.note.NoteDetailEntity
import xyz.larkzhh.lime.data.local.note.ReplyCacheEntity
import xyz.larkzhh.lime.data.local.notification.NotificationDao
import xyz.larkzhh.lime.data.local.notification.NotificationEntity

/** 与导入数据在同一事务提交，避免重启重复导入或清缓存后恢复旧数据 */
@Entity(tableName = "legacy_database_imports")
data class LegacyDatabaseImport(@PrimaryKey val source: String)

/** 每个账号一个数据库，业务之间通过表和 DAO 划分 */
@Database(
    entities = [
        ConversationEntity::class, MessageEntity::class,
        FeedItemEntity::class, FeedCursorEntity::class,
        NoteDetailEntity::class, CommentCacheEntity::class, ReplyCacheEntity::class,
        NotificationEntity::class, LegacyDatabaseImport::class,
    ],
    version = 1,
    exportSchema = true,
)
abstract class UserDatabase : RoomDatabase() {
    abstract fun chatDao(): ChatDao
    abstract fun feedDao(): FeedDao
    abstract fun noteCacheDao(): NoteCacheDao
    abstract fun notificationDao(): NotificationDao
    abstract fun cacheDao(): UserCacheDao
}
