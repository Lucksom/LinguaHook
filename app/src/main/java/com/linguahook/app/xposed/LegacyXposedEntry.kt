package com.linguahook.app.xposed

import com.linguahook.app.data.model.HookApiType
import de.robv.android.xposed.IXposedHookLoadPackage
import de.robv.android.xposed.XC_MethodHook
import de.robv.android.xposed.XposedBridge
import de.robv.android.xposed.callbacks.XC_LoadPackage
import java.lang.reflect.InvocationTargetException
import java.lang.reflect.Method

class LegacyXposedEntry : IXposedHookLoadPackage {

  private val backend = object : HookBackend {
    override val apiMode: HookApiType = HookApiType.LEGACY_82

    override fun hookMethod(method: Method, handler: (HookInvocation) -> Any?) {
      XposedBridge.hookMethod(
        method,
        object : XC_MethodHook() {
          override fun beforeHookedMethod(param: MethodHookParam) {
            var proceeded = false
            val invocation = object : HookInvocation {
              override val thisObject: Any?
                get() = param.thisObject

              override val args: Array<Any?>
                get() = param.args

              override fun proceed(): Any? {
                proceeded = true
                return try {
                  XposedBridge.invokeOriginalMethod(method, param.thisObject, param.args)
                } catch (ite: InvocationTargetException) {
                  throw (ite.targetException ?: ite)
                }
              }
            }
            try {
              val result = handler(invocation)
              if (proceeded || result != null || method.returnType == Void.TYPE) {
                param.result = result
              }
            } catch (t: Throwable) {
              if (proceeded) {
                param.throwable = t
              } else {
                XposedBridge.log("LinguaHook hook error in ${method.name}: ${t.message}")
              }
            }
          }
        }
      )
    }

    override fun logInfo(message: String) {
      XposedBridge.log("LinguaHook [INFO]: $message")
    }

    override fun logError(message: String, error: Throwable?) {
      XposedBridge.log("LinguaHook [ERROR]: $message")
      if (error != null) XposedBridge.log(error)
    }
  }

  override fun handleLoadPackage(lpparam: XC_LoadPackage.LoadPackageParam) {
    if (HookEngine.shouldSkipPackage(lpparam.packageName)) return
    HookEngine.onTargetPackageReady(
      packageName = lpparam.packageName,
      classLoader = lpparam.classLoader,
      backend = backend
    )
  }
}
