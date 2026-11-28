package dev.velo.downloader.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverter
import androidx.room.TypeConverters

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
    entities = [DownloadEntity::class, SegmentEntity::class, ExtensionEntity::class],
    version = 1,
    exportSchema = false
)
@TypeConverters(VeloConverters::class)
abstract class VeloDatabase : RoomDatabase() {
    abstract fun downloadDao(): DownloadDao

    companion object {
        @Volatile
        private var instance: VeloDatabase? = null

        fun getInstance(context: Context): VeloDatabase {
            return instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    VeloDatabase::class.java,
                    "velo.db"
                ).build().also { instance = it }
            }
        }
    }
}
