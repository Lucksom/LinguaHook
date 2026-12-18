package com.linguahook.app.translation

import java.net.URLEncoder
import java.util.concurrent.TimeUnit
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray

data class WebTranslationResult(
  val translatedText: String,
  val detectedSourceLang: String
)

class GoogleWebTranslateClient {

  private val client: OkHttpClient = OkHttpClient.Builder()
    .connectTimeout(6, TimeUnit.SECONDS)
    .readTimeout(6, TimeUnit.SECONDS)
    .writeTimeout(6, TimeUnit.SECONDS)
    .build()

  fun translate(
    text: String,
    sourceLang: String = "auto",
    targetLang: String = "en"
  ): Result<WebTranslationResult> {
    return runCatching {
      val encoded = URLEncoder.encode(text, "UTF-8")
      val sl = sourceLang.ifBlank { "auto" }
      val tl = targetLang.ifBlank { "en" }
      val url = "https://translate.googleapis.com/translate_a/single?client=gtx&sl=$sl&tl=$tl&dt=t&q=$encoded"
      val request = Request.Builder()
        .url(url)
        .header("User-Agent", "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36")
        .get()
        .build()

      client.newCall(request).execute().use { response ->
        if (!response.isSuccessful) {
          error("Google Translate HTTP ${response.code}")
        }
        val body = response.body?.string() ?: error("Empty Google Translate response")
        val root = JSONArray(body)
        val segments = root.optJSONArray(0) ?: error("Invalid translation payload")
        val sb = StringBuilder()
        for (i in 0 until segments.length()) {
          val part = segments.optJSONArray(i) ?: continue
          val translatedSegment = part.optString(0, "")
          sb.append(translatedSegment)
        }
        val detected = root.optString(2, sl).ifBlank { sl }
        val translated = sb.toString().trim()
        if (translated.isEmpty()) error("Blank translation returned")
        WebTranslationResult(translatedText = translated, detectedSourceLang = detected)
      }
    }
  }
}
