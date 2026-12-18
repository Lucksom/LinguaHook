package com.example.translation

import com.example.data.local.LinguaHookDatabase
import com.example.data.local.TranslationEntry
import com.example.data.model.EngineMode
import com.example.data.model.TranslationEngineSource
import com.example.data.preferences.EnginePreferencesRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class TranslationOutcome(
  val originalText: String,
  val translatedText: String,
  val detectedLang: String,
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
    engineModeOverride: EngineMode? = null
  ): TranslationOutcome = withContext(Dispatchers.IO) {
    val settings = preferences.currentSettings()
    val mode = engineModeOverride ?: settings.engineMode
    val preservePlaceholders = preservePlaceholdersOverride ?: settings.preservePlaceholders

    if (!TextFilterAndPlaceholders.shouldConsiderForTranslation(rawText, settings.minTextLength)) {
      return@withContext TranslationOutcome(
        originalText = rawText,
        translatedText = rawText,
        detectedLang = "skip",
        engineSource = "FILTERED",
        fromCache = false,
        skipped = true
      )
    }

    // Check package-specific cache (including pinned overrides), then global cache
    val pkgKey = TranslationEntry.buildKey(packageName, rawText)
    val pkgHit = translationDao.getByKey(pkgKey)
    if (pkgHit != null) {
      translationDao.incrementHitSync(pkgKey)
      return@withContext TranslationOutcome(
        originalText = rawText,
        translatedText = pkgHit.translatedText,
        detectedLang = pkgHit.sourceLang,
        engineSource = pkgHit.engineSource,
        fromCache = true
      )
    }
    if (packageName != "*") {
      val globalKey = TranslationEntry.buildKey("*", rawText)
      val globalHit = translationDao.getByKey(globalKey)
      if (globalHit != null) {
        translationDao.incrementHitSync(globalKey)
        return@withContext TranslationOutcome(
          originalText = rawText,
          translatedText = globalHit.translatedText,
          detectedLang = globalHit.sourceLang,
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

    val detectedLang = mlKitManager.detectLanguage(masked.masked)
    val hasNonAscii = TextFilterAndPlaceholders.hasNonAsciiLetters(rawText)

    if (settings.skipEnglishText && detectedLang == "en" && !hasNonAscii) {
      return@withContext TranslationOutcome(
        originalText = rawText,
        translatedText = rawText,
        detectedLang = "en",
        engineSource = "SKIPPED_EN",
        fromCache = false,
        skipped = true
      )
    }

    var finalTranslated: String? = null
    var finalLang = detectedLang
    var finalSource: TranslationEngineSource? = null
    var lastError: String? = null

    suspend fun tryMlKit(): Boolean {
      if (detectedLang == "auto") return false
      val res = mlKitManager.translateIfDownloaded(masked.masked, detectedLang)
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
      val res = webClient.translateToEnglish(masked.masked, detectedLang)
      return if (res.isSuccess) {
        val webRes = res.getOrThrow()
        finalTranslated = TextFilterAndPlaceholders.unmaskPlaceholders(webRes.translatedText, masked.tokens)
        finalLang = if (webRes.detectedSourceLang.isNotBlank()) webRes.detectedSourceLang else detectedLang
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
      if (settings.skipEnglishText && finalLang == "en" && translated.equals(rawText, ignoreCase = true)) {
        return@withContext TranslationOutcome(
          originalText = rawText,
          translatedText = rawText,
          detectedLang = "en",
          engineSource = "SKIPPED_EN",
          fromCache = false,
          skipped = true
        )
      }

      val entry = TranslationEntry(
        cacheKey = pkgKey,
        packageName = packageName,
        sourceText = rawText,
        sourceLang = finalLang,
        translatedText = translated,
        engineSource = source.name,
        isPinned = false,
        hitCount = 1,
        updatedAt = System.currentTimeMillis()
      )
      translationDao.upsert(entry)

      return@withContext TranslationOutcome(
        originalText = rawText,
        translatedText = translated,
        detectedLang = finalLang,
        engineSource = source.name,
        fromCache = false
      )
    }

    TranslationOutcome(
      originalText = rawText,
      translatedText = rawText,
      detectedLang = detectedLang,
      engineSource = "FAILED",
      fromCache = false,
      errorMessage = lastError ?: "No translation backend available"
    )
  }
}
