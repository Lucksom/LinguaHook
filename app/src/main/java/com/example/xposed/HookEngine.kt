package com.example.xposed

import android.app.AlertDialog
import android.app.AndroidAppHelper
import android.app.Dialog
import android.content.Context
import android.content.SharedPreferences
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
import java.io.BufferedReader
import java.io.InputStreamReader
import java.lang.ref.WeakReference
import java.lang.reflect.Method
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.Collections
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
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
    @Volatile var isEnabled: Boolean = true,
    @Volatile var safeMode: Boolean = false,
    @Volatile var hookTextViews: Boolean = true,
    @Volatile var hookMenus: Boolean = true,
    @Volatile var hookDialogs: Boolean = true,
    @Volatile var hookResources: Boolean = true
  )

  private const val PREFS_NAME = "linguahook_l1_cache"

  private val l1Cache = ConcurrentHashMap<String, String>()
  private val inFlightTexts: MutableSet<String> = Collections.newSetFromMap(ConcurrentHashMap())
  private val isInsideHook = object : ThreadLocal<Boolean>() {
    override fun initialValue(): Boolean = false
  }
  private val mainHandler by lazy { Handler(Looper.getMainLooper()) }
  private val executor = Executors.newFixedThreadPool(3)
  private val initialized = AtomicBoolean(false)
  private val configSyncStarted = AtomicBoolean(false)
  private val localPrefsLoaded = AtomicBoolean(false)
  private val runtimeConfig = TargetRuntimeConfig()

  @Volatile
  private var localPrefs: SharedPreferences? = null

  @Volatile
  private var cachedAppContext: Context? = null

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

    backend.logInfo("Attaching translation hooks to $packageName (${backend.apiMode.label})")
    installUiHooks(packageName, classLoader, backend)
  }

  private fun installSelfHooks(classLoader: ClassLoader, backend: HookBackend) {
    runCatching {
      val statusClass = classLoader.loadClass("com.example.xposed.ModuleStatus")
      runCatching {
        statusClass.getDeclaredField("selfHookedActive").apply { isAccessible = true }.setBoolean(null, true)
        statusClass.getDeclaredField("selfHookedApiMode").apply { isAccessible = true }.set(null, backend.apiMode.name)
        statusClass.getDeclaredField("selfHookedFrameworkVersion").apply { isAccessible = true }.setInt(null, 82)
      }

      val activeMethod = statusClass.getDeclaredMethod("isModuleActive")
      backend.hookMethod(activeMethod) { true }

      val modeMethod = statusClass.getDeclaredMethod("getActiveApiMode")
      backend.hookMethod(modeMethod) { backend.apiMode.name }

      val versionMethod = statusClass.getDeclaredMethod("getFrameworkVersion")
      backend.hookMethod(versionMethod) { 82 }
      backend.logInfo("Self-hook active for ${BuildConfig.APPLICATION_ID}")
    }.onFailure { err ->
      backend.logError("Self-hook setup failed", err)
    }
  }

  private fun ensureConfigAndCacheLoaded(contextHint: Context?, packageName: String) {
    val appCtx = cachedAppContext
      ?: contextHint?.applicationContext
      ?: runCatching { AndroidAppHelper.currentApplication() }.getOrNull()
      ?: return
    cachedAppContext = appCtx

    if (localPrefsLoaded.compareAndSet(false, true)) {
      executor.execute {
        runCatching {
          val prefs = appCtx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
          localPrefs = prefs
          prefs.all.forEach { (k, v) ->
            if (v is String && k.isNotBlank() && v.isNotBlank()) {
              l1Cache.putIfAbsent(k, v)
            }
          }
        }
      }
    }

    if (configSyncStarted.compareAndSet(false, true)) {
      executor.execute {
        runCatching {
          val extras = Bundle().apply {
            putString(TranslationBridgeProvider.KEY_PACKAGE, packageName)
            putString(TranslationBridgeProvider.KEY_API_MODE, HookApiType.LEGACY_82.name)
          }
          val reply = appCtx.contentResolver.call(
            TranslationBridgeProvider.CONTENT_URI,
            TranslationBridgeProvider.METHOD_GET_CONFIG,
            packageName,
            extras
          )
          if (reply != null) {
            val globalEnabled = reply.getBoolean(TranslationBridgeProvider.KEY_GLOBAL_ENABLED, true)
            val appEnabled = reply.getBoolean(TranslationBridgeProvider.KEY_APP_ENABLED, true)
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
        }
        // If ContentProvider is blocked by Android 11+ AppsFilter, runtimeConfig.isEnabled stays true
        // and translations automatically use local SharedPreferences + Google Translate HTTPS fallback.
      }
    }
  }

  private fun installUiHooks(
    packageName: String,
    classLoader: ClassLoader,
    backend: HookBackend
  ) {
    hookTextViews(packageName, backend)
    hookMenuItems(packageName, classLoader, backend)
    hookDialogs(packageName, classLoader, backend)
    hookResources(packageName, backend)
  }

  private fun hookTextViews(packageName: String, backend: HookBackend) {
    runCatching {
      val setTextMethod = TextView::class.java.getDeclaredMethod(
        "setText",
        CharSequence::class.java,
        TextView.BufferType::class.java
      )
      backend.hookMethod(setTextMethod) { inv ->
        if (isInsideHook.get() == true) return@hookMethod inv.proceed()
        val view = inv.thisObject as? TextView ?: return@hookMethod inv.proceed()
        ensureConfigAndCacheLoaded(view.context, packageName)
        if (!runtimeConfig.isEnabled || !runtimeConfig.hookTextViews) return@hookMethod inv.proceed()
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
          translateAsync(view.context, packageName, original) { translated ->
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
        ensureConfigAndCacheLoaded(view.context, packageName)
        if (!runtimeConfig.isEnabled || !runtimeConfig.hookTextViews) return@hookMethod inv.proceed()

        val original = inv.args.getOrNull(0)?.toString() ?: return@hookMethod inv.proceed()
        val cached = l1Cache[original]
        if (cached != null) {
          inv.args[0] = cached
          return@hookMethod inv.proceed()
        }
        val res = inv.proceed()
        if (TextFilterAndPlaceholders.shouldConsiderForTranslation(original)) {
          val viewRef = WeakReference(view)
          translateAsync(view.context, packageName, original) { translated ->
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
          ensureConfigAndCacheLoaded(null, packageName)
          if (!runtimeConfig.isEnabled || !runtimeConfig.hookMenus) return@hookMethod inv.proceed()

          val original = inv.args.getOrNull(0)?.toString() ?: return@hookMethod inv.proceed()
          val cached = l1Cache[original]
          if (cached != null) {
            inv.args[0] = cached
            return@hookMethod inv.proceed()
          }
          val res = inv.proceed()
          if (TextFilterAndPlaceholders.shouldConsiderForTranslation(original)) {
            val targetRef = WeakReference(inv.thisObject)
            translateAsync(null, packageName, original) { translated ->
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
        ensureConfigAndCacheLoaded(toolbar.context, packageName)
        if (!runtimeConfig.isEnabled || !runtimeConfig.hookMenus) return@hookMethod inv.proceed()

        val original = inv.args.getOrNull(0)?.toString() ?: return@hookMethod inv.proceed()
        val cached = l1Cache[original]
        if (cached != null) {
          inv.args[0] = cached
          return@hookMethod inv.proceed()
        }
        val res = inv.proceed()
        if (TextFilterAndPlaceholders.shouldConsiderForTranslation(original)) {
          val ref = WeakReference(toolbar)
          translateAsync(toolbar.context, packageName, original) { translated ->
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
    packageName: String,
    classLoader: ClassLoader,
    backend: HookBackend
  ) {
    runCatching {
      val dialogSetTitle = Dialog::class.java.getDeclaredMethod("setTitle", CharSequence::class.java)
      backend.hookMethod(dialogSetTitle) { inv ->
        if (isInsideHook.get() == true) return@hookMethod inv.proceed()
        val dialog = inv.thisObject as? Dialog ?: return@hookMethod inv.proceed()
        ensureConfigAndCacheLoaded(dialog.context, packageName)
        if (!runtimeConfig.isEnabled || runtimeConfig.safeMode || !runtimeConfig.hookDialogs) {
          return@hookMethod inv.proceed()
        }

        val original = inv.args.getOrNull(0)?.toString() ?: return@hookMethod inv.proceed()
        val cached = l1Cache[original]
        if (cached != null) {
          inv.args[0] = cached
          return@hookMethod inv.proceed()
        }
        val res = inv.proceed()
        if (TextFilterAndPlaceholders.shouldConsiderForTranslation(original)) {
          val ref = WeakReference(dialog)
          translateAsync(dialog.context, packageName, original) { translated ->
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
        ensureConfigAndCacheLoaded(dialog.context, packageName)
        if (!runtimeConfig.isEnabled || runtimeConfig.safeMode || !runtimeConfig.hookDialogs) {
          return@hookMethod inv.proceed()
        }

        val original = inv.args.getOrNull(0)?.toString() ?: return@hookMethod inv.proceed()
        val cached = l1Cache[original]
        if (cached != null) {
          inv.args[0] = cached
          return@hookMethod inv.proceed()
        }
        val res = inv.proceed()
        if (TextFilterAndPlaceholders.shouldConsiderForTranslation(original)) {
          val ref = WeakReference(dialog)
          translateAsync(dialog.context, packageName, original) { translated ->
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
        if (!runtimeConfig.isEnabled || runtimeConfig.safeMode || !runtimeConfig.hookDialogs) {
          return@hookMethod inv.proceed()
        }
        val original = inv.args.getOrNull(0)?.toString() ?: return@hookMethod inv.proceed()
        val cached = l1Cache[original]
        if (cached != null) {
          inv.args[0] = cached
        }
        inv.proceed()
      }
    }
  }

  private fun hookResources(packageName: String, backend: HookBackend) {
    runCatching {
      val getTextMethod = Resources::class.java.getDeclaredMethod("getText", Int::class.javaPrimitiveType)
      backend.hookMethod(getTextMethod) { inv ->
        val res = inv.proceed() ?: return@hookMethod null
        if (!runtimeConfig.isEnabled || runtimeConfig.safeMode || !runtimeConfig.hookResources) {
          return@hookMethod res
        }
        val original = res.toString()
        val cached = l1Cache[original]
        if (cached != null) return@hookMethod cached
        if (TextFilterAndPlaceholders.shouldConsiderForTranslation(original)) {
          translateAsync(null, packageName, original) { /* warmed into L1 cache */ }
        }
        res
      }

      val getStringMethod = Resources::class.java.getDeclaredMethod("getString", Int::class.javaPrimitiveType)
      backend.hookMethod(getStringMethod) { inv ->
        val res = inv.proceed() as? String ?: return@hookMethod null
        if (!runtimeConfig.isEnabled || runtimeConfig.safeMode || !runtimeConfig.hookResources) {
          return@hookMethod res
        }
        val cached = l1Cache[res]
        if (cached != null) return@hookMethod cached
        if (TextFilterAndPlaceholders.shouldConsiderForTranslation(res)) {
          translateAsync(null, packageName, res) { /* warmed into L1 cache */ }
        }
        res
      }
    }.onFailure { err ->
      backend.logError("Resources hook error", err)
    }
  }

  private fun translateAsync(
    contextHint: Context?,
    packageName: String,
    sourceText: String,
    onTranslated: (String) -> Unit
  ) {
    if (!inFlightTexts.add(sourceText)) return
    executor.execute {
      try {
        val appCtx = cachedAppContext
          ?: contextHint?.applicationContext
          ?: runCatching { AndroidAppHelper.currentApplication() }.getOrNull()

        var translated: String? = null
        var skipped = false

        // 1. Try LinguaHook ContentProvider IPC (Hybrid ML Kit + centralized Room DB)
        if (appCtx != null) {
          runCatching {
            val extras = Bundle().apply {
              putString(TranslationBridgeProvider.KEY_PACKAGE, packageName)
              putString(TranslationBridgeProvider.KEY_TEXT, sourceText)
            }
            val reply = appCtx.contentResolver.call(
              TranslationBridgeProvider.CONTENT_URI,
              TranslationBridgeProvider.METHOD_TRANSLATE,
              packageName,
              extras
            )
            if (reply != null) {
              translated = reply.getString(TranslationBridgeProvider.KEY_TRANSLATED)
              skipped = reply.getBoolean(TranslationBridgeProvider.KEY_SKIPPED, false)
            }
          }
        }

        // 2. Fallback to in-process Google Translate HTTPS if Android 11+ AppsFilter blocked IPC
        if (translated == null && !skipped) {
          val webResult = translateDirectViaGoogleWeb(sourceText)
          if (webResult != null) {
            translated = webResult
          }
        }

        val finalStr = translated
        if (!finalStr.isNullOrBlank() && !skipped && finalStr != sourceText) {
          l1Cache[sourceText] = finalStr
          localPrefs?.edit()?.putString(sourceText, finalStr)?.apply()
          onTranslated(finalStr)
        }
      } catch (_: Throwable) {
      } finally {
        inFlightTexts.remove(sourceText)
      }
    }
  }

  private fun translateDirectViaGoogleWeb(text: String): String? {
    val hasNonAscii = TextFilterAndPlaceholders.hasNonAsciiLetters(text)
    if (!hasNonAscii) return null

    val masked = TextFilterAndPlaceholders.maskPlaceholders(text)
    return runCatching {
      val encoded = URLEncoder.encode(masked.masked, "UTF-8")
      val url = URL("https://translate.googleapis.com/translate_a/single?client=gtx&sl=auto&tl=en&dt=t&q=$encoded")
      val conn = (url.openConnection() as HttpURLConnection).apply {
        requestMethod = "GET"
        connectTimeout = 5000
        readTimeout = 5000
        setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36")
      }
      try {
        if (conn.responseCode !in 200..299) return@runCatching null
        val body = BufferedReader(InputStreamReader(conn.inputStream, Charsets.UTF_8)).use { it.readText() }
        val root = JSONArray(body)
        val detected = root.optString(2, "auto")
        if (detected == "en") return@runCatching null
        val segments = root.optJSONArray(0) ?: return@runCatching null
        val sb = StringBuilder()
        for (i in 0 until segments.length()) {
          val part = segments.optJSONArray(i) ?: continue
          sb.append(part.optString(0, ""))
        }
        val out = sb.toString().trim()
        if (out.isEmpty()) null else TextFilterAndPlaceholders.unmaskPlaceholders(out, masked.tokens)
      } finally {
        conn.disconnect()
      }
    }.getOrNull()
  }
}
