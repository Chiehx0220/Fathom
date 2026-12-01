package io.github.aedev.flow.data.local.migrations

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

/**
 * Carries upstream AutoMigration 33→34 (Room walks forward only): downloaded audio's loudness gain.
 * Idempotent, as [Migration10003To10004].
 */
class Migration10005To10006 : Migration(10005, 10006) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.addColumnIfMissing("download_items", "loudnessGainDb", "REAL")
    }
}
