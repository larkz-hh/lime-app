package xyz.larkzhh.lime.data.local

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Transaction

@Dao
interface UserCacheDao {
    @Query("DELETE FROM feed_items")
    suspend fun clearFeedItems()
    @Query("DELETE FROM feed_cursors")
    suspend fun clearFeedCursors()
    @Query("DELETE FROM note_details")
    suspend fun clearNoteDetails()
    @Query("DELETE FROM comment_caches")
    suspend fun clearComments()
    @Query("DELETE FROM reply_caches")
    suspend fun clearReplies()
    @Query("DELETE FROM notifications")
    suspend fun clearNotifications()

    /** 保留聊天、本地待发送消息和导入记录。 */
    @Transaction
    suspend fun clearRecoverableCaches() {
        clearFeedItems()
        clearFeedCursors()
        clearNoteDetails()
        clearComments()
        clearReplies()
        clearNotifications()
    }

    /** 缓存有效载荷的估算大小，不将含聊天数据的整个库文件计为可清理缓存 */
    @Query("""
        SELECT COALESCE(SUM(bytes), 0) FROM (
            SELECT length(CAST(json AS BLOB)) AS bytes FROM feed_items
            UNION ALL SELECT length(CAST(json AS BLOB)) FROM note_details
            UNION ALL SELECT length(CAST(json AS BLOB)) FROM comment_caches
            UNION ALL SELECT length(CAST(json AS BLOB)) FROM reply_caches
            UNION ALL SELECT length(CAST(COALESCE(content, '') || COALESCE(replyToContent, '')
                || COALESCE(senderNickname, '') || COALESCE(senderAvatar, '')
                || COALESCE(noteCover, '') || createTime AS BLOB)) FROM notifications
        )
    """)
    suspend fun recoverableCacheBytes(): Long
}
