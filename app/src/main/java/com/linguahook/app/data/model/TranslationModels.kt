package com.linguahook.app.data.model

enum class EngineMode(val label: String, val subtitle: String) {
  HYBRID_OFFLINE_FIRST(
    label = "Hybrid (Offline ML Kit First)",
    subtitle = "Uses downloaded ML Kit models locally first, then Google Translate web for uncached or missing packs."
  ),
  HYBRID_WEB_FIRST(
    label = "Hybrid (Google Web First)",
    subtitle = "Prefers Google Translate web endpoint for maximum idiom accuracy, falling back to ML Kit offline."
  ),
  OFFLINE_ONLY(
    label = "ML Kit Offline Only",
    subtitle = "Zero network calls. Translates only languages with downloaded on-device ML Kit models."
  ),
  WEB_ONLY(
    label = "Google Translate Web Only",
    subtitle = "Uses Google Translate web endpoint with persistent Room cache. Requires internet on cache miss."
  );

  companion object {
    fun fromName(name: String?): EngineMode =
      entries.firstOrNull { it.name == name } ?: HYBRID_OFFLINE_FIRST
  }
}

enum class TranslationEngineSource(val badge: String) {
  ML_KIT("ML Kit"),
  GOOGLE_WEB("Google Web"),
  USER_OVERRIDE("Pinned")
}

enum class HookApiType(val label: String) {
  INACTIVE("Inactive"),
  LIBXPOSED_102("Modern libxposed (API 102)"),
  LEGACY_82("Legacy Xposed (API 82)")
}

data class LanguageOption(
  val code: String,
  val displayName: String,
  val nativeName: String
)

object SupportedLanguages {
  val AUTO_DETECT = LanguageOption("auto", "Auto Detect", "Automatic")

  val LANGUAGES: List<LanguageOption> = listOf(
    LanguageOption("en", "English", "English"),
    LanguageOption("zh", "Chinese", "中文"),
    LanguageOption("ja", "Japanese", "日本語"),
    LanguageOption("ko", "Korean", "한국어"),
    LanguageOption("es", "Spanish", "Español"),
    LanguageOption("fr", "French", "Français"),
    LanguageOption("de", "German", "Deutsch"),
    LanguageOption("ru", "Russian", "Русский"),
    LanguageOption("ar", "Arabic", "العربية"),
    LanguageOption("hi", "Hindi", "हिन्दी"),
    LanguageOption("pt", "Portuguese", "Português"),
    LanguageOption("it", "Italian", "Italiano"),
    LanguageOption("tr", "Turkish", "Türkçe"),
    LanguageOption("vi", "Vietnamese", "Tiếng Việt"),
    LanguageOption("th", "Thai", "ไทย"),
    LanguageOption("id", "Indonesian", "Bahasa Indonesia"),
    LanguageOption("uk", "Ukrainian", "Українська"),
    LanguageOption("nl", "Dutch", "Nederlands"),
    LanguageOption("pl", "Polish", "Polski"),
    LanguageOption("fa", "Persian", "فارسی"),
    LanguageOption("bn", "Bengali", "বাংলা")
  )

  val SOURCE_OPTIONS: List<LanguageOption> = listOf(AUTO_DETECT) + LANGUAGES
  val TARGET_OPTIONS: List<LanguageOption> = LANGUAGES

  fun optionFor(code: String): LanguageOption {
    if (code.equals("auto", ignoreCase = true)) return AUTO_DETECT
    val normalized = code.lowercase().substringBefore("-")
    return LANGUAGES.firstOrNull { it.code == normalized }
      ?: LanguageOption(normalized, normalized.uppercase(), normalized.uppercase())
  }

  fun displayNameFor(code: String): String = optionFor(code).displayName
}
