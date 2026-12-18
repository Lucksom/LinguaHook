package com.example

import com.example.data.local.TranslationEntry
import com.example.translation.TextFilterAndPlaceholders
import com.example.xposed.HookEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TranslationEngineTest {

  @Test
  fun `filter rejects numbers urls and technical identifiers`() {
    assertFalse(TextFilterAndPlaceholders.shouldConsiderForTranslation("12345"))
    assertFalse(TextFilterAndPlaceholders.shouldConsiderForTranslation("https://example.com/api"))
    assertFalse(TextFilterAndPlaceholders.shouldConsiderForTranslation("com.example.app.main"))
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
  fun `cache keys isolate package scope`() {
    val k1 = TranslationEntry.buildKey("com.app.one", "设置")
    val k2 = TranslationEntry.buildKey("com.app.two", "设置")
    assertTrue(k1 != k2)
    assertEquals(64, k1.length)
  }

  @Test
  fun `protected system packages are skipped by hook engine`() {
    assertTrue(HookEngine.shouldSkipPackage("android"))
    assertTrue(HookEngine.shouldSkipPackage("com.android.systemui"))
    assertTrue(HookEngine.shouldSkipPackage("org.lsposed.manager"))
    assertFalse(HookEngine.shouldSkipPackage("com.example.targetapp"))
  }
}
