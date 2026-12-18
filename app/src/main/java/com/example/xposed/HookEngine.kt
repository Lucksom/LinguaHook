package com.example.xposed

import android.app.AlertDialog
import android.app.Application
import android.app.Dialog
import android.content.Context
import android.content.res.Resources
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.widget.EditText
import android.widget.TextView
import android.widget.Toolbar
import com.example.BuildConfig
import com.example.data.model.HookApiType
import com.example.ipc.TranslationBridgeProvider
import com.example.translation.TextFilterAndPlaceholders
import java.lang.ref.WeakReference
import java.lang.reflect.Method
import java.util.Collections
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import org.json.JSONArray

interface HookInvocation {
  val thisObject: Any?
  val args: Array<Any?>
  fun proceed(): Any?
}

interface HookBackend {
  val apiMode: HookApiType
  fun hookMethod(method: Method, handler: (HookInvocation) -> Any?)
  fun logInfo(message: String)
  fun logError(message: String, error: Throwable? = null)
}

object HookEngine {

  private val PROTECTED_PACKAGES = setOf(
    "android",
    "com.android.systemui",
    "com.android.phone",
    "com.android.settings",
    "com.android.providers.settings",
    "org.lsposed.manager",
    "io.github.lsposed.manager",
    "com.google.android.gms",
    "com.android.vending"
  )

  private data class TargetRuntimeConfig(
    @Volatile var isEnabled: Boolean = false,
    @Volatile var safeMode: Boolean = false,
    @Volatile var hookTextViews: Boolean = true,
    @Volatile var hookMenus: Boolean = true,
    @Volatile var hookDialogs: Boolean = true,
    @Volatile var hookResources: Boolean = true
  )

  private val l1Cache = ConcurrentHashMap<String, String>()
  private val inFlightTexts: MutableSet<String> = Collections.newSetFromMap(ConcurrentHashMap())
  private val isInsideHook = object : ThreadLocal<Boolean>() {
    override fun initialValue(): Boolean = false
  }
  private val mainHandler by lazy { Handler(Looper.getMainLooper()) }
  private val ipcExecutor = Executors.newFixedThreadPool(2)
  private val initialized = AtomicBoolean(false)
  private val hooksInstalled = AtomicBoolean(false)
  private val runtimeConfig = TargetRuntimeConfig()

  fun shouldSkipPackage(packageName: String): Boolean {
    return PROTECTED_PACKAGES.contains(packageName) ||
      packageName.startsWith("com.android.providers.")
  }

  fun onTargetPackageReady(
    packageName: String,
    classLoader: ClassLoader,
    backend: HookBackend
  ) {
    if (packageName == BuildConfig.APPLICATION_ID) {
      installSelfHooks(classLoader, backend)
      return
    }
    if (shouldSkipPackage(packageName)) return
    if (!initialized.compareAndSet(false, true)) return

    runCatching {
      val onCreateMethod = Application::class.java.getDeclaredMethod("onCreate")
      backend.hookMethod(onCreateMethod) { inv ->
        val result = inv.proceed()
        val app = inv.thisObject as? Application
        if (app != null && hooksInstalled.compareAndSet(false, true)) {
          bootstrapTargetApp(app, packageName, classLoader, backend)
        }
        result
      }
    }.onFailure { err ->
      backend.logError("Failed to hook Application.onCreate for $packageName", err)
    }
  }

  private fun installSelfHooks(classLoader: ClassLoader, backend: HookBackend) {
    runCatching {
      val statusClass = classLoader.loadClass("com.example.xposed.ModuleStatus")
      val activeMethod = statusClass.getDeclaredMethod("isModuleActive")
      backend.hookMethod(activeMethod) { true }

      val modeMethod = statusClass.getDeclaredMethod("getActiveApiMode")
      backend.hookMethod(modeMethod) { backend.apiMode.name }

      val versionMethod = statusClass.getDeclaredMethod("getFrameworkVersion")
      val ver = if (backend.apiMode == HookApiType.LIBXPOSED_102) 102 else 82
      backend.hookMethod(versionMethod) { ver }
      backend.logInfo("Self-hook active (${backend.apiMode.name})")
    }.onFailure { err ->
      backend.logError("Self-hook setup failed", err)
    }
  }

  private fun bootstrapTargetApp(
    appContext: Context,
    packageName: String,
    classLoader: ClassLoader,
    backend: HookBackend
  ) {
    val latch = CountDownLatch(1)
    ipcExecutor.execute {
      runCatching {
        val extras = Bundle().apply {
          putString(TranslationBridgeProvider.KEY_PACKAGE, packageName)
          putString(TranslationBridgeProvider.KEY_API_MODE, backend.apiMode.name)
        }
        val reply = appContext.contentResolver.call(
          TranslationBridgeProvider.CONTENT_URI,
          TranslationBridgeProvider.METHOD_GET_CONFIG,
          packageName,
          extras
        )
        if (reply != null) {
          val globalEnabled = reply.getBoolean(TranslationBridgeProvider.KEY_GLOBAL_ENABLED, false)
          val appEnabled = reply.getBoolean(TranslationBridgeProvider.KEY_APP_ENABLED, false)
          runtimeConfig.isEnabled = globalEnabled && appEnabled
          runtimeConfig.safeMode = reply.getBoolean(TranslationBridgeProvider.KEY_SAFE_MODE, false)
          runtimeConfig.hookTextViews = reply.getBoolean(TranslationBridgeProvider.KEY_HOOK_VIEWS, true)
          runtimeConfig.hookMenus = reply.getBoolean(TranslationBridgeProvider.KEY_HOOK_MENUS, true)
          runtimeConfig.hookDialogs = reply.getBoolean(TranslationBridgeProvider.KEY_HOOK_DIALOGS, true)
          runtimeConfig.hookResources = reply.getBoolean(TranslationBridgeProvider.KEY_HOOK_RESOURCES, true)

          val preloadRaw = reply.getString(TranslationBridgeProvider.KEY_PRELOAD_JSON).orEmpty()
          if (preloadRaw.isNotBlank()) {
            val arr = JSONArray(preloadRaw)
            for (i in 0 until arr.length()) {
              val obj = arr.optJSONObject(i) ?: continue
              val src = obj.optString("s")
              val dst = obj.optString("t")
              if (src.isNotBlank() && dst.isNotBlank()) {
                l1Cache[src] = dst
              }
            }
          }
        }
      }.onFailure { err ->
        backend.logError("IPC config fetch failed for $packageName", err)
      }
      latch.countDown()
    }

    // Wait briefly (<= 60ms) so initial cold-start config is ready without stalling app launch
    runCatching { latch.await(60, TimeUnit.MILLISECONDS) }

    if (!runtimeConfig.isEnabled) return

    installUiHooks(appContext, packageName, classLoader, backend)
    sendRemoteLog(
      appContext = appContext,
      packageName = packageName,
      level = "INFO",
      apiMode = backend.apiMode.name,
      message = "Hooks attached (${if (runtimeConfig.safeMode) "Safe Mode" else "Full Standard"}; ${l1Cache.size} cached strings)"
    )
  }

  private fun installUiHooks(
    appContext: Context,
    packageName: String,
    classLoader: ClassLoader,
    backend: HookBackend
  ) {
    if (runtimeConfig.hookTextViews) {
      hookTextViews(appContext, packageName, backend)
    }
    if (runtimeConfig.hookMenus) {
      hookMenuItems(appContext, packageName, classLoader, backend)
    }
    if (runtimeConfig.hookDialogs && !runtimeConfig.safeMode) {
      hookDialogs(appContext, packageName, classLoader, backend)
    }
    if (runtimeConfig.hookResources && !runtimeConfig.safeMode) {
      hookResources(appContext, packageName, backend)
    }
  }

  private fun hookTextViews(appContext: Context, packageName: String, backend: HookBackend) {
    runCatching {
      val setTextMethod = TextView::class.java.getDeclaredMethod(
        "setText",
        CharSequence::class.java,
        TextView.BufferType::class.java
      )
      backend.hookMethod(setTextMethod) { inv ->
        if (isInsideHook.get() == true) return@hookMethod inv.proceed()
        val view = inv.thisObject as? TextView ?: return@hookMethod inv.proceed()
        if (view is EditText) return@hookMethod inv.proceed()

        val original = inv.args.getOrNull(0)?.toString() ?: return@hookMethod inv.proceed()
        val cached = l1Cache[original]
        if (cached != null) {
          inv.args[0] = cached
          return@hookMethod inv.proceed()
        }

        val res = inv.proceed()
        if (TextFilterAndPlaceholders.shouldConsiderForTranslation(original)) {
          val viewRef = WeakReference(view)
          translateAsync(appContext, packageName, original) { translated ->
            mainHandler.post {
              val tv = viewRef.get() ?: return@post
              if (tv.text?.toString() == original) {
                isInsideHook.set(true)
                try {
                  tv.text = translated
                } finally {
                  isInsideHook.set(false)
                }
              }
            }
          }
        }
        res
      }

      val setHintMethod = TextView::class.java.getDeclaredMethod("setHint", CharSequence::class.java)
      backend.hookMethod(setHintMethod) { inv ->
        if (isInsideHook.get() == true) return@hookMethod inv.proceed()
        val view = inv.thisObject as? TextView ?: return@hookMethod inv.proceed()
        val original = inv.args.getOrNull(0)?.toString() ?: return@hookMethod inv.proceed()
        val cached = l1Cache[original]
        if (cached != null) {
          inv.args[0] = cached
          return@hookMethod inv.proceed()
        }
        val res = inv.proceed()
        if (TextFilterAndPlaceholders.shouldConsiderForTranslation(original)) {
          val viewRef = WeakReference(view)
          translateAsync(appContext, packageName, original) { translated ->
            mainHandler.post {
              val tv = viewRef.get() ?: return@post
              if (tv.hint?.toString() == original) {
                isInsideHook.set(true)
                try {
                  tv.hint = translated
                } finally {
                  isInsideHook.set(false)
                }
              }
            }
          }
        }
        res
      }
    }.onFailure { err ->
      backend.logError("TextView hook error", err)
    }
  }

  private fun hookMenuItems(
    appContext: Context,
    packageName: String,
    classLoader: ClassLoader,
    backend: HookBackend
  ) {
    val menuClasses = listOf(
      "com.android.internal.view.menu.MenuItemImpl",
      "androidx.appcompat.view.menu.MenuItemImpl"
    )
    menuClasses.forEach { className ->
      runCatching {
        val clazz = Class.forName(className, false, classLoader)
        val setTitleMethod = clazz.getDeclaredMethod("setTitle", CharSequence::class.java)
        backend.hookMethod(setTitleMethod) { inv ->
          if (isInsideHook.get() == true) return@hookMethod inv.proceed()
          val original = inv.args.getOrNull(0)?.toString() ?: return@hookMethod inv.proceed()
          val cached = l1Cache[original]
          if (cached != null) {
            inv.args[0] = cached
            return@hookMethod inv.proceed()
          }
          val res = inv.proceed()
          if (TextFilterAndPlaceholders.shouldConsiderForTranslation(original)) {
            val targetRef = WeakReference(inv.thisObject)
            translateAsync(appContext, packageName, original) { translated ->
              mainHandler.post {
                val item = targetRef.get() ?: return@post
                isInsideHook.set(true)
                try {
                  setTitleMethod.invoke(item, translated)
                } catch (_: Throwable) {
                } finally {
                  isInsideHook.set(false)
                }
              }
            }
          }
          res
        }
      }
    }

    runCatching {
      val setToolbarTitle = Toolbar::class.java.getDeclaredMethod("setTitle", CharSequence::class.java)
      backend.hookMethod(setToolbarTitle) { inv ->
        if (isInsideHook.get() == true) return@hookMethod inv.proceed()
        val toolbar = inv.thisObject as? Toolbar ?: return@hookMethod inv.proceed()
        val original = inv.args.getOrNull(0)?.toString() ?: return@hookMethod inv.proceed()
        val cached = l1Cache[original]
        if (cached != null) {
          inv.args[0] = cached
          return@hookMethod inv.proceed()
        }
        val res = inv.proceed()
        if (TextFilterAndPlaceholders.shouldConsiderForTranslation(original)) {
          val ref = WeakReference(toolbar)
          translateAsync(appContext, packageName, original) { translated ->
            mainHandler.post {
              val tb = ref.get() ?: return@post
              if (tb.title?.toString() == original) {
                isInsideHook.set(true)
                try {
                  tb.title = translated
                } finally {
                  isInsideHook.set(false)
                }
              }
            }
          }
        }
        res
      }
    }
  }

  private fun hookDialogs(
    appContext: Context,
    packageName: String,
    classLoader: ClassLoader,
    backend: HookBackend
  ) {
    runCatching {
      val dialogSetTitle = Dialog::class.java.getDeclaredMethod("setTitle", CharSequence::class.java)
      backend.hookMethod(dialogSetTitle) { inv ->
        if (isInsideHook.get() == true) return@hookMethod inv.proceed()
        val dialog = inv.thisObject as? Dialog ?: return@hookMethod inv.proceed()
        val original = inv.args.getOrNull(0)?.toString() ?: return@hookMethod inv.proceed()
        val cached = l1Cache[original]
        if (cached != null) {
          inv.args[0] = cached
          return@hookMethod inv.proceed()
        }
        val res = inv.proceed()
        if (TextFilterAndPlaceholders.shouldConsiderForTranslation(original)) {
          val ref = WeakReference(dialog)
          translateAsync(appContext, packageName, original) { translated ->
            mainHandler.post {
              val d = ref.get() ?: return@post
              isInsideHook.set(true)
              try {
                d.setTitle(translated)
              } catch (_: Throwable) {
              } finally {
                isInsideHook.set(false)
              }
            }
          }
        }
        res
      }

      val alertSetMsg = AlertDialog::class.java.getDeclaredMethod("setMessage", CharSequence::class.java)
      backend.hookMethod(alertSetMsg) { inv ->
        if (isInsideHook.get() == true) return@hookMethod inv.proceed()
        val dialog = inv.thisObject as? AlertDialog ?: return@hookMethod inv.proceed()
        val original = inv.args.getOrNull(0)?.toString() ?: return@hookMethod inv.proceed()
        val cached = l1Cache[original]
        if (cached != null) {
          inv.args[0] = cached
          return@hookMethod inv.proceed()
        }
        val res = inv.proceed()
        if (TextFilterAndPlaceholders.shouldConsiderForTranslation(original)) {
          val ref = WeakReference(dialog)
          translateAsync(appContext, packageName, original) { translated ->
            mainHandler.post {
              val d = ref.get() ?: return@post
              isInsideHook.set(true)
              try {
                d.setMessage(translated)
              } catch (_: Throwable) {
              } finally {
                isInsideHook.set(false)
              }
            }
          }
        }
        res
      }
    }

    runCatching {
      val appCompatDialog = Class.forName("androidx.appcompat.app.AlertDialog", false, classLoader)
      val setMsg = appCompatDialog.getDeclaredMethod("setMessage", CharSequence::class.java)
      backend.hookMethod(setMsg) { inv ->
        if (isInsideHook.get() == true) return@hookMethod inv.proceed()
        val original = inv.args.getOrNull(0)?.toString() ?: return@hookMethod inv.proceed()
        val cached = l1Cache[original]
        if (cached != null) {
          inv.args[0] = cached
        }
        inv.proceed()
      }
    }
  }

  private fun hookResources(appContext: Context, packageName: String, backend: HookBackend) {
    runCatching {
      val getTextMethod = Resources::class.java.getDeclaredMethod("getText", Int::class.javaPrimitiveType)
      backend.hookMethod(getTextMethod) { inv ->
        val res = inv.proceed() ?: return@hookMethod null
        val original = res.toString()
        val cached = l1Cache[original]
        if (cached != null) return@hookMethod cached
        if (TextFilterAndPlaceholders.shouldConsiderForTranslation(original)) {
          translateAsync(appContext, packageName, original) { /* warmed into L1 cache */ }
        }
        res
      }

      val getStringMethod = Resources::class.java.getDeclaredMethod("getString", Int::class.javaPrimitiveType)
      backend.hookMethod(getStringMethod) { inv ->
        val res = inv.proceed() as? String ?: return@hookMethod null
        val cached = l1Cache[res]
        if (cached != null) return@hookMethod cached
        if (TextFilterAndPlaceholders.shouldConsiderForTranslation(res)) {
          translateAsync(appContext, packageName, res) { /* warmed into L1 cache */ }
        }
        res
      }
    }.onFailure { err ->
      backend.logError("Resources hook error", err)
    }
  }

  private fun translateAsync(
    appContext: Context,
    packageName: String,
    sourceText: String,
    onTranslated: (String) -> Unit
  ) {
    if (!inFlightTexts.add(sourceText)) return
    ipcExecutor.execute {
      try {
        val extras = Bundle().apply {
          putString(TranslationBridgeProvider.KEY_PACKAGE, packageName)
          putString(TranslationBridgeProvider.KEY_TEXT, sourceText)
        }
        val reply = appContext.contentResolver.call(
          TranslationBridgeProvider.CONTENT_URI,
          TranslationBridgeProvider.METHOD_TRANSLATE,
          packageName,
          extras
        )
        val translated = reply?.getString(TranslationBridgeProvider.KEY_TRANSLATED)
        val skipped = reply?.getBoolean(TranslationBridgeProvider.KEY_SKIPPED, false) ?: false
        if (!translated.isNullOrBlank() && !skipped && translated != sourceText) {
          l1Cache[sourceText] = translated
          onTranslated(translated)
        }
      } catch (_: Throwable) {
      } finally {
        inFlightTexts.remove(sourceText)
      }
    }
  }

  private fun sendRemoteLog(
    appContext: Context,
    packageName: String,
    level: String,
    apiMode: String,
    message: String
  ) {
    ipcExecutor.execute {
      runCatching {
        val extras = Bundle().apply {
          putString(TranslationBridgeProvider.KEY_PACKAGE, packageName)
          putString(TranslationBridgeProvider.KEY_LOG_LEVEL, level)
          putString(TranslationBridgeProvider.KEY_LOG_API_MODE, apiMode)
          putString(TranslationBridgeProvider.KEY_LOG_MESSAGE, message)
        }
        appContext.contentResolver.call(
          TranslationBridgeProvider.CONTENT_URI,
          TranslationBridgeProvider.METHOD_LOG_EVENT,
          packageName,
          extras
        )
      }
    }
  }
}
