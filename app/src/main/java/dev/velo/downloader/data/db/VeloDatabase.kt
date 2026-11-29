package dev.velo.downloader.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverter
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

class VeloConverters {
    @TypeConverter
    fun fromStatus(value: DownloadStatus): String = value.name

    @TypeConverter
    fun toStatus(value: String): DownloadStatus =
        runCatching { DownloadStatus.valueOf(value) }.getOrDefault(DownloadStatus.QUEUED)

    @TypeConverter
    fun fromCategory(value: FileCategory): String = value.name

    @TypeConverter
    fun toCategory(value: String): FileCategory =
        runCatching { FileCategory.valueOf(value) }.getOrDefault(FileCategory.OTHER)

    @TypeConverter
    fun fromEngineType(value: DownloadEngineType): String = value.name

    @TypeConverter
    fun toEngineType(value: String): DownloadEngineType =
        runCatching { DownloadEngineType.valueOf(value) }.getOrDefault(DownloadEngineType.MULTI_SEGMENT)
}

@Database(
    entities = [
        DownloadEntity::class,
        SegmentEntity::class,
        ExtensionEntity::class,
        BookmarkEntity::class,
        HistoryEntity::class
    ],
    version = 4,
    exportSchema = false
)
@TypeConverters(VeloConverters::class)
abstract class VeloDatabase : RoomDatabase() {
    abstract fun downloadDao(): DownloadDao
    abstract fun browserDao(): BrowserDao

    companion object {
        @Volatile
        private var instance: VeloDatabase? = null

        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `bookmarks` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `url` TEXT NOT NULL,
                        `title` TEXT NOT NULL,
                        `colorHex` INTEGER NOT NULL,
                        `createdAtMillis` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    "CREATE UNIQUE INDEX IF NOT EXISTS `index_bookmarks_url` ON `bookmarks` (`url`)"
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `browser_history` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `url` TEXT NOT NULL,
                        `title` TEXT NOT NULL,
                        `visitedAtMillis` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
            }
        }

        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `downloads` ADD COLUMN `targetTreeUri` TEXT")
            }
        }

        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `downloads` ADD COLUMN `etag` TEXT")
                db.execSQL("ALTER TABLE `downloads` ADD COLUMN `lastModified` TEXT")
                db.execSQL("ALTER TABLE `downloads` ADD COLUMN `serverLatencyMs` INTEGER NOT NULL DEFAULT -1")
                db.execSQL("ALTER TABLE `downloads` ADD COLUMN `expectedChecksum` TEXT")
                db.execSQL("ALTER TABLE `downloads` ADD COLUMN `priority` INTEGER NOT NULL DEFAULT 1")
            }
        }

        fun getInstance(context: Context): VeloDatabase {
            return instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    VeloDatabase::class.java,
                    "velo.db"
                )
                    .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4)
                    .build()
                    .also { instance = it }
            }
        }
    }
}
