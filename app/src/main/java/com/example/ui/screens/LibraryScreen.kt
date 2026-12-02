package com.example.ui.screens

import android.app.Activity
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoStories
import androidx.compose.material.icons.outlined.Bookmarks
import androidx.compose.material.icons.outlined.EmojiEvents
import androidx.compose.material.icons.rounded.AccountCircle
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoStories
import androidx.compose.material.icons.rounded.Bookmarks
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.drive.DriveAuthHelper
import com.example.drive.DriveTokenCache
import com.example.model.CloudBook
import com.example.ui.auth.createLegacyGoogleSignInIntent
import com.example.ui.auth.handleLegacyGoogleSignInResult
import com.example.ui.auth.onGoogleSignInClicked
import com.example.ui.auth.signOutUser
import com.example.ui.components.AccountProfileSheet
import com.example.ui.components.AppUpdateSheet
import com.example.ui.components.BookShelfItemCard
import com.example.ui.components.ContinueReadingHeroCard
import com.example.ui.components.DriveLinkImportDialog
import com.example.ui.components.EmptyLibraryState
import com.example.ui.components.GoogleDriveBrowserSheet
import com.example.ui.components.ImportSourceSheet
import com.example.ui.components.NewStoriesTabContent
import com.example.ui.components.RankLeaderboardTabContent
import com.example.ui.components.RenameBookDialog
import com.example.ui.components.formatBytes
import com.example.ui.theme.LocalReaderPalette
import com.example.update.AppUpdateManager
import com.example.viewmodel.AppUpdateState
import com.example.viewmodel.LibraryFilter
import com.example.viewmodel.LibraryTab
import com.example.viewmodel.LibraryUiState
import com.example.viewmodel.LibraryViewModel
import com.google.firebase.auth.FirebaseUser
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LibraryScreen(
  viewModel: LibraryViewModel,
  currentUser: FirebaseUser?,
  openDriveOnStart: Boolean = false,
  onConsumeOpenDriveOnStart: () -> Unit = {},
  onPrepareDriveAfterSignIn: () -> Unit = {},
  onSignedOut: () -> Unit = {},
  onOpenBook: (String) -> Unit,
) {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  val credentialManager = remember(context) { CredentialManager.create(context) }
  val updateManager = remember(context) { AppUpdateManager(context.applicationContext) }
  val palette = LocalReaderPalette.current

  val libraryState by viewModel.libraryState.collectAsStateWithLifecycle()
  val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
  val selectedFilter by viewModel.selectedFilter.collectAsStateWithLifecycle()
  val isImporting by viewModel.isImporting.collectAsStateWithLifecycle()
  val downloadProgress by viewModel.downloadProgress.collectAsStateWithLifecycle()
  val storageStats by viewModel.storageStats.collectAsStateWithLifecycle()
  val snackbarMessage by viewModel.snackbarMessage.collectAsStateWithLifecycle()
  val readerPreferences by viewModel.readerPreferences.collectAsStateWithLifecycle()
  val configuredUpdateRepo by viewModel.configuredUpdateRepo.collectAsStateWithLifecycle()
  val appUpdateState by viewModel.appUpdateState.collectAsStateWithLifecycle()
  val pendingInstallApk by viewModel.pendingInstallApk.collectAsStateWithLifecycle()
  val pendingShareApk by viewModel.pendingShareApk.collectAsStateWithLifecycle()
  val updateBannerDismissed by viewModel.updateBannerDismissed.collectAsStateWithLifecycle()

  val driveAccessToken by viewModel.driveAccessToken.collectAsStateWithLifecycle()
  val driveBrowseScope by viewModel.driveBrowseScope.collectAsStateWithLifecycle()
  val driveBreadcrumbs by viewModel.driveBreadcrumbs.collectAsStateWithLifecycle()
  val driveFiles by viewModel.driveFiles.collectAsStateWithLifecycle()
  val driveSearchQuery by viewModel.driveSearchQuery.collectAsStateWithLifecycle()
  val isLoadingDrive by viewModel.isLoadingDrive.collectAsStateWithLifecycle()
  val driveError by viewModel.driveError.collectAsStateWithLifecycle()

  val newStoriesState by viewModel.newStoriesState.collectAsStateWithLifecycle()
  val storyRankPeriod by viewModel.storyRankPeriod.collectAsStateWithLifecycle()
  val storyRankState by viewModel.storyRankState.collectAsStateWithLifecycle()
  val userRankState by viewModel.userRankState.collectAsStateWithLifecycle()
  val openingOnlineStoryId by viewModel.openingOnlineStoryId.collectAsStateWithLifecycle()

  val snackbarHostState = remember { SnackbarHostState() }
  var selectedTab by remember { mutableStateOf(LibraryTab.BOOKSHELF) }
  var showAccountSheet by remember { mutableStateOf(false) }
  var showUpdateSheet by remember { mutableStateOf(false) }
  var showImportSourceSheet by remember { mutableStateOf(false) }
  var showDriveBrowserSheet by remember { mutableStateOf(false) }
  var showDriveLinkDialog by remember { mutableStateOf(false) }
  var isSigningIn by remember { mutableStateOf(false) }
  var bookToRename by remember { mutableStateOf<CloudBook?>(null) }
  var relinkTargetBookId by remember { mutableStateOf<String?>(null) }

  BackHandler(enabled = selectedTab != LibraryTab.BOOKSHELF) {
    selectedTab = LibraryTab.BOOKSHELF
  }

  LaunchedEffect(selectedTab) {
    when (selectedTab) {
      LibraryTab.NEW_STORIES -> viewModel.ensureNewStoriesLoaded()
      LibraryTab.RANK -> viewModel.ensureRankTabLoaded()
      LibraryTab.BOOKSHELF -> Unit
    }
  }

  // Android Storage Access Framework picker: surfaces Device Storage & Google Drive provider
  val multiDocPicker =
    rememberLauncherForActivityResult(
      contract = ActivityResultContracts.OpenMultipleDocuments(),
      onResult = { uris ->
        if (uris.isNotEmpty()) {
          viewModel.importUris(uris, onOpenBook = onOpenBook)
        }
      },
    )

  val relinkDocPicker =
    rememberLauncherForActivityResult(
      contract = ActivityResultContracts.OpenDocument(),
      onResult = { uri ->
        val targetId = relinkTargetBookId
        relinkTargetBookId = null
        if (uri != null && targetId != null) {
          viewModel.relinkBookFromUri(targetId, uri, onReadyToOpen = onOpenBook)
        }
      },
    )

  val driveResolutionLauncher =
    rememberLauncherForActivityResult(
      contract = ActivityResultContracts.StartIntentSenderForResult(),
      onResult = { activityResult ->
        if (activityResult.resultCode == Activity.RESULT_OK) {
          DriveAuthHelper.extractTokenFromResolutionIntent(
            context = context,
            data = activityResult.data,
            onTokenReady = viewModel::onDriveTokenAcquired,
            onError = viewModel::setDriveError,
          )
        } else {
          viewModel.setDriveError("Đã hủy cấp quyền truy cập Google Drive.")
        }
      },
    )

  val legacyDriveAuthLauncher =
    rememberLauncherForActivityResult(
      contract = ActivityResultContracts.StartActivityForResult(),
      onResult = { activityResult ->
        if (activityResult.data == null && activityResult.resultCode != Activity.RESULT_OK) {
          viewModel.setDriveError("Đã hủy cấp quyền truy cập Google Drive.")
        } else {
          DriveAuthHelper.extractTokenFromLegacyDriveIntent(
            context = context,
            data = activityResult.data,
            scope = scope,
            onTokenReady = viewModel::onDriveTokenAcquired,
            onError = viewModel::setDriveError,
          )
        }
      },
    )

  val legacySignInLauncher =
    rememberLauncherForActivityResult(
      contract = ActivityResultContracts.StartActivityForResult(),
      onResult = { activityResult ->
        if (activityResult.data == null && activityResult.resultCode != Activity.RESULT_OK) {
          isSigningIn = false
          val msg = "Đã hủy chọn tài khoản Google."
          if (showDriveBrowserSheet) viewModel.setDriveError(msg) else viewModel.showMessage(msg)
        } else {
          handleLegacyGoogleSignInResult(
            context = context,
            data = activityResult.data,
            scope = scope,
            onAuthSuccess = {
              isSigningIn = false
              showAccountSheet = false
              DriveTokenCache.accessToken?.let(viewModel::onDriveTokenAcquired)
            },
            onAuthError = { msg ->
              isSigningIn = false
              if (showDriveBrowserSheet) viewModel.setDriveError(msg) else viewModel.showMessage(msg)
            },
            onAuthCancelled = {
              isSigningIn = false
              val msg = "Đã hủy chọn tài khoản Google."
              if (showDriveBrowserSheet) viewModel.setDriveError(msg) else viewModel.showMessage(msg)
            },
          )
        }
      },
    )

  fun launchLegacyGoogleSignIn() {
    val intent = createLegacyGoogleSignInIntent(context, requestDriveScope = true)
    if (intent == null) {
      isSigningIn = false
      val msg =
        "Bản APK này chưa kèm cấu hình Firebase/Google (google-services.json). Bạn có thể mở truyện trên máy hoặc dán link chia sẻ."
      if (showDriveBrowserSheet) viewModel.setDriveError(msg) else viewModel.showMessage(msg)
    } else {
      legacySignInLauncher.launch(intent)
    }
  }

  val installPermissionLauncher =
    rememberLauncherForActivityResult(
      contract = ActivityResultContracts.StartActivityForResult(),
      onResult = { viewModel.onInstallPermissionReturned() },
    )

  fun openExternalUrl(url: String) {
    runCatching {
      context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
    }.onFailure {
      viewModel.showMessage("Không thể mở trình duyệt cho liên kết này.")
    }
  }

  fun shareReleasesUrl(url: String) {
    runCatching {
      val shareIntent =
        Intent(Intent.ACTION_SEND).apply {
          type = "text/plain"
          putExtra(Intent.EXTRA_SUBJECT, "Tải ứng dụng đọc truyện Thư Viện (APK)")
          putExtra(Intent.EXTRA_TEXT, "Tải và cập nhật ứng dụng đọc truyện Thư Viện tại: $url")
        }
      context.startActivity(Intent.createChooser(shareIntent, "Chia sẻ link tải APK"))
    }.onFailure {
      viewModel.showMessage("Không thể mở hộp thoại chia sẻ.")
    }
  }

  fun requestDriveConnect() {
    DriveAuthHelper.requestDriveAuthorization(
      context = context,
      onTokenReady = viewModel::onDriveTokenAcquired,
      onResolutionRequired = { sender ->
        driveResolutionLauncher.launch(IntentSenderRequest.Builder(sender).build())
      },
      onError = viewModel::setDriveError,
      onFallbackIntentRequired = { intent -> legacyDriveAuthLauncher.launch(intent) },
    )
  }

  LaunchedEffect(Unit) {
    viewModel.refreshStorageAndIndices()
    viewModel.autoCheckForUpdatesIfNeeded()
  }

  LaunchedEffect(pendingInstallApk) {
    val apk = pendingInstallApk ?: return@LaunchedEffect
    viewModel.consumePendingInstallApk()
    runCatching {
      context.startActivity(updateManager.createInstallApkIntent(apk))
    }.onFailure {
      viewModel.showMessage("Không thể mở trình cài đặt gói Android cho tệp APK.")
    }
  }

  LaunchedEffect(pendingShareApk) {
    val apk = pendingShareApk ?: return@LaunchedEffect
    viewModel.consumePendingShareApk()
    runCatching {
      context.startActivity(updateManager.createShareApkIntent(apk))
    }.onFailure {
      viewModel.showMessage("Không thể mở hộp thoại chia sẻ tệp APK.")
    }
  }

  LaunchedEffect(snackbarMessage) {
    val msg = snackbarMessage ?: return@LaunchedEffect
    snackbarHostState.showSnackbar(msg)
    viewModel.clearSnackbar()
  }

  LaunchedEffect(openDriveOnStart, currentUser) {
    if (openDriveOnStart && currentUser != null) {
      showDriveBrowserSheet = true
      onConsumeOpenDriveOnStart()
    }
  }

  LaunchedEffect(showDriveBrowserSheet, currentUser, driveAccessToken) {
    if (showDriveBrowserSheet && currentUser != null) {
      val cachedToken = driveAccessToken ?: DriveTokenCache.accessToken
      if (driveAccessToken == null && cachedToken != null) {
        viewModel.onDriveTokenAcquired(cachedToken)
      }
      if (cachedToken != null) {
        viewModel.refreshDriveFolder()
      }
    }
  }

  if (showImportSourceSheet) {
    ImportSourceSheet(
      isRelink = relinkTargetBookId != null,
      isGuestMode = currentUser == null,
      onOpenDriveBrowser = {
        showDriveBrowserSheet = true
      },
      onOpenDriveLink = {
        showDriveLinkDialog = true
      },
      onOpenDevicePicker = {
        val targetId = relinkTargetBookId
        if (targetId != null) {
          relinkDocPicker.launch(arrayOf("*/*"))
        } else {
          multiDocPicker.launch(arrayOf("*/*"))
        }
      },
      onDismiss = {
        showImportSourceSheet = false
        if (!showDriveBrowserSheet && !showDriveLinkDialog) {
          relinkTargetBookId = null
        }
      },
    )
  }

  if (showDriveBrowserSheet) {
    GoogleDriveBrowserSheet(
      isGuestMode = currentUser == null,
      isSigningInForDrive = isSigningIn,
      accessToken = driveAccessToken,
      browseScope = driveBrowseScope,
      breadcrumbs = driveBreadcrumbs,
      files = driveFiles,
      searchQuery = driveSearchQuery,
      isLoading = isLoadingDrive,
      isImporting = isImporting,
      errorMessage = driveError,
      onSignInForDrive = {
        isSigningIn = true
        viewModel.clearDriveAuthError()
        onPrepareDriveAfterSignIn()
        onGoogleSignInClicked(
          context = context,
          credentialManager = credentialManager,
          onAuthSuccess = {
            isSigningIn = false
          },
          onAuthError = { msg ->
            isSigningIn = false
            viewModel.setDriveError(msg)
          },
          scope = scope,
          onAuthCancelled = {
            isSigningIn = false
            viewModel.setDriveError(
              "Không mở được hộp thoại Google nhanh. Hãy nhấn \"Đăng nhập Google (Chế độ tương thích)\" bên dưới."
            )
          },
          onFallbackSignIn = { launchLegacyGoogleSignIn() },
        )
      },
      onLegacySignInForDrive = {
        isSigningIn = true
        viewModel.clearDriveAuthError()
        onPrepareDriveAfterSignIn()
        launchLegacyGoogleSignIn()
      },
      onRequestConnect = { requestDriveConnect() },
      onScopeChange = viewModel::setDriveBrowseScope,
      onSearchQueryChange = viewModel::setDriveSearchQuery,
      onSearchSubmit = viewModel::refreshDriveFolder,
      onRefresh = viewModel::refreshDriveFolder,
      onBreadcrumbClick = viewModel::navigateDriveBreadcrumb,
      onFolderClick = viewModel::openDriveFolder,
      onFileClick = { fileItem ->
        val relinkId = relinkTargetBookId
        viewModel.addDriveBookOnlineAndOpen(
          item = fileItem,
          relinkBookId = relinkId,
          onBookReady = { readyBookId ->
            relinkTargetBookId = null
            showDriveBrowserSheet = false
            onOpenBook(readyBookId)
          },
        )
      },
      onDownloadOfflineClick = { fileItem ->
        val relinkId = relinkTargetBookId
        viewModel.downloadAndImportDriveFile(
          item = fileItem,
          relinkBookId = relinkId,
          onBookReady = { readyBookId ->
            relinkTargetBookId = null
            showDriveBrowserSheet = false
            onOpenBook(readyBookId)
          },
        )
      },
      onSwitchToShareLink = {
        showDriveBrowserSheet = false
        showDriveLinkDialog = true
      },
      onDismiss = {
        showDriveBrowserSheet = false
        relinkTargetBookId = null
      },
    )
  }

  if (showDriveLinkDialog) {
    DriveLinkImportDialog(
      onConfirm = { url, saveOfflineImmediately ->
        val relinkId = relinkTargetBookId
        relinkTargetBookId = null
        showDriveLinkDialog = false
        viewModel.importFromDriveLink(
          rawUrl = url,
          saveOfflineImmediately = saveOfflineImmediately,
          relinkBookId = relinkId,
          onBookReady = onOpenBook,
        )
      },
      onDismiss = {
        showDriveLinkDialog = false
        relinkTargetBookId = null
      },
    )
  }

  bookToRename?.let { target ->
    RenameBookDialog(
      book = target,
      onConfirm = { newTitle, newAuthor ->
        viewModel.renameBook(target.id, newTitle, newAuthor)
        bookToRename = null
      },
      onDismiss = { bookToRename = null },
    )
  }

  if (showAccountSheet) {
    val allBooks = (libraryState as? LibraryUiState.Success)?.books.orEmpty()
    AccountProfileSheet(
      user = currentUser,
      totalBooks = allBooks.size,
      localBooks = allBooks.count { it.hasOfflineFile },
      storageStats = storageStats,
      configuredUpdateRepo = configuredUpdateRepo,
      isNightMode = readerPreferences.parsedThemeMode.isNight,
      isSigningIn = isSigningIn,
      onToggleNightMode = { viewModel.toggleGlobalNightMode() },
      onClearOnlineCache = { viewModel.clearOnlineCache() },
      onClearAllOffline = { viewModel.clearAllOfflineFiles() },
      onOpenAppUpdate = {
        showAccountSheet = false
        showUpdateSheet = true
        if (configuredUpdateRepo.isNotBlank()) {
          viewModel.checkForUpdates(manual = true)
        }
      },
      onShareApkReleases = {
        val url = updateManager.getReleasesPageUrl(configuredUpdateRepo)
        if (url != null) shareReleasesUrl(url)
      },
      onShareInstalledApk = { viewModel.shareInstalledApk() },
      onSignInWithGoogle = {
        isSigningIn = true
        onGoogleSignInClicked(
          context = context,
          credentialManager = credentialManager,
          onAuthSuccess = {
            isSigningIn = false
            showAccountSheet = false
          },
          onAuthError = { msg ->
            isSigningIn = false
            viewModel.showMessage(msg)
          },
          scope = scope,
          onAuthCancelled = {
            isSigningIn = false
            viewModel.showMessage(
              "Không mở được hộp thoại Google nhanh. Hãy thử \"Đăng nhập Google (Chế độ tương thích)\"."
            )
          },
          onFallbackSignIn = { launchLegacyGoogleSignIn() },
        )
      },
      onLegacySignInWithGoogle = {
        isSigningIn = true
        launchLegacyGoogleSignIn()
      },
      onSignOut = {
        showAccountSheet = false
        signOutUser(
          credentialManager = credentialManager,
          scope = scope,
          context = context,
          onSignOutComplete = onSignedOut,
        )
      },
      onDismiss = { showAccountSheet = false },
    )
  }

  if (showUpdateSheet) {
    AppUpdateSheet(
      configuredRepo = configuredUpdateRepo,
      updateState = appUpdateState,
      onSaveRepo = viewModel::saveUpdateRepo,
      onCheckUpdate = { viewModel.checkForUpdates(manual = true) },
      onDownloadAndInstall = viewModel::downloadAndInstallUpdate,
      onOpenInstallPermissionSettings = {
        installPermissionLauncher.launch(updateManager.createUnknownSourcesSettingsIntent())
      },
      onTriggerInstallNow = viewModel::triggerInstallNow,
      onOpenReleasesPage = ::openExternalUrl,
      onShareReleasesLink = ::shareReleasesUrl,
      onShareInstalledApk = { viewModel.shareInstalledApk() },
      onDismiss = { showUpdateSheet = false },
    )
  }

  BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
    val useNavigationRail = maxWidth >= 600.dp

    Scaffold(
      containerColor = palette.background,
      contentWindowInsets = WindowInsets.safeDrawing,
      snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
      topBar = {
        val allBooks = (libraryState as? LibraryUiState.Success)?.books.orEmpty()
        val offlineCount = allBooks.count { it.hasOfflineFile }
        TopAppBar(
          colors =
            TopAppBarDefaults.topAppBarColors(
              containerColor = palette.background.copy(alpha = 0.96f),
              titleContentColor = palette.textPrimary,
            ),
          title = {
            Column {
              val headerTitle =
                when (selectedTab) {
                  LibraryTab.BOOKSHELF -> stringResource(id = R.string.library_title)
                  LibraryTab.NEW_STORIES -> stringResource(id = R.string.tab_new_stories)
                  LibraryTab.RANK -> stringResource(id = R.string.tab_leaderboard)
                }
              Text(
                text = headerTitle,
                style = MaterialTheme.typography.headlineMedium,
                color = palette.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
              val statusSummary =
                when (selectedTab) {
                  LibraryTab.BOOKSHELF ->
                    buildString {
                      if (allBooks.isNotEmpty()) {
                        append("${allBooks.size} truyện")
                        if (offlineCount > 0) append(" • $offlineCount Offline")
                        append(" • ")
                      }
                      append(if (currentUser == null) "Chế độ máy" else "Drive & Đám mây")
                    }
                  LibraryTab.NEW_STORIES -> "Kho truyện trực tuyến • Mở đọc ngay"
                  LibraryTab.RANK -> "Bảng xếp hạng truyện & độc giả chăm chỉ"
                }
              Text(
                text = statusSummary,
                style = MaterialTheme.typography.bodySmall,
                color = palette.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
            }
          },
          actions = {
            IconButton(
              onClick = { viewModel.toggleGlobalNightMode() },
              modifier =
                Modifier.minimumInteractiveComponentSize().testTag("library_night_mode_button"),
            ) {
              Icon(
                imageVector =
                  if (readerPreferences.parsedThemeMode.isNight) Icons.Rounded.LightMode
                  else Icons.Rounded.DarkMode,
                contentDescription = stringResource(id = R.string.reader_night_mode_toggle),
                tint = palette.accent,
              )
            }
            Spacer(modifier = Modifier.width(4.dp))
            IconButton(
              onClick = { showAccountSheet = true },
              modifier = Modifier.minimumInteractiveComponentSize().testTag("account_button"),
            ) {
              Icon(
                imageVector = Icons.Rounded.AccountCircle,
                contentDescription =
                  if (currentUser == null) "Chế độ trên máy & Đăng nhập"
                  else "Tài khoản & Đồng bộ",
                tint = if (currentUser == null) palette.textSecondary else palette.accent,
              )
            }
          },
        )
      },
      bottomBar = {
        if (!useNavigationRail) {
          NavigationBar(
            containerColor = palette.surface,
            tonalElevation = 3.dp,
            modifier = Modifier.border(1.dp, palette.border),
          ) {
            LibraryTab.entries.forEach { tab ->
              val selected = selectedTab == tab
              val icon =
                when (tab) {
                  LibraryTab.BOOKSHELF ->
                    if (selected) Icons.Rounded.Bookmarks else Icons.Outlined.Bookmarks
                  LibraryTab.NEW_STORIES ->
                    if (selected) Icons.Rounded.AutoStories else Icons.Outlined.AutoStories
                  LibraryTab.RANK ->
                    if (selected) Icons.Rounded.EmojiEvents else Icons.Outlined.EmojiEvents
                }
              NavigationBarItem(
                selected = selected,
                onClick = { selectedTab = tab },
                icon = { Icon(imageVector = icon, contentDescription = tab.label) },
                label = { Text(tab.label, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                colors =
                  NavigationBarItemDefaults.colors(
                    selectedIconColor = palette.accent,
                    selectedTextColor = palette.accent,
                    indicatorColor = palette.accent.copy(alpha = 0.14f),
                    unselectedIconColor = palette.textSecondary,
                    unselectedTextColor = palette.textSecondary,
                  ),
                modifier = Modifier.testTag("nav_tab_${tab.name.lowercase()}"),
              )
            }
          }
        }
      },
      floatingActionButton = {
        if (selectedTab == LibraryTab.BOOKSHELF) {
          ExtendedFloatingActionButton(
            onClick = {
              relinkTargetBookId = null
              showImportSourceSheet = true
            },
            containerColor = palette.accent,
            contentColor = MaterialTheme.colorScheme.onPrimary,
            shape = RoundedCornerShape(18.dp),
            modifier = Modifier.heightIn(min = 54.dp).testTag("add_book_fab"),
          ) {
            Icon(Icons.Rounded.Add, contentDescription = null)
            Spacer(modifier = Modifier.width(8.dp))
            Text(stringResource(id = R.string.library_add_book))
          }
        }
      },
    ) { innerPadding ->
      Row(
        modifier =
          Modifier.fillMaxSize()
            .background(
              Brush.verticalGradient(
                colors =
                  listOf(palette.background, palette.surface.copy(alpha = 0.45f), palette.background)
              )
            )
            .background(
              Brush.radialGradient(
                colors = listOf(palette.warmGlow, palette.background.copy(alpha = 0f)),
                center = Offset(300f, 120f),
                radius = 650f,
              )
            )
            .padding(innerPadding),
      ) {
        if (useNavigationRail) {
          NavigationRail(
            containerColor = palette.surface.copy(alpha = 0.92f),
            modifier = Modifier.border(1.dp, palette.border),
          ) {
            Spacer(modifier = Modifier.height(12.dp))
            LibraryTab.entries.forEach { tab ->
              val selected = selectedTab == tab
              val icon =
                when (tab) {
                  LibraryTab.BOOKSHELF ->
                    if (selected) Icons.Rounded.Bookmarks else Icons.Outlined.Bookmarks
                  LibraryTab.NEW_STORIES ->
                    if (selected) Icons.Rounded.AutoStories else Icons.Outlined.AutoStories
                  LibraryTab.RANK ->
                    if (selected) Icons.Rounded.EmojiEvents else Icons.Outlined.EmojiEvents
                }
              NavigationRailItem(
                selected = selected,
                onClick = { selectedTab = tab },
                icon = { Icon(imageVector = icon, contentDescription = tab.label) },
                label = { Text(tab.label) },
                colors =
                  NavigationRailItemDefaults.colors(
                    selectedIconColor = palette.accent,
                    selectedTextColor = palette.accent,
                    indicatorColor = palette.accent.copy(alpha = 0.14f),
                    unselectedIconColor = palette.textSecondary,
                    unselectedTextColor = palette.textSecondary,
                  ),
                modifier = Modifier.testTag("nav_rail_${tab.name.lowercase()}"),
              )
            }
          }
        }

        Box(modifier = Modifier.weight(1f).fillMaxSize(), contentAlignment = Alignment.TopCenter) {
          Crossfade(
            targetState = selectedTab,
            modifier = Modifier.widthIn(max = 880.dp).fillMaxSize(),
            label = "library_tab_switch",
          ) { tab ->
            when (tab) {
              LibraryTab.NEW_STORIES -> {
                NewStoriesTabContent(
                  state = newStoriesState,
                  openingStoryId = openingOnlineStoryId,
                  onRefresh = { viewModel.loadNewStories() },
                  onOpenStory = { story ->
                    viewModel.openOnlineStory(story = story, onBookReady = onOpenBook)
                  },
                )
              }

              LibraryTab.RANK -> {
                RankLeaderboardTabContent(
                  selectedPeriod = storyRankPeriod,
                  storyRankState = storyRankState,
                  userRankState = userRankState,
                  currentUserUid = currentUser?.uid,
                  openingStoryId = openingOnlineStoryId,
                  onSelectPeriod = viewModel::setStoryRankPeriod,
                  onRefresh = viewModel::refreshRankTab,
                  onOpenStory = { story ->
                    viewModel.openOnlineStory(story = story, onBookReady = onOpenBook)
                  },
                )
              }

              LibraryTab.BOOKSHELF -> {
                Column(modifier = Modifier.fillMaxSize()) {
        val availableUpdate = appUpdateState as? AppUpdateState.UpdateAvailable
        AnimatedVisibility(visible = availableUpdate != null && !updateBannerDismissed) {
          if (availableUpdate != null) {
            Surface(
              color = palette.surface,
              shape = RoundedCornerShape(18.dp),
              modifier =
                Modifier.fillMaxWidth()
                  .padding(horizontal = 16.dp, vertical = 6.dp)
                  .border(1.dp, palette.accent.copy(alpha = 0.45f), RoundedCornerShape(18.dp)),
            ) {
              Row(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Icon(
                  imageVector = Icons.Rounded.SystemUpdate,
                  contentDescription = null,
                  tint = palette.accent,
                  modifier = Modifier.size(22.dp),
                )
                Spacer(modifier = Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                  Text(
                    text = "Có bản cập nhật mới v${availableUpdate.info.versionName}",
                    style = MaterialTheme.typography.titleSmall,
                    color = palette.textPrimary,
                    fontWeight = FontWeight.SemiBold,
                  )
                  Text(
                    text = "Cài đè giữ nguyên truyện & tiến độ đọc",
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.textSecondary,
                  )
                }
                Spacer(modifier = Modifier.width(8.dp))
                Button(
                  onClick = { showUpdateSheet = true },
                  colors = ButtonDefaults.buttonColors(containerColor = palette.accent),
                  shape = RoundedCornerShape(12.dp),
                  contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                  modifier = Modifier.heightIn(min = 48.dp).testTag("update_banner_button"),
                ) {
                  Text("Cập nhật")
                }
                Spacer(modifier = Modifier.width(4.dp))
                IconButton(
                  onClick = viewModel::dismissUpdateBanner,
                  modifier = Modifier.minimumInteractiveComponentSize(),
                ) {
                  Icon(Icons.Rounded.Close, contentDescription = "Đóng thông báo cập nhật")
                }
              }
            }
          }
        }

        AnimatedVisibility(visible = isImporting || downloadProgress != null) {
          val dp = downloadProgress
          Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 6.dp)) {
            val frac = dp?.fraction
            if (frac != null) {
              LinearProgressIndicator(
                progress = { frac },
                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(4.dp)),
                color = palette.accent,
                trackColor = palette.surfaceHigh,
              )
            } else {
              LinearProgressIndicator(
                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(4.dp)),
                color = palette.accent,
                trackColor = palette.surfaceHigh,
              )
            }
            Spacer(modifier = Modifier.height(4.dp))
            val statusText =
              if (dp != null) {
                val pctText = if (frac != null) " ${(frac * 100).roundToInt()}%" else ""
                val sizeText =
                  if (dp.totalBytes > 0L) " (${formatBytes(dp.bytesRead)} / ${formatBytes(dp.totalBytes)})"
                  else if (dp.bytesRead > 0L) " (${formatBytes(dp.bytesRead)})"
                  else ""
                "Đang tải “${dp.title}”…$pctText$sizeText"
              } else {
                "Đang tải tệp và đọc chỉ mục trực tiếp…"
              }
            Text(
              text = statusText,
              style = MaterialTheme.typography.bodyMedium,
              color = palette.textSecondary,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }
        }

        // Pill Search box
        OutlinedTextField(
          value = searchQuery,
          onValueChange = viewModel::setSearchQuery,
          placeholder = {
            Text(
              stringResource(id = R.string.library_search_hint),
              color = palette.textSecondary,
            )
          },
          leadingIcon = {
            Icon(Icons.Rounded.Search, contentDescription = null, tint = palette.textSecondary)
          },
          trailingIcon = {
            if (searchQuery.isNotEmpty()) {
              IconButton(
                onClick = { viewModel.setSearchQuery("") },
                modifier = Modifier.minimumInteractiveComponentSize(),
              ) {
                Icon(Icons.Rounded.Close, contentDescription = "Xóa tìm kiếm")
              }
            }
          },
          singleLine = true,
          shape = RoundedCornerShape(26.dp),
          colors =
            OutlinedTextFieldDefaults.colors(
              focusedContainerColor = palette.surface,
              unfocusedContainerColor = palette.surface,
              focusedBorderColor = palette.accent,
              unfocusedBorderColor = palette.border,
              focusedTextColor = palette.textPrimary,
              unfocusedTextColor = palette.textPrimary,
            ),
          modifier =
            Modifier.fillMaxWidth()
              .padding(horizontal = 16.dp, vertical = 6.dp)
              .testTag("library_search_input"),
        )

        // Filter chips (48dp minimum touch height, 8dp spacing)
        LazyRow(
          contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          items(LibraryFilter.entries) { filter ->
            val selected = filter == selectedFilter
            FilterChip(
              selected = selected,
              onClick = { viewModel.setFilter(filter) },
              label = { Text(filter.label) },
              colors =
                FilterChipDefaults.filterChipColors(
                  selectedContainerColor = palette.accent,
                  selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
                  containerColor = palette.surface,
                  labelColor = palette.textPrimary,
                ),
              modifier = Modifier.heightIn(min = 48.dp),
            )
          }
        }

        when (val state = libraryState) {
          LibraryUiState.Loading -> {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
              CircularProgressIndicator(color = palette.accent)
            }
          }
          is LibraryUiState.Error -> {
            Box(
              modifier = Modifier.fillMaxSize().padding(24.dp),
              contentAlignment = Alignment.Center,
            ) {
              Surface(
                color = palette.surface,
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier.border(1.dp, palette.border, RoundedCornerShape(18.dp)),
              ) {
                Text(
                  text = state.message,
                  color = palette.textPrimary,
                  style = MaterialTheme.typography.bodyLarge,
                  modifier = Modifier.padding(20.dp),
                  textAlign = TextAlign.Center,
                )
              }
            }
          }
          is LibraryUiState.Success -> {
            val isFiltered = searchQuery.isNotBlank() || selectedFilter != LibraryFilter.ALL
            if (state.books.isEmpty()) {
              EmptyLibraryState(
                hasActiveFilter = isFiltered,
                onPickSource = {
                  relinkTargetBookId = null
                  showImportSourceSheet = true
                },
              )
            } else {
              val latestReadable = state.books.firstOrNull { it.hasLocalFile }
              val openBookCard: (com.example.model.LibraryBookUi) -> Unit = { item ->
                if (item.hasLocalFile) {
                  onOpenBook(item.cloud.id)
                } else {
                  relinkTargetBookId = item.cloud.id
                  showImportSourceSheet = true
                }
              }

              BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                val isTwoColumn = maxWidth >= 600.dp
                LazyColumn(
                  contentPadding =
                    PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 96.dp),
                  verticalArrangement = Arrangement.spacedBy(12.dp),
                  modifier = Modifier.fillMaxSize(),
                ) {
                  if (latestReadable != null && !isFiltered) {
                    item(key = "hero_${latestReadable.cloud.id}") {
                      ContinueReadingHeroCard(
                        item = latestReadable,
                        onResumeClick = { onOpenBook(latestReadable.cloud.id) },
                      )
                    }
                  }

                  item(key = "shelf_section_header") {
                    Text(
                      text =
                        if (isFiltered) "KẾT QUẢ LỌC (${state.books.size})"
                        else "KỆ SÁCH CỦA BẠN (${state.books.size})",
                      style = MaterialTheme.typography.labelLarge,
                      color = palette.textSecondary,
                      fontWeight = FontWeight.SemiBold,
                      modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp),
                    )
                  }

                  if (isTwoColumn) {
                    val bookRows = state.books.chunked(2)
                    items(bookRows, key = { row -> row.first().cloud.id }) { rowBooks ->
                      Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                      ) {
                        rowBooks.forEach { item ->
                          BookShelfItemCard(
                            item = item,
                            onClick = { openBookCard(item) },
                            onDownloadOffline = {
                              viewModel.downloadBookForOffline(item.cloud) {
                                showDriveBrowserSheet = true
                              }
                            },
                            onRemoveOffline = { viewModel.removeOfflineCopy(item.cloud) },
                            onToggleFavorite = { viewModel.toggleFavorite(item.cloud) },
                            onRename = { bookToRename = item.cloud },
                            onDelete = { viewModel.deleteBook(item.cloud) },
                            modifier = Modifier.weight(1f),
                          )
                        }
                        if (rowBooks.size == 1) {
                          Spacer(modifier = Modifier.weight(1f))
                        }
                      }
                    }
                  } else {
                    items(state.books, key = { it.cloud.id }) { item ->
                      BookShelfItemCard(
                        item = item,
                        onClick = { openBookCard(item) },
                        onDownloadOffline = {
                          viewModel.downloadBookForOffline(item.cloud) {
                            showDriveBrowserSheet = true
                          }
                        },
                        onRemoveOffline = { viewModel.removeOfflineCopy(item.cloud) },
                        onToggleFavorite = { viewModel.toggleFavorite(item.cloud) },
                        onRename = { bookToRename = item.cloud },
                        onDelete = { viewModel.deleteBook(item.cloud) },
                      )
                    }
                  }
                }
              }
            }
          }
        }
              }
            }
          }
        }
      }
    }
  }
}
}
