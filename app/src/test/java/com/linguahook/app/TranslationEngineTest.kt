package com.linguahook.app

import com.linguahook.app.data.local.TranslationEntry
import com.linguahook.app.data.model.SupportedLanguages
import com.linguahook.app.translation.TextFilterAndPlaceholders
import com.linguahook.app.xposed.HookEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TranslationEngineTest {

  @Test
  fun `filter rejects numbers urls and technical identifiers`() {
    assertFalse(TextFilterAndPlaceholders.shouldConsiderForTranslation("12345"))
    assertFalse(TextFilterAndPlaceholders.shouldConsiderForTranslation("https://sample.org/api"))
    assertFalse(TextFilterAndPlaceholders.shouldConsiderForTranslation("com.vendor.app.main"))
    assertFalse(TextFilterAndPlaceholders.shouldConsiderForTranslation("ic_launcher_art"))
    assertTrue(TextFilterAndPlaceholders.shouldConsiderForTranslation("设置与隐私"))
    assertTrue(TextFilterAndPlaceholders.shouldConsiderForTranslation("Bonjour tout le monde"))
  }

  @Test
  fun `placeholders survive masking and unmasking`() {
    val source = "已下载 %1\$d 个文件，共 {total} MB (%s)"
    val masked = TextFilterAndPlaceholders.maskPlaceholders(source)
    assertEquals(3, masked.tokens.size)
    assertFalse(masked.masked.contains("%1\$d"))
    assertFalse(masked.masked.contains("{total}"))

    val simulatedTranslation = "Downloaded __LH0__ files, total __LH1__ MB (__LH2__)"
    val restored = TextFilterAndPlaceholders.unmaskPlaceholders(simulatedTranslation, masked.tokens)
    assertEquals("Downloaded %1\$d files, total {total} MB (%s)", restored)
  }

  @Test
  fun `cache keys isolate package scope and target language while keeping default compatibility`() {
    val k1 = TranslationEntry.buildKey("com.app.one", "设置")
    val k2 = TranslationEntry.buildKey("com.app.two", "设置")
    val k1ExplicitEn = TranslationEntry.buildKey("com.app.one", "设置", "en")
    val k1Spanish = TranslationEntry.buildKey("com.app.one", "设置", "es")
    assertEquals(k1, k1ExplicitEn)
    assertNotEquals(k1, k2)
    assertNotEquals(k1, k1Spanish)
    assertEquals(64, k1.length)
  }

  @Test
  fun `language options include auto detect source and english default target`() {
    assertEquals("auto", SupportedLanguages.SOURCE_OPTIONS.first().code)
    assertEquals("Auto Detect", SupportedLanguages.displayNameFor("auto"))
    assertEquals("en", SupportedLanguages.TARGET_OPTIONS.first().code)
    assertEquals("English", SupportedLanguages.displayNameFor("en"))
  }

  @Test
  fun `protected system packages are skipped by hook engine`() {
    assertTrue(HookEngine.shouldSkipPackage("android"))
    assertTrue(HookEngine.shouldSkipPackage("com.android.systemui"))
    assertTrue(HookEngine.shouldSkipPackage("org.lsposed.manager"))
    assertFalse(HookEngine.shouldSkipPackage("com.vendor.targetapp"))
  }
}
