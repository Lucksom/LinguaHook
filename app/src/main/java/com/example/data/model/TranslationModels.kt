package com.example.data.model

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
