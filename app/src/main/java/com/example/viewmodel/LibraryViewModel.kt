package com.example.viewmodel

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.GUEST_USER_ID
import com.example.data.LibraryRepository
import com.example.drive.DriveBreadcrumb
import com.example.drive.DriveBrowseScope
import com.example.drive.DriveFileItem
import com.example.drive.DriveTokenCache
import com.example.drive.GoogleDriveClient
import com.example.drive.GoogleDriveUnauthorizedException
import com.example.model.BookFormat
import com.example.model.BookSourceType
import com.example.model.CloudBook
import com.example.model.CloudReaderPreferences
import com.example.model.LibraryBookUi
import com.example.model.ReaderThemeMode
import com.example.model.StorageStats
import com.example.network.StoryItem
import com.example.network.TruyenApiClient
import com.example.network.TruyenApiService
import com.example.network.UserRankItem
import com.example.network.ViewBody
import com.example.reader.engine.BookStorageManager
import com.example.reader.engine.ParsedBookMetadata
import com.example.update.AppUpdateCheckResult
import com.example.update.AppUpdateManager
import com.example.update.ReleaseUpdateInfo
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.io.File

enum class LibraryFilter(val label: String) {
  ALL("Tất cả"),
  FAVORITES("Yêu thích"),
  EPUB("EPUB"),
  MOBI("MOBI / AZW3"),
  PDF("PDF"),
  WORD("Word"),
  ARCHIVE("File nén"),
  TEXT("TXT / HTML"),
}

data class DownloadProgressState(
  val title: String,
  val bytesRead: Long,
  val totalBytes: Long,
) {
  val fraction: Float?
    get() = if (totalBytes > 0L) (bytesRead.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f) else null
}

sealed interface LibraryUiState {
  data object Loading : LibraryUiState
  data class Success(val books: List<LibraryBookUi>) : LibraryUiState
  data class Error(val message: String) : LibraryUiState
}

sealed interface AppUpdateState {
  data object Idle : AppUpdateState
  data object Checking : AppUpdateState
  data class UpToDate(val versionName: String, val versionCode: Int) : AppUpdateState
  data class UpdateAvailable(val info: ReleaseUpdateInfo, val alreadyDownloaded: Boolean) : AppUpdateState
  data class Downloading(val info: ReleaseUpdateInfo, val bytesRead: Long, val totalBytes: Long) : AppUpdateState
  data class NeedsInstallPermission(val info: ReleaseUpdateInfo, val apkFile: File) : AppUpdateState
  data class ReadyToInstall(val info: ReleaseUpdateInfo, val apkFile: File) : AppUpdateState
  data class Error(val message: String) : AppUpdateState
}

enum class LibraryTab(val label: String) {
  BOOKSHELF("Tủ sách"),
  NEW_STORIES("Truyện mới"),
  RANK("Đua rank"),
}

enum class StoryRankPeriod(val apiValue: String, val label: String) {
  DAY("day", "Ngày"),
  WEEK("week", "Tuần"),
  MONTH("month", "Tháng"),
  ALL("all", "Tất cả"),
}

enum class RankSubTab(val label: String) {
  STORIES("BXH Truyện"),
  READERS("Độc giả chăm chỉ"),
}

sealed interface RemoteListState<out T> {
  data object Loading : RemoteListState<Nothing>
  data class Success<out T>(val items: List<T>) : RemoteListState<T>
  data class Error(val message: String) : RemoteListState<Nothing>
}

class LibraryViewModel(
  private val repository: LibraryRepository,
  private val storageManager: BookStorageManager,
  private val currentUserId: String,
  private val driveClient: GoogleDriveClient = GoogleDriveClient(),
  private val updateManager: AppUpdateManager? = null,
  private val apiService: TruyenApiService = TruyenApiClient.service,
) : ViewModel() {

  val isGuestMode: Boolean
    get() = currentUserId == GUEST_USER_ID

  val activeUserUidForApi: String?
    get() = if (isGuestMode) null else currentUserId

  private val _localIndexRefresh = MutableStateFlow(storageManager.getLocalEntries())
  private val _onlineCacheIndexRefresh = MutableStateFlow(storageManager.getOnlineCacheEntries())
  private val _storageStats = MutableStateFlow(storageManager.getStorageStats())
  val storageStats: StateFlow<StorageStats> = _storageStats.asStateFlow()

  private val _searchQuery = MutableStateFlow("")
  val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

  private val _selectedFilter = MutableStateFlow(LibraryFilter.ALL)
  val selectedFilter: StateFlow<LibraryFilter> = _selectedFilter.asStateFlow()

  private val _isImporting = MutableStateFlow(false)
  val isImporting: StateFlow<Boolean> = _isImporting.asStateFlow()

  private val _downloadProgress = MutableStateFlow<DownloadProgressState?>(null)
  val downloadProgress: StateFlow<DownloadProgressState?> = _downloadProgress.asStateFlow()

  private val _snackbarMessage = MutableStateFlow<String?>(null)
  val snackbarMessage: StateFlow<String?> = _snackbarMessage.asStateFlow()

  // App self-update via GitHub Releases
  private val _configuredUpdateRepo = MutableStateFlow(updateManager?.getConfiguredRepo().orEmpty())
  val configuredUpdateRepo: StateFlow<String> = _configuredUpdateRepo.asStateFlow()

  private val _appUpdateState = MutableStateFlow<AppUpdateState>(AppUpdateState.Idle)
  val appUpdateState: StateFlow<AppUpdateState> = _appUpdateState.asStateFlow()

  private val _pendingInstallApk = MutableStateFlow<File?>(null)
  val pendingInstallApk: StateFlow<File?> = _pendingInstallApk.asStateFlow()

  private val _pendingShareApk = MutableStateFlow<File?>(null)
  val pendingShareApk: StateFlow<File?> = _pendingShareApk.asStateFlow()

  private val _updateBannerDismissed = MutableStateFlow(false)
  val updateBannerDismissed: StateFlow<Boolean> = _updateBannerDismissed.asStateFlow()

  // In-app Google Drive browser state
  private val _driveAccessToken = MutableStateFlow(DriveTokenCache.accessToken)
  val driveAccessToken: StateFlow<String?> = _driveAccessToken.asStateFlow()

  private val _driveBrowseScope = MutableStateFlow(DriveBrowseScope.MY_DRIVE)
  val driveBrowseScope: StateFlow<DriveBrowseScope> = _driveBrowseScope.asStateFlow()

  private val _driveBreadcrumbs =
    MutableStateFlow(listOf(DriveBreadcrumb(folderId = "root", title = DriveBrowseScope.MY_DRIVE.label)))
  val driveBreadcrumbs: StateFlow<List<DriveBreadcrumb>> = _driveBreadcrumbs.asStateFlow()

  private val _driveFiles = MutableStateFlow<List<DriveFileItem>>(emptyList())
  val driveFiles: StateFlow<List<DriveFileItem>> = _driveFiles.asStateFlow()

  private val _driveSearchQuery = MutableStateFlow("")
  val driveSearchQuery: StateFlow<String> = _driveSearchQuery.asStateFlow()

  private val _isLoadingDrive = MutableStateFlow(false)
  val isLoadingDrive: StateFlow<Boolean> = _isLoadingDrive.asStateFlow()

  private val _driveError = MutableStateFlow<String?>(null)
  val driveError: StateFlow<String?> = _driveError.asStateFlow()

  // Online catalog & leaderboard (Cloudflare Workers + D1 API)
  private val _newStoriesState =
    MutableStateFlow<RemoteListState<StoryItem>>(RemoteListState.Loading)
  val newStoriesState: StateFlow<RemoteListState<StoryItem>> = _newStoriesState.asStateFlow()
  private var hasAttemptedNewStoriesLoad = false

  private val _storyRankPeriod = MutableStateFlow(StoryRankPeriod.WEEK)
  val storyRankPeriod: StateFlow<StoryRankPeriod> = _storyRankPeriod.asStateFlow()

  private val _storyRankState =
    MutableStateFlow<RemoteListState<StoryItem>>(RemoteListState.Loading)
  val storyRankState: StateFlow<RemoteListState<StoryItem>> = _storyRankState.asStateFlow()

  private val _userRankState =
    MutableStateFlow<RemoteListState<UserRankItem>>(RemoteListState.Loading)
  val userRankState: StateFlow<RemoteListState<UserRankItem>> = _userRankState.asStateFlow()
  private var hasAttemptedRankLoad = false

  private val _openingOnlineStoryId = MutableStateFlow<Int?>(null)
  val openingOnlineStoryId: StateFlow<Int?> = _openingOnlineStoryId.asStateFlow()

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

  private val cloudBooksState: StateFlow<Result<List<CloudBook>>?> =
    repository
      .observeBooks(currentUserId)
      .map<List<CloudBook>, Result<List<CloudBook>>?> { Result.success(it) }
      .catch { error ->
        val firestoreError =
          generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) throw error
        emit(Result.failure(firestoreError ?: error))
      }
      .stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = null,
      )

  val libraryState: StateFlow<LibraryUiState> =
    combine(
      cloudBooksState,
      _localIndexRefresh,
      _onlineCacheIndexRefresh,
      _searchQuery,
      _selectedFilter,
    ) { cloudResult, offlineMap, onlineCacheMap, query, filter ->
      if (cloudResult == null) {
        return@combine LibraryUiState.Loading
      }
      cloudResult.fold(
        onSuccess = { cloudBooks ->
          val merged =
            cloudBooks
              .map { book ->
                val offlineEntry = offlineMap[book.fileHash]
                val cacheEntry = onlineCacheMap[book.fileHash]
                LibraryBookUi(
                  cloud = book,
                  localPath = offlineEntry?.localFilePath,
                  cachedPath = cacheEntry?.localFilePath,
                  coverPath = offlineEntry?.coverImagePath ?: cacheEntry?.coverImagePath,
                )
              }
              .filter { item -> matchesFilter(item.cloud, filter) }
              .filter { item ->
                if (query.isBlank()) true
                else {
                  val q = query.trim().lowercase()
                  item.cloud.title.lowercase().contains(q) ||
                    item.cloud.author.lowercase().contains(q) ||
                    item.cloud.fileName.lowercase().contains(q)
                }
              }
          LibraryUiState.Success(merged)
        },
        onFailure = { err ->
          LibraryUiState.Error(err.localizedMessage ?: "Không thể tải tủ sách từ đám mây.")
        },
      )
    }.stateIn(
      scope = viewModelScope,
      started = SharingStarted.WhileSubscribed(5000L),
      initialValue = LibraryUiState.Loading,
    )

  fun refreshStorageAndIndices() {
    _localIndexRefresh.value = storageManager.getLocalEntries()
    _onlineCacheIndexRefresh.value = storageManager.getOnlineCacheEntries()
    _storageStats.value = storageManager.getStorageStats()
  }

  fun setSearchQuery(query: String) {
    _searchQuery.value = query
  }

  fun setFilter(filter: LibraryFilter) {
    _selectedFilter.value = filter
  }

  fun clearSnackbar() {
    _snackbarMessage.value = null
  }

  fun showMessage(message: String) {
    _snackbarMessage.value = message
  }

  fun importUris(uris: List<Uri>, onOpenBook: ((String) -> Unit)? = null) {
    if (uris.isEmpty()) return
    viewModelScope.launch {
      _isImporting.value = true
      var importedCount = 0
      var lastImportedBookId: String? = null
      try {
        for (uri in uris) {
          val meta = storageManager.importUri(uri)
          val res = repository.upsertBookOnImport(currentUserId, meta)
          res.onSuccess { bookId ->
            importedCount++
            lastImportedBookId = bookId
          }.onFailure { err ->
            _snackbarMessage.value =
              "Đã lưu tệp trên máy nhưng lỗi đồng bộ: ${err.localizedMessage ?: "Lỗi mạng"}"
          }
        }
        refreshStorageAndIndices()
        if (importedCount > 0) {
          _snackbarMessage.value =
            when {
              importedCount == 1 && isGuestMode -> "Đã thêm truyện vào tủ sách trên máy."
              importedCount == 1 -> "Đã thêm truyện vào tủ sách và đồng bộ đám mây."
              else -> "Đã thêm $importedCount truyện vào tủ sách."
            }
          if (uris.size == 1 && lastImportedBookId != null) {
            onOpenBook?.invoke(lastImportedBookId!!)
          }
        }
      } catch (e: CancellationException) {
        throw e
      } catch (e: Exception) {
        _snackbarMessage.value = e.localizedMessage ?: "Không thể đọc tệp đã chọn."
      } finally {
        _isImporting.value = false
      }
    }
  }

  fun relinkBookFromUri(bookId: String, uri: Uri, onReadyToOpen: (String) -> Unit) {
    viewModelScope.launch {
      _isImporting.value = true
      try {
        val meta = storageManager.importUri(uri)
        finalizeImportedMetadata(meta = meta, relinkBookId = bookId, onBookReady = onReadyToOpen)
      } catch (e: CancellationException) {
        throw e
      } catch (e: Exception) {
        _snackbarMessage.value = e.localizedMessage ?: "Không thể gắn lại tệp."
      } finally {
        _isImporting.value = false
      }
    }
  }

  // --- Google Drive In-App Browser & Online-First Reading ---

  fun onDriveTokenAcquired(token: String) {
    DriveTokenCache.accessToken = token
    _driveAccessToken.value = token
    _driveError.value = null
    refreshDriveFolder()
  }

  fun clearDriveAuthError() {
    _driveError.value = null
  }

  fun setDriveError(message: String) {
    _driveError.value = message
  }

  fun setDriveSearchQuery(query: String) {
    _driveSearchQuery.value = query
  }

  fun setDriveBrowseScope(scope: DriveBrowseScope) {
    _driveBrowseScope.value = scope
    _driveSearchQuery.value = ""
    _driveBreadcrumbs.value = listOf(DriveBreadcrumb(folderId = "root", title = scope.label))
    refreshDriveFolder()
  }

  fun refreshDriveFolder() {
    val token = _driveAccessToken.value ?: DriveTokenCache.accessToken ?: return
    val folderId = _driveBreadcrumbs.value.lastOrNull()?.folderId ?: "root"
    val query = _driveSearchQuery.value
    val scope = _driveBrowseScope.value
    viewModelScope.launch {
      _isLoadingDrive.value = true
      _driveError.value = null
      try {
        _driveFiles.value =
          driveClient.listFiles(
            accessToken = token,
            folderId = folderId,
            searchQuery = query,
            browseScope = scope,
          )
      } catch (e: CancellationException) {
        throw e
      } catch (e: GoogleDriveUnauthorizedException) {
        DriveTokenCache.clear()
        _driveAccessToken.value = null
        _driveFiles.value = emptyList()
        _driveError.value = e.localizedMessage
      } catch (e: Exception) {
        _driveError.value = e.localizedMessage ?: "Không thể tải thư mục Google Drive."
      } finally {
        _isLoadingDrive.value = false
      }
    }
  }

  fun openDriveFolder(folder: DriveFileItem) {
    if (!folder.isFolder) return
    _driveSearchQuery.value = ""
    _driveBreadcrumbs.value = _driveBreadcrumbs.value + DriveBreadcrumb(folder.id, folder.name)
    refreshDriveFolder()
  }

  fun navigateDriveBreadcrumb(index: Int) {
    val current = _driveBreadcrumbs.value
    if (index !in current.indices) return
    _driveSearchQuery.value = ""
    _driveBreadcrumbs.value = current.subList(0, index + 1)
    refreshDriveFolder()
  }

  /**
   * Default action when tapping a file in Google Drive Browser:
   * Instant zero-download registration into bookshelf so the user can read directly online,
   * and optionally download offline later whenever needed.
   */
  fun addDriveBookOnlineAndOpen(
    item: DriveFileItem,
    relinkBookId: String? = null,
    onBookReady: (String) -> Unit,
  ) {
    if (relinkBookId != null) {
      downloadAndImportDriveFile(item = item, relinkBookId = relinkBookId, onBookReady = onBookReady)
      return
    }
    viewModelScope.launch {
      _isImporting.value = true
      _driveError.value = null
      try {
        val fileHash = "drive_${item.effectiveId}"
        val fileName =
          if (item.isGoogleDoc && !item.name.endsWith(".docx", ignoreCase = true)) "${item.name}.docx"
          else item.name
        val cleanTitle =
          fileName
            .substringBeforeLast('.')
            .replace('_', ' ')
            .replace('-', ' ')
            .trim()
            .ifBlank { item.name }
            .take(180)
        val format = item.format ?: BookFormat.EPUB

        repository
          .upsertOnlineBook(
            userId = currentUserId,
            title = cleanTitle,
            format = format,
            fileName = fileName,
            fileHash = fileHash,
            fileSizeBytes = item.sizeBytes,
            sourceType = BookSourceType.DRIVE_FILE,
            driveFileId = item.effectiveId,
            sourceUrl = "",
            googleDoc = item.isGoogleDoc,
          )
          .onSuccess { bookId ->
            _snackbarMessage.value = "Đã thêm “$cleanTitle” (Đọc Online trên Drive)."
            onBookReady(bookId)
          }
          .onFailure { err ->
            val msg = err.localizedMessage ?: "Không thể thêm truyện từ Google Drive."
            _driveError.value = msg
            _snackbarMessage.value = msg
          }
      } catch (e: CancellationException) {
        throw e
      } catch (e: Exception) {
        val msg = e.localizedMessage ?: "Không thể thêm tệp Google Drive."
        _driveError.value = msg
        _snackbarMessage.value = msg
      } finally {
        _isImporting.value = false
      }
    }
  }

  /**
   * Explicit Offline download from Google Drive Browser (secondary button or relink).
   */
  fun downloadAndImportDriveFile(
    item: DriveFileItem,
    relinkBookId: String? = null,
    onBookReady: (String) -> Unit,
  ) {
    val token = _driveAccessToken.value ?: DriveTokenCache.accessToken
    if (token.isNullOrBlank()) {
      _driveError.value = "Vui lòng cấp quyền Google Drive trước khi tải tệp."
      return
    }
    viewModelScope.launch {
      _isImporting.value = true
      _driveError.value = null
      _downloadProgress.value = DownloadProgressState(item.name, 0L, item.sizeBytes)
      try {
        val payload =
          driveClient.downloadDriveItem(
            accessToken = token,
            item = item,
            stagingFileFactory = storageManager::createStagingFile,
            onProgress = { read, total ->
              _downloadProgress.value = DownloadProgressState(item.name, read, total)
            },
          )
        try {
          val meta =
            storageManager.importLocalFile(
              stagedFile = payload.stagedFile,
              displayName = payload.displayName,
              preferredFileHash = "drive_${item.effectiveId}",
              saveOffline = true,
              sourceType = BookSourceType.DRIVE_FILE,
              driveFileId = item.effectiveId,
              sourceUrl = "",
              googleDoc = item.isGoogleDoc,
            )
          finalizeImportedMetadata(meta = meta, relinkBookId = relinkBookId, onBookReady = onBookReady)
        } finally {
          payload.stagedFile.delete()
        }
      } catch (e: CancellationException) {
        throw e
      } catch (e: GoogleDriveUnauthorizedException) {
        DriveTokenCache.clear()
        _driveAccessToken.value = null
        _driveError.value = e.localizedMessage
      } catch (e: Exception) {
        val msg = e.localizedMessage ?: "Không thể tải tệp từ Google Drive."
        _driveError.value = msg
        _snackbarMessage.value = msg
      } finally {
        _downloadProgress.value = null
        _isImporting.value = false
      }
    }
  }

  /**
   * Adds a shared Drive link / direct URL either online-only (default, instant) or saving offline immediately.
   */
  fun importFromDriveLink(
    rawUrl: String,
    saveOfflineImmediately: Boolean = false,
    relinkBookId: String? = null,
    onBookReady: (String) -> Unit,
  ) {
    viewModelScope.launch {
      _isImporting.value = true
      try {
        val token = _driveAccessToken.value ?: DriveTokenCache.accessToken
        if (!saveOfflineImmediately && relinkBookId == null) {
          val desc = driveClient.inspectOnlineLink(rawUrl = rawUrl, accessToken = token)
          val fileHash =
            if (desc.driveFileId.isNotBlank()) "drive_${desc.driveFileId}"
            else "url_${BookStorageManager.hashString(desc.sourceUrl).take(24)}"
          val sourceType =
            if (desc.driveFileId.isNotBlank()) BookSourceType.DRIVE_FILE else BookSourceType.URL_LINK

          repository
            .upsertOnlineBook(
              userId = currentUserId,
              title = desc.title,
              format = desc.format,
              fileName = desc.fileName,
              fileHash = fileHash,
              fileSizeBytes = desc.sizeBytes,
              sourceType = sourceType,
              driveFileId = desc.driveFileId,
              sourceUrl = desc.sourceUrl,
              googleDoc = desc.googleDoc,
            )
            .onSuccess { bookId ->
              _snackbarMessage.value = "Đã thêm “${desc.title}” (Đọc Online từ liên kết)."
              onBookReady(bookId)
            }
            .onFailure { err ->
              _snackbarMessage.value = err.localizedMessage ?: "Không thể lưu liên kết truyện."
            }
        } else {
          _downloadProgress.value = DownloadProgressState("Đang tải từ liên kết…", 0L, 0L)
          val payload =
            driveClient.downloadFromShareLinkOrUrl(
              rawUrl = rawUrl,
              accessToken = token,
              stagingFileFactory = storageManager::createStagingFile,
              onProgress = { read, total ->
                _downloadProgress.value = DownloadProgressState("Đang tải từ liên kết…", read, total)
              },
            )
          try {
            val meta =
              storageManager.importLocalFile(
                stagedFile = payload.stagedFile,
                displayName = payload.displayName,
                saveOffline = true,
                sourceType = BookSourceType.URL_LINK,
                sourceUrl = rawUrl.trim(),
              )
            finalizeImportedMetadata(meta = meta, relinkBookId = relinkBookId, onBookReady = onBookReady)
          } finally {
            payload.stagedFile.delete()
          }
        }
      } catch (e: CancellationException) {
        throw e
      } catch (e: Exception) {
        _snackbarMessage.value = e.localizedMessage ?: "Không thể tải truyện từ liên kết."
      } finally {
        _downloadProgress.value = null
        _isImporting.value = false
      }
    }
  }

  /**
   * Downloads or promotes an Online Drive/URL book into permanent Offline storage on demand.
   */
  fun downloadBookForOffline(book: CloudBook, onNeedDriveAuth: () -> Unit = {}) {
    viewModelScope.launch {
      // 1. Instant promotion from recent online cache if present (zero network!)
      val promoted = storageManager.promoteOnlineCacheToOffline(book.fileHash)
      if (promoted != null) {
        refreshStorageAndIndices()
        _snackbarMessage.value = "Đã chuyển “${book.title}” sang Offline tức thì."
        return@launch
      }

      if (!book.canFetchOnline) {
        _snackbarMessage.value = "Truyện này chưa có liên kết Drive/URL. Hãy gắn lại tệp từ máy."
        return@launch
      }

      _isImporting.value = true
      _downloadProgress.value = DownloadProgressState(book.title, 0L, book.fileSizeBytes)
      try {
        val token = _driveAccessToken.value ?: DriveTokenCache.accessToken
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
                onProgress = { read, total ->
                  _downloadProgress.value = DownloadProgressState(book.title, read, total)
                },
              )
            book.sourceUrl.isNotBlank() ->
              driveClient.downloadFromShareLinkOrUrl(
                rawUrl = book.sourceUrl,
                accessToken = token,
                stagingFileFactory = storageManager::createStagingFile,
                onProgress = { read, total ->
                  _downloadProgress.value = DownloadProgressState(book.title, read, total)
                },
              )
            else -> {
              onNeedDriveAuth()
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
          refreshStorageAndIndices()
          _snackbarMessage.value = "Đã tải “${book.title}” về máy để đọc Offline."
        } finally {
          payload.stagedFile.delete()
        }
      } catch (e: CancellationException) {
        throw e
      } catch (e: GoogleDriveUnauthorizedException) {
        DriveTokenCache.clear()
        _driveAccessToken.value = null
        _snackbarMessage.value = e.localizedMessage
        onNeedDriveAuth()
      } catch (e: Exception) {
        _snackbarMessage.value = e.localizedMessage ?: "Không thể tải bản Offline."
      } finally {
        _downloadProgress.value = null
        _isImporting.value = false
      }
    }
  }

  fun removeOfflineCopy(book: CloudBook) {
    viewModelScope.launch {
      storageManager.removeOfflineCopy(book.fileHash)
      refreshStorageAndIndices()
      _snackbarMessage.value =
        if (book.canFetchOnline) {
          "Đã xóa bản Offline của “${book.title}”. Bạn vẫn có thể đọc Online bất kỳ lúc nào."
        } else {
          "Đã xóa tệp khỏi bộ nhớ máy (vẫn giữ thông tin trong tủ sách)."
        }
    }
  }

  fun clearOnlineCache() {
    viewModelScope.launch {
      storageManager.clearOnlineCache()
      updateManager?.clearCachedUpdates()
      refreshStorageAndIndices()
      _snackbarMessage.value = "Đã dọn sạch bộ nhớ đệm đọc Online và tệp cài đặt tạm."
    }
  }

  // --- App Self-Update via GitHub Releases ---

  fun saveUpdateRepo(rawInput: String) {
    val manager = updateManager ?: return
    val normalized = manager.setConfiguredRepo(rawInput)
    _configuredUpdateRepo.value = normalized
    if (normalized.isNotBlank()) {
      checkForUpdates(manual = true)
    } else {
      _appUpdateState.value = AppUpdateState.Idle
    }
  }

  fun autoCheckForUpdatesIfNeeded() {
    val manager = updateManager ?: return
    if (!manager.shouldAutoCheck()) return
    checkForUpdates(manual = false)
  }

  fun checkForUpdates(manual: Boolean = true) {
    val manager = updateManager ?: return
    val repo = manager.getConfiguredRepo()
    if (repo.isBlank()) {
      if (manual) {
        _appUpdateState.value =
          AppUpdateState.Error("Chưa cấu hình GitHub repository (dạng owner/repo).")
      }
      return
    }
    if (_appUpdateState.value is AppUpdateState.Checking ||
      _appUpdateState.value is AppUpdateState.Downloading
    ) {
      return
    }
    viewModelScope.launch {
      _appUpdateState.value = AppUpdateState.Checking
      try {
        when (val result = manager.checkForUpdate(repo)) {
          is AppUpdateCheckResult.UpdateAvailable -> {
            _updateBannerDismissed.value = false
            _appUpdateState.value =
              AppUpdateState.UpdateAvailable(
                info = result.info,
                alreadyDownloaded = result.alreadyDownloaded,
              )
          }
          is AppUpdateCheckResult.UpToDate -> {
            _appUpdateState.value =
              if (manual) {
                AppUpdateState.UpToDate(result.currentVersionName, result.currentVersionCode)
              } else {
                AppUpdateState.Idle
              }
          }
        }
      } catch (e: CancellationException) {
        throw e
      } catch (e: Exception) {
        _appUpdateState.value =
          if (manual) {
            AppUpdateState.Error(e.localizedMessage ?: "Không thể kiểm tra bản cập nhật.")
          } else {
            AppUpdateState.Idle
          }
      }
    }
  }

  fun downloadAndInstallUpdate(info: ReleaseUpdateInfo) {
    val manager = updateManager ?: return
    viewModelScope.launch {
      _appUpdateState.value = AppUpdateState.Downloading(info, 0L, info.sizeBytes)
      try {
        val apkFile =
          manager.downloadOrReuseApk(info) { read, total ->
            _appUpdateState.value = AppUpdateState.Downloading(info, read, total)
          }
        refreshStorageAndIndices()
        if (manager.canInstallPackages()) {
          _appUpdateState.value = AppUpdateState.ReadyToInstall(info, apkFile)
          _pendingInstallApk.value = apkFile
        } else {
          _appUpdateState.value = AppUpdateState.NeedsInstallPermission(info, apkFile)
        }
      } catch (e: CancellationException) {
        throw e
      } catch (e: Exception) {
        _appUpdateState.value =
          AppUpdateState.Error(e.localizedMessage ?: "Không thể tải tệp APK cập nhật.")
      }
    }
  }

  fun onInstallPermissionReturned() {
    val manager = updateManager ?: return
    val current = _appUpdateState.value
    val (info, apkFile) =
      when (current) {
        is AppUpdateState.NeedsInstallPermission -> current.info to current.apkFile
        is AppUpdateState.ReadyToInstall -> current.info to current.apkFile
        else -> return
      }
    if (manager.canInstallPackages()) {
      _appUpdateState.value = AppUpdateState.ReadyToInstall(info, apkFile)
      _pendingInstallApk.value = apkFile
    } else {
      _snackbarMessage.value = "Bạn cần bật \"Cho phép từ nguồn này\" để cài đè bản mới."
    }
  }

  fun triggerInstallNow(info: ReleaseUpdateInfo, apkFile: File) {
    val manager = updateManager ?: return
    if (manager.canInstallPackages()) {
      _appUpdateState.value = AppUpdateState.ReadyToInstall(info, apkFile)
      _pendingInstallApk.value = apkFile
    } else {
      _appUpdateState.value = AppUpdateState.NeedsInstallPermission(info, apkFile)
    }
  }

  fun consumePendingInstallApk() {
    _pendingInstallApk.value = null
  }

  fun shareInstalledApk() {
    val manager = updateManager ?: return
    viewModelScope.launch {
      try {
        val file = manager.prepareSelfApkForShare()
        refreshStorageAndIndices()
        _pendingShareApk.value = file
      } catch (e: CancellationException) {
        throw e
      } catch (e: Exception) {
        _snackbarMessage.value = e.localizedMessage ?: "Không thể chuẩn bị tệp APK để chia sẻ."
      }
    }
  }

  fun consumePendingShareApk() {
    _pendingShareApk.value = null
  }

  fun dismissUpdateBanner() {
    _updateBannerDismissed.value = true
  }

  fun clearAllOfflineFiles() {
    viewModelScope.launch {
      storageManager.clearAllOfflineFiles()
      refreshStorageAndIndices()
      _snackbarMessage.value = "Đã xóa toàn bộ bản tải Offline (vẫn giữ tủ sách & dấu trang)."
    }
  }

  private suspend fun finalizeImportedMetadata(
    meta: ParsedBookMetadata,
    relinkBookId: String?,
    onBookReady: (String) -> Unit,
  ) {
    refreshStorageAndIndices()
    if (relinkBookId != null) {
      repository
        .relinkBookMetadata(currentUserId, relinkBookId, meta)
        .onSuccess {
          _snackbarMessage.value = "Đã tải tệp “${meta.title}” về máy."
          onBookReady(relinkBookId)
        }
        .onFailure { err ->
          _snackbarMessage.value = err.localizedMessage ?: "Không thể cập nhật tệp."
        }
    } else {
      repository
        .upsertBookOnImport(currentUserId, meta)
        .onSuccess { bookId ->
          _snackbarMessage.value =
            if (isGuestMode) "Đã lưu “${meta.title}” trên máy."
            else "Đã lưu Offline và đồng bộ “${meta.title}”."
          onBookReady(bookId)
        }
        .onFailure { err ->
          _snackbarMessage.value =
            "Đã lưu tệp trên máy nhưng lỗi đồng bộ: ${err.localizedMessage ?: "Lỗi mạng"}"
        }
    }
  }

  fun toggleFavorite(book: CloudBook) {
    viewModelScope.launch {
      repository.toggleFavorite(currentUserId, book.id, !book.favorite).onFailure { err ->
        _snackbarMessage.value = err.localizedMessage ?: "Không thể cập nhật yêu thích."
      }
    }
  }

  fun renameBook(bookId: String, newTitle: String, newAuthor: String) {
    viewModelScope.launch {
      repository.renameBook(currentUserId, bookId, newTitle, newAuthor)
        .onSuccess { _snackbarMessage.value = "Đã cập nhật thông tin truyện." }
        .onFailure { err ->
          _snackbarMessage.value = err.localizedMessage ?: "Không thể đổi tên truyện."
        }
    }
  }

  fun deleteBook(book: CloudBook) {
    viewModelScope.launch {
      repository.deleteBook(currentUserId, book.id)
        .onSuccess {
          storageManager.removeLocalEntry(book.fileHash)
          refreshStorageAndIndices()
          _snackbarMessage.value = "Đã xóa “${book.title}”."
        }
        .onFailure { err ->
          _snackbarMessage.value = err.localizedMessage ?: "Không thể xóa truyện."
        }
    }
  }

  fun toggleGlobalNightMode() {
    val prefs = readerPreferences.value
    val nextMode =
      if (prefs.parsedThemeMode.isNight) ReaderThemeMode.WARM_PAPER else ReaderThemeMode.NIGHT
    viewModelScope.launch {
      repository.saveReaderPreferences(
        userId = currentUserId,
        themeMode = nextMode,
        fontFamily = prefs.parsedFontFamily,
        fontSizeSp = prefs.fontSizeSp.toInt(),
        lineHeightPercent = prefs.lineHeightPercent.toInt(),
        horizontalMarginDp = prefs.horizontalMarginDp.toInt(),
        warmFilterPercent = prefs.warmFilterPercent.toInt(),
      )
    }
  }

  // --- Online Catalog (Truyện Mới), Leaderboard (Đua Rank) & View Tracking ---

  fun ensureNewStoriesLoaded() {
    if (!hasAttemptedNewStoriesLoad) {
      loadNewStories()
    }
  }

  fun loadNewStories(limit: Int = 30) {
    hasAttemptedNewStoriesLoad = true
    viewModelScope.launch {
      _newStoriesState.value = RemoteListState.Loading
      try {
        val response = apiService.getNewStories(limit = limit)
        if (response.success) {
          _newStoriesState.value = RemoteListState.Success(response.data)
        } else {
          _newStoriesState.value = RemoteListState.Error("Không thể tải danh sách truyện mới.")
        }
      } catch (e: CancellationException) {
        throw e
      } catch (e: Exception) {
        _newStoriesState.value =
          RemoteListState.Error(e.localizedMessage ?: "Không thể kết nối máy chủ truyện mới.")
      }
    }
  }

  fun ensureRankTabLoaded() {
    if (!hasAttemptedRankLoad) {
      refreshRankTab()
    }
  }

  fun setStoryRankPeriod(period: StoryRankPeriod) {
    if (_storyRankPeriod.value == period && _storyRankState.value is RemoteListState.Success) {
      return
    }
    _storyRankPeriod.value = period
    loadStoryRank(period)
  }

  fun refreshRankTab() {
    hasAttemptedRankLoad = true
    loadStoryRank(_storyRankPeriod.value)
    loadUserRank()
  }

  fun loadStoryRank(period: StoryRankPeriod = _storyRankPeriod.value) {
    hasAttemptedRankLoad = true
    viewModelScope.launch {
      _storyRankState.value = RemoteListState.Loading
      try {
        val response = apiService.getStoryRank(type = period.apiValue)
        if (response.success) {
          _storyRankState.value = RemoteListState.Success(response.data)
        } else {
          _storyRankState.value = RemoteListState.Error("Không thể tải bảng xếp hạng truyện.")
        }
      } catch (e: CancellationException) {
        throw e
      } catch (e: Exception) {
        _storyRankState.value =
          RemoteListState.Error(e.localizedMessage ?: "Không thể tải bảng xếp hạng truyện.")
      }
    }
  }

  fun loadUserRank() {
    hasAttemptedRankLoad = true
    viewModelScope.launch {
      _userRankState.value = RemoteListState.Loading
      try {
        val response = apiService.getUserRank()
        if (response.success) {
          _userRankState.value = RemoteListState.Success(response.data)
        } else {
          _userRankState.value = RemoteListState.Error("Không thể tải bảng xếp hạng độc giả.")
        }
      } catch (e: CancellationException) {
        throw e
      } catch (e: Exception) {
        _userRankState.value =
          RemoteListState.Error(e.localizedMessage ?: "Không thể tải bảng xếp hạng độc giả.")
      }
    }
  }

  fun refreshUserRankIfLoaded() {
    if (!hasAttemptedRankLoad) return
    viewModelScope.launch {
      runCatching { apiService.getUserRank() }
        .onSuccess { response ->
          if (response.success) {
            _userRankState.value = RemoteListState.Success(response.data)
          }
        }
    }
  }

  fun openOnlineStory(story: StoryItem, onBookReady: (String) -> Unit) {
    val cleanUrl = story.file_url.trim()
    if (!cleanUrl.startsWith("https://", ignoreCase = true) &&
      !cleanUrl.startsWith("http://", ignoreCase = true)
    ) {
      _snackbarMessage.value = "Liên kết tệp truyện chưa hợp lệ."
      return
    }
    if (_openingOnlineStoryId.value != null) return

    // Record view & award +1 rank point in background
    recordStoryViewAsync(story.id)

    viewModelScope.launch {
      _openingOnlineStoryId.value = story.id
      try {
        val token = _driveAccessToken.value ?: DriveTokenCache.accessToken
        val inspected =
          runCatching {
            driveClient.inspectOnlineLink(rawUrl = cleanUrl, accessToken = token)
          }.getOrNull()

        val fallbackName =
          cleanUrl.substringBefore('?').substringAfterLast('/').takeIf { it.isNotBlank() }
            ?: "${story.title}.epub"
        val fallbackExt = fallbackName.substringAfterLast('.', "").lowercase()
        val fallbackFormat = BookFormat.fromExtension(fallbackExt) ?: BookFormat.EPUB

        val fileName = inspected?.fileName ?: fallbackName
        val format = inspected?.format ?: fallbackFormat
        val driveFileId = inspected?.driveFileId.orEmpty()
        val sourceUrl = inspected?.sourceUrl ?: cleanUrl
        val googleDoc = inspected?.googleDoc ?: false
        val sizeBytes = inspected?.sizeBytes ?: 0L
        val fileHash =
          if (driveFileId.isNotBlank()) "drive_$driveFileId"
          else "story_${story.id}_${BookStorageManager.hashString(sourceUrl).take(18)}"
        val sourceType =
          if (driveFileId.isNotBlank()) BookSourceType.DRIVE_FILE else BookSourceType.URL_LINK

        repository
          .upsertOnlineBook(
            userId = currentUserId,
            title = story.title,
            author = story.author.orEmpty(),
            format = format,
            fileName = fileName,
            fileHash = fileHash,
            fileSizeBytes = sizeBytes,
            sourceType = sourceType,
            driveFileId = driveFileId,
            sourceUrl = sourceUrl,
            googleDoc = googleDoc,
          )
          .onSuccess { bookId ->
            onBookReady(bookId)
          }
          .onFailure { err ->
            _snackbarMessage.value = err.localizedMessage ?: "Không thể mở truyện trực tuyến."
          }
      } catch (e: CancellationException) {
        throw e
      } catch (e: Exception) {
        _snackbarMessage.value = e.localizedMessage ?: "Không thể mở truyện trực tuyến."
      } finally {
        _openingOnlineStoryId.value = null
      }
    }
  }

  private fun recordStoryViewAsync(storyId: Int) {
    val uid = activeUserUidForApi
    incrementLocalStoryViews(storyId, uid)
    viewModelScope.launch(Dispatchers.IO) {
      runCatching {
        apiService.recordStoryView(ViewBody(story_id = storyId, uid = uid))
      }
    }
  }

  private fun incrementLocalStoryViews(storyId: Int, uid: String?) {
    val newState = _newStoriesState.value
    if (newState is RemoteListState.Success) {
      _newStoriesState.value =
        RemoteListState.Success(
          newState.items.map { item ->
            if (item.id == storyId) item.copy(total_views = item.total_views + 1) else item
          }
        )
    }
    val rankState = _storyRankState.value
    if (rankState is RemoteListState.Success) {
      _storyRankState.value =
        RemoteListState.Success(
          rankState.items.map { item ->
            if (item.id == storyId) {
              item.copy(
                total_views = item.total_views + 1,
                period_views = item.period_views + 1,
              )
            } else {
              item
            }
          }
        )
    }
    if (!uid.isNullOrBlank()) {
      val readerState = _userRankState.value
      if (readerState is RemoteListState.Success) {
        _userRankState.value =
          RemoteListState.Success(
            readerState.items
              .map { reader ->
                if (reader.uid == uid) reader.copy(points = reader.points + 1) else reader
              }
              .sortedByDescending { it.points }
          )
      }
    }
  }

  private fun matchesFilter(book: CloudBook, filter: LibraryFilter): Boolean =
    when (filter) {
      LibraryFilter.ALL -> true
      LibraryFilter.FAVORITES -> book.favorite
      LibraryFilter.EPUB -> book.bookFormat == BookFormat.EPUB
      LibraryFilter.MOBI -> book.bookFormat == BookFormat.MOBI || book.bookFormat == BookFormat.AZW3
      LibraryFilter.PDF -> book.bookFormat == BookFormat.PDF
      LibraryFilter.WORD -> book.bookFormat == BookFormat.DOCX || book.bookFormat == BookFormat.DOC
      LibraryFilter.ARCHIVE -> book.bookFormat.isArchive
      LibraryFilter.TEXT -> book.bookFormat == BookFormat.TXT || book.bookFormat == BookFormat.HTML
    }
}
