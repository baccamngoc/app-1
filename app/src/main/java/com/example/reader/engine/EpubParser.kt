package com.example.reader.engine

import android.util.Xml
import com.example.model.BookFormat
import com.example.model.ReaderUnit
import com.example.model.StyledParagraph
import org.xmlpull.v1.XmlPullParser
import java.io.ByteArrayInputStream
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.net.URLDecoder
import java.util.zip.ZipFile
import java.util.zip.ZipInputStream

data class EpubMetadataResult(
  val title: String,
  val author: String,
  val chapters: List<ReaderUnit.TextChapter>,
  val coverImageBytes: ByteArray?,
)

object EpubParser {
  fun parse(file: File, fallbackTitle: String, coverOutputFile: File? = null): EpubMetadataResult {
    return try {
      ZipFile(file).use { zip ->
        val entries = zip.entries().asSequence().filter { !it.isDirectory }.map { it.name }.toList()
        parseFromSource(
          entryNames = entries,
          openEntry = { name ->
            resolveZipEntryName(entries, name)?.let { matched ->
              zip.getEntry(matched)?.let { zip.getInputStream(it) }
            }
          },
          fallbackTitle = fallbackTitle,
          coverOutputFile = coverOutputFile,
        )
      }
    } catch (e: Exception) {
      // Handle renamed ZIP/RAR/7Z/MOBI or fallback stream parsing
      parseBytes(file.readBytes(), fallbackTitle, coverOutputFile)
    }
  }

  fun parseBytes(
    bytes: ByteArray,
    fallbackTitle: String,
    coverOutputFile: File? = null,
  ): EpubMetadataResult {
    val entries = linkedMapOf<String, ByteArray>()
    runCatching {
      ZipInputStream(ByteArrayInputStream(bytes)).use { zis ->
        var entry = zis.nextEntry
        while (entry != null) {
          if (!entry.isDirectory) {
            entries[entry.name] = zis.readBytes()
          }
          entry = zis.nextEntry
        }
      }
    }
    if (entries.isEmpty()) {
      // Fallback: check if bytes are actually plain/HTML text
      val decoded = TextEncodingDetector.decodeBytes(bytes)
      if (decoded.isNotBlank()) {
        val chapters = TextAndHtmlParser.parseBytes(bytes, BookFormat.HTML, fallbackTitle)
        return EpubMetadataResult(fallbackTitle, "Không rõ tác giả", chapters, null)
      }
    }
    val keys = entries.keys.toList()
    return parseFromSource(
      entryNames = keys,
      openEntry = { name ->
        resolveZipEntryName(keys, name)?.let { matched ->
          entries[matched]?.let { ByteArrayInputStream(it) }
        }
      },
      fallbackTitle = fallbackTitle,
      coverOutputFile = coverOutputFile,
    )
  }

  private fun resolveZipEntryName(entryNames: List<String>, target: String): String? {
    if (target.isBlank()) return null
    val normalizedTarget = target.replace('\\', '/').trimStart('/')
    val decodedTarget = runCatching { URLDecoder.decode(normalizedTarget, "UTF-8") }.getOrDefault(normalizedTarget)

    // 1. Exact match
    if (normalizedTarget in entryNames) return normalizedTarget
    if (decodedTarget in entryNames) return decodedTarget

    // 2. Normalized & case-insensitive match
    for (entry in entryNames) {
      val normEntry = entry.replace('\\', '/').trimStart('/')
      if (normEntry.equals(normalizedTarget, ignoreCase = true) ||
        normEntry.equals(decodedTarget, ignoreCase = true)
      ) {
        return entry
      }
      val decEntry = runCatching { URLDecoder.decode(normEntry, "UTF-8") }.getOrDefault(normEntry)
      if (decEntry.equals(decodedTarget, ignoreCase = true)) {
        return entry
      }
    }

    // 3. Suffix match by filename when OPF base dir differs
    val suffix = "/${decodedTarget.substringAfterLast('/')}"
    return entryNames.firstOrNull {
      val norm = it.replace('\\', '/')
      norm.endsWith(suffix, ignoreCase = true) || norm.equals(decodedTarget.substringAfterLast('/'), ignoreCase = true)
    }
  }

  private fun parseFromSource(
    entryNames: List<String>,
    openEntry: (String) -> InputStream?,
    fallbackTitle: String,
    coverOutputFile: File?,
  ): EpubMetadataResult {
    val opfPath = findOpfPath(entryNames, openEntry)
    val opfDir = opfPath.substringBeforeLast('/', "")
    val opfData = parseOpf(openEntry, opfPath)
    val tocTitles = parseNcxOrNavTitles(openEntry, opfDir, opfData)
    val chapters = mutableListOf<ReaderUnit.TextChapter>()

    opfData.spineIds.forEach { idRef ->
      val href = opfData.manifest[idRef] ?: return@forEach
      val cleanHref = href.substringBefore('#')
      val entryPath = resolveRelativePath(opfDir, cleanHref)
      val stream = openEntry(entryPath) ?: openEntry(cleanHref) ?: return@forEach
      val rawHtml = stream.use { TextEncodingDetector.decodeBytes(it.readBytes()) }
      val paragraphs = extractXhtmlParagraphs(rawHtml)
      if (paragraphs.isNotEmpty()) {
        val tocTitle =
          tocTitles[entryPath]
            ?: tocTitles[cleanHref]
            ?: extractTitleFromHtml(rawHtml)
            ?: "Chương ${chapters.size + 1}"
        chapters.add(
          ReaderUnit.TextChapter(
            index = chapters.size,
            title = tocTitle.take(180),
            paragraphs = paragraphs,
          )
        )
      }
    }

    // Fallback when OPF spine is broken/missing or hrefs don't match ZIP entries:
    // scan all XHTML/HTML/TXT files inside the EPUB in natural order
    if (chapters.isEmpty()) {
      val htmlCandidates =
        entryNames
          .filter { name ->
            val lower = name.lowercase()
            val fileName = lower.substringAfterLast('/')
            !lower.startsWith("meta-inf/") &&
              !lower.startsWith("__macosx/") &&
              fileName != "nav.xhtml" &&
              fileName != "toc.xhtml" &&
              (lower.endsWith(".xhtml") || lower.endsWith(".html") || lower.endsWith(".htm"))
          }
          .sortedWith { a, b -> UnifiedArchiveSource.naturalCompare(a, b) }

      htmlCandidates.forEach { entryName ->
        val stream = openEntry(entryName) ?: return@forEach
        val rawHtml = stream.use { TextEncodingDetector.decodeBytes(it.readBytes()) }
        val paragraphs = extractXhtmlParagraphs(rawHtml)
        if (paragraphs.isNotEmpty()) {
          val title =
            tocTitles[entryName]
              ?: extractTitleFromHtml(rawHtml)
              ?: entryName.substringAfterLast('/').substringBeforeLast('.')
          chapters.add(
            ReaderUnit.TextChapter(
              index = chapters.size,
              title = title.take(180).ifBlank { "Chương ${chapters.size + 1}" },
              paragraphs = paragraphs,
            )
          )
        }
      }
    }

    if (chapters.isEmpty()) {
      val txtCandidates =
        entryNames
          .filter { it.endsWith(".txt", ignoreCase = true) && !it.startsWith("__MACOSX/") }
          .sortedWith { a, b -> UnifiedArchiveSource.naturalCompare(a, b) }
      txtCandidates.forEach { entryName ->
        val rawBytes = openEntry(entryName)?.use { it.readBytes() } ?: return@forEach
        val entryTitle = entryName.substringAfterLast('/').substringBeforeLast('.')
        TextAndHtmlParser.parseBytes(rawBytes, BookFormat.TXT, entryTitle).forEach { ch ->
          chapters.add(ch.copy(index = chapters.size))
        }
      }
    }

    var coverBytes: ByteArray? = null
    val coverHref = opfData.coverHref
    if (!coverHref.isNullOrBlank()) {
      val coverPath = resolveRelativePath(opfDir, coverHref)
      (openEntry(coverPath) ?: openEntry(coverHref))?.use { stream ->
        coverBytes = stream.readBytes()
        if (coverOutputFile != null && coverBytes!!.isNotEmpty()) {
          coverOutputFile.parentFile?.mkdirs()
          FileOutputStream(coverOutputFile).use { it.write(coverBytes) }
        }
      }
    }

    val finalChapters =
      if (chapters.isNotEmpty()) {
        chapters
      } else {
        listOf(
          ReaderUnit.TextChapter(
            index = 0,
            title = opfData.title.ifBlank { fallbackTitle },
            paragraphs = listOf(StyledParagraph("(Không thể đọc nội dung chương trong tệp EPUB này)")),
          )
        )
      }

    return EpubMetadataResult(
      title = opfData.title.ifBlank { fallbackTitle },
      author = opfData.author.ifBlank { "Không rõ tác giả" },
      chapters = finalChapters,
      coverImageBytes = coverBytes,
    )
  }

  private fun findOpfPath(
    entryNames: List<String>,
    openEntry: (String) -> InputStream?,
  ): String {
    openEntry("META-INF/container.xml")?.use { input ->
      runCatching {
        val parser = Xml.newPullParser()
        parser.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false)
        parser.setInput(input, "UTF-8")
        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
          if (event == XmlPullParser.START_TAG && parser.name?.substringAfter(':') == "rootfile") {
            val fullPath = parser.getAttributeValue(null, "full-path")
            if (!fullPath.isNullOrBlank()) return fullPath
          }
          event = parser.next()
        }
      }
    }
    return entryNames.firstOrNull { it.endsWith(".opf", ignoreCase = true) } ?: "content.opf"
  }

  private data class OpfData(
    val title: String,
    val author: String,
    val manifest: Map<String, String>,
    val spineIds: List<String>,
    val ncxHref: String?,
    val navHref: String?,
    val coverHref: String?,
  )

  private fun parseOpf(openEntry: (String) -> InputStream?, opfPath: String): OpfData {
    val stream = openEntry(opfPath)
      ?: return OpfData("", "", emptyMap(), emptyList(), null, null, null)

    var title = ""
    var author = ""
    val manifest = mutableMapOf<String, String>()
    val spineIds = mutableListOf<String>()
    var ncxId: String? = null
    var ncxHref: String? = null
    var navHref: String? = null
    var coverMetaId: String? = null
    var coverHref: String? = null

    runCatching {
      stream.use { input ->
        val parser = Xml.newPullParser()
        parser.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false)
        parser.setInput(input, "UTF-8")

        var currentTag = ""
        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
          val name = parser.name?.substringAfter(':') ?: ""
          when (event) {
            XmlPullParser.START_TAG -> {
              currentTag = name
              when (name) {
                "meta" -> {
                  val metaName = parser.getAttributeValue(null, "name")
                  if (metaName == "cover") {
                    coverMetaId = parser.getAttributeValue(null, "content")
                  }
                }
                "item" -> {
                  val id = parser.getAttributeValue(null, "id").orEmpty()
                  val href = parser.getAttributeValue(null, "href").orEmpty()
                  val mediaType = parser.getAttributeValue(null, "media-type").orEmpty()
                  val props = parser.getAttributeValue(null, "properties").orEmpty()
                  if (id.isNotBlank() && href.isNotBlank()) {
                    manifest[id] = href
                    if (mediaType == "application/x-dtbncx+xml") ncxHref = href
                    if (props.contains("nav")) navHref = href
                    if (props.contains("cover-image") || id == coverMetaId) coverHref = href
                  }
                }
                "spine" -> ncxId = parser.getAttributeValue(null, "toc")
                "itemref" -> {
                  val idref = parser.getAttributeValue(null, "idref")
                  val linear = parser.getAttributeValue(null, "linear")
                  if (!idref.isNullOrBlank() && linear != "no") {
                    spineIds.add(idref)
                  }
                }
              }
            }
            XmlPullParser.TEXT -> {
              val txt = parser.text?.trim().orEmpty()
              if (txt.isNotEmpty()) {
                if (currentTag == "title" && title.isEmpty()) title = txt
                if (currentTag == "creator" && author.isEmpty()) author = txt
              }
            }
            XmlPullParser.END_TAG -> currentTag = ""
          }
          event = parser.next()
        }
      }
    }

    if (ncxHref == null && ncxId != null) ncxHref = manifest[ncxId]
    if (coverHref == null && coverMetaId != null) coverHref = manifest[coverMetaId]

    return OpfData(title, author, manifest, spineIds, ncxHref, navHref, coverHref)
  }

  private fun parseNcxOrNavTitles(
    openEntry: (String) -> InputStream?,
    opfDir: String,
    opf: OpfData,
  ): Map<String, String> {
    val map = mutableMapOf<String, String>()
    val ncxHref = opf.ncxHref ?: return map
    val ncxPath = resolveRelativePath(opfDir, ncxHref)
    val ncxDir = ncxPath.substringBeforeLast('/', "")
    openEntry(ncxPath)?.use { input ->
      runCatching {
        val parser = Xml.newPullParser()
        parser.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false)
        parser.setInput(input, "UTF-8")
        var inLabel = false
        var inText = false
        var currentLabel = ""
        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
          val tag = parser.name?.substringAfter(':') ?: ""
          when (event) {
            XmlPullParser.START_TAG -> {
              if (tag == "navLabel") inLabel = true
              if (tag == "text" && inLabel) inText = true
              if (tag == "content") {
                val src = parser.getAttributeValue(null, "src")?.substringBefore('#')
                if (!src.isNullOrBlank() && currentLabel.isNotBlank()) {
                  val resolved = resolveRelativePath(ncxDir, src)
                  map.putIfAbsent(resolved, currentLabel)
                  map.putIfAbsent(src, currentLabel)
                }
              }
            }
            XmlPullParser.TEXT -> if (inText) currentLabel = parser.text?.trim().orEmpty()
            XmlPullParser.END_TAG -> {
              if (tag == "text") inText = false
              if (tag == "navLabel") inLabel = false
              if (tag == "navPoint") currentLabel = ""
            }
          }
          event = parser.next()
        }
      }
    }
    return map
  }

  private fun extractTitleFromHtml(rawHtml: String): String? {
    val headingMatch = Regex("(?is)<h[1-3][^>]*>(.*?)</h[1-3]>").find(rawHtml)
    val headingText =
      headingMatch?.groupValues?.getOrNull(1)
        ?.let { TextEncodingDetector.decodeHtmlEntities(it.replace(Regex("<[^>]+>"), " ")) }
        ?.replace(Regex("\\s+"), " ")
        ?.trim()
    if (!headingText.isNullOrBlank()) return headingText

    val titleMatch = Regex("(?is)<title[^>]*>(.*?)</title>").find(rawHtml)
    return titleMatch?.groupValues?.getOrNull(1)
      ?.let { TextEncodingDetector.decodeHtmlEntities(it.replace(Regex("<[^>]+>"), " ")) }
      ?.replace(Regex("\\s+"), " ")
      ?.trim()
      ?.takeIf { it.isNotBlank() && !it.equals("unknown", ignoreCase = true) }
  }

  private fun extractXhtmlParagraphs(rawHtml: String): List<StyledParagraph> {
    val marked =
      rawHtml
        .replace(Regex("(?is)<(script|style|head)[^>]*>.*?</\\1>"), " ")
        .replace(Regex("(?is)<h([1-3])[^>]*>(.*?)</h\\1>")) { match ->
          val txt = TextEncodingDetector.decodeHtmlEntities(match.groupValues[2].replace(Regex("<[^>]+>"), " ")).trim()
          "\n@@H${match.groupValues[1]}@@$txt\n"
        }
    return TextEncodingDetector.stripHtmlToParagraphs(marked).mapNotNull { line ->
      when {
        line.startsWith("@@H1@@") -> {
          val t = line.removePrefix("@@H1@@").trim()
          if (t.isBlank()) null else StyledParagraph(t, isHeading = true, headingLevel = 1, isBold = true)
        }
        line.startsWith("@@H2@@") || line.startsWith("@@H3@@") -> {
          val t = line.drop(6).trim()
          if (t.isBlank()) null else StyledParagraph(t, isHeading = true, headingLevel = 2, isBold = true)
        }
        else -> StyledParagraph(line)
      }
    }
  }

  private fun resolveRelativePath(baseDir: String, href: String): String {
    val cleanHref = href.trimStart('/')
    if (baseDir.isBlank()) return cleanHref
    val combined = "$baseDir/$cleanHref"
    val parts = mutableListOf<String>()
    for (segment in combined.split('/')) {
      when {
        segment.isEmpty() || segment == "." -> Unit
        segment == ".." -> if (parts.isNotEmpty()) parts.removeAt(parts.lastIndex)
        else -> parts.add(segment)
      }
    }
    return parts.joinToString("/")
  }
}
