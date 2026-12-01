package com.example.viewmodel

import android.content.Context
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
) : ViewModel() {

  private val flushScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
  private var progressSyncJob: Job? = null
  private var latestBook: CloudBook? = null
  private var latestUnitIndex: Int = 0
  private var latestScrollOffset: Int = 0
  private var latestProgressPercent: Double = 0.0
  private var hasPendingProgressWrite = false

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

    progressSyncJob?.cancel()
    progressSyncJob =
      viewModelScope.launch {
        delay(1500L)
        persistProgress(safeTotal.toLong())
      }
  }

  fun flushProgressNow() {
    if (!hasPendingProgressWrite) return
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
    flushScope.launch { persistProgress(totalUnits.coerceAtLeast(1L)) }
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
    flushProgressNow()
  }
}
