package com.example.xposed

import android.util.Log
import com.example.data.model.HookApiType
import io.github.libxposed.api.XposedInterface
import io.github.libxposed.api.XposedModule
import io.github.libxposed.api.XposedModuleInterface.PackageLoadedParam
import io.github.libxposed.api.XposedModuleInterface.PackageReadyParam
import java.lang.reflect.Method

class ModernLibXposedEntry : XposedModule() {

  private val backend = object : HookBackend {
    override val apiMode: HookApiType = HookApiType.LIBXPOSED_102

    override fun hookMethod(method: Method, handler: (HookInvocation) -> Any?) {
      hook(method)
        .setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE)
        .intercept { chain ->
          val invocation = object : HookInvocation {
            override val thisObject: Any?
              get() = chain.thisObject

            override val args: Array<Any?>
              get() = chain.args.toTypedArray()

            override fun proceed(): Any? = chain.proceed()
          }
          val result = handler(invocation)
          result
        }
    }

    override fun logInfo(message: String) {
      log(Log.INFO, "LinguaHook", message)
    }

    override fun logError(message: String, error: Throwable?) {
      if (error != null) {
        log(Log.ERROR, "LinguaHook", message, error)
      } else {
        log(Log.ERROR, "LinguaHook", message)
      }
    }
  }

  override fun onPackageReady(param: PackageReadyParam) {
    super.onPackageReady(param)
    if (HookEngine.shouldSkipPackage(param.packageName)) return
    HookEngine.onTargetPackageReady(
      packageName = param.packageName,
      classLoader = param.classLoader,
      backend = backend
    )
  }
}
