package com.example.reader.engine

import java.nio.ByteBuffer
import java.nio.charset.CharacterCodingException
import java.nio.charset.Charset
import java.nio.charset.CodingErrorAction

object TextEncodingDetector {
  fun decodeBytes(bytes: ByteArray): String {
    if (bytes.isEmpty()) return ""

    // Check BOM headers first
    if (bytes.size >= 3 &&
      bytes[0] == 0xEF.toByte() &&
      bytes[1] == 0xBB.toByte() &&
      bytes[2] == 0xBF.toByte()
    ) {
      return String(bytes, 3, bytes.size - 3, Charsets.UTF_8)
    }
    if (bytes.size >= 2 && bytes[0] == 0xFF.toByte() && bytes[1] == 0xFE.toByte()) {
      return String(bytes, 2, bytes.size - 2, Charsets.UTF_16LE)
    }
    if (bytes.size >= 2 && bytes[0] == 0xFE.toByte() && bytes[1] == 0xFF.toByte()) {
      return String(bytes, 2, bytes.size - 2, Charsets.UTF_16BE)
    }

    // Strict UTF-8 check
    val utf8Decoder =
      Charsets.UTF_8.newDecoder()
        .onMalformedInput(CodingErrorAction.REPORT)
        .onUnmappableCharacter(CodingErrorAction.REPORT)
    try {
      return utf8Decoder.decode(ByteBuffer.wrap(bytes)).toString()
    } catch (_: CharacterCodingException) {
      // Fall back to Windows-1258 (common for legacy Vietnamese txt files) or ISO-8859-1
    }

    val fallbackCharset =
      runCatching { Charset.forName("windows-1258") }.getOrElse { Charsets.ISO_8859_1 }
    return String(bytes, fallbackCharset)
  }

  fun stripHtmlToParagraphs(html: String): List<String> {
    if (html.isBlank()) return emptyList()
    val withoutScripts =
      html
        .replace(Regex("(?is)<(script|style|head)[^>]*>.*?</\\1>"), " ")
        .replace(Regex("(?i)<br\\s*/?>"), "\n")
        .replace(Regex("(?i)</(p|div|h[1-6]|li|tr|blockquote|section|article)>"), "\n")
        .replace(Regex("(?i)<li[^>]*>"), "• ")
        .replace(Regex("<[^>]+>"), " ")

    val decoded = decodeHtmlEntities(withoutScripts)
    return decoded
      .lines()
      .map { it.replace(Regex("[ \\t\\u00A0]+"), " ").trim() }
      .filter { it.isNotBlank() }
  }

  fun decodeHtmlEntities(input: String): String {
    var result =
      input
        .replace("&nbsp;", " ")
        .replace("&amp;", "&")
        .replace("&lt;", "<")
        .replace("&gt;", ">")
        .replace("&quot;", "\"")
        .replace("&apos;", "'")
        .replace("&#39;", "'")
        .replace("&ndash;", "–")
        .replace("&mdash;", "—")
        .replace("&hellip;", "…")
        .replace("&ldquo;", "“")
        .replace("&rdquo;", "”")
        .replace("&lsquo;", "‘")
        .replace("&rsquo;", "’")

    result =
      Regex("&#(\\d+);").replace(result) { match ->
        val code = match.groupValues[1].toIntOrNull() ?: return@replace match.value
        if (code in 1..0x10FFFF) String(Character.toChars(code)) else match.value
      }
    result =
      Regex("&#x([0-9a-fA-F]+);").replace(result) { match ->
        val code = match.groupValues[1].toIntOrNull(16) ?: return@replace match.value
        if (code in 1..0x10FFFF) String(Character.toChars(code)) else match.value
      }
    return result
  }
}
