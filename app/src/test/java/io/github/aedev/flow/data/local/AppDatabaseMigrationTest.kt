package io.github.aedev.flow.data.local

import android.app.Application
import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.aedev.flow.data.local.migrations.Migration10007To10008
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import java.io.File

/** Upgrades run on real files, so each one starts from the schema an older build exported. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], application = Application::class)
class AppDatabaseMigrationTest {
    private val context: Context = ApplicationProvider.getApplicationContext()

    private val parents = listOf("videos", "playlists", "subscription_feed_cache", "downloads", "watch_history", "home_feed_cache")

    @Test
    fun room_opens_the_rebuilt_tables_and_keeps_every_row() {
        val name = "app_migration_room"
        context.deleteDatabase(name)
        createAt10007(name)

        val db = AppDatabase.open(context, name)
        val open = db.openHelper.writableDatabase
        assertMigrated { open.query(it) }
        db.close()
    }

    @Test
    fun cascade_children_survive_with_foreign_keys_enforced() {
        val name = "app_migration_fk"
        context.deleteDatabase(name)
        createAt10007(name)

        val callback =
            object : SupportSQLiteOpenHelper.Callback(10007) {
                override fun onConfigure(db: androidx.sqlite.db.SupportSQLiteDatabase) = db.setForeignKeyConstraintsEnabled(true)

                override fun onCreate(db: androidx.sqlite.db.SupportSQLiteDatabase) = Unit

                override fun onUpgrade(
                    db: androidx.sqlite.db.SupportSQLiteDatabase,
                    oldVersion: Int,
                    newVersion: Int,
                ) = Unit
            }
        val helper =
            FrameworkSQLiteOpenHelperFactory().create(
                SupportSQLiteOpenHelper.Configuration
                    .builder(context)
                    .name(name)
                    .callback(callback)
                    .build(),
            )
        val db = helper.writableDatabase
        val enforced = db.query("PRAGMA foreign_keys").use { it.moveToFirst() && it.getLong(0) == 1L }
        assertTrue(enforced)
        db.beginTransaction()
        Migration10007To10008().migrate(db)
        db.setTransactionSuccessful()
        db.endTransaction()
        assertMigrated { db.query(it) }
        helper.close()
    }

    private fun assertMigrated(query: (String) -> Cursor) {
        fun <T> rows(
            sql: String,
            read: (Cursor) -> T,
        ): List<T> = query(sql).use { c -> generateSequence { if (c.moveToNext()) read(c) else null }.toList() }

        for (table in parents) {
            assertEquals(table, 2, rows("SELECT COUNT(*) FROM `$table`") { it.getInt(0) }.single())
            assertFalse(table, "serviceId" in rows("PRAGMA table_info(`$table`)") { it.getString(1) })
        }
        assertEquals(2, rows("SELECT COUNT(*) FROM playlist_video_cross_ref") { it.getInt(0) }.single())
        assertEquals(2, rows("SELECT COUNT(*) FROM download_items") { it.getInt(0) }.single())
        for ((table, expected) in mapOf("watch_history" to 5, "home_feed_cache" to 5, "playlists" to 1)) {
            val sql = "SELECT name FROM sqlite_master WHERE type = 'index' AND tbl_name = '$table' AND sql IS NOT NULL"
            val indices = rows(sql) { it.getString(0) }
            assertEquals(table, expected, indices.size)
        }
    }

    private fun createAt10007(name: String) {
        val schema =
            Json
                .parseToJsonElement(File("schemas/${AppDatabase::class.qualifiedName}/10007.json").readText())
                .jsonObject
                .getValue("database")
                .jsonObject
        context.openOrCreateDatabase(name, Context.MODE_PRIVATE, null).use { db ->
            for (entity in schema.getValue("entities").jsonArray.map { it.jsonObject }) {
                val table = entity.text("tableName")
                db.execSQL(entity.text("createSql").replace("\${TABLE_NAME}", table))
                entity["indices"]?.jsonArray?.forEach { db.execSQL(it.jsonObject.text("createSql").replace("\${TABLE_NAME}", table)) }
            }
            schema.getValue("setupQueries").jsonArray.forEach { db.execSQL(it.jsonPrimitive.content) }
            for (parent in parents) {
                db.insert(parent, mapOf(idColumn(parent) to "a", "serviceId" to 5))
                db.insert(parent, mapOf(idColumn(parent) to "b", "serviceId" to 0))
            }
            db.insert("playlist_video_cross_ref", mapOf("playlistId" to "a", "videoId" to "a"))
            db.insert("playlist_video_cross_ref", mapOf("playlistId" to "b", "videoId" to "b"))
            db.insert("download_items", mapOf("id" to 1, "videoId" to "a", "filePath" to "fa"))
            db.insert("download_items", mapOf("id" to 2, "videoId" to "b", "filePath" to "fb"))
            db.version = 10007
        }
    }

    private fun idColumn(table: String) =
        when (table) {
            "videos", "playlists" -> "id"
            "home_feed_cache" -> "cacheKey"
            else -> "videoId"
        }

    /** Every NOT NULL column without a default gets a placeholder; [values] override. */
    private fun SQLiteDatabase.insert(
        table: String,
        values: Map<String, Any>,
    ) {
        val row = ContentValues()
        rawQuery("PRAGMA table_info(`$table`)", null).use { c ->
            while (c.moveToNext()) {
                val column = c.getString(1)
                val required = c.getInt(3) == 1 && c.isNull(4)
                val value = values[column] ?: if (required) (if (c.getString(2) == "TEXT") "x" else 1) else continue
                if (value is Int) row.put(column, value) else row.put(column, value.toString())
            }
        }
        insertOrThrow(table, null, row)
    }

    private fun JsonObject.text(key: String) = getValue(key).jsonPrimitive.content
}
