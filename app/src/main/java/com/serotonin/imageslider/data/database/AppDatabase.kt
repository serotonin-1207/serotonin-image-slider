package com.serotonin.imageslider.data.database

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [StorageFolderEntity::class, PlaybackStateEntity::class, ScheduleRuleEntity::class, MediaItemEntity::class],
    version = 2,
    exportSchema = true,
)
@TypeConverters(Converters::class)
abstract class AppDatabase : RoomDatabase() {
    abstract fun appDao(): AppDao

    companion object {
        fun create(context: Context): AppDatabase = Room.databaseBuilder(
            context.applicationContext,
            AppDatabase::class.java,
            "serotonin-image-slider.db",
        ).addMigrations(MIGRATION_1_2).build()

        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("CREATE TABLE IF NOT EXISTS `media_items` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `folderId` INTEGER NOT NULL, `mediaType` TEXT NOT NULL, `uri` TEXT NOT NULL, `displayName` TEXT NOT NULL, `mimeType` TEXT, `size` INTEGER NOT NULL, `modifiedAt` INTEGER NOT NULL, `duration` INTEGER NOT NULL, `favorite` INTEGER NOT NULL, `hidden` INTEGER NOT NULL, FOREIGN KEY(`folderId`) REFERENCES `storage_folders`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_media_items_folderId` ON `media_items` (`folderId`)")
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_media_items_uri` ON `media_items` (`uri`)")
            }
        }
    }
}
