package com.example.ui.screens

import android.app.Activity
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.rounded.AccountCircle
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.CloudQueue
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DownloadForOffline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.OfflinePin
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.example.R
import com.example.drive.DriveAuthHelper
import com.example.model.BookFormat
import com.example.model.CloudBook
import com.example.model.LibraryBookUi
import com.example.ui.auth.onGoogleSignInClicked
import com.example.ui.auth.signOutUser
import com.example.ui.components.AccountProfileSheet
import com.example.ui.components.AppUpdateSheet
import com.example.ui.components.DriveLinkImportDialog
import com.example.ui.components.GoogleDriveBrowserSheet
import com.example.ui.components.ImportSourceSheet
import com.example.ui.components.RenameBookDialog
import com.example.ui.components.formatBytes
import com.example.ui.theme.FormatDocxColor
import com.example.ui.theme.FormatEpubColor
import com.example.ui.theme.FormatMobiColor
import com.example.ui.theme.FormatPdfColor
import com.example.ui.theme.FormatTxtColor
import com.example.ui.theme.FormatZipColor
import com.example.ui.theme.LocalReaderPalette
import com.example.update.AppUpdateManager
import com.example.viewmodel.AppUpdateState
import com.example.viewmodel.LibraryFilter
import com.example.viewmodel.LibraryUiState
import com.example.viewmodel.LibraryViewModel
import com.google.firebase.auth.FirebaseUser
import java.io.File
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

  val snackbarHostState = remember { SnackbarHostState() }
  var showAccountSheet by remember { mutableStateOf(false) }
  var showUpdateSheet by remember { mutableStateOf(false) }
  var showImportSourceSheet by remember { mutableStateOf(false) }
  var showDriveBrowserSheet by remember { mutableStateOf(false) }
  var showDriveLinkDialog by remember { mutableStateOf(false) }
  var isSigningIn by remember { mutableStateOf(false) }
  var bookToRename by remember { mutableStateOf<CloudBook?>(null) }
  var relinkTargetBookId by remember { mutableStateOf<String?>(null) }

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

  LaunchedEffect(showDriveBrowserSheet) {
    if (showDriveBrowserSheet && currentUser != null && driveAccessToken != null) {
      viewModel.refreshDriveFolder()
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
            showDriveBrowserSheet = false
          },
          onAuthError = { msg ->
            isSigningIn = false
            viewModel.setDriveError(msg)
          },
          scope = scope,
          onAuthCancelled = { isSigningIn = false },
        )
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
          onAuthCancelled = { isSigningIn = false },
        )
      },
      onSignOut = {
        showAccountSheet = false
        signOutUser(credentialManager, scope, onSignOutComplete = onSignedOut)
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

  Scaffold(
    containerColor = palette.background,
    contentWindowInsets = WindowInsets.safeDrawing,
    snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
    topBar = {
      TopAppBar(
        colors =
          TopAppBarDefaults.topAppBarColors(
            containerColor = palette.background,
            titleContentColor = palette.textPrimary,
          ),
        title = {
          Column {
            Text(
              text = stringResource(id = R.string.library_title),
              style = MaterialTheme.typography.headlineMedium,
              color = palette.textPrimary,
            )
            Text(
              text =
                if (currentUser == null) "Đọc trên máy (Chưa đăng nhập) • Link URL"
                else "MOBI • EPUB • ZIP • 7Z • RAR • Drive",
              style = MaterialTheme.typography.bodyMedium,
              color = palette.textSecondary,
            )
          }
        },
        actions = {
          IconButton(
            onClick = { viewModel.toggleGlobalNightMode() },
            modifier = Modifier.testTag("library_night_mode_button"),
          ) {
            Icon(
              imageVector =
                if (readerPreferences.parsedThemeMode.isNight) Icons.Rounded.LightMode
                else Icons.Rounded.DarkMode,
              contentDescription = stringResource(id = R.string.reader_night_mode_toggle),
              tint = palette.accent,
            )
          }
          IconButton(
            onClick = { showAccountSheet = true },
            modifier = Modifier.testTag("account_button"),
          ) {
            Icon(
              imageVector = Icons.Rounded.AccountCircle,
              contentDescription = if (currentUser == null) "Chế độ trên máy & Đăng nhập" else "Tài khoản & Đồng bộ",
              tint = if (currentUser == null) palette.textSecondary else palette.accent,
            )
          }
        },
      )
    },
    floatingActionButton = {
      ExtendedFloatingActionButton(
        onClick = {
          relinkTargetBookId = null
          showImportSourceSheet = true
        },
        containerColor = palette.accent,
        contentColor = MaterialTheme.colorScheme.onPrimary,
        shape = RoundedCornerShape(18.dp),
        modifier = Modifier.testTag("add_book_fab"),
      ) {
        Icon(Icons.Rounded.Add, contentDescription = null)
        Spacer(modifier = Modifier.width(8.dp))
        Text(stringResource(id = R.string.library_add_book))
      }
    },
  ) { innerPadding ->
    Box(
      modifier = Modifier.fillMaxSize().padding(innerPadding),
      contentAlignment = Alignment.TopCenter,
    ) {
      Column(modifier = Modifier.widthIn(max = 720.dp).fillMaxSize()) {
        val availableUpdate = appUpdateState as? AppUpdateState.UpdateAvailable
        AnimatedVisibility(visible = availableUpdate != null && !updateBannerDismissed) {
          if (availableUpdate != null) {
            Surface(
              color = palette.surface,
              shape = RoundedCornerShape(16.dp),
              modifier =
                Modifier.fillMaxWidth()
                  .padding(horizontal = 16.dp, vertical = 6.dp)
                  .border(1.dp, palette.accent.copy(alpha = 0.5f), RoundedCornerShape(16.dp)),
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
                Button(
                  onClick = { showUpdateSheet = true },
                  colors = ButtonDefaults.buttonColors(containerColor = palette.accent),
                  shape = RoundedCornerShape(10.dp),
                  contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                  modifier = Modifier.testTag("update_banner_button"),
                ) {
                  Text("Cập nhật")
                }
                IconButton(onClick = viewModel::dismissUpdateBanner) {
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

        // Search box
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
              IconButton(onClick = { viewModel.setSearchQuery("") }) {
                Icon(Icons.Rounded.Close, contentDescription = "Xóa tìm kiếm")
              }
            }
          },
          singleLine = true,
          shape = RoundedCornerShape(16.dp),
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

        // Filter chips
        LazyRow(
          contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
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
            if (state.books.isEmpty()) {
              EmptyLibraryState(
                hasActiveFilter = searchQuery.isNotBlank() || selectedFilter != LibraryFilter.ALL,
                onPickSource = {
                  relinkTargetBookId = null
                  showImportSourceSheet = true
                },
              )
            } else {
              val latestReadable = state.books.firstOrNull { it.hasLocalFile }
              LazyColumn(
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 96.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
              ) {
                if (latestReadable != null &&
                  searchQuery.isBlank() &&
                  selectedFilter == LibraryFilter.ALL
                ) {
                  item(key = "hero_${latestReadable.cloud.id}") {
                    ContinueReadingHeroCard(
                      item = latestReadable,
                      onResumeClick = { onOpenBook(latestReadable.cloud.id) },
                    )
                  }
                }

                items(state.books, key = { it.cloud.id }) { item ->
                  BookShelfItemCard(
                    item = item,
                    onClick = {
                      if (item.hasLocalFile) {
                        onOpenBook(item.cloud.id)
                      } else {
                        relinkTargetBookId = item.cloud.id
                        showImportSourceSheet = true
                      }
                    },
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

@Composable
private fun ContinueReadingHeroCard(
  item: LibraryBookUi,
  onResumeClick: () -> Unit,
) {
  val palette = LocalReaderPalette.current
  val book = item.cloud
  val pct = book.progressPercent.roundToInt().coerceIn(0, 100)

  Surface(
    color = palette.surface,
    shape = RoundedCornerShape(22.dp),
    tonalElevation = 3.dp,
    modifier =
      Modifier.fillMaxWidth()
        .border(1.dp, palette.border, RoundedCornerShape(22.dp))
        .clickable(onClick = onResumeClick),
  ) {
    Row(
      modifier = Modifier.padding(18.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      BookCoverBadge(
        title = book.title,
        format = book.bookFormat,
        coverPath = item.coverPath,
        modifier = Modifier.size(width = 72.dp, height = 102.dp),
      )
      Spacer(modifier = Modifier.width(16.dp))
      Column(modifier = Modifier.weight(1f)) {
        Text(
          text = stringResource(id = R.string.library_continue_reading).uppercase(),
          style = MaterialTheme.typography.labelSmall,
          color = palette.accent,
          fontWeight = FontWeight.Bold,
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
          text = book.title,
          style = MaterialTheme.typography.titleLarge,
          color = palette.textPrimary,
          maxLines = 2,
          overflow = TextOverflow.Ellipsis,
        )
        Text(
          text = book.author.ifBlank { "Không rõ tác giả" },
          style = MaterialTheme.typography.bodyMedium,
          color = palette.textSecondary,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
        Spacer(modifier = Modifier.height(10.dp))
        LinearProgressIndicator(
          progress = { (pct / 100f).coerceIn(0f, 1f) },
          color = palette.accent,
          trackColor = palette.surfaceHigh,
          modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)),
        )
        Spacer(modifier = Modifier.height(8.dp))
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          val modeLabel =
            when {
              item.hasOfflineFile -> "Offline"
              item.hasOnlineCache -> "Đệm nhanh"
              else -> "Online"
            }
          Text(
            text = "$modeLabel • Phần ${book.currentUnitIndex + 1}/${book.totalUnits} • $pct%",
            style = MaterialTheme.typography.bodyMedium,
            color = palette.textSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f).padding(end = 8.dp),
          )
          Button(
            onClick = onResumeClick,
            shape = RoundedCornerShape(12.dp),
            colors = ButtonDefaults.buttonColors(containerColor = palette.accent),
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
            modifier = Modifier.testTag("resume_reading_button"),
          ) {
            Text(stringResource(id = R.string.library_resume_button))
          }
        }
      }
    }
  }
}

@Composable
private fun BookShelfItemCard(
  item: LibraryBookUi,
  onClick: () -> Unit,
  onDownloadOffline: () -> Unit,
  onRemoveOffline: () -> Unit,
  onToggleFavorite: () -> Unit,
  onRename: () -> Unit,
  onDelete: () -> Unit,
) {
  val palette = LocalReaderPalette.current
  val book = item.cloud
  val pct = book.progressPercent.roundToInt().coerceIn(0, 100)
  var menuExpanded by remember { mutableStateOf(false) }

  Surface(
    color = palette.surface,
    shape = RoundedCornerShape(18.dp),
    modifier =
      Modifier.fillMaxWidth()
        .border(1.dp, palette.border, RoundedCornerShape(18.dp))
        .clickable(onClick = onClick)
        .testTag("book_item_${book.id}"),
  ) {
    Row(
      modifier = Modifier.padding(14.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      BookCoverBadge(
        title = book.title,
        format = book.bookFormat,
        coverPath = item.coverPath,
        modifier = Modifier.size(width = 56.dp, height = 80.dp),
      )
      Spacer(modifier = Modifier.width(14.dp))
      Column(modifier = Modifier.weight(1f)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
          FormatPill(format = book.bookFormat)
          if (book.fileSizeBytes > 0L) {
            Spacer(modifier = Modifier.width(8.dp))
            Text(
              text = formatBytes(book.fileSizeBytes),
              style = MaterialTheme.typography.labelSmall,
              color = palette.textSecondary,
            )
          }
        }
        Spacer(modifier = Modifier.height(6.dp))
        Text(
          text = book.title,
          style = MaterialTheme.typography.titleMedium,
          color = palette.textPrimary,
          maxLines = 2,
          overflow = TextOverflow.Ellipsis,
        )
        Text(
          text = book.author.ifBlank { book.fileName },
          style = MaterialTheme.typography.bodyMedium,
          color = palette.textSecondary,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
        Spacer(modifier = Modifier.height(6.dp))
        when {
          item.hasOfflineFile -> {
            Row(verticalAlignment = Alignment.CenterVertically) {
              Icon(
                imageVector = Icons.Rounded.OfflinePin,
                contentDescription = null,
                tint = palette.accent,
                modifier = Modifier.size(15.dp),
              )
              Spacer(modifier = Modifier.width(4.dp))
              Text(
                text = "Đã lưu Offline • Phần ${book.currentUnitIndex + 1}/${book.totalUnits} • $pct%",
                style = MaterialTheme.typography.labelSmall,
                color = palette.accent,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
            }
          }
          item.hasOnlineCache -> {
            Row(verticalAlignment = Alignment.CenterVertically) {
              Icon(
                imageVector = Icons.Rounded.CloudQueue,
                contentDescription = null,
                tint = palette.accent,
                modifier = Modifier.size(15.dp),
              )
              Spacer(modifier = Modifier.width(4.dp))
              Text(
                text = "Đệm nhanh Online • Phần ${book.currentUnitIndex + 1}/${book.totalUnits} • $pct%",
                style = MaterialTheme.typography.labelSmall,
                color = palette.accent,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
            }
          }
          item.cloud.canFetchOnline -> {
            Row(verticalAlignment = Alignment.CenterVertically) {
              Icon(
                imageVector = Icons.Rounded.CloudQueue,
                contentDescription = null,
                tint = palette.secondaryAccent,
                modifier = Modifier.size(15.dp),
              )
              Spacer(modifier = Modifier.width(4.dp))
              val onlineLabel =
                if (book.driveFileId.isNotBlank()) "Online Drive • Chạm đọc ngay"
                else "Online URL • Chạm đọc ngay"
              Text(
                text = onlineLabel,
                style = MaterialTheme.typography.labelSmall,
                color = palette.secondaryAccent,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
            }
          }
          else -> {
            Row(verticalAlignment = Alignment.CenterVertically) {
              Icon(
                imageVector = Icons.Rounded.CloudDownload,
                contentDescription = null,
                tint = palette.secondaryAccent,
                modifier = Modifier.size(15.dp),
              )
              Spacer(modifier = Modifier.width(4.dp))
              Text(
                text = stringResource(id = R.string.library_missing_local),
                style = MaterialTheme.typography.labelSmall,
                color = palette.secondaryAccent,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
            }
          }
        }
      }

      Column(horizontalAlignment = Alignment.End) {
        Row(verticalAlignment = Alignment.CenterVertically) {
          if (!item.hasOfflineFile && book.canFetchOnline) {
            IconButton(
              onClick = onDownloadOffline,
              modifier = Modifier.testTag("download_offline_${book.id}"),
            ) {
              Icon(
                imageVector = Icons.Rounded.DownloadForOffline,
                contentDescription = "Tải về đọc Offline",
                tint = palette.accent,
              )
            }
          }
          IconButton(onClick = onToggleFavorite) {
            Icon(
              imageVector = if (book.favorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
              contentDescription = "Yêu thích",
              tint = if (book.favorite) palette.accent else palette.textSecondary,
            )
          }
        }
        Box {
          IconButton(onClick = { menuExpanded = true }) {
            Icon(
              imageVector = Icons.Rounded.MoreVert,
              contentDescription = "Tùy chọn truyện",
              tint = palette.textSecondary,
            )
          }
          DropdownMenu(
            expanded = menuExpanded,
            onDismissRequest = { menuExpanded = false },
          ) {
            if (!item.hasOfflineFile && book.canFetchOnline) {
              DropdownMenuItem(
                text = { Text("Tải về đọc Offline") },
                leadingIcon = { Icon(Icons.Rounded.DownloadForOffline, contentDescription = null) },
                onClick = {
                  menuExpanded = false
                  onDownloadOffline()
                },
              )
            }
            if (item.hasOfflineFile) {
              DropdownMenuItem(
                text = { Text("Xóa bản Offline (giữ trên tủ)") },
                leadingIcon = { Icon(Icons.Rounded.CloudOff, contentDescription = null) },
                onClick = {
                  menuExpanded = false
                  onRemoveOffline()
                },
              )
            }
            DropdownMenuItem(
              text = { Text("Đổi tên / Tác giả") },
              leadingIcon = { Icon(Icons.Rounded.Edit, contentDescription = null) },
              onClick = {
                menuExpanded = false
                onRename()
              },
            )
            DropdownMenuItem(
              text = { Text("Xóa khỏi tủ sách") },
              leadingIcon = { Icon(Icons.Rounded.DeleteOutline, contentDescription = null) },
              onClick = {
                menuExpanded = false
                onDelete()
              },
            )
          }
        }
      }
    }
  }
}

@Composable
private fun BookCoverBadge(
  title: String,
  format: BookFormat,
  coverPath: String?,
  modifier: Modifier = Modifier,
) {
  val spineColor = formatColor(format)
  if (!coverPath.isNullOrBlank() && File(coverPath).exists()) {
    AsyncImage(
      model = File(coverPath),
      contentDescription = title,
      contentScale = ContentScale.Crop,
      modifier = modifier.clip(RoundedCornerShape(10.dp)),
    )
  } else {
    Box(
      modifier =
        modifier
          .clip(RoundedCornerShape(10.dp))
          .background(spineColor),
      contentAlignment = Alignment.Center,
    ) {
      Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.padding(6.dp),
      ) {
        Icon(
          imageVector = Icons.AutoMirrored.Rounded.MenuBook,
          contentDescription = null,
          tint = Color.White.copy(alpha = 0.88f),
          modifier = Modifier.size(22.dp),
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
          text = format.label,
          style = MaterialTheme.typography.labelSmall,
          color = Color.White,
          fontWeight = FontWeight.Bold,
        )
      }
    }
  }
}

@Composable
private fun FormatPill(format: BookFormat) {
  val color = formatColor(format)
  Surface(
    color = color.copy(alpha = 0.14f),
    shape = CircleShape,
  ) {
    Text(
      text = format.label,
      style = MaterialTheme.typography.labelSmall,
      color = color,
      fontWeight = FontWeight.SemiBold,
      modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
    )
  }
}

private fun formatColor(format: BookFormat): Color =
  when (format) {
    BookFormat.EPUB -> FormatEpubColor
    BookFormat.MOBI, BookFormat.AZW3 -> FormatMobiColor
    BookFormat.PDF -> FormatPdfColor
    BookFormat.DOCX, BookFormat.DOC -> FormatDocxColor
    BookFormat.ZIP, BookFormat.CBZ, BookFormat.SEVEN_Z, BookFormat.RAR -> FormatZipColor
    BookFormat.TXT, BookFormat.HTML -> FormatTxtColor
  }

@Composable
private fun EmptyLibraryState(
  hasActiveFilter: Boolean,
  onPickSource: () -> Unit,
) {
  val palette = LocalReaderPalette.current
  Column(
    modifier = Modifier.fillMaxSize().padding(horizontal = 28.dp, vertical = 20.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.Center,
  ) {
    Image(
      painter = painterResource(id = R.drawable.img_empty_bookshelf),
      contentDescription = stringResource(id = R.string.library_empty_title),
      contentScale = ContentScale.Crop,
      modifier =
        Modifier.size(width = 240.dp, height = 180.dp)
          .clip(RoundedCornerShape(22.dp))
          .border(1.dp, palette.border, RoundedCornerShape(22.dp)),
    )
    Spacer(modifier = Modifier.height(20.dp))
    Text(
      text =
        if (hasActiveFilter) "Không tìm thấy truyện phù hợp"
        else stringResource(id = R.string.library_empty_title),
      style = MaterialTheme.typography.titleLarge,
      color = palette.textPrimary,
      textAlign = TextAlign.Center,
    )
    Spacer(modifier = Modifier.height(8.dp))
    Text(
      text =
        if (hasActiveFilter) "Thử từ khóa khác hoặc chọn bộ lọc Tất cả."
        else stringResource(id = R.string.library_empty_subtitle),
      style = MaterialTheme.typography.bodyMedium,
      color = palette.textSecondary,
      textAlign = TextAlign.Center,
    )
    if (!hasActiveFilter) {
      Spacer(modifier = Modifier.height(20.dp))
      Button(
        onClick = onPickSource,
        shape = RoundedCornerShape(14.dp),
        colors = ButtonDefaults.buttonColors(containerColor = palette.accent),
        modifier = Modifier.height(48.dp).testTag("empty_import_button"),
      ) {
        Icon(Icons.Rounded.Add, contentDescription = null)
        Spacer(modifier = Modifier.width(8.dp))
        Text("Mở truyện từ Máy hoặc Drive")
      }
    }
  }
}
