package com.example.data.history

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.example.data.bookmarks.BookmarkDao
import com.example.data.bookmarks.BookmarkEntity
import com.example.data.bookmarks.BookmarkFolderEntity
import com.example.data.downloads.DownloadDao
import com.example.data.downloads.DownloadEntity

@Database(
    entities = [
        HistoryEntity::class,
        BookmarkEntity::class,
        BookmarkFolderEntity::class,
        DownloadEntity::class
    ],
    version = 6,
    exportSchema = true
)
abstract class BrowsonDatabase : RoomDatabase() {
    abstract fun historyDao(): HistoryDao
    abstract fun bookmarkDao(): BookmarkDao
    abstract fun downloadDao(): DownloadDao

    companion object {
        @Volatile
        private var INSTANCE: BrowsonDatabase? = null

        @Volatile
        private var INSTANCE_DB_PATH: String? = null

        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `bookmarks` (
                        `id` TEXT NOT NULL,
                        `title` TEXT NOT NULL,
                        `url` TEXT NOT NULL,
                        `initial` TEXT NOT NULL,
                        `colorHex` INTEGER NOT NULL,
                        `customIconUrl` TEXT,
                        `posterUrl` TEXT,
                        `showOnHomeScreen` INTEGER NOT NULL,
                        `folderId` TEXT NOT NULL,
                        `folderName` TEXT NOT NULL,
                        `timestamp` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_bookmarks_folderId` ON `bookmarks` (`folderId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_bookmarks_url` ON `bookmarks` (`url`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_bookmarks_timestamp` ON `bookmarks` (`timestamp`)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `bookmark_folders` (
                        `id` TEXT NOT NULL,
                        `name` TEXT NOT NULL,
                        `colorHex` INTEGER NOT NULL,
                        `isDefault` INTEGER NOT NULL,
                        `sortOrder` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
            }
        }

        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `downloads` (
                        `id` TEXT NOT NULL,
                        `fileName` TEXT NOT NULL,
                        `url` TEXT NOT NULL,
                        `totalBytes` INTEGER NOT NULL,
                        `downloadedBytes` INTEGER NOT NULL,
                        `speedBytesPerSec` INTEGER NOT NULL,
                        `isDownloading` INTEGER NOT NULL,
                        `extension` TEXT NOT NULL,
                        `timestamp` INTEGER NOT NULL,
                        `systemDownloadId` INTEGER NOT NULL,
                        `localUri` TEXT,
                        `mimeType` TEXT NOT NULL,
                        `status` TEXT NOT NULL,
                        `errorReason` TEXT,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_downloads_timestamp` ON `downloads` (`timestamp`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_downloads_systemDownloadId` ON `downloads` (`systemDownloadId`)")
            }
        }

        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `downloads` ADD COLUMN `userAgent` TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE `downloads` ADD COLUMN `referer` TEXT")
                db.execSQL("ALTER TABLE `downloads` ADD COLUMN `directoryType` TEXT")
                db.execSQL("ALTER TABLE `downloads` ADD COLUMN `treeUri` TEXT")
                db.execSQL("ALTER TABLE `downloads` ADD COLUMN `etag` TEXT")
                db.execSQL("ALTER TABLE `downloads` ADD COLUMN `lastModified` TEXT")
            }
        }

        val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `bookmark_folders` ADD COLUMN `parentFolderId` TEXT DEFAULT NULL")
            }
        }

        val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `downloads` ADD COLUMN `lastPhase` TEXT DEFAULT NULL")
                db.execSQL("ALTER TABLE `downloads` ADD COLUMN `failureCategory` TEXT DEFAULT NULL")
                db.execSQL("ALTER TABLE `downloads` ADD COLUMN `recoveryHint` TEXT DEFAULT NULL")
            }
        }

        fun getInstance(context: Context): BrowsonDatabase {
            val appCtx = context.applicationContext ?: context
            val dbPath = appCtx.getDatabasePath("browson_browser.db").absolutePath
            val current = INSTANCE
            if (current != null && INSTANCE_DB_PATH == dbPath && current.isOpen) {
                return current
            }
            return synchronized(this) {
                val existing = INSTANCE
                if (existing != null && INSTANCE_DB_PATH == dbPath && existing.isOpen) {
                    existing
                } else {
                    if (existing != null && INSTANCE_DB_PATH != dbPath && existing.isOpen) {
                        runCatching { existing.close() }
                    }
                    Room.databaseBuilder(
                        appCtx,
                        BrowsonDatabase::class.java,
                        "browson_browser.db"
                    )
                        .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6)
                        .build()
                        .also {
                            INSTANCE = it
                            INSTANCE_DB_PATH = dbPath
                        }
                }
            }
        }
    }
}
