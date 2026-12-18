package com.linguahook.app.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
  entities = [TranslationEntry::class, AppHookConfig::class, HookDiagnosticLog::class],
  version = 2,
  exportSchema = false
)
abstract class LinguaHookDatabase : RoomDatabase() {
  abstract fun translationDao(): TranslationDao
  abstract fun appHookConfigDao(): AppHookConfigDao
  abstract fun hookLogDao(): HookLogDao

  companion object {
    @Volatile
    private var INSTANCE: LinguaHookDatabase? = null

    private val MIGRATION_1_2 = object : Migration(1, 2) {
      override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE translations ADD COLUMN targetLang TEXT NOT NULL DEFAULT 'en'")
        db.execSQL("CREATE INDEX IF NOT EXISTS index_translations_targetLang ON translations(targetLang)")
      }
    }

    fun getInstance(context: Context): LinguaHookDatabase {
      return INSTANCE ?: synchronized(this) {
        INSTANCE ?: Room.databaseBuilder(
          context.applicationContext,
          LinguaHookDatabase::class.java,
          "linguahook.db"
        )
          .addMigrations(MIGRATION_1_2)
          .build()
          .also { INSTANCE = it }
      }
    }
  }
}
