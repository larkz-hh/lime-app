package xyz.larkzhh.lime.data.local

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import xyz.larkzhh.lime.data.local.ai.ConversationEntity
import xyz.larkzhh.lime.data.local.ai.MessageEntity
import xyz.larkzhh.lime.data.local.feed.FeedCursorEntity
import xyz.larkzhh.lime.data.local.feed.FeedItemEntity
import xyz.larkzhh.lime.data.local.note.NoteDetailEntity

@RunWith(AndroidJUnit4::class)
class UserDatabaseTest {
    private val context: Context = InstrumentationRegistry.getInstrumentation().targetContext
    private val opened = mutableListOf<UserDatabase>()
    private val names = mutableSetOf<String>()
    private val first = 910001L
    private val second = 910002L

    private fun open(uid: Long? = first, import: Boolean = true): UserDatabase {
        val name = if (uid == null) "lime_test_guest.db" else "lime_test_$uid.db"
        names += name
        return Room.databaseBuilder(context, UserDatabase::class.java, name)
            .apply { if (import) addCallback(LegacyDatabaseImporter(context, uid)) }
            .build().also { opened += it }
    }

    private fun legacy(prefix: String, uid: Long? = first, create: SQLiteDatabase.() -> Unit) {
        val name = if (uid == null) "$prefix.db" else "${prefix}_$uid.db"
        names += name
        context.openOrCreateDatabase(name, Context.MODE_PRIVATE, null).use { it.create() }
    }

    private fun seedLegacyFeed() = legacy("lime_feed") {
        execSQL("CREATE TABLE feed_items(rowId INTEGER PRIMARY KEY, feedKey TEXT NOT NULL, noteId INTEGER NOT NULL, sortIndex INTEGER NOT NULL, json TEXT NOT NULL)")
        execSQL("INSERT INTO feed_items VALUES (7, 'discover', 99, 0, '{}')")
        execSQL("CREATE TABLE feed_cursors(feedKey TEXT PRIMARY KEY, nextCursor INTEGER)")
        execSQL("INSERT INTO feed_cursors VALUES ('discover', 99)")
    }

    @After
    fun cleanup() {
        opened.forEach { it.close() }
        names.forEach { context.deleteDatabase(it) }
    }

    @Test
    fun importsAllFourLegacyDatabasesAndPreservesLocalMessageIds() = runBlocking {
        legacy("lime_chat") {
            execSQL("CREATE TABLE ai_conversations(id TEXT PRIMARY KEY NOT NULL, title TEXT NOT NULL, updateTime INTEGER NOT NULL)")
            execSQL("INSERT INTO ai_conversations VALUES ('c', 'old chat', 1)")
            execSQL("CREATE TABLE ai_messages(localId INTEGER PRIMARY KEY, conversationId TEXT NOT NULL, role TEXT NOT NULL, content TEXT NOT NULL, status TEXT NOT NULL, createTime INTEGER NOT NULL)")
            execSQL("INSERT INTO ai_messages VALUES (42, 'c', 'user', 'unsent text', 'FAILED', 1)")
        }
        legacy("lime_feed") {
            execSQL("CREATE TABLE feed_items(rowId INTEGER PRIMARY KEY, feedKey TEXT NOT NULL, noteId INTEGER NOT NULL, sortIndex INTEGER NOT NULL, json TEXT NOT NULL)")
            execSQL("INSERT INTO feed_items VALUES (7, 'discover', 99, 0, '{}')")
            execSQL("CREATE TABLE feed_cursors(feedKey TEXT PRIMARY KEY, nextCursor INTEGER)")
            execSQL("INSERT INTO feed_cursors VALUES ('discover', 99)")
        }
        legacy("lime_note_cache") {
            execSQL("CREATE TABLE note_details(noteId INTEGER PRIMARY KEY, json TEXT NOT NULL, cachedAt INTEGER NOT NULL)")
            execSQL("INSERT INTO note_details VALUES (99, '{}', 1)")
            execSQL("CREATE TABLE comment_caches(noteId INTEGER PRIMARY KEY, json TEXT NOT NULL, nextCursor TEXT, hasMore INTEGER NOT NULL, cachedAt INTEGER NOT NULL)")
            execSQL("INSERT INTO comment_caches VALUES (99, '[]', 'next', 1, 1)")
            execSQL("CREATE TABLE reply_caches(commentId INTEGER PRIMARY KEY, json TEXT NOT NULL, nextCursor INTEGER, hasMore INTEGER NOT NULL, cachedAt INTEGER NOT NULL)")
            execSQL("INSERT INTO reply_caches VALUES (100, '[]', 101, 1, 1)")
        }
        legacy("lime_notification") {
            execSQL("CREATE TABLE notifications(id INTEGER PRIMARY KEY, type INTEGER NOT NULL, isRead INTEGER NOT NULL, createTime TEXT NOT NULL)")
            execSQL("INSERT INTO notifications VALUES (8, 1, 0, '2026-12-10')")
        }
        val db = open()
        assertEquals("old chat", db.chatDao().getConversation("c")?.title)
        val message = db.chatDao().getMessages("c").single()
        assertEquals(42L, message.localId)
        assertEquals("FAILED", message.status)
        assertEquals("unsent text", message.content)
        assertNull(message.clientId) // 旧版本缺少的可空字段应正常导入。
        assertEquals(99L, db.feedDao().getCursor("discover")?.nextCursor)
        assertNotNull(db.noteCacheDao().getNoteDetail(99))
        assertEquals("next", db.noteCacheDao().getComments(99)?.nextCursor)
        assertEquals(101L, db.noteCacheDao().getReplies(100)?.nextCursor)
        assertEquals(8L, db.notificationDao().getRecent(10).single().id)
        assertTrue(
            db.chatDao().upsertMessage(
                MessageEntity(
                    conversationId = "c",
                    role = "user",
                    createTime = 2
                )
            ) > 42
        )
        assertFalse(context.getDatabasePath("lime_chat_$first.db").exists())
        assertFalse(context.getDatabasePath("lime_feed_$first.db").exists())
    }

    @Test
    fun accountAndGuestDatabasesDoNotShareRows() = runBlocking {
        val a = open(first)
        val b = open(second)
        val guest = open(null)
        a.chatDao().upsertConversation(ConversationEntity("same-id", "A", 1))
        b.chatDao().upsertConversation(ConversationEntity("same-id", "B", 1))
        assertEquals("A", a.chatDao().getConversation("same-id")?.title)
        assertEquals("B", b.chatDao().getConversation("same-id")?.title)
        assertNull(guest.chatDao().getConversation("same-id"))
    }

    @Test
    fun clearingCachesPreservesChatAndDoesNotRestoreLegacyDataOnReopen() = runBlocking {
        seedLegacyFeed()
        val db = open()
        db.chatDao().upsertConversation(ConversationEntity("c", "keep", 1))
        db.chatDao().upsertMessage(
            MessageEntity(
                conversationId = "c",
                role = "user",
                content = "keep",
                createTime = 1
            )
        )
        db.feedDao().insertAll(
            listOf(
                FeedItemEntity(
                    feedKey = "discover",
                    noteId = 1,
                    sortIndex = 0,
                    json = "cached"
                )
            )
        )
        db.feedDao().upsertCursor(FeedCursorEntity("discover", 1))
        db.noteCacheDao().upsertNoteDetail(NoteDetailEntity(1, "cached", 1))
        assertTrue(db.cacheDao().recoverableCacheBytes() > 0)
        db.cacheDao().clearRecoverableCaches()
        assertEquals(0L, db.cacheDao().recoverableCacheBytes())
        assertNull(db.feedDao().getCursor("discover"))
        assertEquals("keep", db.chatDao().getMessages("c").single().content)
        db.close()
        // 模拟旧文件删除失败或崩溃后残留，导入标记必须阻止清过的缓存被恢复。
        seedLegacyFeed()
        val reopened = open()
        assertEquals("keep", reopened.chatDao().getConversation("c")?.title)
        assertNull(reopened.noteCacheDao().getNoteDetail(1))
        assertNull(reopened.feedDao().getCursor("discover"))
    }

    @Test
    fun failedImportRollsBackAndRetainsLegacyDatabaseForRetry() = runBlocking {
        legacy("lime_chat") {
            execSQL("CREATE TABLE ai_conversations(id TEXT PRIMARY KEY, title TEXT NOT NULL, updateTime INTEGER NOT NULL)")
            execSQL("INSERT INTO ai_conversations VALUES ('c', 'must rollback', 1)")
            execSQL("CREATE TABLE ai_messages(localId INTEGER PRIMARY KEY, conversationId TEXT, role TEXT, content TEXT, status TEXT, createTime INTEGER)")
            execSQL("INSERT INTO ai_messages VALUES (42, 'c', 'user', NULL, 'FAILED', 1)")
        }
        val broken = open()
        try {
            broken.chatDao().getConversation("c")
            fail("Expected import failure")
        } catch (_: android.database.SQLException) {
        }
        broken.close()
        assertTrue(context.getDatabasePath("lime_chat_$first.db").exists())
        val inspect = open(import = false)
        assertNull(inspect.chatDao().getConversation("c"))
        inspect.close()
        context.openOrCreateDatabase("lime_chat_$first.db", 0, null).use {
            it.execSQL("UPDATE ai_messages SET content = 'recovered'")
        }
        assertEquals("recovered", open().chatDao().getMessages("c").single().content)
    }

    @Test
    fun missingMigrationFailsWithoutDeletingChat() = runBlocking {
        val db = open()
        db.chatDao().upsertConversation(ConversationEntity("c", "keep", 1))
        db.close()
        context.openOrCreateDatabase("lime_test_$first.db", 0, null).use { it.version = 2 }
        val unsupported = open()
        try {
            unsupported.chatDao().getConversation("c")
            fail("Missing migration must fail instead of deleting data")
        } catch (_: IllegalStateException) {
        }
        unsupported.close()
        SQLiteDatabase.openDatabase(
            context.getDatabasePath("lime_test_$first.db").path,
            null,
            SQLiteDatabase.OPEN_READONLY
        ).use { raw ->
            raw.rawQuery("SELECT title FROM ai_conversations WHERE id = 'c'", null).use {
                assertTrue(it.moveToFirst())
                assertEquals("keep", it.getString(0))
            }
        }
    }
}
