package com.linguahook.app.xposed

import com.linguahook.app.data.model.HookApiType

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
