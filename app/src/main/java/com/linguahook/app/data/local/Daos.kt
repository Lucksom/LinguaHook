package com.linguahook.app.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface TranslationDao {
  @Query("SELECT * FROM translations ORDER BY updatedAt DESC")
  fun observeAll(): Flow<List<TranslationEntry>>

  @Query("SELECT COUNT(*) FROM translations")
  fun observeTotalCount(): Flow<Int>

  @Query("SELECT COALESCE(SUM(hitCount), 0) FROM translations")
  fun observeTotalHits(): Flow<Int>

  @Query("SELECT * FROM translations WHERE cacheKey = :cacheKey LIMIT 1")
  suspend fun getByKey(cacheKey: String): TranslationEntry?

  @Query("SELECT * FROM translations WHERE cacheKey = :cacheKey LIMIT 1")
  fun getByKeySync(cacheKey: String): TranslationEntry?

  @Query("SELECT * FROM translations WHERE (packageName = :packageName OR packageName = '*') AND targetLang = :targetLang ORDER BY hitCount DESC, updatedAt DESC LIMIT :limit")
  fun getPreloadForPackageSync(
    packageName: String,
    targetLang: String = "en",
    limit: Int = 5000
  ): List<TranslationEntry>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsert(entry: TranslationEntry)

  @Insert(onConflict = OnConflictStrategy.IGNORE)
  suspend fun insertIfNotExists(entry: TranslationEntry)

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  fun upsertSync(entry: TranslationEntry)

  @Query("UPDATE translations SET hitCount = hitCount + 1, updatedAt = :now WHERE cacheKey = :cacheKey")
  fun incrementHitSync(cacheKey: String, now: Long = System.currentTimeMillis())

  @Query("DELETE FROM translations WHERE cacheKey = :cacheKey")
  suspend fun deleteByKey(cacheKey: String)

  @Query("DELETE FROM translations WHERE packageName = :packageName AND isPinned = 0")
  suspend fun clearPackageUnpinned(packageName: String)

  @Query("DELETE FROM translations WHERE isPinned = 0")
  suspend fun clearAllUnpinned()
}

@Dao
interface AppHookConfigDao {
  @Query("SELECT * FROM app_configs ORDER BY isEnabled DESC, appLabel ASC")
  fun observeAll(): Flow<List<AppHookConfig>>

  @Query("SELECT COUNT(*) FROM app_configs WHERE isEnabled = 1")
  fun observeEnabledCount(): Flow<Int>

  @Query("SELECT * FROM app_configs WHERE packageName = :packageName LIMIT 1")
  suspend fun getConfig(packageName: String): AppHookConfig?

  @Query("SELECT * FROM app_configs WHERE packageName = :packageName LIMIT 1")
  fun getConfigSync(packageName: String): AppHookConfig?

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsert(config: AppHookConfig)

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  fun upsertSync(config: AppHookConfig)

  @Query("UPDATE app_configs SET translatedCount = translatedCount + 1, lastHookedAt = :now WHERE packageName = :packageName")
  fun incrementTranslatedCountSync(packageName: String, now: Long = System.currentTimeMillis())
}

@Dao
interface HookLogDao {
  @Query("SELECT * FROM hook_logs ORDER BY timestamp DESC LIMIT 150")
  fun observeRecent(): Flow<List<HookDiagnosticLog>>

  @Insert
  suspend fun insert(log: HookDiagnosticLog)

  @Insert
  fun insertSync(log: HookDiagnosticLog)

  @Query("DELETE FROM hook_logs WHERE id NOT IN (SELECT id FROM hook_logs ORDER BY timestamp DESC LIMIT 250)")
  fun trimOldSync()

  @Query("DELETE FROM hook_logs")
  suspend fun clearAll()
}
