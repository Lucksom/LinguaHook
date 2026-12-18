package com.linguahook.app.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.linguahook.app.data.local.AppHookConfig
import com.linguahook.app.data.local.HookDiagnosticLog
import com.linguahook.app.data.local.LinguaHookDatabase
import com.linguahook.app.data.local.TranslationEntry
import com.linguahook.app.data.model.EngineMode
import com.linguahook.app.data.model.HookApiType
import com.linguahook.app.data.preferences.EnginePreferencesRepository
import com.linguahook.app.data.preferences.EngineSettings
import com.linguahook.app.data.repository.InstalledAppItem
import com.linguahook.app.data.repository.LinguaHookRepository
import com.linguahook.app.translation.HybridTranslationCoordinator
import com.linguahook.app.translation.OfflineLanguagePack
import com.linguahook.app.translation.TranslationOutcome
import com.linguahook.app.xposed.ModuleStatus
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class DictionaryFilter(val label: String) {
  ALL("All"),
  PINNED("Pinned"),
  ML_KIT("ML Kit"),
  GOOGLE_WEB("Google Web")
}

enum class AppsFilter(val label: String) {
  USER_APPS("User Apps"),
  ACTIVE_ONLY("Active"),
  ALL_APPS("All + System")
}

data class LinguaHookUiState(
  val isModuleActive: Boolean = false,
  val activeApiMode: HookApiType = HookApiType.INACTIVE,
  val frameworkVersion: Int = 0,
  val frameworkLabel: String = "LSPosed Ready",
  val settings: EngineSettings = EngineSettings(),
  val enabledAppsCount: Int = 0,
  val totalCachedCount: Int = 0,
  val totalCacheHits: Int = 0,
  val installedApps: List<InstalledAppItem> = emptyList(),
  val isLoadingApps: Boolean = true,
  val appSearchQuery: String = "",
  val appsFilter: AppsFilter = AppsFilter.USER_APPS,
  val translations: List<TranslationEntry> = emptyList(),
  val dictionarySearchQuery: String = "",
  val dictionaryFilter: DictionaryFilter = DictionaryFilter.ALL,
  val offlinePacks: List<OfflineLanguagePack> = emptyList(),
  val downloadingPackCodes: Set<String> = emptySet(),
  val hookLogs: List<HookDiagnosticLog> = emptyList(),
  val sandboxInput: String = "设置 • 隐私与安全 • 立即更新",
  val sandboxOutcome: TranslationOutcome? = null,
  val isTranslatingSandbox: Boolean = false,
  val snackbarMessage: String? = null
)

class MainViewModel(application: Application) : AndroidViewModel(application) {

  private val database = LinguaHookDatabase.getInstance(application)
  private val preferences = EnginePreferencesRepository(application)
  private val coordinator = HybridTranslationCoordinator(database, preferences)
  private val repository = LinguaHookRepository(application, database, preferences, coordinator)

  private val installedAppsFlow = MutableStateFlow<List<InstalledAppItem>>(emptyList())
  private val isLoadingAppsFlow = MutableStateFlow(true)
  private val appSearchQueryFlow = MutableStateFlow("")
  private val appsFilterFlow = MutableStateFlow(AppsFilter.USER_APPS)
  private val dictionarySearchFlow = MutableStateFlow("")
  private val dictionaryFilterFlow = MutableStateFlow(DictionaryFilter.ALL)
  private val offlinePacksFlow = MutableStateFlow<List<OfflineLanguagePack>>(emptyList())
  private val downloadingCodesFlow = MutableStateFlow<Set<String>>(emptySet())
  private val sandboxInputFlow = MutableStateFlow("设置 • 隐私与安全 • 立即更新")
  private val sandboxOutcomeFlow = MutableStateFlow<TranslationOutcome?>(null)
  private val isTranslatingSandboxFlow = MutableStateFlow(false)
  private val snackbarFlow = MutableStateFlow<String?>(null)

  private val moduleActive = runCatching { ModuleStatus.isModuleActive() }.getOrDefault(false)
  private val activeApi = runCatching {
    HookApiType.entries.firstOrNull { it.name == ModuleStatus.getActiveApiMode() } ?: HookApiType.INACTIVE
  }.getOrDefault(HookApiType.INACTIVE)
  private val fwVersion = runCatching { ModuleStatus.getFrameworkVersion() }.getOrDefault(0)

  private val coreStatsFlow = combine(
    repository.settingsFlow,
    repository.enabledAppsCountFlow,
    repository.translationCountFlow,
    repository.totalHitsFlow
  ) { settings, enabledApps, cachedCount, hits ->
    CoreStats(settings, enabledApps, cachedCount, hits)
  }

  private val appsMetaFlow = combine(
    installedAppsFlow,
    isLoadingAppsFlow,
    appSearchQueryFlow,
    appsFilterFlow,
    repository.appConfigsFlow
  ) { apps, loading, query, filter, configs ->
    val configMap = configs.associateBy { it.packageName }
    val merged = apps.map { app ->
      val updatedCfg = configMap[app.packageName]
      if (updatedCfg != null) app.copy(config = updatedCfg) else app
    }
    AppsMeta(merged, loading, query, filter)
  }

  private val dictMetaFlow = combine(
    repository.translationsFlow,
    dictionarySearchFlow,
    dictionaryFilterFlow
  ) { list, query, filter ->
    DictMeta(list, query, filter)
  }

  private val toolsMetaFlow = combine(
    offlinePacksFlow,
    downloadingCodesFlow,
    repository.hookLogsFlow,
    sandboxInputFlow,
    sandboxOutcomeFlow
  ) { packs, downloading, logs, input, outcome ->
    ToolsMeta(packs, downloading, logs, input, outcome)
  }

  val uiState: StateFlow<LinguaHookUiState> = combine(
    coreStatsFlow,
    appsMetaFlow,
    dictMetaFlow,
    toolsMetaFlow,
    combine(isTranslatingSandboxFlow, snackbarFlow) { a, b -> a to b }
  ) { core, appsMeta, dictMeta, toolsMeta, (translating, snackbar) ->
    val bridgeActive = core.settings.lastBridgeSeenAt > 0L
    val isActiveNow = moduleActive || bridgeActive
    val resolvedApiMode = when {
      moduleActive -> activeApi
      bridgeActive -> HookApiType.entries.firstOrNull { it.name == core.settings.lastBridgeApiMode }
        ?: HookApiType.LEGACY_82
      else -> HookApiType.INACTIVE
    }
    val resolvedLabel = when {
      moduleActive -> "LSPosed Hooked"
      bridgeActive -> "LSPosed Bridge Active"
      else -> "LSPosed Ready"
    }

    LinguaHookUiState(
      isModuleActive = isActiveNow,
      activeApiMode = resolvedApiMode,
      frameworkVersion = fwVersion,
      frameworkLabel = resolvedLabel,
      settings = core.settings,
      enabledAppsCount = core.enabledAppsCount,
      totalCachedCount = core.totalCachedCount,
      totalCacheHits = core.totalCacheHits,
      installedApps = appsMeta.apps,
      isLoadingApps = appsMeta.loading,
      appSearchQuery = appsMeta.query,
      appsFilter = appsMeta.filter,
      translations = dictMeta.entries,
      dictionarySearchQuery = dictMeta.query,
      dictionaryFilter = dictMeta.filter,
      offlinePacks = toolsMeta.packs,
      downloadingPackCodes = toolsMeta.downloading,
      hookLogs = toolsMeta.logs,
      sandboxInput = toolsMeta.sandboxInput,
      sandboxOutcome = toolsMeta.sandboxOutcome,
      isTranslatingSandbox = translating,
      snackbarMessage = snackbar
    )
  }.stateIn(
    scope = viewModelScope,
    started = SharingStarted.WhileSubscribed(5000),
    initialValue = LinguaHookUiState(
      isModuleActive = moduleActive,
      activeApiMode = activeApi,
      frameworkVersion = fwVersion
    )
  )

  init {
    refreshInstalledApps()
    refreshOfflinePacks()
  }

  fun refreshInstalledApps() {
    viewModelScope.launch {
      isLoadingAppsFlow.value = true
      installedAppsFlow.value = repository.loadInstalledApps()
      isLoadingAppsFlow.value = false
    }
  }

  fun refreshOfflinePacks() {
    viewModelScope.launch {
      offlinePacksFlow.value = repository.getOfflinePacks()
    }
  }

  fun onSandboxInputChanged(text: String) {
    sandboxInputFlow.value = text
  }

  fun runSandboxTranslation() {
    val text = sandboxInputFlow.value.trim()
    if (text.isEmpty()) return
    viewModelScope.launch {
      isTranslatingSandboxFlow.value = true
      val outcome = repository.testTranslate(text)
      sandboxOutcomeFlow.value = outcome
      isTranslatingSandboxFlow.value = false
      if (outcome.errorMessage != null) {
        snackbarFlow.value = outcome.errorMessage
      }
    }
  }

  fun setEngineMode(mode: EngineMode) {
    viewModelScope.launch { repository.setEngineMode(mode) }
  }

  fun setGlobalEnabled(enabled: Boolean) {
    viewModelScope.launch { repository.setGlobalEnabled(enabled) }
  }

  fun setSourceLanguageCode(code: String) {
    viewModelScope.launch { repository.setSourceLanguageCode(code) }
  }

  fun setTargetLanguageCode(code: String) {
    viewModelScope.launch { repository.setTargetLanguageCode(code) }
  }

  fun swapLanguages() {
    val current = uiState.value.settings
    if (current.sourceLanguageCode == "auto") return
    viewModelScope.launch {
      repository.setSourceLanguageCode(current.targetLanguageCode)
      repository.setTargetLanguageCode(current.sourceLanguageCode)
    }
  }

  fun setSkipEnglishText(skip: Boolean) {
    viewModelScope.launch { repository.setSkipEnglishText(skip) }
  }

  fun setPreservePlaceholders(preserve: Boolean) {
    viewModelScope.launch { repository.setPreservePlaceholders(preserve) }
  }

  fun onAppSearchChanged(query: String) {
    appSearchQueryFlow.value = query
  }

  fun onAppsFilterChanged(filter: AppsFilter) {
    appsFilterFlow.value = filter
  }

  fun toggleAppEnabled(app: InstalledAppItem, enabled: Boolean) {
    viewModelScope.launch {
      repository.toggleAppEnabled(app, enabled)
      snackbarFlow.value = if (enabled) {
        "${app.appLabel} added to LinguaHook translation"
      } else {
        "${app.appLabel} translation paused"
      }
    }
  }

  fun updateAppConfig(config: AppHookConfig) {
    viewModelScope.launch {
      repository.updateAppConfig(config)
      snackbarFlow.value = "Updated hook rules for ${config.appLabel}"
    }
  }

  fun clearPackageCache(packageName: String, appLabel: String) {
    viewModelScope.launch {
      repository.clearUnpinnedCache(packageName)
      snackbarFlow.value = "Cleared unpinned cache for $appLabel"
    }
  }

  fun onDictionarySearchChanged(query: String) {
    dictionarySearchFlow.value = query
  }

  fun onDictionaryFilterChanged(filter: DictionaryFilter) {
    dictionaryFilterFlow.value = filter
  }

  fun saveOverrideTranslation(entry: TranslationEntry, updatedText: String) {
    if (updatedText.isBlank()) return
    viewModelScope.launch {
      repository.updatePinnedTranslation(entry, updatedText)
      snackbarFlow.value = "Pinned custom translation override"
    }
  }

  fun togglePin(entry: TranslationEntry) {
    viewModelScope.launch { repository.togglePin(entry) }
  }

  fun deleteTranslation(entry: TranslationEntry) {
    viewModelScope.launch { repository.deleteTranslation(entry.cacheKey) }
  }

  fun clearAllUnpinned() {
    viewModelScope.launch {
      repository.clearUnpinnedCache(null)
      snackbarFlow.value = "Cleared unpinned translation cache"
    }
  }

  suspend fun exportDictionaryJson(): String {
    return repository.exportDictionaryJson(uiState.value.translations)
  }

  fun importDictionaryJson(json: String) {
    viewModelScope.launch {
      val res = repository.importDictionaryJson(json)
      snackbarFlow.value = res.fold(
        onSuccess = { count -> "Imported $count dictionary entries" },
        onFailure = { err -> "Import failed: ${err.message}" }
      )
    }
  }

  fun downloadLanguagePack(pack: OfflineLanguagePack) {
    viewModelScope.launch {
      downloadingCodesFlow.update { it + pack.code }
      val result = repository.downloadLanguagePack(pack.code)
      downloadingCodesFlow.update { it - pack.code }
      refreshOfflinePacks()
      snackbarFlow.value = result.fold(
        onSuccess = { "${pack.displayName} offline pack ready" },
        onFailure = { err -> "Download failed: ${err.message}" }
      )
    }
  }

  fun deleteLanguagePack(pack: OfflineLanguagePack) {
    viewModelScope.launch {
      val result = repository.deleteLanguagePack(pack.code)
      refreshOfflinePacks()
      snackbarFlow.value = result.fold(
        onSuccess = { "Removed ${pack.displayName} offline pack" },
        onFailure = { err -> "Remove failed: ${err.message}" }
      )
    }
  }

  fun clearLogs() {
    viewModelScope.launch {
      repository.clearLogs()
      snackbarFlow.value = "Diagnostic logs cleared"
    }
  }

  fun consumeSnackbar() {
    snackbarFlow.value = null
  }

  private data class CoreStats(
    val settings: EngineSettings,
    val enabledAppsCount: Int,
    val totalCachedCount: Int,
    val totalCacheHits: Int
  )

  private data class AppsMeta(
    val apps: List<InstalledAppItem>,
    val loading: Boolean,
    val query: String,
    val filter: AppsFilter
  )

  private data class DictMeta(
    val entries: List<TranslationEntry>,
    val query: String,
    val filter: DictionaryFilter
  )

  private data class ToolsMeta(
    val packs: List<OfflineLanguagePack>,
    val downloading: Set<String>,
    val logs: List<HookDiagnosticLog>,
    val sandboxInput: String,
    val sandboxOutcome: TranslationOutcome?
  )
}
