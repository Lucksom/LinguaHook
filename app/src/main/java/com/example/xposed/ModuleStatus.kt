package com.example.xposed

import com.example.data.model.HookApiType

/**
 * Self-hooked by ModernLibXposedEntry or LegacyXposedEntry when LinguaHook itself is in scope.
 * Uses volatile backing fields so R8/ART never constant-folds the default return values.
 */
object ModuleStatus {
  @Volatile
  private var defaultActive = false

  @Volatile
  private var defaultMode = HookApiType.INACTIVE.name

  @Volatile
  private var defaultVersion = 0

  @JvmStatic
  fun isModuleActive(): Boolean = defaultActive

  @JvmStatic
  fun getActiveApiMode(): String = defaultMode

  @JvmStatic
  fun getFrameworkVersion(): Int = defaultVersion
}
