package com.example.reader.engine

import android.util.Xml
import com.example.model.ReaderUnit
import com.example.model.StyledParagraph
import org.xmlpull.v1.XmlPullParser
import java.io.ByteArrayInputStream
import java.io.File
import java.io.InputStream
import java.util.zip.ZipFile
import java.util.zip.ZipInputStream

object DocxParser {
  fun parseDocx(file: File, fallbackTitle: String): List<ReaderUnit.TextChapter> {
    ZipFile(file).use { zip ->
      val docEntry =
        zip.getEntry("word/document.xml")
          ?: return emptyDocxFallback(fallbackTitle)
      zip.getInputStream(docEntry).use { input ->
        return parseDocumentXmlStream(input, fallbackTitle)
      }
    }
  }

  fun parseDocxBytes(bytes: ByteArray, fallbackTitle: String): List<ReaderUnit.TextChapter> {
    ZipInputStream(ByteArrayInputStream(bytes)).use { zis ->
      var entry = zis.nextEntry
      while (entry != null) {
        if (!entry.isDirectory && entry.name.equals("word/document.xml", ignoreCase = true)) {
          return parseDocumentXmlStream(zis, fallbackTitle)
        }
        entry = zis.nextEntry
      }
    }
    return emptyDocxFallback(fallbackTitle)
  }

  private fun emptyDocxFallback(fallbackTitle: String): List<ReaderUnit.TextChapter> =
    listOf(
      ReaderUnit.TextChapter(
        index = 0,
        title = fallbackTitle,
        paragraphs = listOf(StyledParagraph("(Không tìm thấy word/document.xml trong tệp DOCX)")),
      )
    )

  private fun parseDocumentXmlStream(
    input: InputStream,
    fallbackTitle: String,
  ): List<ReaderUnit.TextChapter> {
    val rawParagraphs = mutableListOf<StyledParagraph>()
    val parser = Xml.newPullParser()
    parser.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false)
    parser.setInput(input, "UTF-8")

    var inParagraph = false
    var inParagraphProps = false
    var inRunProps = false
    var inText = false
    var isHeading = false
    var headingLevel = 0
    var isBold = false
    var isItalic = false
    var isBullet = false
    val currentParaText = StringBuilder()

    var eventType = parser.eventType
    while (eventType != XmlPullParser.END_DOCUMENT) {
      val tagName = parser.name?.substringAfter(':') ?: ""
      when (eventType) {
        XmlPullParser.START_TAG -> {
          when (tagName) {
            "p" -> {
              inParagraph = true
              isHeading = false
              headingLevel = 0
              isBold = false
              isItalic = false
              isBullet = false
              currentParaText.clear()
            }
            "pPr" -> if (inParagraph) inParagraphProps = true
            "numPr" -> if (inParagraphProps) isBullet = true
            "pStyle" -> {
              if (inParagraphProps) {
                val styleVal =
                  parser.getAttributeValue(null, "w:val")
                    ?: parser.getAttributeValue(null, "val")
                    ?: ""
                if (styleVal.startsWith("Heading", ignoreCase = true) ||
                  styleVal.startsWith("Title", ignoreCase = true) ||
                  styleVal.matches(Regex("^H[1-6]$", RegexOption.IGNORE_CASE))
                ) {
                  isHeading = true
                  headingLevel = styleVal.filter { it.isDigit() }.toIntOrNull() ?: 1
                }
              }
            }
            "rPr" -> if (inParagraph && !inParagraphProps) inRunProps = true
            "b" -> if (inRunProps) isBold = true
            "i" -> if (inRunProps) isItalic = true
            "t" -> if (inParagraph) inText = true
            "br", "cr" -> if (inParagraph) currentParaText.append('\n')
            "tab" -> if (inParagraph) currentParaText.append("    ")
          }
        }
        XmlPullParser.TEXT -> {
          if (inText && inParagraph) {
            currentParaText.append(parser.text)
          }
        }
        XmlPullParser.END_TAG -> {
          when (tagName) {
            "t" -> inText = false
            "rPr" -> inRunProps = false
            "pPr" -> inParagraphProps = false
            "p" -> {
              val text = currentParaText.toString().trim()
              if (text.isNotEmpty()) {
                val finalText = if (isBullet && !isHeading) "• $text" else text
                rawParagraphs.add(
                  StyledParagraph(
                    text = finalText,
                    isHeading = isHeading,
                    headingLevel = headingLevel,
                    isBold = isBold || isHeading,
                    isItalic = isItalic,
                  )
                )
              }
              inParagraph = false
            }
          }
        }
      }
      eventType = parser.next()
    }

    if (rawParagraphs.isEmpty()) {
      return listOf(
        ReaderUnit.TextChapter(
          index = 0,
          title = fallbackTitle,
          paragraphs = listOf(StyledParagraph("(Tài liệu Word không có văn bản hiển thị)")),
        )
      )
    }

    return groupDocxIntoChapters(rawParagraphs, fallbackTitle)
  }

  fun parseLegacyDocFallback(file: File, fallbackTitle: String): List<ReaderUnit.TextChapter> =
    parseLegacyDocBytes(file.readBytes(), fallbackTitle)

  fun parseLegacyDocBytes(bytes: ByteArray, fallbackTitle: String): List<ReaderUnit.TextChapter> {
    val candidateSb = StringBuilder()
    var i = 0
    while (i + 1 < bytes.size) {
      val low = bytes[i].toInt() and 0xFF
      val high = bytes[i + 1].toInt() and 0xFF
      val ch = ((high shl 8) or low).toChar()
      if (ch == '\r' || ch == '\n' || ch == '\t' || (ch.code >= 0x20 && !Character.isISOControl(ch) && ch.code < 0xFFF0)) {
        candidateSb.append(if (ch == '\r') '\n' else ch)
        i += 2
      } else {
        if (candidateSb.isNotEmpty() && candidateSb.last() != '\n') {
          candidateSb.append('\n')
        }
        i += 2
      }
    }
    val paragraphs =
      candidateSb
        .toString()
        .lines()
        .map { it.trim() }
        .filter { line ->
          line.length >= 6 &&
            line.count { it.isLetterOrDigit() || it == ' ' } >= (line.length * 0.65)
        }
        .distinct()
        .map { StyledParagraph(it) }

    val safeParagraphs =
      if (paragraphs.isNotEmpty()) {
        paragraphs
      } else {
        listOf(
          StyledParagraph(
            "Tệp .doc định dạng nhị phân cũ không trích xuất được văn bản đầy đủ. Vui lòng chuyển sang .docx hoặc .pdf để giữ nguyên bố cục."
          )
        )
      }

    return safeParagraphs.chunked(40).mapIndexed { index, group ->
      ReaderUnit.TextChapter(
        index = index,
        title = if (index == 0) fallbackTitle else "Phần ${index + 1}",
        paragraphs = group,
      )
    }
  }

  private fun groupDocxIntoChapters(
    paragraphs: List<StyledParagraph>,
    fallbackTitle: String,
  ): List<ReaderUnit.TextChapter> {
    val hasHeadings = paragraphs.any { it.isHeading }
    if (!hasHeadings) {
      return paragraphs.chunked(40).mapIndexed { index, group ->
        ReaderUnit.TextChapter(
          index = index,
          title = if (index == 0) fallbackTitle else "Phần ${index + 1}",
          paragraphs = group,
        )
      }
    }

    val chapters = mutableListOf<ReaderUnit.TextChapter>()
    var currentTitle = fallbackTitle
    var currentList = mutableListOf<StyledParagraph>()

    for (para in paragraphs) {
      if (para.isHeading && para.headingLevel <= 2 && currentList.isNotEmpty()) {
        chapters.add(
          ReaderUnit.TextChapter(
            index = chapters.size,
            title = currentTitle.take(180),
            paragraphs = currentList.toList(),
          )
        )
        currentList = mutableListOf()
        currentTitle = para.text
      } else if (para.isHeading && chapters.isEmpty() && currentList.isEmpty()) {
        currentTitle = para.text
      }
      currentList.add(para)
    }
    if (currentList.isNotEmpty()) {
      chapters.add(
        ReaderUnit.TextChapter(
          index = chapters.size,
          title = currentTitle.take(180).ifBlank { "Phần ${chapters.size + 1}" },
          paragraphs = currentList,
        )
      )
    }
    return chapters
  }
}
