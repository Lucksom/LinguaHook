package com.linguahook.app.translation

object TextFilterAndPlaceholders {

  private val URL_OR_EMAIL_REGEX = Regex(
    """^(https?://|ftp://|www\.|mailto:|content://|file://).*|^[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\.[A-Za-z]{2,}$""",
    RegexOption.IGNORE_CASE
  )
  private val PACKAGE_OR_PATH_REGEX = Regex("""^(/[A-Za-z0-9_.\-/]+|[a-z][a-z0-9_]*(\.[a-z0-9_]+){2,})$""")
  private val SNAKE_OR_CODE_REGEX = Regex("""^[A-Za-z0-9_]+_[A-Za-z0-9_]+$""")
  private val PLACEHOLDER_REGEX = Regex("""%(\d+\$)?[-#+ 0,(]*\d*(\.\d+)?[bBhHsScCdoxXeEfgGaAtT%]|\{\d+\}|\{\w+\}""")

  data class MaskedText(
    val masked: String,
    val tokens: List<String>
  )

  fun shouldConsiderForTranslation(text: String, minLength: Int = 2): Boolean {
    val trimmed = text.trim()
    if (trimmed.length < minLength || trimmed.length > 1500) return false
    if (URL_OR_EMAIL_REGEX.matches(trimmed)) return false
    if (PACKAGE_OR_PATH_REGEX.matches(trimmed)) return false
    if (SNAKE_OR_CODE_REGEX.matches(trimmed)) return false

    var hasLetter = false
    for (ch in trimmed) {
      if (Character.isLetter(ch)) {
        hasLetter = true
        break
      }
    }
    return hasLetter
  }

  fun hasNonAsciiLetters(text: String): Boolean {
    for (ch in text) {
      if (ch.code > 127 && Character.isLetter(ch)) {
        return true
      }
    }
    return false
  }

  fun maskPlaceholders(text: String): MaskedText {
    val tokens = mutableListOf<String>()
    val masked = PLACEHOLDER_REGEX.replace(text) { match ->
      val idx = tokens.size
      tokens.add(match.value)
      "__LH${idx}__"
    }
    return MaskedText(masked = masked, tokens = tokens)
  }

  fun unmaskPlaceholders(translated: String, tokens: List<String>): String {
    if (tokens.isEmpty()) return translated
    var result = translated
    tokens.forEachIndexed { idx, originalToken ->
      val relaxedRegex = Regex("""__\s*LH\s*$idx\s*__""", RegexOption.IGNORE_CASE)
      result = relaxedRegex.replace(result, Regex.escapeReplacement(originalToken))
    }
    return result
  }
}
