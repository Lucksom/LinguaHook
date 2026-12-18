package com.example.data.repository

import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.graphics.drawable.Drawable
import com.example.data.local.AppHookConfig
import com.example.data.local.HookDiagnosticLog
import com.example.data.local.LinguaHookDatabase
import com.example.data.local.TranslationEntry
import com.example.data.model.EngineMode
import com.example.data.model.TranslationEngineSource
import com.example.data.preferences.EnginePreferencesRepository
import com.example.data.preferences.EngineSettings
import com.example.translation.HybridTranslationCoordinator
import com.example.translation.OfflineLanguagePack
import com.example.translation.TranslationOutcome
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

data class InstalledAppItem(
  val packageName: String,
  val appLabel: String,
  val isSystemApp: Boolean,
  val icon: Drawable?,
  val config: AppHookConfig
)

class LinguaHookRepository(
  private val context: Context,
  private val database: LinguaHookDatabase,
  private val preferences: EnginePreferencesRepository,
  private val coordinator: HybridTranslationCoordinator
) {

  private val translationDao = database.translationDao()
  private val appConfigDao = database.appHookConfigDao()
  private val hookLogDao = database.hookLogDao()

  val settingsFlow: Flow<EngineSettings> = preferences.settingsFlow
  val translationsFlow: Flow<List<TranslationEntry>> = translationDao.observeAll()
  val translationCountFlow: Flow<Int> = translationDao.observeTotalCount()
  val totalHitsFlow: Flow<Int> = translationDao.observeTotalHits()
  val appConfigsFlow: Flow<List<AppHookConfig>> = appConfigDao.observeAll()
  val enabledAppsCountFlow: Flow<Int> = appConfigDao.observeEnabledCount()
  val hookLogsFlow: Flow<List<HookDiagnosticLog>> = hookLogDao.observeRecent()

  suspend fun loadInstalledApps(): List<InstalledAppItem> = withContext(Dispatchers.IO) {
    val pm = context.packageManager
    val selfPkg = context.packageName
    val apps = pm.getInstalledApplications(PackageManager.GET_META_DATA)
    apps.mapNotNull { info ->
      if (info.packageName == selfPkg) return@mapNotNull null
      val isSystem = (info.flags and ApplicationInfo.FLAG_SYSTEM) != 0
      val label = runCatching { pm.getApplicationLabel(info).toString() }.getOrDefault(info.packageName)
      val icon = runCatching { pm.getApplicationIcon(info) }.getOrNull()
      val existingConfig = appConfigDao.getConfig(info.packageName) ?: AppHookConfig(
        packageName = info.packageName,
        appLabel = label,
        isEnabled = false
      )
      InstalledAppItem(
        packageName = info.packageName,
        appLabel = label,
        isSystemApp = isSystem,
        icon = icon,
        config = existingConfig.copy(appLabel = label)
      )
    }.sortedWith(
      compareByDescending<InstalledAppItem> { it.config.isEnabled }
        .thenBy { it.isSystemApp }
        .thenBy { it.appLabel.lowercase() }
    )
  }

  suspend fun toggleAppEnabled(app: InstalledAppItem, enabled: Boolean) {
    appConfigDao.upsert(app.config.copy(isEnabled = enabled))
    hookLogDao.insert(
      HookDiagnosticLog(
        packageName = app.packageName,
        level = "INFO",
        apiMode = "CONFIG",
        message = if (enabled) "Translation hooks enabled for ${app.appLabel}" else "Translation hooks disabled for ${app.appLabel}"
      )
    )
  }

  suspend fun updateAppConfig(config: AppHookConfig) {
    appConfigDao.upsert(config)
  }

  suspend fun testTranslate(text: String, modeOverride: EngineMode? = null): TranslationOutcome {
    val outcome = coordinator.translate(rawText = text, packageName = "*", engineModeOverride = modeOverride)
    if (!outcome.skipped && outcome.errorMessage == null) {
      hookLogDao.insert(
        HookDiagnosticLog(
          packageName = "sandbox",
          level = "INFO",
          apiMode = "SANDBOX",
          message = "Translated (${outcome.detectedLang} -> en) via ${outcome.engineSource}: \"${outcome.translatedText.take(48)}\""
        )
      )
    }
    return outcome
  }

  suspend fun updatePinnedTranslation(entry: TranslationEntry, newEnglishText: String) {
    val updated = entry.copy(
      translatedText = newEnglishText.trim(),
      engineSource = TranslationEngineSource.USER_OVERRIDE.name,
      isPinned = true,
      updatedAt = System.currentTimeMillis()
    )
    translationDao.upsert(updated)
  }

  suspend fun togglePin(entry: TranslationEntry) {
    translationDao.upsert(entry.copy(isPinned = !entry.isPinned, updatedAt = System.currentTimeMillis()))
  }

  suspend fun deleteTranslation(cacheKey: String) {
    translationDao.deleteByKey(cacheKey)
  }

  suspend fun clearUnpinnedCache(packageName: String? = null) {
    if (packageName == null) {
      translationDao.clearAllUnpinned()
    } else {
      translationDao.clearPackageUnpinned(packageName)
    }
  }

  suspend fun clearLogs() {
    hookLogDao.clearAll()
  }

  suspend fun setEngineMode(mode: EngineMode) = preferences.setEngineMode(mode)
  suspend fun setGlobalEnabled(enabled: Boolean) = preferences.setGlobalEnabled(enabled)
  suspend fun setSkipEnglishText(skip: Boolean) = preferences.setSkipEnglishText(skip)
  suspend fun setPreservePlaceholders(preserve: Boolean) = preferences.setPreservePlaceholders(preserve)

  suspend fun getOfflinePacks(): List<OfflineLanguagePack> = withContext(Dispatchers.IO) {
    val downloaded = coordinator.mlKitManager.getDownloadedLanguageCodes()
    coordinator.mlKitManager.supportedPacks.map { pack ->
      pack.copy(isDownloaded = downloaded.contains(pack.code))
    }
  }

  suspend fun downloadLanguagePack(code: String): Result<Unit> = withContext(Dispatchers.IO) {
    coordinator.mlKitManager.downloadModel(code)
  }

  suspend fun deleteLanguagePack(code: String): Result<Unit> = withContext(Dispatchers.IO) {
    coordinator.mlKitManager.deleteModel(code)
  }

  suspend fun exportDictionaryJson(entries: List<TranslationEntry>): String = withContext(Dispatchers.Default) {
    val arr = JSONArray()
    entries.forEach { item ->
      arr.put(
        JSONObject().apply {
          put("packageName", item.packageName)
          put("sourceText", item.sourceText)
          put("sourceLang", item.sourceLang)
          put("translatedText", item.translatedText)
          put("engineSource", item.engineSource)
          put("isPinned", item.isPinned)
        }
      )
    }
    arr.toString(2)
  }

  suspend fun importDictionaryJson(json: String): Result<Int> = withContext(Dispatchers.IO) {
    runCatching {
      val arr = JSONArray(json)
      var count = 0
      for (i in 0 until arr.length()) {
        val obj = arr.getJSONObject(i)
        val pkg = obj.optString("packageName", "*").ifBlank { "*" }
        val src = obj.getString("sourceText")
        val dst = obj.getString("translatedText")
        val lang = obj.optString("sourceLang", "auto")
        val pinned = obj.optBoolean("isPinned", true)
        translationDao.upsert(
          TranslationEntry(
            cacheKey = TranslationEntry.buildKey(pkg, src),
            packageName = pkg,
            sourceText = src,
            sourceLang = lang,
            translatedText = dst,
            engineSource = TranslationEngineSource.USER_OVERRIDE.name,
            isPinned = pinned,
            hitCount = 1,
            updatedAt = System.currentTimeMillis()
          )
        )
        count++
      }
      count
    }
  }
}
