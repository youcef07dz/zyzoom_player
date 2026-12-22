package com.f2w.subframe.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
  entities = [
    LinkedFolderEntity::class,
    VideoMetaEntity::class,
    SubtitleTrackEntity::class,
    SubtitleCueEntity::class
  ],
  version = 3,
  exportSchema = false
)
abstract class SubFrameDatabase : RoomDatabase() {
  abstract fun linkedFolderDao(): LinkedFolderDao
  abstract fun videoMetaDao(): VideoMetaDao
  abstract fun subtitleDao(): SubtitleDao

  companion object {
    @Volatile
    private var INSTANCE: SubFrameDatabase? = null

    private val MIGRATION_1_2 = object : Migration(1, 2) {
      override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE video_meta ADD COLUMN displayPath TEXT NOT NULL DEFAULT ''")
      }
    }

    private val MIGRATION_2_3 = object : Migration(2, 3) {
      override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE video_meta ADD COLUMN folderName TEXT NOT NULL DEFAULT ''")
      }
    }

    fun getInstance(context: Context): SubFrameDatabase {
      return INSTANCE ?: synchronized(this) {
        INSTANCE ?: Room.databaseBuilder(
          context.applicationContext,
          SubFrameDatabase::class.java,
          "subframe.db"
        ).addMigrations(MIGRATION_1_2, MIGRATION_2_3)
          .setJournalMode(JournalMode.WRITE_AHEAD_LOGGING)
          .fallbackToDestructiveMigration(dropAllTables = true)
          .build()
          .also { INSTANCE = it }
      }
    }
  }
}
