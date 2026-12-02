package io.github.aedev.flow.data.local.migrations

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

/** Upstream AutoMigration 33→34: download loudness gain; idempotent. */
class Migration10005To10006 : Migration(10005, 10006) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.addColumnIfMissing("download_items", "loudnessGainDb", "REAL")
    }
}
