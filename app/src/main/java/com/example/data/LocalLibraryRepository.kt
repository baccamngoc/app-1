package com.example.data

import android.content.Context
import com.example.model.BookFormat
import com.example.model.BookSourceType
import com.example.model.CloudBook
import com.example.model.CloudBookmark
import com.example.model.CloudReaderPreferences
import com.example.model.ReaderFontFamily
import com.example.model.ReaderThemeMode
import com.example.reader.engine.ParsedBookMetadata
import com.google.firebase.Timestamp
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID

class LocalLibraryRepository(context: Context) : LibraryRepository {
  private val appContext = context.applicationContext
  private val booksFile = File(appContext.filesDir, "guest_books.json")
  private val bookmarksFile = File(appContext.filesDir, "guest_bookmarks.json")
  private val prefsFile = File(appContext.filesDir, "guest_prefs.json")

  private val booksFlow = MutableStateFlow(loadBooksFromDisk())
  private val bookmarksFlow = MutableStateFlow(loadBookmarksFromDisk())
  private val prefsFlow = MutableStateFlow(loadPrefsFromDisk())

  override fun observeBooks(userId: String): Flow<List<CloudBook>> =
    booksFlow.map { list ->
      list.sortedByDescending { (it.lastReadAt ?: it.updatedAt ?: it.createdAt)?.seconds ?: 0L }
    }

  override fun observeBook(userId: String, bookId: String): Flow<CloudBook?> =
    booksFlow.map { list -> list.firstOrNull { it.id == bookId } }

  override fun observeBookmarks(userId: String, bookId: String): Flow<List<CloudBookmark>> =
    bookmarksFlow.map { list ->
      list.filter { it.bookId == bookId }.sortedByDescending { it.createdAt?.seconds ?: 0L }
    }

  override fun observeReaderPreferences(userId: String): Flow<CloudReaderPreferences> = prefsFlow

  override suspend fun upsertBookOnImport(
    userId: String,
    meta: ParsedBookMetadata,
  ): Result<String> = runCatching {
    val bookId = "book_${meta.fileHash.take(48)}"
    val now = Timestamp.now()
    val safeTotalUnits = meta.totalUnits.coerceIn(1, 100000).toLong()
    val safeTitle = meta.title.trim().take(200).ifBlank { "Truyện chưa đặt tên" }
    val safeAuthor = meta.author.trim().take(150)
    val safeFileName = meta.fileName.trim().take(255).ifBlank { "book" }

    val updated = booksFlow.value.toMutableList()
    val existingIdx = updated.indexOfFirst { it.id == bookId }
    if (existingIdx >= 0) {
      val prev = updated[existingIdx]
      updated[existingIdx] =
        prev.copy(
          fileName = safeFileName,
          fileHash = meta.fileHash.take(128),
          fileSizeBytes = meta.fileSizeBytes.coerceAtLeast(0L),
          totalUnits = safeTotalUnits,
          sourceType = meta.sourceType.name,
          driveFileId = meta.driveFileId.trim().take(128),
          sourceUrl = meta.sourceUrl.trim().take(1024),
          googleDoc = meta.googleDoc,
          updatedAt = now,
        )
    } else {
      updated.add(
        CloudBook(
          id = bookId,
          userId = userId,
          title = safeTitle,
          author = safeAuthor,
          format = meta.format.name,
          fileName = safeFileName,
          fileHash = meta.fileHash.take(128),
          fileSizeBytes = meta.fileSizeBytes.coerceAtLeast(0L),
          totalUnits = safeTotalUnits,
          currentUnitIndex = 0L,
          scrollOffset = 0L,
          progressPercent = 0.0,
          favorite = false,
          sourceType = meta.sourceType.name,
          driveFileId = meta.driveFileId.trim().take(128),
          sourceUrl = meta.sourceUrl.trim().take(1024),
          googleDoc = meta.googleDoc,
          lastReadAt = now,
          createdAt = now,
          updatedAt = now,
        )
      )
    }
    saveBooksToDisk(updated)
    booksFlow.value = updated
    bookId
  }

  override suspend fun upsertOnlineBook(
    userId: String,
    title: String,
    author: String,
    format: BookFormat,
    fileName: String,
    fileHash: String,
    fileSizeBytes: Long,
    sourceType: BookSourceType,
    driveFileId: String,
    sourceUrl: String,
    googleDoc: Boolean,
  ): Result<String> = runCatching {
    val bookId = "book_${fileHash.take(48)}"
    val now = Timestamp.now()
    val safeTitle = title.trim().take(200).ifBlank { "Truyện trực tuyến" }
    val safeAuthor = author.trim().take(120)
    val safeFileName = fileName.trim().take(255).ifBlank { "online_book" }
    val safeFileHash = fileHash.trim().take(128)

    val updated = booksFlow.value.toMutableList()
    val existingIdx = updated.indexOfFirst { it.id == bookId }
    if (existingIdx >= 0) {
      val prev = updated[existingIdx]
      updated[existingIdx] =
        prev.copy(
          author = prev.author.ifBlank { safeAuthor },
          fileName = safeFileName,
          fileHash = safeFileHash,
          fileSizeBytes = fileSizeBytes.coerceAtLeast(0L),
          sourceType = sourceType.name,
          driveFileId = driveFileId.trim().take(128),
          sourceUrl = sourceUrl.trim().take(1024),
          googleDoc = googleDoc,
          lastReadAt = now,
          updatedAt = now,
        )
    } else {
      updated.add(
        CloudBook(
          id = bookId,
          userId = userId,
          title = safeTitle,
          author = safeAuthor,
          format = format.name,
          fileName = safeFileName,
          fileHash = safeFileHash,
          fileSizeBytes = fileSizeBytes.coerceAtLeast(0L),
          totalUnits = 1L,
          currentUnitIndex = 0L,
          scrollOffset = 0L,
          progressPercent = 0.0,
          favorite = false,
          sourceType = sourceType.name,
          driveFileId = driveFileId.trim().take(128),
          sourceUrl = sourceUrl.trim().take(1024),
          googleDoc = googleDoc,
          lastReadAt = now,
          createdAt = now,
          updatedAt = now,
        )
      )
    }
    saveBooksToDisk(updated)
    booksFlow.value = updated
    bookId
  }

  override suspend fun relinkBookMetadata(
    userId: String,
    bookId: String,
    meta: ParsedBookMetadata,
  ): Result<Unit> = runCatching {
    val now = Timestamp.now()
    val updated =
      booksFlow.value.map { book ->
        if (book.id == bookId) {
          book.copy(
            fileName = meta.fileName.trim().take(255).ifBlank { "book" },
            fileHash = meta.fileHash.take(128),
            fileSizeBytes = meta.fileSizeBytes.coerceAtLeast(0L),
            totalUnits = meta.totalUnits.coerceIn(1, 100000).toLong(),
            sourceType = meta.sourceType.name,
            driveFileId = meta.driveFileId.trim().take(128),
            sourceUrl = meta.sourceUrl.trim().take(1024),
            googleDoc = meta.googleDoc,
            updatedAt = now,
          )
        } else {
          book
        }
      }
    saveBooksToDisk(updated)
    booksFlow.value = updated
  }

  override suspend fun updateReadingProgress(
    userId: String,
    bookId: String,
    totalUnits: Long,
    currentUnitIndex: Int,
    scrollOffset: Int,
    progressPercent: Double,
  ): Result<Unit> = runCatching {
    val now = Timestamp.now()
    val safeTotal = totalUnits.coerceAtLeast(1L)
    val safeIndex = currentUnitIndex.toLong().coerceIn(0L, safeTotal - 1L)
    val safeOffset = scrollOffset.toLong().coerceIn(0L, 10_000_000L)
    val safePercent = progressPercent.coerceIn(0.0, 100.0)

    val updated =
      booksFlow.value.map { book ->
        if (book.id == bookId) {
          book.copy(
            totalUnits = safeTotal,
            currentUnitIndex = safeIndex,
            scrollOffset = safeOffset,
            progressPercent = safePercent,
            lastReadAt = now,
            updatedAt = now,
          )
        } else {
          book
        }
      }
    saveBooksToDisk(updated)
    booksFlow.value = updated
  }

  override suspend fun toggleFavorite(
    userId: String,
    bookId: String,
    favorite: Boolean,
  ): Result<Unit> = runCatching {
    val now = Timestamp.now()
    val updated =
      booksFlow.value.map { book ->
        if (book.id == bookId) book.copy(favorite = favorite, updatedAt = now) else book
      }
    saveBooksToDisk(updated)
    booksFlow.value = updated
  }

  override suspend fun renameBook(
    userId: String,
    bookId: String,
    title: String,
    author: String,
  ): Result<Unit> = runCatching {
    val cleanTitle = title.trim().take(200)
    require(cleanTitle.isNotEmpty()) { "Tên truyện không được để trống." }
    val cleanAuthor = author.trim().take(150)
    val now = Timestamp.now()
    val updated =
      booksFlow.value.map { book ->
        if (book.id == bookId) book.copy(title = cleanTitle, author = cleanAuthor, updatedAt = now)
        else book
      }
    saveBooksToDisk(updated)
    booksFlow.value = updated
  }

  override suspend fun deleteBook(userId: String, bookId: String): Result<Unit> = runCatching {
    val updatedBooks = booksFlow.value.filterNot { it.id == bookId }
    saveBooksToDisk(updatedBooks)
    booksFlow.value = updatedBooks

    val updatedBookmarks = bookmarksFlow.value.filterNot { it.bookId == bookId }
    saveBookmarksToDisk(updatedBookmarks)
    bookmarksFlow.value = updatedBookmarks
  }

  override suspend fun addBookmark(
    userId: String,
    bookId: String,
    unitIndex: Int,
    unitTitle: String,
    excerpt: String,
    note: String,
  ): Result<String> = runCatching {
    val bookmarkId = "bm_${UUID.randomUUID().toString().replace("-", "").take(20)}"
    val now = Timestamp.now()
    val newBookmark =
      CloudBookmark(
        id = bookmarkId,
        userId = userId,
        bookId = bookId,
        unitIndex = unitIndex.coerceIn(0, 100000).toLong(),
        unitTitle = unitTitle.trim().take(200),
        excerpt = excerpt.trim().take(500),
        note = note.trim().take(500),
        createdAt = now,
        updatedAt = now,
      )
    val updated = bookmarksFlow.value + newBookmark
    saveBookmarksToDisk(updated)
    bookmarksFlow.value = updated
    bookmarkId
  }

  override suspend fun updateBookmarkNote(
    userId: String,
    bookId: String,
    bookmarkId: String,
    note: String,
  ): Result<Unit> = runCatching {
    val now = Timestamp.now()
    val updated =
      bookmarksFlow.value.map { bm ->
        if (bm.id == bookmarkId && bm.bookId == bookId) {
          bm.copy(note = note.trim().take(500), updatedAt = now)
        } else {
          bm
        }
      }
    saveBookmarksToDisk(updated)
    bookmarksFlow.value = updated
  }

  override suspend fun deleteBookmark(
    userId: String,
    bookId: String,
    bookmarkId: String,
  ): Result<Unit> = runCatching {
    val updated = bookmarksFlow.value.filterNot { it.id == bookmarkId && it.bookId == bookId }
    saveBookmarksToDisk(updated)
    bookmarksFlow.value = updated
  }

  override suspend fun saveReaderPreferences(
    userId: String,
    themeMode: ReaderThemeMode,
    fontFamily: ReaderFontFamily,
    fontSizeSp: Int,
    lineHeightPercent: Int,
    horizontalMarginDp: Int,
    warmFilterPercent: Int,
  ): Result<Unit> = runCatching {
    val now = Timestamp.now()
    val updated =
      prefsFlow.value.copy(
        id = "reader",
        userId = userId,
        themeMode = themeMode.name,
        fontFamily = fontFamily.name,
        fontSizeSp = fontSizeSp.coerceIn(14, 32).toLong(),
        lineHeightPercent = lineHeightPercent.coerceIn(120, 220).toLong(),
        horizontalMarginDp = horizontalMarginDp.coerceIn(8, 40).toLong(),
        warmFilterPercent = warmFilterPercent.coerceIn(0, 50).toLong(),
        updatedAt = now,
      )
    savePrefsToDisk(updated)
    prefsFlow.value = updated
  }

  @Synchronized
  private fun loadBooksFromDisk(): List<CloudBook> {
    if (!booksFile.exists()) return emptyList()
    return runCatching {
      val arr = JSONArray(booksFile.readText())
      buildList {
        for (i in 0 until arr.length()) {
          val o = arr.getJSONObject(i)
          val lastReadSec = o.optLong("lastReadSec", 0L)
          val createdSec = o.optLong("createdSec", 0L)
          val updatedSec = o.optLong("updatedSec", 0L)
          add(
            CloudBook(
              id = o.optString("id"),
              userId = o.optString("userId", GUEST_USER_ID),
              title = o.optString("title"),
              author = o.optString("author"),
              format = BookFormat.fromRaw(o.optString("format")).name,
              fileName = o.optString("fileName"),
              fileHash = o.optString("fileHash"),
              fileSizeBytes = o.optLong("fileSizeBytes", 0L),
              totalUnits = o.optLong("totalUnits", 1L).coerceAtLeast(1L),
              currentUnitIndex = o.optLong("currentUnitIndex", 0L).coerceAtLeast(0L),
              scrollOffset = o.optLong("scrollOffset", 0L).coerceAtLeast(0L),
              progressPercent = o.optDouble("progressPercent", 0.0),
              favorite = o.optBoolean("favorite", false),
              sourceType = o.optString("sourceType", BookSourceType.LOCAL.name),
              driveFileId = o.optString("driveFileId", ""),
              sourceUrl = o.optString("sourceUrl", ""),
              googleDoc = o.optBoolean("googleDoc", false),
              lastReadAt = if (lastReadSec > 0L) Timestamp(lastReadSec, 0) else null,
              createdAt = if (createdSec > 0L) Timestamp(createdSec, 0) else null,
              updatedAt = if (updatedSec > 0L) Timestamp(updatedSec, 0) else null,
            )
          )
        }
      }
    }.getOrDefault(emptyList())
  }

  @Synchronized
  private fun saveBooksToDisk(books: List<CloudBook>) {
    val arr = JSONArray()
    books.forEach { b ->
      arr.put(
        JSONObject().apply {
          put("id", b.id)
          put("userId", b.userId)
          put("title", b.title)
          put("author", b.author)
          put("format", b.format)
          put("fileName", b.fileName)
          put("fileHash", b.fileHash)
          put("fileSizeBytes", b.fileSizeBytes)
          put("totalUnits", b.totalUnits)
          put("currentUnitIndex", b.currentUnitIndex)
          put("scrollOffset", b.scrollOffset)
          put("progressPercent", b.progressPercent)
          put("favorite", b.favorite)
          put("sourceType", b.sourceType)
          put("driveFileId", b.driveFileId)
          put("sourceUrl", b.sourceUrl)
          put("googleDoc", b.googleDoc)
          put("lastReadSec", b.lastReadAt?.seconds ?: 0L)
          put("createdSec", b.createdAt?.seconds ?: 0L)
          put("updatedSec", b.updatedAt?.seconds ?: 0L)
        }
      )
    }
    booksFile.writeText(arr.toString())
  }

  @Synchronized
  private fun loadBookmarksFromDisk(): List<CloudBookmark> {
    if (!bookmarksFile.exists()) return emptyList()
    return runCatching {
      val arr = JSONArray(bookmarksFile.readText())
      buildList {
        for (i in 0 until arr.length()) {
          val o = arr.getJSONObject(i)
          val createdSec = o.optLong("createdSec", 0L)
          val updatedSec = o.optLong("updatedSec", 0L)
          add(
            CloudBookmark(
              id = o.optString("id"),
              userId = o.optString("userId", GUEST_USER_ID),
              bookId = o.optString("bookId"),
              unitIndex = o.optLong("unitIndex", 0L),
              unitTitle = o.optString("unitTitle"),
              excerpt = o.optString("excerpt"),
              note = o.optString("note"),
              createdAt = if (createdSec > 0L) Timestamp(createdSec, 0) else null,
              updatedAt = if (updatedSec > 0L) Timestamp(updatedSec, 0) else null,
            )
          )
        }
      }
    }.getOrDefault(emptyList())
  }

  @Synchronized
  private fun saveBookmarksToDisk(items: List<CloudBookmark>) {
    val arr = JSONArray()
    items.forEach { bm ->
      arr.put(
        JSONObject().apply {
          put("id", bm.id)
          put("userId", bm.userId)
          put("bookId", bm.bookId)
          put("unitIndex", bm.unitIndex)
          put("unitTitle", bm.unitTitle)
          put("excerpt", bm.excerpt)
          put("note", bm.note)
          put("createdSec", bm.createdAt?.seconds ?: 0L)
          put("updatedSec", bm.updatedAt?.seconds ?: 0L)
        }
      )
    }
    bookmarksFile.writeText(arr.toString())
  }

  @Synchronized
  private fun loadPrefsFromDisk(): CloudReaderPreferences {
    if (!prefsFile.exists()) return CloudReaderPreferences(userId = GUEST_USER_ID)
    return runCatching {
      val o = JSONObject(prefsFile.readText())
      CloudReaderPreferences(
        id = "reader",
        userId = GUEST_USER_ID,
        themeMode = o.optString("themeMode", ReaderThemeMode.WARM_PAPER.name),
        fontFamily = o.optString("fontFamily", ReaderFontFamily.LITERATA.name),
        fontSizeSp = o.optLong("fontSizeSp", 18L),
        lineHeightPercent = o.optLong("lineHeightPercent", 165L),
        horizontalMarginDp = o.optLong("horizontalMarginDp", 20L),
        warmFilterPercent = o.optLong("warmFilterPercent", 8L),
      )
    }.getOrDefault(CloudReaderPreferences(userId = GUEST_USER_ID))
  }

  @Synchronized
  private fun savePrefsToDisk(prefs: CloudReaderPreferences) {
    prefsFile.writeText(
      JSONObject().apply {
        put("themeMode", prefs.themeMode)
        put("fontFamily", prefs.fontFamily)
        put("fontSizeSp", prefs.fontSizeSp)
        put("lineHeightPercent", prefs.lineHeightPercent)
        put("horizontalMarginDp", prefs.horizontalMarginDp)
        put("warmFilterPercent", prefs.warmFilterPercent)
      }.toString()
    )
  }
}
