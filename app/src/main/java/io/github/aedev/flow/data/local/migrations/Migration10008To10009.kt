package io.github.aedev.flow.data.local.migrations

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

/** Upstream AutoMigration 35→36: saved comments table; idempotent. */
class Migration10008To10009 : Migration(10008, 10009) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `saved_comments` (`id` TEXT NOT NULL, `text` TEXT NOT NULL, `authorName` TEXT NOT NULL, " +
                "`authorChannelId` TEXT NOT NULL, `authorAvatarUrl` TEXT NOT NULL, `likeCountText` TEXT NOT NULL, " +
                "`publishedText` TEXT NOT NULL, `publishedAt` INTEGER, `imageUrl` TEXT, `imageWidth` INTEGER, `imageHeight` INTEGER, " +
                "`targetId` TEXT NOT NULL, `targetKind` TEXT NOT NULL, `targetTitle` TEXT NOT NULL, `targetChannelName` TEXT NOT NULL, " +
                "`targetChannelId` TEXT NOT NULL, `targetThumbnailUrl` TEXT NOT NULL, `targetDurationSeconds` INTEGER NOT NULL, " +
                "`savedAt` INTEGER NOT NULL, PRIMARY KEY(`id`))",
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_saved_comments_targetId` ON `saved_comments` (`targetId`)")
    }
}
