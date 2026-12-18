package com.example.translation

import com.google.android.gms.tasks.Task
import com.google.mlkit.common.model.DownloadConditions
import com.google.mlkit.common.model.RemoteModelManager
import com.google.mlkit.nl.languageid.LanguageIdentification
import com.google.mlkit.nl.languageid.LanguageIdentificationOptions
import com.google.mlkit.nl.translate.TranslateLanguage
import com.google.mlkit.nl.translate.TranslateRemoteModel
import com.google.mlkit.nl.translate.Translation
import com.google.mlkit.nl.translate.TranslatorOptions
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

data class OfflineLanguagePack(
  val code: String,
  val displayName: String,
  val nativeSample: String,
  val isDownloaded: Boolean = false,
  val isDownloading: Boolean = false
)

class MlKitTranslationManager {

  private val modelManager: RemoteModelManager? by lazy {
    runCatching { RemoteModelManager.getInstance() }.getOrNull()
  }

  private val languageIdentifier by lazy {
    runCatching {
      LanguageIdentification.getClient(
        LanguageIdentificationOptions.Builder()
          .setConfidenceThreshold(0.42f)
          .build()
      )
    }.getOrNull()
  }

  val supportedPacks: List<OfflineLanguagePack> = listOf(
    OfflineLanguagePack(TranslateLanguage.CHINESE, "Chinese", "中文"),
    OfflineLanguagePack(TranslateLanguage.JAPANESE, "Japanese", "日本語"),
    OfflineLanguagePack(TranslateLanguage.KOREAN, "Korean", "한국어"),
    OfflineLanguagePack(TranslateLanguage.RUSSIAN, "Russian", "Русский"),
    OfflineLanguagePack(TranslateLanguage.SPANISH, "Spanish", "Español"),
    OfflineLanguagePack(TranslateLanguage.FRENCH, "French", "Français"),
    OfflineLanguagePack(TranslateLanguage.GERMAN, "German", "Deutsch"),
    OfflineLanguagePack(TranslateLanguage.ARABIC, "Arabic", "العربية"),
    OfflineLanguagePack(TranslateLanguage.HINDI, "Hindi", "हिन्दी"),
    OfflineLanguagePack(TranslateLanguage.PORTUGUESE, "Portuguese", "Português"),
    OfflineLanguagePack(TranslateLanguage.ITALIAN, "Italian", "Italiano"),
    OfflineLanguagePack(TranslateLanguage.TURKISH, "Turkish", "Türkçe"),
    OfflineLanguagePack(TranslateLanguage.VIETNAMESE, "Vietnamese", "Tiếng Việt"),
    OfflineLanguagePack(TranslateLanguage.THAI, "Thai", "ไทย"),
    OfflineLanguagePack(TranslateLanguage.INDONESIAN, "Indonesian", "Bahasa"),
    OfflineLanguagePack(TranslateLanguage.UKRAINIAN, "Ukrainian", "Українська")
  )

  suspend fun detectLanguage(text: String): String {
    return runCatching {
      val idClient = languageIdentifier ?: return@runCatching "auto"
      val tag = idClient.identifyLanguage(text).awaitResult()
      if (tag == "und" || tag.isBlank()) "auto" else normalizeLangTag(tag)
    }.getOrDefault("auto")
  }

  suspend fun getDownloadedLanguageCodes(): Set<String> {
    return runCatching {
      val mgr = modelManager ?: return@runCatching emptySet()
      val models = mgr.getDownloadedModels(TranslateRemoteModel::class.java).awaitResult()
      models.map { it.language }.toSet()
    }.getOrDefault(emptySet())
  }

  suspend fun isModelDownloaded(languageCode: String): Boolean {
    val mgr = modelManager ?: return false
    val mlKitLang = TranslateLanguage.fromLanguageTag(normalizeLangTag(languageCode)) ?: return false
    val model = TranslateRemoteModel.Builder(mlKitLang).build()
    return runCatching {
      mgr.isModelDownloaded(model).awaitResult()
    }.getOrDefault(false)
  }

  suspend fun downloadModel(languageCode: String): Result<Unit> {
    return runCatching {
      val mgr = modelManager ?: error("ML Kit RemoteModelManager unavailable")
      val mlKitLang = TranslateLanguage.fromLanguageTag(normalizeLangTag(languageCode))
        ?: error("Unsupported ML Kit language: $languageCode")
      val model = TranslateRemoteModel.Builder(mlKitLang).build()
      val conditions = DownloadConditions.Builder().build()
      mgr.download(model, conditions).awaitResult()
      // Ensure English target model is also ready
      val enModel = TranslateRemoteModel.Builder(TranslateLanguage.ENGLISH).build()
      if (!mgr.isModelDownloaded(enModel).awaitResult()) {
        mgr.download(enModel, conditions).awaitResult()
      }
    }
  }

  suspend fun deleteModel(languageCode: String): Result<Unit> {
    return runCatching {
      val mgr = modelManager ?: error("ML Kit RemoteModelManager unavailable")
      val mlKitLang = TranslateLanguage.fromLanguageTag(normalizeLangTag(languageCode))
        ?: error("Unsupported ML Kit language: $languageCode")
      val model = TranslateRemoteModel.Builder(mlKitLang).build()
      mgr.deleteDownloadedModel(model).awaitResult()
    }
  }

  suspend fun translateIfDownloaded(text: String, sourceLang: String): Result<String> {
    return runCatching {
      val mgr = modelManager ?: error("ML Kit RemoteModelManager unavailable")
      val normalized = normalizeLangTag(sourceLang)
      val mlKitLang = TranslateLanguage.fromLanguageTag(normalized)
        ?: error("No ML Kit mapping for $sourceLang")
      if (mlKitLang == TranslateLanguage.ENGLISH) return@runCatching text

      val sourceModel = TranslateRemoteModel.Builder(mlKitLang).build()
      val downloaded = mgr.isModelDownloaded(sourceModel).awaitResult()
      if (!downloaded) error("ML Kit model for $mlKitLang not downloaded")

      val enModel = TranslateRemoteModel.Builder(TranslateLanguage.ENGLISH).build()
      if (!mgr.isModelDownloaded(enModel).awaitResult()) {
        error("ML Kit English target model not downloaded")
      }

      val options = TranslatorOptions.Builder()
        .setSourceLanguage(mlKitLang)
        .setTargetLanguage(TranslateLanguage.ENGLISH)
        .build()
      val translator = Translation.getClient(options)
      try {
        translator.translate(text).awaitResult()
      } finally {
        translator.close()
      }
    }
  }

  private fun normalizeLangTag(tag: String): String {
    val lower = tag.lowercase()
    return when {
      lower.startsWith("zh") -> TranslateLanguage.CHINESE
      lower.contains("-") -> lower.substringBefore("-")
      else -> lower
    }
  }

  private suspend fun <T> Task<T>.awaitResult(): T = suspendCancellableCoroutine { cont ->
    addOnSuccessListener { result ->
      if (cont.isActive) cont.resume(result)
    }
    addOnFailureListener { e ->
      if (cont.isActive) cont.resumeWithException(e)
    }
  }
}
