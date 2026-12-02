package com.example.data

import com.example.model.BookFormat
import com.example.model.BookSourceType
import com.example.model.CloudBook
import com.example.model.CloudBookmark
import com.example.model.CloudReaderPreferences
import com.example.model.ReaderFontFamily
import com.example.model.ReaderThemeMode
import com.example.reader.engine.ParsedBookMetadata
import kotlinx.coroutines.flow.Flow

const val GUEST_USER_ID = "local_guest"

interface LibraryRepository {
  fun observeBooks(userId: String): Flow<List<CloudBook>>

  fun observeBook(userId: String, bookId: String): Flow<CloudBook?>

  fun observeBookmarks(userId: String, bookId: String): Flow<List<CloudBookmark>>

  fun observeReaderPreferences(userId: String): Flow<CloudReaderPreferences>

  suspend fun upsertBookOnImport(userId: String, meta: ParsedBookMetadata): Result<String>

  suspend fun upsertOnlineBook(
    userId: String,
    title: String,
    author: String = "",
    format: BookFormat,
    fileName: String,
    fileHash: String,
    fileSizeBytes: Long,
    sourceType: BookSourceType,
    driveFileId: String,
    sourceUrl: String,
    googleDoc: Boolean,
  ): Result<String>

  suspend fun relinkBookMetadata(
    userId: String,
    bookId: String,
    meta: ParsedBookMetadata,
  ): Result<Unit>

  suspend fun updateReadingProgress(
    userId: String,
    bookId: String,
    totalUnits: Long,
    currentUnitIndex: Int,
    scrollOffset: Int,
    progressPercent: Double,
  ): Result<Unit>

  suspend fun toggleFavorite(userId: String, bookId: String, favorite: Boolean): Result<Unit>

  suspend fun renameBook(userId: String, bookId: String, title: String, author: String): Result<Unit>

  suspend fun deleteBook(userId: String, bookId: String): Result<Unit>

  suspend fun addBookmark(
    userId: String,
    bookId: String,
    unitIndex: Int,
    unitTitle: String,
    excerpt: String,
    note: String,
  ): Result<String>

  suspend fun updateBookmarkNote(
    userId: String,
    bookId: String,
    bookmarkId: String,
    note: String,
  ): Result<Unit>

  suspend fun deleteBookmark(userId: String, bookId: String, bookmarkId: String): Result<Unit>

  suspend fun saveReaderPreferences(
    userId: String,
    themeMode: ReaderThemeMode,
    fontFamily: ReaderFontFamily,
    fontSizeSp: Int,
    lineHeightPercent: Int,
    horizontalMarginDp: Int,
    warmFilterPercent: Int,
  ): Result<Unit>
}
