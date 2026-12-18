package com.linguahook.app.data.local

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import java.security.MessageDigest

@Entity(
  tableName = "translations",
  indices = [
    Index(value = ["packageName", "updatedAt"]),
    Index(value = ["sourceText"]),
    Index(value = ["targetLang"])
  ]
)
data class TranslationEntry(
  @PrimaryKey val cacheKey: String,
  val packageName: String,
  val sourceText: String,
  val sourceLang: String,
  val targetLang: String = "en",
  val translatedText: String,
  val engineSource: String,
  val isPinned: Boolean = false,
  val hitCount: Int = 1,
  val updatedAt: Long = System.currentTimeMillis()
) {
  companion object {
    fun buildKey(
      packageName: String,
      sourceText: String,
      targetLang: String = "en"
    ): String {
      val normalizedTarget = targetLang.lowercase().ifBlank { "en" }
      val payload = if (normalizedTarget == "en") {
        "$packageName\u0000$sourceText"
      } else {
        "$packageName\u0000$normalizedTarget\u0000$sourceText"
      }
      val digest = MessageDigest.getInstance("SHA-256")
      val bytes = digest.digest(payload.toByteArray(Charsets.UTF_8))
      return bytes.joinToString("") { "%02x".format(it) }
    }
  }
}

@Entity(tableName = "app_configs")
data class AppHookConfig(
  @PrimaryKey val packageName: String,
  val appLabel: String,
  val isEnabled: Boolean = false,
  val safeMode: Boolean = false,
  val hookTextViews: Boolean = true,
  val hookMenus: Boolean = true,
  val hookDialogs: Boolean = true,
  val hookResources: Boolean = true,
  val translatedCount: Int = 0,
  val lastHookedAt: Long = 0L
)

@Entity(
  tableName = "hook_logs",
  indices = [Index(value = ["timestamp"])]
)
data class HookDiagnosticLog(
  @PrimaryKey(autoGenerate = true) val id: Long = 0,
  val packageName: String,
  val level: String,
  val apiMode: String,
  val message: String,
  val timestamp: Long = System.currentTimeMillis()
)
