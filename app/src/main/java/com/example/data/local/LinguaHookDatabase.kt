package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
  entities = [TranslationEntry::class, AppHookConfig::class, HookDiagnosticLog::class],
  version = 1,
  exportSchema = false
)
abstract class LinguaHookDatabase : RoomDatabase() {
  abstract fun translationDao(): TranslationDao
  abstract fun appHookConfigDao(): AppHookConfigDao
  abstract fun hookLogDao(): HookLogDao

  companion object {
    @Volatile
    private var INSTANCE: LinguaHookDatabase? = null

    fun getInstance(context: Context): LinguaHookDatabase {
      return INSTANCE ?: synchronized(this) {
        INSTANCE ?: Room.databaseBuilder(
          context.applicationContext,
          LinguaHookDatabase::class.java,
          "linguahook.db"
        )
          .fallbackToDestructiveMigration(dropAllTables = false)
          .build()
          .also { INSTANCE = it }
      }
    }
  }
}
