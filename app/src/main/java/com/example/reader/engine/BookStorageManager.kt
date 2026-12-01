package com.example.reader.engine

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import com.example.model.BookFormat
import com.example.model.BookSourceType
import com.example.model.LoadedBookContent
import com.example.model.LocalBookEntry
import com.example.model.StorageStats
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest

data class ParsedBookMetadata(
  val title: String,
  val author: String,
  val format: BookFormat,
  val fileName: String,
  val fileHash: String,
  val fileSizeBytes: Long,
  val totalUnits: Int,
  val localFilePath: String,
  val coverImagePath: String?,
  val sourceType: BookSourceType = BookSourceType.LOCAL,
  val driveFileId: String = "",
  val sourceUrl: String = "",
  val googleDoc: Boolean = false,
)

class BookStorageManager(private val context: Context) {
  private val appContext = context.applicationContext
  private val booksDir = File(appContext.filesDir, "books").apply { mkdirs() }
  private val coversDir = File(appContext.filesDir, "covers").apply { mkdirs() }
  private val onlineCacheDir = File(appContext.cacheDir, "online_cache").apply { mkdirs() }
  private val legacyCbzCacheDir = File(appContext.filesDir, "cbz_cache")
  private val stagingDir = File(appContext.cacheDir, "import_staging").apply { mkdirs() }
  private val indexFile = File(appContext.filesDir, "local_books_index.json")
  private val onlineCacheIndexFile = File(appContext.cacheDir, "online_cache_index.json")

  fun createStagingFile(fileName: String): File =
    File(stagingDir, "stage_${System.currentTimeMillis()}_${sanitizeFileName(fileName)}")

  @Synchronized
  fun getLocalEntries(): Map<String, LocalBookEntry> = readEntriesIndex(indexFile)

  @Synchronized
  fun getOnlineCacheEntries(): Map<String, LocalBookEntry> = readEntriesIndex(onlineCacheIndexFile)

  @Synchronized
  fun saveLocalEntry(entry: LocalBookEntry) {
    val current = getLocalEntries().toMutableMap()
    current[entry.fileHash] = entry
    writeEntriesIndex(indexFile, current.values)
  }

  @Synchronized
  private fun saveOnlineCacheEntry(entry: LocalBookEntry) {
    val current = getOnlineCacheEntries().toMutableMap()
    current[entry.fileHash] = entry
    evictOnlineCacheIfNeeded(current)
    writeEntriesIndex(onlineCacheIndexFile, current.values)
  }

  @Synchronized
  fun touchOnlineCacheEntry(fileHash: String): LocalBookEntry? {
    val current = getOnlineCacheEntries().toMutableMap()
    val existing = current[fileHash] ?: return null
    val file = File(existing.localFilePath)
    if (!file.exists() || file.length() == 0L) {
      current.remove(fileHash)
      writeEntriesIndex(onlineCacheIndexFile, current.values)
      return null
    }
    val updated = existing.copy(lastAccessedAtMs = System.currentTimeMillis())
    current[fileHash] = updated
    writeEntriesIndex(onlineCacheIndexFile, current.values)
    return updated
  }

  @Synchronized
  fun resolveReadableEntry(fileHash: String): LocalBookEntry? {
    val offline = getLocalEntries()[fileHash]
    if (offline != null && File(offline.localFilePath).exists()) {
      return offline
    }
    return touchOnlineCacheEntry(fileHash)
  }

  @Synchronized
  fun promoteOnlineCacheToOffline(fileHash: String): LocalBookEntry? {
    val existingOffline = getLocalEntries()[fileHash]
    if (existingOffline != null && File(existingOffline.localFilePath).exists()) {
      return existingOffline
    }
    val cachedMap = getOnlineCacheEntries().toMutableMap()
    val cached = cachedMap[fileHash] ?: return null
    val cachedFile = File(cached.localFilePath)
    if (!cachedFile.exists() || cachedFile.length() == 0L) {
      cachedMap.remove(fileHash)
      writeEntriesIndex(onlineCacheIndexFile, cachedMap.values)
      return null
    }

    val ext = cachedFile.extension.takeIf { it.isNotBlank() } ?: "bin"
    val destFile = File(booksDir, "${sanitizeHashForFile(fileHash)}.$ext")
    moveOrCopyFile(cachedFile, destFile)
    cachedMap.remove(fileHash)
    writeEntriesIndex(onlineCacheIndexFile, cachedMap.values)

    val offlineEntry =
      LocalBookEntry(
        fileHash = fileHash,
        localFilePath = destFile.absolutePath,
        coverImagePath = cached.coverImagePath,
        lastAccessedAtMs = System.currentTimeMillis(),
      )
    saveLocalEntry(offlineEntry)
    return offlineEntry
  }

  @Synchronized
  fun removeOfflineCopy(fileHash: String) {
    val current = getLocalEntries().toMutableMap()
    val removed = current.remove(fileHash)
    removed?.localFilePath?.let { path -> File(path).delete() }
    removed?.coverImagePath?.let { path -> File(path).delete() }
    val legacyDir = File(legacyCbzCacheDir, fileHash)
    if (legacyDir.exists()) legacyDir.deleteRecursively()
    writeEntriesIndex(indexFile, current.values)
  }

  @Synchronized
  fun removeLocalEntry(fileHash: String) {
    removeOfflineCopy(fileHash)
    val cached = getOnlineCacheEntries().toMutableMap()
    val removedCache = cached.remove(fileHash)
    removedCache?.localFilePath?.let { path -> File(path).delete() }
    writeEntriesIndex(onlineCacheIndexFile, cached.values)
  }

  @Synchronized
  fun clearOnlineCache(): Long {
    var freed = 0L
    onlineCacheDir.listFiles()?.forEach { f ->
      freed += f.length()
      f.delete()
    }
    stagingDir.listFiles()?.forEach { f ->
      freed += f.length()
      f.deleteRecursively()
    }
    writeEntriesIndex(onlineCacheIndexFile, emptyList())
    return freed
  }

  @Synchronized
  fun clearAllOfflineFiles(): Long {
    var freed = 0L
    booksDir.listFiles()?.forEach { f ->
      freed += f.length()
      f.delete()
    }
    coversDir.listFiles()?.forEach { f ->
      freed += f.length()
      f.delete()
    }
    if (legacyCbzCacheDir.exists()) {
      freed += directorySize(legacyCbzCacheDir)
      legacyCbzCacheDir.deleteRecursively()
    }
    writeEntriesIndex(indexFile, emptyList())
    return freed
  }

  @Synchronized
  fun getStorageStats(): StorageStats {
    val offlineEntries = getLocalEntries().values.filter { File(it.localFilePath).exists() }
    val offlineBytes = directorySize(booksDir)
    val cacheEntries = getOnlineCacheEntries().values.filter { File(it.localFilePath).exists() }
    val onlineCacheBytes = directorySize(onlineCacheDir)
    val coversAndTempBytes = directorySize(coversDir) + directorySize(stagingDir)
    return StorageStats(
      offlineBytes = offlineBytes,
      offlineBookCount = offlineEntries.size,
      onlineCacheBytes = onlineCacheBytes,
      onlineCacheCount = cacheEntries.size,
      coversAndTempBytes = coversAndTempBytes,
    )
  }

  suspend fun importUri(uri: Uri): ParsedBookMetadata =
    withContext(Dispatchers.IO) {
      val (displayName, _) = queryDisplayNameAndSize(uri)
      val stagedFile = createStagingFile(displayName)
      try {
        appContext.contentResolver.openInputStream(uri)?.use { input ->
          val buffer = ByteArray(IO_BUFFER_SIZE)
          FileOutputStream(stagedFile).use { output ->
            while (true) {
              val read = input.read(buffer)
              if (read <= 0) break
              output.write(buffer, 0, read)
            }
          }
        } ?: error("Không thể mở luồng tệp từ thiết bị hoặc Google Drive")

        importLocalFile(stagedFile, displayName, saveOffline = true)
      } finally {
        stagedFile.delete()
      }
    }

  suspend fun importLocalFile(
    stagedFile: File,
    displayName: String,
    preferredFileHash: String? = null,
    saveOffline: Boolean = true,
    sourceType: BookSourceType = BookSourceType.LOCAL,
    driveFileId: String = "",
    sourceUrl: String = "",
    googleDoc: Boolean = false,
  ): ParsedBookMetadata =
    withContext(Dispatchers.IO) {
      if (!stagedFile.exists() || stagedFile.length() == 0L) {
        stagedFile.delete()
        error("Tệp trống hoặc chưa tải xuống hoàn tất")
      }
      val ext = displayName.substringAfterLast('.', "").lowercase()
      val detectedFormat = detectFormat(stagedFile, ext)
      finalizeBookFile(
        sourceFile = stagedFile,
        originalFileName = displayName,
        format = detectedFormat,
        preferredFileHash = preferredFileHash,
        saveOffline = saveOffline,
        sourceType = sourceType,
        driveFileId = driveFileId,
        sourceUrl = sourceUrl,
        googleDoc = googleDoc,
      )
    }

  private fun finalizeBookFile(
    sourceFile: File,
    originalFileName: String,
    format: BookFormat,
    preferredFileHash: String?,
    saveOffline: Boolean,
    sourceType: BookSourceType,
    driveFileId: String,
    sourceUrl: String,
    googleDoc: Boolean,
  ): ParsedBookMetadata {
    val hash = preferredFileHash?.takeIf { it.isNotBlank() } ?: sha256(sourceFile).take(24)
    val safeFileKey = sanitizeHashForFile(hash)
    val ext =
      originalFileName.substringAfterLast('.', "").lowercase().takeIf { it.isNotBlank() }
        ?: format.extensions.first()
    val targetDir = if (saveOffline) booksDir else onlineCacheDir
    val destFile = File(targetDir, "$safeFileKey.$ext")
    if (sourceFile.absolutePath != destFile.absolutePath) {
      if (!destFile.exists() || destFile.length() != sourceFile.length()) {
        moveOrCopyFile(sourceFile, destFile)
      } else {
        sourceFile.delete()
      }
    }

    val fallbackTitle =
      originalFileName
        .substringBeforeLast('.')
        .replace('_', ' ')
        .replace('-', ' ')
        .trim()
        .ifBlank { "Truyện chưa đặt tên" }
        .take(180)

    var title = fallbackTitle
    var author = "Không rõ tác giả"
    var totalUnits = 1
    var coverPath: String? = null

    try {
      when (format) {
        BookFormat.EPUB -> {
          val coverOut = File(coversDir, "${safeFileKey}_cover.jpg")
          val epub = EpubParser.parse(destFile, fallbackTitle, coverOut)
          title = epub.title.take(180)
          author = epub.author.take(140)
          totalUnits = epub.chapters.size.coerceAtLeast(1)
          if (coverOut.exists() && coverOut.length() > 0L) {
            coverPath = coverOut.absolutePath
          }
        }
        BookFormat.MOBI, BookFormat.AZW3 -> {
          val coverOut = File(coversDir, "${safeFileKey}_cover.jpg")
          val mobi = MobiParser.parse(destFile, fallbackTitle, coverOut)
          title = mobi.title.take(180)
          author = mobi.author.take(140)
          totalUnits = mobi.chapters.size.coerceAtLeast(1)
          if (coverOut.exists() && coverOut.length() > 0L) {
            coverPath = coverOut.absolutePath
          }
        }
        BookFormat.PDF -> {
          totalUnits = PdfPageRenderer.fromFile(destFile).use { it.pageCount.coerceAtLeast(1) }
        }
        BookFormat.DOCX -> {
          totalUnits = DocxParser.parseDocx(destFile, fallbackTitle).size.coerceAtLeast(1)
        }
        BookFormat.DOC -> {
          totalUnits = DocxParser.parseLegacyDocFallback(destFile, fallbackTitle).size.coerceAtLeast(1)
        }
        BookFormat.TXT, BookFormat.HTML -> {
          totalUnits = TextAndHtmlParser.parse(destFile, format, fallbackTitle).size.coerceAtLeast(1)
        }
        BookFormat.ZIP, BookFormat.CBZ, BookFormat.SEVEN_Z, BookFormat.RAR -> {
          val summary =
            UnifiedArchiveSource.summarizeArchiveForImport(
              file = destFile,
              format = format,
              fallbackTitle = fallbackTitle,
              cacheDir = stagingDir,
            )
          title = summary.title
          author = summary.author
          totalUnits = summary.totalUnits.coerceAtLeast(1)
          val bytes = summary.coverBytes
          if (bytes != null && bytes.isNotEmpty()) {
            val coverOut = File(coversDir, "${safeFileKey}_cover.jpg")
            coverOut.writeBytes(bytes)
            coverPath = coverOut.absolutePath
          }
        }
      }
    } catch (e: Exception) {
      destFile.delete()
      throw e
    }

    val entry =
      LocalBookEntry(
        fileHash = hash,
        localFilePath = destFile.absolutePath,
        coverImagePath = coverPath,
        lastAccessedAtMs = System.currentTimeMillis(),
      )
    if (saveOffline) {
      saveLocalEntry(entry)
    } else {
      saveOnlineCacheEntry(entry)
    }

    return ParsedBookMetadata(
      title = title,
      author = author,
      format = format,
      fileName = originalFileName.take(240),
      fileHash = hash,
      fileSizeBytes = destFile.length(),
      totalUnits = totalUnits,
      localFilePath = destFile.absolutePath,
      coverImagePath = coverPath,
      sourceType = sourceType,
      driveFileId = driveFileId,
      sourceUrl = sourceUrl,
      googleDoc = googleDoc,
    )
  }

  suspend fun loadBookContent(
    localFilePath: String,
    format: BookFormat,
    title: String,
  ): LoadedBookContent =
    withContext(Dispatchers.IO) {
      val file = File(localFilePath)
      require(file.exists()) { "Không tìm thấy tệp truyện cục bộ trên máy" }

      when (format) {
        BookFormat.EPUB -> LoadedBookContent.TextChapters(EpubParser.parse(file, title).chapters)
        BookFormat.MOBI, BookFormat.AZW3 ->
          LoadedBookContent.TextChapters(MobiParser.parse(file, title).chapters)
        BookFormat.DOCX -> LoadedBookContent.TextChapters(DocxParser.parseDocx(file, title))
        BookFormat.DOC -> LoadedBookContent.TextChapters(DocxParser.parseLegacyDocFallback(file, title))
        BookFormat.TXT, BookFormat.HTML ->
          LoadedBookContent.TextChapters(TextAndHtmlParser.parse(file, format, title))
        BookFormat.PDF -> {
          val pageCount = PdfPageRenderer.fromFile(file).use { it.pageCount.coerceAtLeast(1) }
          LoadedBookContent.PdfDocumentContent(pdfBytes = null, file = file, pageCount = pageCount)
        }
        BookFormat.ZIP, BookFormat.CBZ, BookFormat.SEVEN_Z, BookFormat.RAR ->
          UnifiedArchiveSource.loadArchiveContentDirect(
            file = file,
            format = format,
            fallbackTitle = title,
            cacheDir = stagingDir,
          )
      }
    }

  private fun evictOnlineCacheIfNeeded(cacheMap: MutableMap<String, LocalBookEntry>) {
    // Drop entries whose files no longer exist
    val staleKeys = cacheMap.filterValues { !File(it.localFilePath).exists() }.keys.toList()
    staleKeys.forEach { cacheMap.remove(it) }

    fun totalCachedBytes(): Long = cacheMap.values.sumOf { File(it.localFilePath).length() }

    while (cacheMap.size > MAX_ONLINE_CACHE_BOOKS || (cacheMap.size > 1 && totalCachedBytes() > MAX_ONLINE_CACHE_BYTES)) {
      val oldest = cacheMap.values.minByOrNull { it.lastAccessedAtMs } ?: break
      File(oldest.localFilePath).delete()
      cacheMap.remove(oldest.fileHash)
    }
  }

  private fun readEntriesIndex(file: File): Map<String, LocalBookEntry> {
    if (!file.exists()) return emptyMap()
    return runCatching {
      val json = JSONArray(file.readText())
      buildMap {
        for (i in 0 until json.length()) {
          val obj = json.getJSONObject(i)
          val hash = obj.optString("fileHash")
          val path = obj.optString("localFilePath")
          val cover = obj.optString("coverImagePath").takeIf { it.isNotBlank() }
          val accessed = obj.optLong("lastAccessedAtMs", 0L).takeIf { it > 0L } ?: System.currentTimeMillis()
          if (hash.isNotBlank() && path.isNotBlank()) {
            put(hash, LocalBookEntry(hash, path, cover, accessed))
          }
        }
      }
    }.getOrDefault(emptyMap())
  }

  private fun writeEntriesIndex(file: File, entries: Collection<LocalBookEntry>) {
    val arr = JSONArray()
    entries.forEach { item ->
      arr.put(
        JSONObject().apply {
          put("fileHash", item.fileHash)
          put("localFilePath", item.localFilePath)
          put("coverImagePath", item.coverImagePath.orEmpty())
          put("lastAccessedAtMs", item.lastAccessedAtMs)
        }
      )
    }
    file.writeText(arr.toString())
  }

  private fun moveOrCopyFile(source: File, dest: File) {
    if (dest.exists()) dest.delete()
    if (source.renameTo(dest)) return
    source.copyTo(dest, overwrite = true)
    source.delete()
  }

  private fun directorySize(dir: File): Long {
    if (!dir.exists()) return 0L
    if (dir.isFile) return dir.length()
    var total = 0L
    dir.listFiles()?.forEach { child ->
      total += if (child.isDirectory) directorySize(child) else child.length()
    }
    return total
  }

  private fun detectFormat(file: File, extension: String): BookFormat {
    val header = ByteArray(72)
    val readCount = file.inputStream().use { it.read(header) }

    if (readCount >= 4 && header[0] == '%'.code.toByte() && header[1] == 'P'.code.toByte() &&
      header[2] == 'D'.code.toByte() && header[3] == 'F'.code.toByte()
    ) {
      return BookFormat.PDF
    }
    if (readCount >= 6 &&
      header[0] == 0x37.toByte() && header[1] == 0x7A.toByte() &&
      header[2] == 0xBC.toByte() && header[3] == 0xAF.toByte() &&
      header[4] == 0x27.toByte() && header[5] == 0x1C.toByte()
    ) {
      return BookFormat.SEVEN_Z
    }
    if (readCount >= 4 && header[0] == 'R'.code.toByte() && header[1] == 'a'.code.toByte() &&
      header[2] == 'r'.code.toByte() && header[3] == '!'.code.toByte()
    ) {
      return BookFormat.RAR
    }
    if (readCount >= 68) {
      val palmId = String(header, 60, 8, Charsets.ISO_8859_1)
      if (palmId == "BOOKMOBI" || palmId == "TEXtREAd") {
        val extFmt = BookFormat.fromExtension(extension)
        return if (extFmt == BookFormat.AZW3) BookFormat.AZW3 else BookFormat.MOBI
      }
    }

    BookFormat.fromExtension(extension)?.let { return it }

    if (readCount >= 2 && header[0] == 'P'.code.toByte() && header[1] == 'K'.code.toByte()) {
      return BookFormat.ZIP
    }
    return BookFormat.TXT
  }

  private fun queryDisplayNameAndSize(uri: Uri): Pair<String, Long> {
    var name = "truyen_${System.currentTimeMillis()}.txt"
    var size = 0L
    appContext.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
      if (cursor.moveToFirst()) {
        val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
        val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
        if (nameIdx >= 0) {
          cursor.getString(nameIdx)?.takeIf { it.isNotBlank() }?.let { name = it }
        }
        if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) {
          size = cursor.getLong(sizeIdx)
        }
      }
    }
    return name to size
  }

  private fun sha256(file: File): String {
    val digest = MessageDigest.getInstance("SHA-256")
    val buffer = ByteArray(IO_BUFFER_SIZE)
    file.inputStream().use { input ->
      while (true) {
        val read = input.read(buffer)
        if (read <= 0) break
        digest.update(buffer, 0, read)
      }
    }
    return digest.digest().joinToString("") { "%02x".format(it) }
  }

  private fun sanitizeHashForFile(raw: String): String =
    raw.replace(Regex("[^a-zA-Z0-9._\\-]"), "_").take(64).ifBlank { "book" }

  private fun sanitizeFileName(raw: String): String =
    raw.replace(Regex("[^a-zA-Z0-9._\\-]"), "_").take(80).ifBlank { "book_file" }

  companion object {
    private const val IO_BUFFER_SIZE = 65_536
    private const val MAX_ONLINE_CACHE_BOOKS = 3
    private const val MAX_ONLINE_CACHE_BYTES = 150L * 1024L * 1024L

    fun hashString(raw: String): String {
      val digest = MessageDigest.getInstance("SHA-256").digest(raw.toByteArray(Charsets.UTF_8))
      return digest.joinToString("") { "%02x".format(it) }
    }
  }
}
