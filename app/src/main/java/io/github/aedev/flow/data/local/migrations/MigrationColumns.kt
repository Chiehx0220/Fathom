package io.github.aedev.flow.data.local.migrations

import androidx.sqlite.db.SupportSQLiteDatabase

// Fork versioning: upstream AutoMigration chain up to 36, fork Migration block 10001+ (next 10009→10010); each step idempotent on upstream columns.

/** Column presence guard: duplicate ALTER TABLE ("duplicate column name") blocks database open. */
internal fun SupportSQLiteDatabase.hasColumn(
    table: String,
    column: String,
): Boolean =
    query("PRAGMA table_info(`$table`)").use { cursor ->
        val nameIndex = cursor.getColumnIndex("name")
        if (nameIndex < 0) return@use false
        var found = false
        while (!found && cursor.moveToNext()) {
            found = cursor.getString(nameIndex).equals(column, ignoreCase = true)
        }
        found
    }

/** Idempotent column addition. */
internal fun SupportSQLiteDatabase.addColumnIfMissing(
    table: String,
    column: String,
    columnDef: String,
) {
    if (!hasColumn(table, column)) {
        execSQL("ALTER TABLE $table ADD COLUMN $column $columnDef")
    }
}

/** `notes` creation (upstream AutoMigration(26, 27) skipped past fork v27). */
internal fun SupportSQLiteDatabase.ensureNotesTable() {
    execSQL(
        "CREATE TABLE IF NOT EXISTS `notes` (`id` TEXT NOT NULL, `targetId` TEXT NOT NULL, " +
            "`kind` TEXT NOT NULL, `text` TEXT NOT NULL, `updatedAt` INTEGER NOT NULL, PRIMARY KEY(`id`))",
    )
}
