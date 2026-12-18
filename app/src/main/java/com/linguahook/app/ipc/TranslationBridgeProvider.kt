package com.linguahook.app.ipc

import android.content.ContentProvider
import android.content.ContentValues
import android.database.Cursor
import android.net.Uri
import android.os.Bundle
import com.linguahook.app.BuildConfig
import com.linguahook.app.data.local.AppHookConfig
import com.linguahook.app.data.local.HookDiagnosticLog
import com.linguahook.app.data.local.LinguaHookDatabase
import com.linguahook.app.data.preferences.EnginePreferencesRepository
import com.linguahook.app.translation.HybridTranslationCoordinator
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject

class TranslationBridgeProvider : ContentProvider() {

  companion object {
    const val AUTHORITY = "${BuildConfig.APPLICATION_ID}.translation_bridge"
    val CONTENT_URI: Uri = Uri.parse("content://$AUTHORITY")

    const val METHOD_GET_CONFIG = "get_config"
    const val METHOD_TRANSLATE = "translate"
    const val METHOD_LOG_EVENT = "log_event"

    const val KEY_PACKAGE = "package"
    const val KEY_API_MODE = "api_mode"
    const val KEY_TEXT = "text"
    const val KEY_TRANSLATED = "translated"
    const val KEY_SKIPPED = "skipped"
    const val KEY_ERROR = "error"

    const val KEY_GLOBAL_ENABLED = "global_enabled"
    const val KEY_APP_ENABLED = "app_enabled"
    const val KEY_SAFE_MODE = "safe_mode"
    const val KEY_HOOK_VIEWS = "hook_views"
    const val KEY_HOOK_MENUS = "hook_menus"
    const val KEY_HOOK_DIALOGS = "hook_dialogs"
    const val KEY_HOOK_RESOURCES = "hook_resources"
    const val KEY_SOURCE_LANG = "source_lang"
    const val KEY_TARGET_LANG = "target_lang"
    const val KEY_PRELOAD_JSON = "preload_json"

    const val KEY_LOG_LEVEL = "log_level"
    const val KEY_LOG_API_MODE = "log_api_mode"
    const val KEY_LOG_MESSAGE = "log_message"
  }

  private val database by lazy {
    LinguaHookDatabase.getInstance(requireNotNull(context).applicationContext)
  }

  private val preferences by lazy {
    EnginePreferencesRepository(requireNotNull(context).applicationContext)
  }

  private val coordinator by lazy {
    HybridTranslationCoordinator(database, preferences)
  }

  override fun onCreate(): Boolean = true

  override fun call(method: String, arg: String?, extras: Bundle?): Bundle {
    val result = Bundle()
    val ctx = context ?: return result
    val packageName = extras?.getString(KEY_PACKAGE) ?: arg.orEmpty()
    val apiMode = extras?.getString(KEY_API_MODE).orEmpty()

    return when (method) {
      METHOD_GET_CONFIG -> {
        runCatching {
          runBlocking {
            preferences.recordBridgeHeartbeat(packageName, apiMode)
          }
          val settings = runBlocking { preferences.settingsFlow.first() }
          var config = database.appHookConfigDao().getConfigSync(packageName)
          if (config == null && packageName.isNotBlank() && packageName != ctx.packageName) {
            val label = runCatching {
              val ai = ctx.packageManager.getApplicationInfo(packageName, 0)
              ctx.packageManager.getApplicationLabel(ai).toString()
            }.getOrDefault(packageName)
            config = AppHookConfig(
              packageName = packageName,
              appLabel = label,
              isEnabled = true,
              lastHookedAt = System.currentTimeMillis()
            )
            database.appHookConfigDao().upsertSync(config)
          }
          val preloaded = database.translationDao().getPreloadForPackageSync(
            packageName = packageName,
            targetLang = settings.targetLanguageCode,
            limit = 5000
          )
          val arr = JSONArray()
          preloaded.forEach { entry ->
            arr.put(
              JSONObject().apply {
                put("s", entry.sourceText)
                put("t", entry.translatedText)
              }
            )
          }
          result.putBoolean(KEY_GLOBAL_ENABLED, settings.globalEnabled)
          result.putBoolean(KEY_APP_ENABLED, config?.isEnabled ?: true)
          result.putBoolean(KEY_SAFE_MODE, config?.safeMode ?: false)
          result.putBoolean(KEY_HOOK_VIEWS, config?.hookTextViews ?: true)
          result.putBoolean(KEY_HOOK_MENUS, config?.hookMenus ?: true)
          result.putBoolean(KEY_HOOK_DIALOGS, config?.hookDialogs ?: true)
          result.putBoolean(KEY_HOOK_RESOURCES, config?.hookResources ?: true)
          result.putString(KEY_SOURCE_LANG, settings.sourceLanguageCode)
          result.putString(KEY_TARGET_LANG, settings.targetLanguageCode)
          result.putString(KEY_PRELOAD_JSON, arr.toString())
        }.onFailure { err ->
          result.putString(KEY_ERROR, err.message)
        }
        result
      }

      METHOD_TRANSLATE -> {
        val text = extras?.getString(KEY_TEXT).orEmpty()
        if (text.isBlank()) {
          result.putString(KEY_TRANSLATED, text)
          result.putBoolean(KEY_SKIPPED, true)
          return result
        }
        runCatching {
          val outcome = runBlocking {
            coordinator.translate(
              rawText = text,
              packageName = packageName,
              sourceLangOverride = extras?.getString(KEY_SOURCE_LANG)?.takeIf { it.isNotBlank() },
              targetLangOverride = extras?.getString(KEY_TARGET_LANG)?.takeIf { it.isNotBlank() }
            )
          }
          result.putString(KEY_TRANSLATED, outcome.translatedText)
          result.putBoolean(KEY_SKIPPED, outcome.skipped)
          if (outcome.errorMessage != null) {
            result.putString(KEY_ERROR, outcome.errorMessage)
          } else if (!outcome.skipped) {
            database.appHookConfigDao().incrementTranslatedCountSync(packageName)
          }
        }.onFailure { err ->
          result.putString(KEY_TRANSLATED, text)
          result.putString(KEY_ERROR, err.message)
        }
        result
      }

      METHOD_LOG_EVENT -> {
        runCatching {
          val level = extras?.getString(KEY_LOG_LEVEL) ?: "INFO"
          val apiModeVal = extras?.getString(KEY_LOG_API_MODE) ?: "LSPosed"
          val message = extras?.getString(KEY_LOG_MESSAGE) ?: ""
          if (message.isNotBlank()) {
            database.hookLogDao().insertSync(
              HookDiagnosticLog(
                packageName = packageName.ifBlank { ctx.packageName },
                level = level,
                apiMode = apiModeVal,
                message = message
              )
            )
            database.hookLogDao().trimOldSync()
          }
        }
        result
      }

      else -> result
    }
  }

  override fun query(
    uri: Uri,
    projection: Array<out String>?,
    selection: String?,
    selectionArgs: Array<out String>?,
    sortOrder: String?
  ): Cursor? = null

  override fun getType(uri: Uri): String? = null
  override fun insert(uri: Uri, values: ContentValues?): Uri? = null
  override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int = 0
  override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<out String>?): Int = 0
}
