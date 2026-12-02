package com.example.viewmodel

import android.content.Context
import android.os.SystemClock
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.GUEST_USER_ID
import com.example.data.LibraryRepository
import com.example.drive.DriveAuthHelper
import com.example.drive.DriveTokenCache
import com.example.drive.GoogleDriveClient
import com.example.drive.GoogleDriveUnauthorizedException
import com.example.model.CloudBook
import com.example.model.CloudBookmark
import com.example.model.CloudReaderPreferences
import com.example.model.LoadedBookContent
import com.example.model.ReaderFontFamily
import com.example.model.ReaderThemeMode
import com.example.network.ReadingStatsBody
import com.example.network.TruyenApiClient
import com.example.network.TruyenApiService
import com.example.reader.engine.BookStorageManager
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

sealed interface ReaderContentState {
  data object Loading : ReaderContentState

  data class Downloading(
    val book: CloudBook,
    val bytesRead: Long,
    val totalBytes: Long,
  ) : ReaderContentState

  data class NeedsDriveAuth(
    val book: CloudBook,
    val reason: String,
  ) : ReaderContentState

  data class Ready(
    val book: CloudBook,
    val content: LoadedBookContent,
    val isOfflineSaved: Boolean,
    val isSavingOffline: Boolean = false,
  ) : ReaderContentState

  data class MissingFile(val book: CloudBook) : ReaderContentState
  data class Error(val message: String) : ReaderContentState
}

class ReaderViewModel(
  private val appContext: Context,
  private val repository: LibraryRepository,
  private val storageManager: BookStorageManager,
  private val currentUserId: String,
  private val bookId: String,
  private val driveClient: GoogleDriveClient = GoogleDriveClient(),
  private val apiService: TruyenApiService = TruyenApiClient.service,
) : ViewModel() {

  private val flushScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
  private var progressSyncJob: Job? = null
  private var latestBook: CloudBook? = null
  private var latestUnitIndex: Int = 0
  private var latestScrollOffset: Int = 0
  private var latestProgressPercent: Double = 0.0
  private var hasPendingProgressWrite = false

  private val statsPrefs by lazy {
    appContext.getSharedPreferences(STATS_PREFS_NAME, Context.MODE_PRIVATE)
  }
  private val statsLock = Any()
  private var isLifecycleResumed = false
  private var isReadingClockActive = false
  private var sessionStartElapsedMs: Long = 0L

  private val _contentState = MutableStateFlow<ReaderContentState>(ReaderContentState.Loading)
  val contentState: StateFlow<ReaderContentState> = _contentState.asStateFlow()

  private val _currentUnitIndex = MutableStateFlow(0)
  val currentUnitIndex: StateFlow<Int> = _currentUnitIndex.asStateFlow()

  private val _progressPercent = MutableStateFlow(0.0)
  val progressPercent: StateFlow<Double> = _progressPercent.asStateFlow()

  private val _toastMessage = MutableStateFlow<String?>(null)
  val toastMessage: StateFlow<String?> = _toastMessage.asStateFlow()

  val bookmarks: StateFlow<List<CloudBookmark>> =
    repository
      .observeBookmarks(currentUserId, bookId)
      .catch { error ->
        val firestoreError =
          generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) throw error
        emit(emptyList())
      }
      .stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = emptyList(),
      )

  val readerPreferences: StateFlow<CloudReaderPreferences> =
    repository
      .observeReaderPreferences(currentUserId)
      .catch { error ->
        val firestoreError =
          generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) throw error
        emit(CloudReaderPreferences(userId = currentUserId))
      }
      .stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = CloudReaderPreferences(userId = currentUserId),
      )

  init {
    loadBook()
  }

  fun onDriveTokenAcquired(token: String) {
    DriveTokenCache.accessToken = token
    loadBook()
  }

  fun loadBook() {
    viewModelScope.launch {
      _contentState.value = ReaderContentState.Loading
      try {
        val book = repository.observeBook(currentUserId, bookId).firstOrNull()
        if (book == null) {
          _contentState.value = ReaderContentState.Error("Không tìm thấy thông tin truyện.")
          return@launch
        }
        latestBook = book
        latestUnitIndex = book.currentUnitIndex.toInt().coerceAtLeast(0)
        latestScrollOffset = book.scrollOffset.toInt().coerceAtLeast(0)
        latestProgressPercent = book.progressPercent
        _currentUnitIndex.value = latestUnitIndex
        _progressPercent.value = latestProgressPercent

        val existingEntry = storageManager.resolveReadableEntry(book.fileHash)
        if (existingEntry != null) {
          val isOffline = storageManager.getLocalEntries().containsKey(book.fileHash)
          val loaded =
            storageManager.loadBookContent(
              localFilePath = existingEntry.localFilePath,
              format = book.bookFormat,
              title = book.title,
            )
          _contentState.value =
            ReaderContentState.Ready(
              book = book,
              content = loaded,
              isOfflineSaved = isOffline,
            )
          startReadingClockIfReady()
          return@launch
        }

        if (!book.canFetchOnline) {
          _contentState.value = ReaderContentState.MissingFile(book)
          return@launch
        }

        fetchOnlineIntoRecentCache(book)
      } catch (e: CancellationException) {
        throw e
      } catch (e: Exception) {
        _contentState.value =
          ReaderContentState.Error(e.localizedMessage ?: "Không thể mở nội dung truyện.")
      }
    }
  }

  private suspend fun fetchOnlineIntoRecentCache(book: CloudBook) {
    _contentState.value = ReaderContentState.Downloading(book, 0L, book.fileSizeBytes)

    var token = DriveTokenCache.accessToken
    if (token.isNullOrBlank() && book.driveFileId.isNotBlank()) {
      token = DriveAuthHelper.tryAcquireSilentToken(appContext)
    }

    val payload =
      try {
        when {
          book.driveFileId.isNotBlank() && !token.isNullOrBlank() ->
            driveClient.downloadDriveFileById(
              accessToken = token,
              fileId = book.driveFileId,
              displayName = book.fileName,
              isGoogleDoc = book.googleDoc,
              sizeHint = book.fileSizeBytes,
              stagingFileFactory = storageManager::createStagingFile,
              onProgress = { read, total ->
                _contentState.value = ReaderContentState.Downloading(book, read, total)
              },
            )
          book.sourceUrl.isNotBlank() ->
            driveClient.downloadFromShareLinkOrUrl(
              rawUrl = book.sourceUrl,
              accessToken = token,
              stagingFileFactory = storageManager::createStagingFile,
              onProgress = { read, total ->
                _contentState.value = ReaderContentState.Downloading(book, read, total)
              },
            )
          else -> {
            _contentState.value =
              ReaderContentState.NeedsDriveAuth(
                book = book,
                reason = "Kết nối quyền đọc Google Drive để mở trực tiếp truyện này.",
              )
            return
          }
        }
      } catch (e: GoogleDriveUnauthorizedException) {
        DriveTokenCache.clear()
        val refreshed = DriveAuthHelper.tryAcquireSilentToken(appContext)
        if (!refreshed.isNullOrBlank() && book.driveFileId.isNotBlank()) {
          driveClient.downloadDriveFileById(
            accessToken = refreshed,
            fileId = book.driveFileId,
            displayName = book.fileName,
            isGoogleDoc = book.googleDoc,
            sizeHint = book.fileSizeBytes,
            stagingFileFactory = storageManager::createStagingFile,
            onProgress = { read, total ->
              _contentState.value = ReaderContentState.Downloading(book, read, total)
            },
          )
        } else {
          _contentState.value =
            ReaderContentState.NeedsDriveAuth(
              book = book,
              reason = e.localizedMessage ?: "Phiên Google Drive đã hết hạn. Vui lòng kết nối lại.",
            )
          return
        }
      }

    try {
      val meta =
        storageManager.importLocalFile(
          stagedFile = payload.stagedFile,
          displayName = payload.displayName,
          preferredFileHash = book.fileHash,
          saveOffline = false,
          sourceType = book.parsedSourceType,
          driveFileId = book.driveFileId,
          sourceUrl = book.sourceUrl,
          googleDoc = book.googleDoc,
        )
      repository.relinkBookMetadata(currentUserId, book.id, meta)
      val updatedBook =
        book.copy(
          format = meta.format.name,
          fileName = meta.fileName,
          fileSizeBytes = meta.fileSizeBytes,
          totalUnits = meta.totalUnits.toLong(),
        )
      latestBook = updatedBook
      val loaded =
        storageManager.loadBookContent(
          localFilePath = meta.localFilePath,
          format = meta.format,
          title = updatedBook.title,
        )
      _contentState.value =
        ReaderContentState.Ready(
          book = updatedBook,
          content = loaded,
          isOfflineSaved = false,
        )
      startReadingClockIfReady()
    } finally {
      payload.stagedFile.delete()
    }
  }

  fun saveCurrentBookOffline() {
    val current = _contentState.value as? ReaderContentState.Ready ?: return
    if (current.isOfflineSaved || current.isSavingOffline) return
    val book = current.book
    viewModelScope.launch {
      _contentState.value = current.copy(isSavingOffline = true)
      val promoted = storageManager.promoteOnlineCacheToOffline(book.fileHash)
      if (promoted != null) {
        _contentState.value = current.copy(isOfflineSaved = true, isSavingOffline = false)
        _toastMessage.value = "Đã lưu “${book.title}” để đọc Offline không cần mạng."
        return@launch
      }

      if (!book.canFetchOnline) {
        _contentState.value = current.copy(isSavingOffline = false)
        _toastMessage.value = "Không thể lưu Offline vì thiếu nguồn tệp."
        return@launch
      }

      try {
        val token = DriveTokenCache.accessToken ?: DriveAuthHelper.tryAcquireSilentToken(appContext)
        val payload =
          when {
            book.driveFileId.isNotBlank() && !token.isNullOrBlank() ->
              driveClient.downloadDriveFileById(
                accessToken = token,
                fileId = book.driveFileId,
                displayName = book.fileName,
                isGoogleDoc = book.googleDoc,
                sizeHint = book.fileSizeBytes,
                stagingFileFactory = storageManager::createStagingFile,
              )
            book.sourceUrl.isNotBlank() ->
              driveClient.downloadFromShareLinkOrUrl(
                rawUrl = book.sourceUrl,
                accessToken = token,
                stagingFileFactory = storageManager::createStagingFile,
              )
            else -> {
              _contentState.value = current.copy(isSavingOffline = false)
              _toastMessage.value = "Vui lòng kết nối lại Google Drive để tải Offline."
              return@launch
            }
          }
        try {
          val meta =
            storageManager.importLocalFile(
              stagedFile = payload.stagedFile,
              displayName = payload.displayName,
              preferredFileHash = book.fileHash,
              saveOffline = true,
              sourceType = book.parsedSourceType,
              driveFileId = book.driveFileId,
              sourceUrl = book.sourceUrl,
              googleDoc = book.googleDoc,
            )
          repository.relinkBookMetadata(currentUserId, book.id, meta)
          _contentState.value = current.copy(isOfflineSaved = true, isSavingOffline = false)
          _toastMessage.value = "Đã tải “${book.title}” về máy để đọc Offline."
        } finally {
          payload.stagedFile.delete()
        }
      } catch (e: CancellationException) {
        throw e
      } catch (e: Exception) {
        _contentState.value = current.copy(isSavingOffline = false)
        _toastMessage.value = e.localizedMessage ?: "Không thể lưu bản Offline."
      }
    }
  }

  fun onScrollPositionChanged(unitIndex: Int, scrollOffset: Int, totalUnits: Int) {
    val safeTotal = totalUnits.coerceAtLeast(1)
    val safeIndex = unitIndex.coerceIn(0, safeTotal - 1)
    val percent = (((safeIndex + 1).toDouble() / safeTotal.toDouble()) * 100.0).coerceIn(0.0, 100.0)

    latestUnitIndex = safeIndex
    latestScrollOffset = scrollOffset.coerceAtLeast(0)
    latestProgressPercent = percent
    _currentUnitIndex.value = safeIndex
    _progressPercent.value = percent
    hasPendingProgressWrite = true
    if (percent >= COMPLETION_THRESHOLD_PERCENT && _contentState.value is ReaderContentState.Ready) {
      markBookCompletedIfNew()
    }

    progressSyncJob?.cancel()
    progressSyncJob =
      viewModelScope.launch {
        delay(1500L)
        persistProgress(safeTotal.toLong())
      }
  }

  fun onReadingSessionResumed() {
    isLifecycleResumed = true
    startReadingClockIfReady()
  }

  fun onReadingSessionPaused() {
    isLifecycleResumed = false
    captureElapsedReadingTime()
  }

  private fun startReadingClockIfReady() {
    if (!isLifecycleResumed || _contentState.value !is ReaderContentState.Ready) return
    synchronized(statsLock) {
      if (!isReadingClockActive) {
        isReadingClockActive = true
        sessionStartElapsedMs = SystemClock.elapsedRealtime()
      }
    }
  }

  private fun captureElapsedReadingTime() {
    val nowMs = SystemClock.elapsedRealtime()
    synchronized(statsLock) {
      if (!isReadingClockActive) return
      isReadingClockActive = false
      val elapsedSec = ((nowMs - sessionStartElapsedMs) / 1000L).coerceIn(0L, MAX_SESSION_SECONDS)
      sessionStartElapsedMs = 0L
      if (elapsedSec <= 0L) return

      val remKey = "remainder_sec_$currentUserId"
      val pendingMinKey = "pending_minutes_$currentUserId"
      val prevRemainder = statsPrefs.getLong(remKey, 0L).coerceAtLeast(0L)
      val totalSec = prevRemainder + elapsedSec
      val wholeMinutes = (totalSec / 60L).toInt()
      val nextRemainder = totalSec % 60L
      val prevPendingMin = statsPrefs.getInt(pendingMinKey, 0).coerceAtLeast(0)
      statsPrefs.edit()
        .putLong(remKey, nextRemainder)
        .putInt(pendingMinKey, prevPendingMin + wholeMinutes)
        .apply()
    }
  }

  private fun currentBookStableKey(): String =
    latestBook?.fileHash?.takeIf { it.isNotBlank() } ?: bookId

  private fun markBookCompletedIfNew() {
    val stableKey = currentBookStableKey()
    synchronized(statsLock) {
      val completedKey = "completed_books_$currentUserId"
      val pendingBooksKey = "pending_books_$currentUserId"
      val completedSet = HashSet(statsPrefs.getStringSet(completedKey, emptySet()) ?: emptySet())
      if (completedSet.add(stableKey)) {
        val prevPending = statsPrefs.getInt(pendingBooksKey, 0).coerceAtLeast(0)
        statsPrefs.edit()
          .putStringSet(completedKey, completedSet)
          .putInt(pendingBooksKey, prevPending + 1)
          .putString("last_completed_book_$currentUserId", stableKey)
          .apply()
      }
    }
  }

  fun flushProgressNow() {
    captureElapsedReadingTime()
    val shouldFlushProgress = hasPendingProgressWrite
    val totalUnits =
      when (val state = _contentState.value) {
        is ReaderContentState.Ready ->
          when (val content = state.content) {
            is LoadedBookContent.TextChapters -> content.chapters.size.toLong()
            is LoadedBookContent.PdfDocumentContent -> content.pageCount.toLong()
            is LoadedBookContent.ArchiveImageStream -> content.pages.size.toLong()
          }
        else -> latestBook?.totalUnits ?: 1L
      }
    flushScope.launch {
      if (shouldFlushProgress) {
        persistProgress(totalUnits.coerceAtLeast(1L))
      }
      flushPendingReadingStats()
    }
  }

  private suspend fun flushPendingReadingStats() {
    if (currentUserId == GUEST_USER_ID || currentUserId.isBlank()) return

    var minutesToSend = 0
    var booksToSend = 0
    var bookKey: String? = null
    val pendingMinKey = "pending_minutes_$currentUserId"
    val pendingBooksKey = "pending_books_$currentUserId"
    val lastBookKeyPref = "last_completed_book_$currentUserId"

    synchronized(statsLock) {
      minutesToSend = statsPrefs.getInt(pendingMinKey, 0).coerceIn(0, 1440)
      booksToSend = statsPrefs.getInt(pendingBooksKey, 0).coerceIn(0, 5)
      if (minutesToSend == 0 && booksToSend == 0) return
      bookKey = statsPrefs.getString(lastBookKeyPref, null)

      val remainingMin = (statsPrefs.getInt(pendingMinKey, 0) - minutesToSend).coerceAtLeast(0)
      val remainingBooks = (statsPrefs.getInt(pendingBooksKey, 0) - booksToSend).coerceAtLeast(0)
      statsPrefs.edit()
        .putInt(pendingMinKey, remainingMin)
        .putInt(pendingBooksKey, remainingBooks)
        .apply()
    }

    try {
      apiService.recordReadingStats(
        ReadingStatsBody(
          uid = currentUserId,
          read_minutes_delta = minutesToSend,
          books_read_delta = booksToSend,
          book_key = bookKey,
        )
      )
    } catch (e: CancellationException) {
      restorePendingStats(minutesToSend, booksToSend, pendingMinKey, pendingBooksKey)
      throw e
    } catch (_: Exception) {
      // Restore deltas for retry on next flush when offline or transient failure
      restorePendingStats(minutesToSend, booksToSend, pendingMinKey, pendingBooksKey)
    }
  }

  private fun restorePendingStats(
    minutes: Int,
    books: Int,
    pendingMinKey: String,
    pendingBooksKey: String,
  ) {
    synchronized(statsLock) {
      val curMin = statsPrefs.getInt(pendingMinKey, 0).coerceAtLeast(0)
      val curBooks = statsPrefs.getInt(pendingBooksKey, 0).coerceAtLeast(0)
      statsPrefs.edit()
        .putInt(pendingMinKey, curMin + minutes)
        .putInt(pendingBooksKey, curBooks + books)
        .apply()
    }
  }

  private suspend fun persistProgress(totalUnits: Long) {
    hasPendingProgressWrite = false
    repository.updateReadingProgress(
      userId = currentUserId,
      bookId = bookId,
      totalUnits = totalUnits,
      currentUnitIndex = latestUnitIndex,
      scrollOffset = latestScrollOffset,
      progressPercent = latestProgressPercent,
    )
  }

  fun addBookmark(unitIndex: Int, unitTitle: String, excerpt: String, note: String) {
    viewModelScope.launch {
      repository
        .addBookmark(
          userId = currentUserId,
          bookId = bookId,
          unitIndex = unitIndex,
          unitTitle = unitTitle,
          excerpt = excerpt,
          note = note,
        )
        .onSuccess {
          _toastMessage.value =
            if (currentUserId == GUEST_USER_ID) "Đã lưu dấu trang trên máy."
            else "Đã lưu dấu trang lên đám mây."
        }
        .onFailure { err ->
          _toastMessage.value = err.localizedMessage ?: "Không thể lưu dấu trang."
        }
    }
  }

  fun updateBookmarkNote(bookmarkId: String, note: String) {
    viewModelScope.launch {
      repository.updateBookmarkNote(currentUserId, bookId, bookmarkId, note).onFailure { err ->
        _toastMessage.value = err.localizedMessage ?: "Không thể cập nhật ghi chú."
      }
    }
  }

  fun deleteBookmark(bookmarkId: String) {
    viewModelScope.launch {
      repository
        .deleteBookmark(currentUserId, bookId, bookmarkId)
        .onSuccess { _toastMessage.value = "Đã xóa dấu trang." }
        .onFailure { err ->
          _toastMessage.value = err.localizedMessage ?: "Không thể xóa dấu trang."
        }
    }
  }

  fun updatePreferences(
    themeMode: ReaderThemeMode = readerPreferences.value.parsedThemeMode,
    fontFamily: ReaderFontFamily = readerPreferences.value.parsedFontFamily,
    fontSizeSp: Int = readerPreferences.value.fontSizeSp.toInt(),
    lineHeightPercent: Int = readerPreferences.value.lineHeightPercent.toInt(),
    horizontalMarginDp: Int = readerPreferences.value.horizontalMarginDp.toInt(),
    warmFilterPercent: Int = readerPreferences.value.warmFilterPercent.toInt(),
  ) {
    viewModelScope.launch {
      repository.saveReaderPreferences(
        userId = currentUserId,
        themeMode = themeMode,
        fontFamily = fontFamily,
        fontSizeSp = fontSizeSp,
        lineHeightPercent = lineHeightPercent,
        horizontalMarginDp = horizontalMarginDp,
        warmFilterPercent = warmFilterPercent,
      )
    }
  }

  fun toggleNightMode() {
    val current = readerPreferences.value.parsedThemeMode
    val next = if (current.isNight) ReaderThemeMode.WARM_PAPER else ReaderThemeMode.NIGHT
    updatePreferences(themeMode = next)
  }

  fun clearToast() {
    _toastMessage.value = null
  }

  override fun onCleared() {
    super.onCleared()
    onReadingSessionPaused()
    flushProgressNow()
  }

  private companion object {
    const val STATS_PREFS_NAME = "mucgiay_reading_stats"
    const val COMPLETION_THRESHOLD_PERCENT = 95.0
    const val MAX_SESSION_SECONDS = 86400L
  }
}
