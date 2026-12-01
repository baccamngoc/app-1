package com.example.reader.engine

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import com.example.model.ArchiveEntryItem
import com.example.model.ArchiveImageStreamDecoder
import com.example.model.BookFormat
import com.example.model.LoadedBookContent
import com.example.model.ReaderUnit
import com.example.model.StyledParagraph
import com.github.junrar.Archive
import com.github.junrar.exception.RarException
import com.github.junrar.exception.UnsupportedRarV5Exception
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.apache.commons.compress.archivers.sevenz.SevenZFile
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.zip.ZipFile

data class ArchiveInspectionSummary(
  val title: String,
  val author: String,
  val totalUnits: Int,
  val coverBytes: ByteArray?,
)

object UnifiedArchiveSource {
  private val imageExtensions = setOf("jpg", "jpeg", "png", "webp", "bmp")

  fun inspectArchive(file: File, format: BookFormat): List<ArchiveEntryItem> {
    val raw =
      when (format) {
        BookFormat.ZIP, BookFormat.CBZ -> inspectZip(file)
        BookFormat.SEVEN_Z -> inspectSevenZ(file)
        BookFormat.RAR -> inspectRar(file)
        else -> emptyList()
      }
    return raw.sortedWith { a, b -> naturalCompare(a.entryName, b.entryName) }
  }

  fun summarizeArchiveForImport(
    file: File,
    format: BookFormat,
    fallbackTitle: String,
    cacheDir: File,
  ): ArchiveInspectionSummary {
    val entries = inspectArchive(file, format)
    if (entries.isEmpty()) {
      error("File nén không chứa định dạng truyện được hỗ trợ (EPUB, PDF, Word, TXT, HTML hoặc ảnh).")
    }

    val textDocEntries = entries.filter { it.detectedFormat != null && it.detectedFormat != BookFormat.PDF }
    if (textDocEntries.isNotEmpty()) {
      var resolvedTitle = fallbackTitle
      var resolvedAuthor = "Không rõ tác giả"
      var coverBytes: ByteArray? = null
      var unitCount = 0

      val bytesByName = readSelectedEntriesBytes(file, format, textDocEntries.map { it.entryName }.toSet())
      textDocEntries.forEachIndexed { idx, item ->
        val bytes = bytesByName[item.entryName] ?: return@forEachIndexed
        val entryTitle = item.displayName.substringBeforeLast('.').ifBlank { fallbackTitle }
        when (item.detectedFormat) {
          BookFormat.EPUB -> {
            val epub = EpubParser.parseBytes(bytes, entryTitle)
            if (idx == 0 && textDocEntries.size == 1) {
              resolvedTitle = epub.title.ifBlank { fallbackTitle }
              resolvedAuthor = epub.author.ifBlank { resolvedAuthor }
            }
            if (coverBytes == null) coverBytes = epub.coverImageBytes
            unitCount += epub.chapters.size
          }
          BookFormat.MOBI, BookFormat.AZW3 -> {
            val mobi = MobiParser.parseBytes(bytes, entryTitle)
            if (idx == 0 && textDocEntries.size == 1) {
              resolvedTitle = mobi.title.ifBlank { fallbackTitle }
              resolvedAuthor = mobi.author.ifBlank { resolvedAuthor }
            }
            if (coverBytes == null) coverBytes = mobi.coverImageBytes
            unitCount += mobi.chapters.size
          }
          BookFormat.DOCX -> unitCount += DocxParser.parseDocxBytes(bytes, entryTitle).size
          BookFormat.DOC -> unitCount += DocxParser.parseLegacyDocBytes(bytes, entryTitle).size
          BookFormat.TXT, BookFormat.HTML ->
            unitCount += TextAndHtmlParser.parseBytes(bytes, item.detectedFormat, entryTitle).size
          else -> Unit
        }
      }

      return ArchiveInspectionSummary(
        title = resolvedTitle.take(180),
        author = resolvedAuthor.take(140),
        totalUnits = unitCount.coerceAtLeast(1),
        coverBytes = coverBytes,
      )
    }

    val pdfEntry = entries.firstOrNull { it.detectedFormat == BookFormat.PDF }
    if (pdfEntry != null) {
      val pdfBytes = readSelectedEntriesBytes(file, format, setOf(pdfEntry.entryName))[pdfEntry.entryName]
        ?: error("Không thể đọc tệp PDF bên trong file nén.")
      val pageCount =
        PdfPageRenderer.fromBytes(pdfBytes, cacheDir).use { renderer ->
          renderer.pageCount.coerceAtLeast(1)
        }
      return ArchiveInspectionSummary(
        title = fallbackTitle.take(180),
        author = "Không rõ tác giả",
        totalUnits = pageCount,
        coverBytes = null,
      )
    }

    val imageEntries = entries.filter { it.isImage }
    return ArchiveInspectionSummary(
      title = fallbackTitle.take(180),
      author = "Không rõ tác giả",
      totalUnits = imageEntries.size.coerceAtLeast(1),
      coverBytes = null,
    )
  }

  fun loadArchiveContentDirect(
    file: File,
    format: BookFormat,
    fallbackTitle: String,
    cacheDir: File,
  ): LoadedBookContent {
    val entries = inspectArchive(file, format)
    val textDocEntries = entries.filter { it.detectedFormat != null && it.detectedFormat != BookFormat.PDF }

    if (textDocEntries.isNotEmpty()) {
      val bytesByName = readSelectedEntriesBytes(file, format, textDocEntries.map { it.entryName }.toSet())
      val combinedChapters = mutableListOf<ReaderUnit.TextChapter>()
      val multiFile = textDocEntries.size > 1

      for (item in textDocEntries) {
        val bytes = bytesByName[item.entryName] ?: continue
        val entryTitle = item.displayName.substringBeforeLast('.').ifBlank { fallbackTitle }
        val chapters =
          when (item.detectedFormat) {
            BookFormat.EPUB -> EpubParser.parseBytes(bytes, entryTitle).chapters
            BookFormat.MOBI, BookFormat.AZW3 -> MobiParser.parseBytes(bytes, entryTitle).chapters
            BookFormat.DOCX -> DocxParser.parseDocxBytes(bytes, entryTitle)
            BookFormat.DOC -> DocxParser.parseLegacyDocBytes(bytes, entryTitle)
            BookFormat.TXT, BookFormat.HTML ->
              TextAndHtmlParser.parseBytes(bytes, item.detectedFormat, entryTitle)
            else -> emptyList()
          }
        chapters.forEach { chapter ->
          val prefixTitle =
            if (multiFile && !chapter.title.equals(entryTitle, ignoreCase = true)) {
              "$entryTitle • ${chapter.title}"
            } else {
              chapter.title
            }
          combinedChapters.add(
            chapter.copy(
              index = combinedChapters.size,
              title = prefixTitle.take(180),
            )
          )
        }
      }

      val finalChapters =
        if (combinedChapters.isNotEmpty()) {
          combinedChapters
        } else {
          listOf(
            ReaderUnit.TextChapter(
              index = 0,
              title = fallbackTitle,
              paragraphs = listOf(StyledParagraph("(File nén không có nội dung văn bản đọc được)")),
            )
          )
        }
      return LoadedBookContent.TextChapters(finalChapters)
    }

    val pdfEntry = entries.firstOrNull { it.detectedFormat == BookFormat.PDF }
    if (pdfEntry != null) {
      val pdfBytes =
        readSelectedEntriesBytes(file, format, setOf(pdfEntry.entryName))[pdfEntry.entryName]
          ?: error("Không thể giải mã tệp PDF trong file nén.")
      val pageCount =
        PdfPageRenderer.fromBytes(pdfBytes, cacheDir).use { renderer ->
          renderer.pageCount.coerceAtLeast(1)
        }
      return LoadedBookContent.PdfDocumentContent(
        pdfBytes = pdfBytes,
        file = null,
        pageCount = pageCount,
      )
    }

    val imageEntries = entries.filter { it.isImage }
    if (imageEntries.isNotEmpty()) {
      val pages =
        imageEntries.mapIndexed { idx, item ->
          ReaderUnit.ImagePageRef(
            index = idx,
            title = "Trang ${idx + 1} (${item.displayName})",
            entryName = item.entryName,
          )
        }
      return LoadedBookContent.ArchiveImageStream(
        decoder = ArchiveBitmapDecoder(file, format),
        pages = pages,
      )
    }

    return LoadedBookContent.TextChapters(
      listOf(
        ReaderUnit.TextChapter(
          index = 0,
          title = fallbackTitle,
          paragraphs = listOf(StyledParagraph("(Không tìm thấy truyện hay trang ảnh hợp lệ trong file nén)")),
        )
      )
    )
  }

  private fun inspectZip(file: File): List<ArchiveEntryItem> {
    val result = mutableListOf<ArchiveEntryItem>()
    ZipFile(file).use { zip ->
      val enumEntries = zip.entries()
      while (enumEntries.hasMoreElements()) {
        val entry = enumEntries.nextElement()
        if (entry.isDirectory) continue
        toArchiveEntryItem(entry.name, entry.size.coerceAtLeast(0L))?.let(result::add)
      }
    }
    return result
  }

  private fun inspectSevenZ(file: File): List<ArchiveEntryItem> {
    val result = mutableListOf<ArchiveEntryItem>()
    try {
      SevenZFile.builder().setFile(file).get().use { sevenZ ->
        while (true) {
          val entry = sevenZ.nextEntry ?: break
          if (entry.isDirectory) continue
          toArchiveEntryItem(entry.name, entry.size.coerceAtLeast(0L))?.let(result::add)
        }
      }
    } catch (e: Exception) {
      throw IllegalStateException(
        "Không thể đọc file 7Z (${e.localizedMessage ?: "tệp bị lỗi hoặc có mật khẩu"}).",
        e,
      )
    }
    return result
  }

  private fun inspectRar(file: File): List<ArchiveEntryItem> {
    val result = mutableListOf<ArchiveEntryItem>()
    try {
      Archive(file).use { archive ->
        if (archive.isEncrypted) {
          error("Tệp RAR có mật khẩu bảo vệ nên chưa thể đọc trực tiếp.")
        }
        for (header in archive.fileHeaders) {
          if (header.isDirectory) continue
          if (header.isEncrypted) {
            error("Tệp RAR có mật khẩu bảo vệ nên chưa thể đọc trực tiếp.")
          }
          val normalizedName = header.fileName.replace('\\', '/')
          toArchiveEntryItem(normalizedName, header.fullUnpackSize.coerceAtLeast(0L))?.let(result::add)
        }
      }
    } catch (e: UnsupportedRarV5Exception) {
      throw IllegalStateException(
        "Định dạng RAR5 chưa được hỗ trợ đọc trực tiếp trên máy. Vui lòng nén lại dạng ZIP, 7Z hoặc RAR4 không mật khẩu.",
        e,
      )
    } catch (e: RarException) {
      throw IllegalStateException(
        "Không thể đọc tệp RAR (${e.localizedMessage ?: "tệp hỏng hoặc được mã hóa"}).",
        e,
      )
    }
    return result
  }

  private fun toArchiveEntryItem(rawName: String, sizeBytes: Long): ArchiveEntryItem? {
    val safeName = sanitizeEntryPath(rawName) ?: return null
    val displayName = safeName.substringAfterLast('/')
    if (safeName.startsWith("__MACOSX/") || displayName.startsWith(".")) return null
    val ext = displayName.substringAfterLast('.', "").lowercase()
    val isImage = ext in imageExtensions
    val format =
      if (isImage) null
      else BookFormat.fromExtension(ext)?.takeIf { !it.isArchive }
    if (format == null && !isImage) return null
    return ArchiveEntryItem(
      entryName = safeName,
      displayName = displayName,
      sizeBytes = sizeBytes,
      detectedFormat = format,
      isImage = isImage,
    )
  }

  private fun sanitizeEntryPath(raw: String): String? {
    val normalized = raw.replace('\\', '/').trimStart('/')
    if (normalized.isBlank()) return null
    val segments = normalized.split('/')
    if (segments.any { it == ".." || it == "." }) return null
    return normalized
  }

  internal fun readSelectedEntriesBytes(
    file: File,
    format: BookFormat,
    wantedEntryNames: Set<String>,
  ): Map<String, ByteArray> {
    if (wantedEntryNames.isEmpty()) return emptyMap()
    val result = linkedMapOf<String, ByteArray>()
    when (format) {
      BookFormat.ZIP, BookFormat.CBZ -> {
        ZipFile(file).use { zip ->
          for (name in wantedEntryNames) {
            val entry = zip.getEntry(name) ?: continue
            result[name] = zip.getInputStream(entry).use { it.readBytes() }
          }
        }
      }
      BookFormat.SEVEN_Z -> {
        SevenZFile.builder().setFile(file).get().use { sevenZ ->
          while (true) {
            val entry = sevenZ.nextEntry ?: break
            if (entry.isDirectory) continue
            val safeName = sanitizeEntryPath(entry.name) ?: continue
            if (safeName in wantedEntryNames) {
              result[safeName] = sevenZ.getInputStream(entry).use { it.readBytes() }
              if (result.size == wantedEntryNames.size) break
            }
          }
        }
      }
      BookFormat.RAR -> {
        try {
          Archive(file).use { archive ->
            for (header in archive.fileHeaders) {
              if (header.isDirectory) continue
              val safeName = sanitizeEntryPath(header.fileName) ?: continue
              if (safeName in wantedEntryNames) {
                val out = ByteArrayOutputStream()
                archive.extractFile(header, out)
                result[safeName] = out.toByteArray()
                if (result.size == wantedEntryNames.size) break
              }
            }
          }
        } catch (e: UnsupportedRarV5Exception) {
          throw IllegalStateException(
            "Định dạng RAR5 chưa được hỗ trợ đọc trực tiếp trên máy.",
            e,
          )
        }
      }
      else -> Unit
    }
    return result
  }

  fun naturalCompare(a: String, b: String): Int {
    val tokensA = Regex("(\\d+|\\D+)").findAll(a.lowercase()).map { it.value }.toList()
    val tokensB = Regex("(\\d+|\\D+)").findAll(b.lowercase()).map { it.value }.toList()
    val count = minOf(tokensA.size, tokensB.size)
    for (i in 0 until count) {
      val ta = tokensA[i]
      val tb = tokensB[i]
      val na = ta.toLongOrNull()
      val nb = tb.toLongOrNull()
      val cmp =
        if (na != null && nb != null) na.compareTo(nb)
        else ta.compareTo(tb)
      if (cmp != 0) return cmp
    }
    return tokensA.size.compareTo(tokensB.size)
  }
}

private class ArchiveBitmapDecoder(
  private val archiveFile: File,
  private val format: BookFormat,
) : ArchiveImageStreamDecoder {
  private val decodeMutex = Mutex()
  private var closed = false

  private val maxCacheKb = (Runtime.getRuntime().maxMemory() / 1024L / 8L).toInt().coerceIn(8192, 32768)
  private val cache =
    object : LruCache<String, Bitmap>(maxCacheKb) {
      override fun sizeOf(key: String, value: Bitmap): Int = (value.byteCount / 1024).coerceAtLeast(1)
    }

  private var zipHandle: ZipFile? = null
  private var sevenZHandle: SevenZFile? = null
  private var rarHandle: Archive? = null

  override suspend fun decodePageBitmap(entryName: String, targetWidthPx: Int): Bitmap? {
    val clampedWidth = targetWidthPx.coerceIn(360, 1440)
    val key = "${entryName}_$clampedWidth"
    cache.get(key)?.let { cached ->
      if (!cached.isRecycled) return cached
    }

    return withContext(Dispatchers.IO) {
      decodeMutex.withLock {
        if (closed) return@withLock null
        cache.get(key)?.let { cached ->
          if (!cached.isRecycled) return@withLock cached
        }
        val rawBytes = readEntryBytesLocked(entryName) ?: return@withLock null
        val bitmap = decodeSampledBitmap(rawBytes, clampedWidth) ?: return@withLock null
        cache.put(key, bitmap)
        bitmap
      }
    }
  }

  private fun readEntryBytesLocked(entryName: String): ByteArray? =
    when (format) {
      BookFormat.ZIP, BookFormat.CBZ -> {
        val zip = zipHandle ?: ZipFile(archiveFile).also { zipHandle = it }
        val entry = zip.getEntry(entryName) ?: return null
        zip.getInputStream(entry).use { it.readBytes() }
      }
      BookFormat.SEVEN_Z -> {
        val sevenZ = sevenZHandle ?: SevenZFile.builder().setFile(archiveFile).get().also { sevenZHandle = it }
        val targetEntry = sevenZ.entries.firstOrNull { it.name.replace('\\', '/').trimStart('/') == entryName }
          ?: return null
        sevenZ.getInputStream(targetEntry).use { it.readBytes() }
      }
      BookFormat.RAR -> {
        val rar = rarHandle ?: Archive(archiveFile).also { rarHandle = it }
        val header = rar.fileHeaders.firstOrNull { it.fileName.replace('\\', '/').trimStart('/') == entryName }
          ?: return null
        ByteArrayOutputStream().use { out ->
          rar.extractFile(header, out)
          out.toByteArray()
        }
      }
      else -> null
    }

  private fun decodeSampledBitmap(bytes: ByteArray, reqWidth: Int): Bitmap? {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

    var sampleSize = 1
    while (bounds.outWidth / (sampleSize * 2) >= reqWidth) {
      sampleSize *= 2
    }

    val opts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
    return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
  }

  override fun close() {
    closed = true
    cache.evictAll()
    runCatching { zipHandle?.close() }
    runCatching { sevenZHandle?.close() }
    runCatching { rarHandle?.close() }
    zipHandle = null
    sevenZHandle = null
    rarHandle = null
  }
}
