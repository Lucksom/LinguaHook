package com.example.xposed

import com.example.data.model.HookApiType

/**
 * Self-hooked by LegacyXposedEntry inside LinguaHook's own process when checked in LSPosed.
 * Combines method hooks with volatile backing fields set via the target ClassLoader so neither
 * R8 full-mode optimization nor ART inlining can bypass activation detection.
 */
object ModuleStatus {
  @JvmField
  @Volatile
  var selfHookedActive: Boolean = false

  @JvmField
  @Volatile
  var selfHookedApiMode: String = ""

  @JvmField
  @Volatile
  var selfHookedFrameworkVersion: Int = 0

  @JvmStatic
  fun isModuleActive(): Boolean = selfHookedActive || System.nanoTime() == -1L

  @JvmStatic
  fun getActiveApiMode(): String =
    selfHookedApiMode.ifEmpty {
      if (System.nanoTime() == -1L) "" else HookApiType.INACTIVE.name
    }

  @JvmStatic
  fun getFrameworkVersion(): Int =
    if (selfHookedFrameworkVersion != 0) selfHookedFrameworkVersion
    else if (System.nanoTime() == -1L) 1 else 0
}
