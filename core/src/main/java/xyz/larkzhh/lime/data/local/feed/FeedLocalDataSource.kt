package xyz.larkzhh.lime.data.local.feed

import androidx.paging.PagingSource
import xyz.larkzhh.lime.data.local.UserDatabases
import xyz.larkzhh.lime.data.local.AccountSession
import javax.inject.Inject
import javax.inject.Singleton

/**
 * 信息流本地数据源
 */
@Singleton
class FeedLocalDataSource private constructor(
    private val userDatabases: UserDatabases,
    private val session: AccountSession?,
) {
    @Inject constructor(userDatabases: UserDatabases) : this(userDatabases, null)

    fun forSession(session: AccountSession) = FeedLocalDataSource(userDatabases, session)

    private fun dao(): FeedDao = session?.let { userDatabases.databaseFor(it.userId).feedDao() }
        ?: userDatabases.feedDao()

    /// 提供分页数据源
    fun pagingSource(feedKey: String): PagingSource<Int, FeedItemEntity> =
        dao().pagingSource(feedKey)

    /// 批量插入或替换数据
    suspend fun getCursor(feedKey: String): FeedCursorEntity? = dao().getCursor(feedKey)

    /// 替换整页数据与游标
    suspend fun replacePage(feedKey: String, items: List<FeedItemEntity>, cursor: Long?) =
        dao().replacePage(feedKey, items, cursor)

    /// 追加一页
    suspend fun appendPage(feedKey: String, items: List<FeedItemEntity>, cursor: Long?) =
        dao().appendPage(feedKey, items, cursor)

    /// 从信息流缓存中删除某条笔记
    suspend fun deleteByNoteId(noteId: Long) = dao().deleteByNoteId(noteId)

    /// 更新笔记在信息流缓存中的快照
    suspend fun updateNoteItem(noteId: Long, json: String) =
        dao().updateJsonByNoteId(noteId, json)

    /// 取某条笔记在信息流缓存里的全部快照
    suspend fun getNoteItems(noteId: Long): List<FeedItemEntity> =
        dao().getByNoteId(noteId)
}
