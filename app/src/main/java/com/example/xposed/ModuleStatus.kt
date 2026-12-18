package com.example.xposed

import com.example.data.model.HookApiType

/**
 * Self-hooked by ModernLibXposedEntry or LegacyXposedEntry inside LinguaHook's own process
 * so the dashboard accurately reflects whether LSPosed is active and which API mode is running.
 */
object ModuleStatus {
  @JvmStatic
  fun isModuleActive(): Boolean = false

  @JvmStatic
  fun getActiveApiMode(): String = HookApiType.INACTIVE.name

  @JvmStatic
  fun getFrameworkVersion(): Int = 0
}
