package io.github.aedev.flow.data.local.migrations

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

/**
 * Drops the stored `serviceId` columns; platform derives from the id.
 * Table rebuild (no DROP COLUMN below SQLite 3.35); cascade children staged around the parent drops.
 */
class Migration10007To10008 : Migration(10007, 10008) {
    override fun migrate(db: SupportSQLiteDatabase) {
        CASCADE_CHILDREN.forEach { db.execSQL("CREATE TEMP TABLE `stash_$it` AS SELECT * FROM `$it`") }
        TABLES.forEach { db.dropColumn(it, COLUMN) }
        CASCADE_CHILDREN.forEach {
            db.execSQL("INSERT OR IGNORE INTO `$it` SELECT * FROM `stash_$it`")
            db.execSQL("DROP TABLE `stash_$it`")
        }
    }

    private companion object {
        const val COLUMN = "serviceId"
        val TABLES = listOf("videos", "playlists", "subscription_feed_cache", "downloads", "watch_history", "home_feed_cache")
        val CASCADE_CHILDREN = listOf("playlist_video_cross_ref", "download_items")
    }
}

/** Rebuild from the live table definition and indices; idempotent. */
private fun SupportSQLiteDatabase.dropColumn(
    table: String,
    column: String,
) {
    if (!hasColumn(table, column)) return
    val kept = mutableListOf<String>()
    val definitions = mutableListOf<String>()
    val primaryKey = sortedMapOf<Int, String>()
    query("PRAGMA table_info(`$table`)").use { cursor ->
        while (cursor.moveToNext()) {
            val name = cursor.getString(1)
            if (name.equals(column, ignoreCase = true)) continue
            val notNull = if (cursor.getInt(3) == 1) " NOT NULL" else ""
            val default = if (cursor.isNull(4)) "" else " DEFAULT ${cursor.getString(4)}"
            kept += "`$name`"
            definitions += "`$name` ${cursor.getString(2)}$notNull$default"
            if (cursor.getInt(5) > 0) primaryKey[cursor.getInt(5)] = "`$name`"
        }
    }
    val indices = mutableListOf<String>()
    query("SELECT sql FROM sqlite_master WHERE type = 'index' AND tbl_name = '$table' AND sql IS NOT NULL").use { cursor ->
        while (cursor.moveToNext()) indices += cursor.getString(0)
    }
    val columns = kept.joinToString()
    execSQL("CREATE TABLE `${table}_new` (${definitions.joinToString()}, PRIMARY KEY(${primaryKey.values.joinToString()}))")
    execSQL("INSERT INTO `${table}_new` ($columns) SELECT $columns FROM `$table`")
    execSQL("DROP TABLE `$table`")
    execSQL("ALTER TABLE `${table}_new` RENAME TO `$table`")
    indices.forEach(::execSQL)
}
