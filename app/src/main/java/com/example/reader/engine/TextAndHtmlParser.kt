package com.example.reader.engine

import com.example.model.BookFormat
import com.example.model.ReaderUnit
import com.example.model.StyledParagraph
import java.io.File

object TextAndHtmlParser {
  private val chapterHeadingRegex =
    Regex(
      """^(chương|hồi|quyển|phần|tiết|chapter|part|book|epilogue|prologue)\s+([0-9ivxlcdm]+|một|hai|ba|bốn|năm|sáu|bảy|tám|chín|mười)\b.*$""",
      RegexOption.IGNORE_CASE,
    )

  fun parse(file: File, format: BookFormat, fallbackTitle: String): List<ReaderUnit.TextChapter> =
    parseBytes(file.readBytes(), format, fallbackTitle)

  fun parseBytes(
    bytes: ByteArray,
    format: BookFormat,
    fallbackTitle: String,
  ): List<ReaderUnit.TextChapter> {
    val raw = TextEncodingDetector.decodeBytes(bytes)
    val lines =
      when (format) {
        BookFormat.HTML -> extractHtmlLines(raw)
        else -> raw.replace("\r\n", "\n").replace("\r", "\n").lines()
      }

    val cleaned =
      lines
        .map { it.trimEnd() }
        .fold(mutableListOf<String>()) { acc, line ->
          val trimmed = line.trim()
          if (trimmed.isNotEmpty()) {
            acc.add(trimmed)
          }
          acc
        }

    if (cleaned.isEmpty()) {
      return listOf(
        ReaderUnit.TextChapter(
          index = 0,
          title = fallbackTitle,
          paragraphs = listOf(StyledParagraph("(Tệp không có nội dung văn bản hiển thị)")),
        )
      )
    }

    val detectedChapters = splitByHeadings(cleaned, fallbackTitle)
    if (detectedChapters.size > 1) return detectedChapters

    return chunkParagraphs(cleaned, fallbackTitle)
  }

  private fun extractHtmlLines(rawHtml: String): List<String> {
    val normalized =
      rawHtml
        .replace(Regex("(?is)<(script|style)[^>]*>.*?</\\1>"), " ")
        .replace(Regex("(?i)<h([1-3])[^>]*>(.*?)</h\\1>")) { match ->
          "\n##HEADING##${TextEncodingDetector.decodeHtmlEntities(match.groupValues[2].replace(Regex("<[^>]+>"), " ").trim())}\n"
        }
    return TextEncodingDetector.stripHtmlToParagraphs(normalized)
  }

  private fun splitByHeadings(lines: List<String>, fallbackTitle: String): List<ReaderUnit.TextChapter> {
    val chapters = mutableListOf<ReaderUnit.TextChapter>()
    var currentTitle = fallbackTitle
    var currentParas = mutableListOf<StyledParagraph>()

    fun flushChapter() {
      if (currentParas.isNotEmpty() || chapters.isEmpty()) {
        chapters.add(
          ReaderUnit.TextChapter(
            index = chapters.size,
            title = currentTitle.take(180).ifBlank { "Phần ${chapters.size + 1}" },
            paragraphs = currentParas.toList(),
          )
        )
        currentParas = mutableListOf()
      }
    }

    for (line in lines) {
      val explicitHtmlHeading = line.startsWith("##HEADING##")
      val cleanLine = if (explicitHtmlHeading) line.removePrefix("##HEADING##").trim() else line
      val isMarkdownHeading = cleanLine.startsWith("# ") || cleanLine.startsWith("## ")
      val plainHeadingText = cleanLine.trimStart('#', ' ').trim()
      val isChapterHeading =
        explicitHtmlHeading ||
          isMarkdownHeading ||
          (plainHeadingText.length <= 120 && chapterHeadingRegex.matches(plainHeadingText))

      if (isChapterHeading && (currentParas.isNotEmpty() || chapters.isNotEmpty())) {
        flushChapter()
        currentTitle = plainHeadingText
        currentParas.add(StyledParagraph(plainHeadingText, isHeading = true, headingLevel = 1, isBold = true))
      } else if (isChapterHeading && chapters.isEmpty() && currentParas.isEmpty()) {
        currentTitle = plainHeadingText
        currentParas.add(StyledParagraph(plainHeadingText, isHeading = true, headingLevel = 1, isBold = true))
      } else {
        currentParas.add(StyledParagraph(cleanLine))
      }
    }
    flushChapter()
    return chapters
  }

  private fun chunkParagraphs(lines: List<String>, fallbackTitle: String): List<ReaderUnit.TextChapter> {
    val chunkSize = 40
    if (lines.size <= chunkSize) {
      return listOf(
        ReaderUnit.TextChapter(
          index = 0,
          title = fallbackTitle,
          paragraphs = lines.map { StyledParagraph(it) },
        )
      )
    }
    return lines.chunked(chunkSize).mapIndexed { index, group ->
      ReaderUnit.TextChapter(
        index = index,
        title = if (index == 0) fallbackTitle else "Phần ${index + 1}",
        paragraphs = group.map { StyledParagraph(it) },
      )
    }
  }
}
