package com.example.data.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.data.model.EngineMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "linguahook_prefs")

data class EngineSettings(
  val engineMode: EngineMode = EngineMode.HYBRID_OFFLINE_FIRST,
  val globalEnabled: Boolean = true,
  val minTextLength: Int = 2,
  val skipEnglishText: Boolean = true,
  val preservePlaceholders: Boolean = true
)

class EnginePreferencesRepository(private val context: Context) {

  private object Keys {
    val ENGINE_MODE = stringPreferencesKey("engine_mode")
    val GLOBAL_ENABLED = booleanPreferencesKey("global_enabled")
    val MIN_TEXT_LENGTH = intPreferencesKey("min_text_length")
    val SKIP_ENGLISH_TEXT = booleanPreferencesKey("skip_english_text")
    val PRESERVE_PLACEHOLDERS = booleanPreferencesKey("preserve_placeholders")
  }

  val settingsFlow: Flow<EngineSettings> = context.dataStore.data.map { prefs ->
    EngineSettings(
      engineMode = EngineMode.fromName(prefs[Keys.ENGINE_MODE]),
      globalEnabled = prefs[Keys.GLOBAL_ENABLED] ?: true,
      minTextLength = prefs[Keys.MIN_TEXT_LENGTH] ?: 2,
      skipEnglishText = prefs[Keys.SKIP_ENGLISH_TEXT] ?: true,
      preservePlaceholders = prefs[Keys.PRESERVE_PLACEHOLDERS] ?: true
    )
  }

  suspend fun currentSettings(): EngineSettings = settingsFlow.first()

  suspend fun setEngineMode(mode: EngineMode) {
    context.dataStore.edit { it[Keys.ENGINE_MODE] = mode.name }
  }

  suspend fun setGlobalEnabled(enabled: Boolean) {
    context.dataStore.edit { it[Keys.GLOBAL_ENABLED] = enabled }
  }

  suspend fun setSkipEnglishText(skip: Boolean) {
    context.dataStore.edit { it[Keys.SKIP_ENGLISH_TEXT] = skip }
  }

  suspend fun setPreservePlaceholders(preserve: Boolean) {
    context.dataStore.edit { it[Keys.PRESERVE_PLACEHOLDERS] = preserve }
  }
}
