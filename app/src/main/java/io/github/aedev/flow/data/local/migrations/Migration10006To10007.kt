package io.github.aedev.flow.data.local.migrations

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

/** Upstream AutoMigration 34→35: playlist custom cover; idempotent. */
class Migration10006To10007 : Migration(10006, 10007) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.addColumnIfMissing("playlists", "customCover", "TEXT")
    }
}
