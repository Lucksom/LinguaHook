package com.linguahook.app.translation

import com.linguahook.app.data.local.LinguaHookDatabase
import com.linguahook.app.data.local.TranslationEntry
import com.linguahook.app.data.model.EngineMode
import com.linguahook.app.data.model.TranslationEngineSource
import com.linguahook.app.data.preferences.EnginePreferencesRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class TranslationOutcome(
  val originalText: String,
  val translatedText: String,
  val detectedLang: String,
  val targetLang: String = "en",
  val engineSource: String,
  val fromCache: Boolean,
  val skipped: Boolean = false,
  val errorMessage: String? = null
)

class HybridTranslationCoordinator(
  private val database: LinguaHookDatabase,
  private val preferences: EnginePreferencesRepository,
  val mlKitManager: MlKitTranslationManager = MlKitTranslationManager(),
  private val webClient: GoogleWebTranslateClient = GoogleWebTranslateClient()
) {

  private val translationDao = database.translationDao()

  suspend fun translate(
    rawText: String,
    packageName: String = "*",
    preservePlaceholdersOverride: Boolean? = null,
    engineModeOverride: EngineMode? = null,
    sourceLangOverride: String? = null,
    targetLangOverride: String? = null
  ): TranslationOutcome = withContext(Dispatchers.IO) {
    val settings = preferences.currentSettings()
    val mode = engineModeOverride ?: settings.engineMode
    val preservePlaceholders = preservePlaceholdersOverride ?: settings.preservePlaceholders
    val configuredSource = (sourceLangOverride ?: settings.sourceLanguageCode).ifBlank { "auto" }
    val targetLang = (targetLangOverride ?: settings.targetLanguageCode).ifBlank { "en" }

    if (!TextFilterAndPlaceholders.shouldConsiderForTranslation(rawText, settings.minTextLength)) {
      return@withContext TranslationOutcome(
        originalText = rawText,
        translatedText = rawText,
        detectedLang = "skip",
        targetLang = targetLang,
        engineSource = "FILTERED",
        fromCache = false,
        skipped = true
      )
    }

    val pkgKey = TranslationEntry.buildKey(packageName, rawText, targetLang)
    val pkgHit = translationDao.getByKey(pkgKey)
    if (pkgHit != null && pkgHit.targetLang.equals(targetLang, ignoreCase = true)) {
      translationDao.incrementHitSync(pkgKey)
      return@withContext TranslationOutcome(
        originalText = rawText,
        translatedText = pkgHit.translatedText,
        detectedLang = pkgHit.sourceLang,
        targetLang = targetLang,
        engineSource = pkgHit.engineSource,
        fromCache = true
      )
    }
    if (packageName != "*") {
      val globalKey = TranslationEntry.buildKey("*", rawText, targetLang)
      val globalHit = translationDao.getByKey(globalKey)
      if (globalHit != null && globalHit.targetLang.equals(targetLang, ignoreCase = true)) {
        translationDao.incrementHitSync(globalKey)
        return@withContext TranslationOutcome(
          originalText = rawText,
          translatedText = globalHit.translatedText,
          detectedLang = globalHit.sourceLang,
          targetLang = targetLang,
          engineSource = globalHit.engineSource,
          fromCache = true
        )
      }
    }

    val masked = if (preservePlaceholders) {
      TextFilterAndPlaceholders.maskPlaceholders(rawText)
    } else {
      TextFilterAndPlaceholders.MaskedText(rawText, emptyList())
    }

    val resolvedSourceLang = if (configuredSource == "auto") {
      mlKitManager.detectLanguage(masked.masked)
    } else {
      configuredSource
    }
    val hasNonAscii = TextFilterAndPlaceholders.hasNonAsciiLetters(rawText)

    val shouldSkipSameLanguage = settings.skipEnglishText &&
      configuredSource == "auto" &&
      resolvedSourceLang.equals(targetLang, ignoreCase = true) &&
      (targetLang != "en" || !hasNonAscii)

    if (shouldSkipSameLanguage || resolvedSourceLang.equals(targetLang, ignoreCase = true)) {
      return@withContext TranslationOutcome(
        originalText = rawText,
        translatedText = rawText,
        detectedLang = resolvedSourceLang,
        targetLang = targetLang,
        engineSource = "SKIPPED_${targetLang.uppercase()}",
        fromCache = false,
        skipped = true
      )
    }

    var finalTranslated: String? = null
    var finalLang = resolvedSourceLang
    var finalSource: TranslationEngineSource? = null
    var lastError: String? = null

    suspend fun tryMlKit(): Boolean {
      if (resolvedSourceLang == "auto") return false
      val res = mlKitManager.translateIfDownloaded(masked.masked, resolvedSourceLang, targetLang)
      return if (res.isSuccess) {
        finalTranslated = TextFilterAndPlaceholders.unmaskPlaceholders(res.getOrThrow(), masked.tokens)
        finalSource = TranslationEngineSource.ML_KIT
        true
      } else {
        lastError = res.exceptionOrNull()?.message
        false
      }
    }

    fun tryWeb(): Boolean {
      val res = webClient.translate(masked.masked, resolvedSourceLang, targetLang)
      return if (res.isSuccess) {
        val webRes = res.getOrThrow()
        finalTranslated = TextFilterAndPlaceholders.unmaskPlaceholders(webRes.translatedText, masked.tokens)
        finalLang = if (configuredSource != "auto") {
          configuredSource
        } else if (webRes.detectedSourceLang.isNotBlank()) {
          webRes.detectedSourceLang
        } else {
          resolvedSourceLang
        }
        finalSource = TranslationEngineSource.GOOGLE_WEB
        true
      } else {
        lastError = res.exceptionOrNull()?.message
        false
      }
    }

    when (mode) {
      EngineMode.HYBRID_OFFLINE_FIRST -> {
        if (!tryMlKit()) tryWeb()
      }
      EngineMode.HYBRID_WEB_FIRST -> {
        if (!tryWeb()) tryMlKit()
      }
      EngineMode.OFFLINE_ONLY -> {
        tryMlKit()
      }
      EngineMode.WEB_ONLY -> {
        tryWeb()
      }
    }

    val translated = finalTranslated
    val source = finalSource
    if (translated != null && source != null) {
      if (settings.skipEnglishText &&
        finalLang.equals(targetLang, ignoreCase = true) &&
        translated.equals(rawText, ignoreCase = true)
      ) {
        return@withContext TranslationOutcome(
          originalText = rawText,
          translatedText = rawText,
          detectedLang = finalLang,
          targetLang = targetLang,
          engineSource = "SKIPPED_${targetLang.uppercase()}",
          fromCache = false,
          skipped = true
        )
      }

      val entry = TranslationEntry(
        cacheKey = pkgKey,
        packageName = packageName,
        sourceText = rawText,
        sourceLang = finalLang,
        targetLang = targetLang,
        translatedText = translated,
        engineSource = source.name,
        isPinned = false,
        hitCount = 1,
        updatedAt = System.currentTimeMillis()
      )
      translationDao.insertIfNotExists(entry)

      return@withContext TranslationOutcome(
        originalText = rawText,
        translatedText = translated,
        detectedLang = finalLang,
        targetLang = targetLang,
        engineSource = source.name,
        fromCache = false
      )
    }

    TranslationOutcome(
      originalText = rawText,
      translatedText = rawText,
      detectedLang = resolvedSourceLang,
      targetLang = targetLang,
      engineSource = "FAILED",
      fromCache = false,
      errorMessage = lastError ?: "No translation backend available"
    )
  }
}
