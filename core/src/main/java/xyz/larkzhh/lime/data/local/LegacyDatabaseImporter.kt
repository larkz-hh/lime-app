package xyz.larkzhh.lime.data.local

import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import androidx.room.RoomDatabase
import androidx.sqlite.db.SupportSQLiteDatabase

/** 先事务提交数据与导入标记，再删除旧文件；失败回滚并保留来源，下次打开重试 */
internal class LegacyDatabaseImporter(
    private val context: Context,
    private val userId: Long?,
) : RoomDatabase.Callback() {
    override fun onOpen(db: SupportSQLiteDatabase) {
        for ((prefix, tables) in SOURCES) {
            val name = if (userId == null) "$prefix.db" else "${prefix}_$userId.db"
            val file = context.getDatabasePath(name)
            if (!file.exists()) continue
            val imported = db.query(
                "SELECT 1 FROM legacy_database_imports WHERE source = ?", arrayOf(name),
            ).use { it.moveToFirst() }
            if (!imported) {
                // 直接读取旧 SQLite，不触发旧版 Room 的破坏性迁移
                SQLiteDatabase.openDatabase(file.path, null, SQLiteDatabase.OPEN_READONLY).use { source ->
                    db.beginTransaction()
                    try {
                        tables.forEach { copyTable(source, db, it) }
                        db.execSQL("INSERT INTO legacy_database_imports(source) VALUES (?)", arrayOf(name))
                        db.setTransactionSuccessful()
                    } finally {
                        db.endTransaction()
                    }
                }
            }
            // 删除失败时仍有导入标记阻止重复导入
            context.deleteDatabase(name)
        }
    }

    private fun copyTable(source: SQLiteDatabase, target: SupportSQLiteDatabase, table: String) {
        val exists = source.rawQuery(
            "SELECT 1 FROM sqlite_master WHERE type = 'table' AND name = ?", arrayOf(table),
        ).use { it.moveToFirst() }
        if (!exists) return
        val targetColumns = target.query("PRAGMA table_info(`$table`)").use { cursor ->
            buildSet { while (cursor.moveToNext()) add(cursor.getString(cursor.getColumnIndexOrThrow("name"))) }
        }
        source.rawQuery("SELECT * FROM `$table`", null).use { cursor ->
            val columns = cursor.columnNames.withIndex().filter { it.value in targetColumns }
            while (cursor.moveToNext()) {
                val values = ContentValues()
                for ((index, name) in columns) {
                    when (cursor.getType(index)) {
                        Cursor.FIELD_TYPE_NULL -> values.putNull(name)
                        Cursor.FIELD_TYPE_INTEGER -> values.put(name, cursor.getLong(index))
                        Cursor.FIELD_TYPE_FLOAT -> values.put(name, cursor.getDouble(index))
                        Cursor.FIELD_TYPE_BLOB -> values.put(name, cursor.getBlob(index))
                        else -> values.put(name, cursor.getString(index))
                    }
                }
                target.insert(table, SQLiteDatabase.CONFLICT_ABORT, values)
            }
        }
    }

    companion object {
        private val SOURCES = mapOf(
            "lime_chat" to listOf("ai_conversations", "ai_messages"),
            "lime_feed" to listOf("feed_items", "feed_cursors"),
            "lime_note_cache" to listOf("note_details", "comment_caches", "reply_caches"),
            "lime_notification" to listOf("notifications"),
        )
    }
}
