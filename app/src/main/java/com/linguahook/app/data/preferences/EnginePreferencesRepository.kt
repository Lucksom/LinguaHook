package com.linguahook.app.data.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.linguahook.app.data.model.EngineMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "linguahook_prefs")

data class EngineSettings(
  val engineMode: EngineMode = EngineMode.HYBRID_OFFLINE_FIRST,
  val globalEnabled: Boolean = true,
  val sourceLanguageCode: String = "auto",
  val targetLanguageCode: String = "en",
  val minTextLength: Int = 2,
  val skipEnglishText: Boolean = true,
  val preservePlaceholders: Boolean = true,
  val lastBridgeSeenAt: Long = 0L,
  val lastBridgeApiMode: String = "",
  val lastBridgePackage: String = ""
)

class EnginePreferencesRepository(private val context: Context) {

  private object Keys {
    val ENGINE_MODE = stringPreferencesKey("engine_mode")
    val GLOBAL_ENABLED = booleanPreferencesKey("global_enabled")
    val SOURCE_LANGUAGE_CODE = stringPreferencesKey("source_language_code")
    val TARGET_LANGUAGE_CODE = stringPreferencesKey("target_language_code")
    val MIN_TEXT_LENGTH = intPreferencesKey("min_text_length")
    val SKIP_ENGLISH_TEXT = booleanPreferencesKey("skip_english_text")
    val PRESERVE_PLACEHOLDERS = booleanPreferencesKey("preserve_placeholders")
    val LAST_BRIDGE_SEEN_AT = longPreferencesKey("last_bridge_seen_at")
    val LAST_BRIDGE_API_MODE = stringPreferencesKey("last_bridge_api_mode")
    val LAST_BRIDGE_PACKAGE = stringPreferencesKey("last_bridge_package")
  }

  val settingsFlow: Flow<EngineSettings> = context.dataStore.data.map { prefs ->
    EngineSettings(
      engineMode = EngineMode.fromName(prefs[Keys.ENGINE_MODE]),
      globalEnabled = prefs[Keys.GLOBAL_ENABLED] ?: true,
      sourceLanguageCode = prefs[Keys.SOURCE_LANGUAGE_CODE]?.ifBlank { "auto" } ?: "auto",
      targetLanguageCode = prefs[Keys.TARGET_LANGUAGE_CODE]?.ifBlank { "en" } ?: "en",
      minTextLength = prefs[Keys.MIN_TEXT_LENGTH] ?: 2,
      skipEnglishText = prefs[Keys.SKIP_ENGLISH_TEXT] ?: true,
      preservePlaceholders = prefs[Keys.PRESERVE_PLACEHOLDERS] ?: true,
      lastBridgeSeenAt = prefs[Keys.LAST_BRIDGE_SEEN_AT] ?: 0L,
      lastBridgeApiMode = prefs[Keys.LAST_BRIDGE_API_MODE].orEmpty(),
      lastBridgePackage = prefs[Keys.LAST_BRIDGE_PACKAGE].orEmpty()
    )
  }

  suspend fun currentSettings(): EngineSettings = settingsFlow.first()

  suspend fun setEngineMode(mode: EngineMode) {
    context.dataStore.edit { it[Keys.ENGINE_MODE] = mode.name }
  }

  suspend fun setGlobalEnabled(enabled: Boolean) {
    context.dataStore.edit { it[Keys.GLOBAL_ENABLED] = enabled }
  }

  suspend fun setSourceLanguageCode(code: String) {
    context.dataStore.edit { it[Keys.SOURCE_LANGUAGE_CODE] = code.ifBlank { "auto" } }
  }

  suspend fun setTargetLanguageCode(code: String) {
    context.dataStore.edit { it[Keys.TARGET_LANGUAGE_CODE] = code.ifBlank { "en" } }
  }

  suspend fun setSkipEnglishText(skip: Boolean) {
    context.dataStore.edit { it[Keys.SKIP_ENGLISH_TEXT] = skip }
  }

  suspend fun setPreservePlaceholders(preserve: Boolean) {
    context.dataStore.edit { it[Keys.PRESERVE_PLACEHOLDERS] = preserve }
  }

  suspend fun recordBridgeHeartbeat(packageName: String, apiMode: String) {
    context.dataStore.edit { prefs ->
      prefs[Keys.LAST_BRIDGE_SEEN_AT] = System.currentTimeMillis()
      if (apiMode.isNotBlank()) prefs[Keys.LAST_BRIDGE_API_MODE] = apiMode
      if (packageName.isNotBlank()) prefs[Keys.LAST_BRIDGE_PACKAGE] = packageName
    }
  }
}
