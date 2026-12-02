package com.example.ui.screens

import android.app.Activity
import android.graphics.Bitmap
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.FormatListBulleted
import androidx.compose.material.icons.rounded.AddToDrive
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.DownloadForOffline
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.OfflinePin
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.drive.DriveAuthHelper
import com.example.model.ArchiveImageStreamDecoder
import com.example.model.CloudBook
import com.example.model.CloudReaderPreferences
import com.example.model.LoadedBookContent
import com.example.model.ReaderThemeMode
import com.example.model.ReaderUnit
import com.example.reader.engine.PdfPageRenderer
import com.example.ui.components.AddBookmarkDialog
import com.example.ui.components.EditorialChapterDivider
import com.example.ui.components.ReaderSettingsSheet
import com.example.ui.components.TocAndBookmarksSheet
import com.example.ui.components.formatBytes
import com.example.ui.theme.LocalReaderPalette
import com.example.ui.theme.toComposeFontFamily
import com.example.viewmodel.ReaderContentState
import com.example.viewmodel.ReaderViewModel
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

@Composable
fun VerticalReaderScreen(
  viewModel: ReaderViewModel,
  onNavigateBack: () -> Unit,
) {
  val palette = LocalReaderPalette.current
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  val contentState by viewModel.contentState.collectAsStateWithLifecycle()
  val preferences by viewModel.readerPreferences.collectAsStateWithLifecycle()
  val bookmarks by viewModel.bookmarks.collectAsStateWithLifecycle()
  val currentUnitIndex by viewModel.currentUnitIndex.collectAsStateWithLifecycle()
  val progressPercent by viewModel.progressPercent.collectAsStateWithLifecycle()
  val toastMessage by viewModel.toastMessage.collectAsStateWithLifecycle()

  var showHud by remember { mutableStateOf(true) }
  var showSettingsSheet by remember { mutableStateOf(false) }
  var showTocSheet by remember { mutableStateOf(false) }
  var showAddBookmarkDialog by remember { mutableStateOf(false) }
  val snackbarHostState = remember { SnackbarHostState() }

  val driveResolutionLauncher =
    rememberLauncherForActivityResult(
      contract = ActivityResultContracts.StartIntentSenderForResult(),
      onResult = { activityResult ->
        if (activityResult.resultCode == Activity.RESULT_OK) {
          DriveAuthHelper.extractTokenFromResolutionIntent(
            context = context,
            data = activityResult.data,
            onTokenReady = viewModel::onDriveTokenAcquired,
            onError = { msg -> scope.launch { snackbarHostState.showSnackbar(msg) } },
          )
        } else {
          scope.launch { snackbarHostState.showSnackbar("Đã hủy cấp quyền Google Drive.") }
        }
      },
    )

  val legacyDriveAuthLauncher =
    rememberLauncherForActivityResult(
      contract = ActivityResultContracts.StartActivityForResult(),
      onResult = { activityResult ->
        if (activityResult.data == null && activityResult.resultCode != Activity.RESULT_OK) {
          scope.launch { snackbarHostState.showSnackbar("Đã hủy cấp quyền Google Drive.") }
        } else {
          DriveAuthHelper.extractTokenFromLegacyDriveIntent(
            context = context,
            data = activityResult.data,
            scope = scope,
            onTokenReady = viewModel::onDriveTokenAcquired,
            onError = { msg -> scope.launch { snackbarHostState.showSnackbar(msg) } },
          )
        }
      },
    )

  val lifecycleOwner = LocalLifecycleOwner.current

  LaunchedEffect(toastMessage) {
    val msg = toastMessage ?: return@LaunchedEffect
    snackbarHostState.showSnackbar(msg)
    viewModel.clearToast()
  }

  LaunchedEffect(contentState is ReaderContentState.Ready) {
    if (contentState is ReaderContentState.Ready) {
      viewModel.onReadingSessionResumed()
    }
  }

  DisposableEffect(lifecycleOwner) {
    val observer = LifecycleEventObserver { _, event ->
      when (event) {
        Lifecycle.Event.ON_RESUME -> viewModel.onReadingSessionResumed()
        Lifecycle.Event.ON_PAUSE -> {
          viewModel.onReadingSessionPaused()
          viewModel.flushProgressNow()
        }
        else -> Unit
      }
    }
    lifecycleOwner.lifecycle.addObserver(observer)
    onDispose {
      lifecycleOwner.lifecycle.removeObserver(observer)
      viewModel.onReadingSessionPaused()
      viewModel.flushProgressNow()
    }
  }

  Box(
    modifier =
      Modifier.fillMaxSize()
        .background(palette.background)
  ) {
    when (val state = contentState) {
      ReaderContentState.Loading -> {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
          Column(horizontalAlignment = Alignment.CenterHorizontally) {
            CircularProgressIndicator(color = palette.accent)
            Spacer(modifier = Modifier.height(12.dp))
            Text("Đang mở trang truyện…", color = palette.textSecondary)
          }
        }
      }
      is ReaderContentState.Downloading -> {
        DownloadingOnlineNotice(
          book = state.book,
          bytesRead = state.bytesRead,
          totalBytes = state.totalBytes,
          onBack = onNavigateBack,
        )
      }
      is ReaderContentState.NeedsDriveAuth -> {
        DriveAuthRequiredNotice(
          book = state.book,
          reason = state.reason,
          onConnectDrive = {
            DriveAuthHelper.requestDriveAuthorization(
              context = context,
              onTokenReady = viewModel::onDriveTokenAcquired,
              onResolutionRequired = { sender ->
                driveResolutionLauncher.launch(IntentSenderRequest.Builder(sender).build())
              },
              onError = { msg -> scope.launch { snackbarHostState.showSnackbar(msg) } },
              onFallbackIntentRequired = { intent -> legacyDriveAuthLauncher.launch(intent) },
            )
          },
          onBack = onNavigateBack,
        )
      }
      is ReaderContentState.MissingFile -> {
        MissingFileNotice(
          book = state.book,
          onBack = onNavigateBack,
        )
      }
      is ReaderContentState.Error -> {
        Column(
          modifier = Modifier.fillMaxSize().padding(28.dp),
          horizontalAlignment = Alignment.CenterHorizontally,
          verticalArrangement = Arrangement.Center,
        ) {
          Text(
            text = state.message,
            style = MaterialTheme.typography.bodyLarge,
            color = palette.textPrimary,
            textAlign = TextAlign.Center,
          )
          Spacer(modifier = Modifier.height(16.dp))
          Button(onClick = onNavigateBack) { Text("Quay lại tủ sách") }
        }
      }
      is ReaderContentState.Ready -> {
        VerticalReaderBody(
          book = state.book,
          content = state.content,
          isOfflineSaved = state.isOfflineSaved,
          isSavingOffline = state.isSavingOffline,
          preferences = preferences,
          bookmarks = bookmarks,
          currentUnitIndex = currentUnitIndex,
          progressPercent = progressPercent,
          showHud = showHud,
          onToggleHud = { showHud = !showHud },
          onScrollChanged = viewModel::onScrollPositionChanged,
          onNavigateBack = {
            viewModel.onReadingSessionPaused()
            viewModel.flushProgressNow()
            onNavigateBack()
          },
          onSaveOffline = viewModel::saveCurrentBookOffline,
          onToggleNightMode = { viewModel.toggleNightMode() },
          onOpenSettings = { showSettingsSheet = true },
          onOpenToc = { showTocSheet = true },
          onOpenAddBookmark = { showAddBookmarkDialog = true },
          showSettingsSheet = showSettingsSheet,
          onDismissSettings = { showSettingsSheet = false },
          showTocSheet = showTocSheet,
          onDismissToc = { showTocSheet = false },
          showAddBookmarkDialog = showAddBookmarkDialog,
          onDismissAddBookmark = { showAddBookmarkDialog = false },
          viewModel = viewModel,
        )
      }
    }

    // Blue-light warm amber eye-care overlay (non-touch-blocking)
    val warmStrength = (preferences.warmFilterPercent / 100f).coerceIn(0f, 0.45f)
    if (warmStrength > 0.01f) {
      Box(
        modifier =
          Modifier.fillMaxSize()
            .background(palette.amberFilterTint.copy(alpha = warmStrength * 0.42f))
      )
    }

    SnackbarHost(
      hostState = snackbarHostState,
      modifier = Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(16.dp),
    )
  }
}

@Composable
private fun VerticalReaderBody(
  book: CloudBook,
  content: LoadedBookContent,
  isOfflineSaved: Boolean,
  isSavingOffline: Boolean,
  preferences: CloudReaderPreferences,
  bookmarks: List<com.example.model.CloudBookmark>,
  currentUnitIndex: Int,
  progressPercent: Double,
  showHud: Boolean,
  onToggleHud: () -> Unit,
  onScrollChanged: (unitIndex: Int, scrollOffset: Int, totalUnits: Int) -> Unit,
  onNavigateBack: () -> Unit,
  onSaveOffline: () -> Unit,
  onToggleNightMode: () -> Unit,
  onOpenSettings: () -> Unit,
  onOpenToc: () -> Unit,
  onOpenAddBookmark: () -> Unit,
  showSettingsSheet: Boolean,
  onDismissSettings: () -> Unit,
  showTocSheet: Boolean,
  onDismissToc: () -> Unit,
  showAddBookmarkDialog: Boolean,
  onDismissAddBookmark: () -> Unit,
  viewModel: ReaderViewModel,
) {
  val palette = LocalReaderPalette.current
  val scope = rememberCoroutineScope()

  val totalUnits =
    when (content) {
      is LoadedBookContent.TextChapters -> content.chapters.size.coerceAtLeast(1)
      is LoadedBookContent.PdfDocumentContent -> content.pageCount.coerceAtLeast(1)
      is LoadedBookContent.ArchiveImageStream -> content.pages.size.coerceAtLeast(1)
    }

  val unitTitles =
    remember(content) {
      when (content) {
        is LoadedBookContent.TextChapters -> content.chapters.map { it.title }
        is LoadedBookContent.PdfDocumentContent ->
          List(content.pageCount) { idx -> "Trang ${idx + 1}" }
        is LoadedBookContent.ArchiveImageStream -> content.pages.map { it.title }
      }
    }

  val initialIndex = book.currentUnitIndex.toInt().coerceIn(0, totalUnits - 1)
  val initialOffset = book.scrollOffset.toInt().coerceAtLeast(0)
  val listState =
    rememberLazyListState(
      initialFirstVisibleItemIndex = initialIndex,
      initialFirstVisibleItemScrollOffset = initialOffset,
    )

  LaunchedEffect(listState, totalUnits) {
    snapshotFlow { listState.firstVisibleItemIndex to listState.firstVisibleItemScrollOffset }
      .distinctUntilChanged()
      .collect { (idx, offset) ->
        onScrollChanged(idx, offset, totalUnits)
      }
  }

  val activeUnitTitle = unitTitles.getOrElse(currentUnitIndex) { "Phần ${currentUnitIndex + 1}" }
  val activeExcerpt =
    remember(content, currentUnitIndex) {
      when (content) {
        is LoadedBookContent.TextChapters ->
          content.chapters
            .getOrNull(currentUnitIndex)
            ?.paragraphs
            ?.firstOrNull { !it.isHeading }
            ?.text
            ?.take(200)
            .orEmpty()
        else -> activeUnitTitle
      }
    }

  if (showSettingsSheet) {
    ReaderSettingsSheet(
      preferences = preferences,
      onSelectTheme = { viewModel.updatePreferences(themeMode = it) },
      onSelectFont = { viewModel.updatePreferences(fontFamily = it) },
      onFontSizeChange = { viewModel.updatePreferences(fontSizeSp = it) },
      onLineHeightChange = { viewModel.updatePreferences(lineHeightPercent = it) },
      onMarginChange = { viewModel.updatePreferences(horizontalMarginDp = it) },
      onWarmFilterChange = { viewModel.updatePreferences(warmFilterPercent = it) },
      onDismiss = onDismissSettings,
    )
  }

  if (showTocSheet) {
    TocAndBookmarksSheet(
      unitTitles = unitTitles,
      currentUnitIndex = currentUnitIndex,
      bookmarks = bookmarks,
      onSelectUnit = { targetIndex ->
        scope.launch { listState.scrollToItem(targetIndex.coerceIn(0, totalUnits - 1)) }
      },
      onDeleteBookmark = viewModel::deleteBookmark,
      onDismiss = onDismissToc,
    )
  }

  if (showAddBookmarkDialog) {
    AddBookmarkDialog(
      unitTitle = activeUnitTitle,
      excerpt = activeExcerpt,
      onConfirm = { note ->
        viewModel.addBookmark(
          unitIndex = currentUnitIndex,
          unitTitle = activeUnitTitle,
          excerpt = activeExcerpt,
          note = note,
        )
        onDismissAddBookmark()
      },
      onDismiss = onDismissAddBookmark,
    )
  }

  val tapInteraction = remember { MutableInteractionSource() }

  Box(
    modifier =
      Modifier.fillMaxSize()
        .clickable(
          interactionSource = tapInteraction,
          indication = null,
          onClick = onToggleHud,
        )
  ) {
    when (content) {
      is LoadedBookContent.TextChapters -> {
        val bodyFont = preferences.parsedFontFamily.toComposeFontFamily()
        val fontSize = preferences.fontSizeSp.toInt().coerceIn(14, 32).sp
        val lineHeight =
          (preferences.fontSizeSp.toFloat() * (preferences.lineHeightPercent / 100f)).sp
        val hMargin = preferences.horizontalMarginDp.toInt().coerceIn(8, 40).dp

        SelectionContainer {
          LazyColumn(
            state = listState,
            contentPadding = PaddingValues(top = 84.dp, bottom = 110.dp),
            modifier = Modifier.fillMaxSize(),
          ) {
            itemsIndexed(
              items = content.chapters,
              key = { _, chapter -> chapter.index },
            ) { idx, chapter ->
              Column(
                modifier =
                  Modifier.fillMaxWidth()
                    .padding(horizontal = hMargin),
                horizontalAlignment = Alignment.CenterHorizontally,
              ) {
                Column(modifier = Modifier.widthIn(max = 700.dp).fillMaxWidth()) {
                  if (idx > 0) {
                    Spacer(modifier = Modifier.height(24.dp))
                    EditorialChapterDivider(
                      accent = palette.accent,
                      border = palette.border,
                    )
                    Spacer(modifier = Modifier.height(24.dp))
                  }

                  Text(
                    text = chapter.title,
                    style = MaterialTheme.typography.headlineMedium,
                    color = palette.accent,
                    modifier = Modifier.padding(bottom = 16.dp),
                  )

                  chapter.paragraphs.forEach { para ->
                    if (para.isHeading) {
                      Text(
                        text = para.text,
                        fontFamily = bodyFont,
                        fontSize = (preferences.fontSizeSp.toInt() + 3).sp,
                        lineHeight = ((preferences.fontSizeSp.toInt() + 3) * 1.4f).sp,
                        fontWeight = FontWeight.Bold,
                        color = palette.textPrimary,
                        modifier = Modifier.padding(top = 12.dp, bottom = 8.dp),
                      )
                    } else {
                      Text(
                        text = para.text,
                        fontFamily = bodyFont,
                        fontSize = fontSize,
                        lineHeight = lineHeight,
                        fontWeight = if (para.isBold) FontWeight.SemiBold else FontWeight.Normal,
                        fontStyle = if (para.isItalic) FontStyle.Italic else FontStyle.Normal,
                        color = palette.textPrimary,
                        modifier = Modifier.padding(bottom = 14.dp),
                      )
                    }
                  }
                }
              }
            }
          }
        }
      }

      is LoadedBookContent.PdfDocumentContent -> {
        val context = LocalContext.current
        val renderer =
          remember(content.file?.absolutePath, content.pdfBytes) {
            val bytes = content.pdfBytes
            if (bytes != null) {
              PdfPageRenderer.fromBytes(bytes, context.cacheDir)
            } else {
              PdfPageRenderer.fromFile(requireNotNull(content.file))
            }
          }
        DisposableEffect(renderer) {
          onDispose { renderer.close() }
        }

        val pageColorFilter = remember(preferences.parsedThemeMode) {
          buildReaderColorFilter(preferences.parsedThemeMode)
        }

        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
          val density = LocalDensity.current
          val renderWidthPx = with(density) { maxWidth.roundToPx().coerceIn(480, 1280) }

          LazyColumn(
            state = listState,
            contentPadding = PaddingValues(top = 76.dp, bottom = 96.dp, start = 10.dp, end = 10.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.fillMaxSize(),
          ) {
            items(count = content.pageCount, key = { it }) { pageIdx ->
              PdfPageItem(
                renderer = renderer,
                pageIndex = pageIdx,
                totalPages = content.pageCount,
                targetWidthPx = renderWidthPx,
                colorFilter = pageColorFilter,
              )
            }
          }
        }
      }

      is LoadedBookContent.ArchiveImageStream -> {
        DisposableEffect(content.decoder) {
          onDispose { content.decoder.close() }
        }
        val imageColorFilter =
          remember(preferences.parsedThemeMode) {
            if (preferences.parsedThemeMode.isNight) {
              ColorFilter.colorMatrix(
                ColorMatrix().apply {
                  setToScale(0.86f, 0.84f, 0.80f, 1f)
                }
              )
            } else {
              null
            }
          }

        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
          val density = LocalDensity.current
          val renderWidthPx = with(density) { maxWidth.roundToPx().coerceIn(480, 1280) }

          LazyColumn(
            state = listState,
            contentPadding = PaddingValues(top = 72.dp, bottom = 92.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
            modifier = Modifier.fillMaxSize(),
          ) {
            itemsIndexed(
              items = content.pages,
              key = { _, page -> page.index },
            ) { _, page ->
              ArchiveStreamPageItem(
                decoder = content.decoder,
                page = page,
                targetWidthPx = renderWidthPx,
                colorFilter = imageColorFilter,
              )
            }
          }
        }
      }
    }

    // Floating Top HUD
    AnimatedVisibility(
      visible = showHud,
      enter =
        fadeIn() +
          slideInVertically(
            animationSpec = spring(dampingRatio = 0.88f, stiffness = Spring.StiffnessMediumLow)
          ) { -it },
      exit = fadeOut() + slideOutVertically { -it },
      modifier = Modifier.align(Alignment.TopCenter),
    ) {
      Surface(
        color = palette.surface.copy(alpha = 0.96f),
        shadowElevation = 6.dp,
        modifier = Modifier.fillMaxWidth(),
      ) {
        Column(modifier = Modifier.fillMaxWidth()) {
          Row(
            modifier =
              Modifier.fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
          ) {
            IconButton(
              onClick = onNavigateBack,
              modifier = Modifier.minimumInteractiveComponentSize().testTag("reader_back_button"),
            ) {
              Icon(
                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                contentDescription = "Quay lại tủ sách",
                tint = palette.textPrimary,
              )
            }
            Column(modifier = Modifier.weight(1f).padding(horizontal = 4.dp)) {
              Text(
                text = book.title,
                style = MaterialTheme.typography.titleMedium,
                color = palette.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
              val subPrefix = if (isOfflineSaved) "Offline" else "Online"
              Text(
                text = "$subPrefix • $activeUnitTitle",
                style = MaterialTheme.typography.bodySmall,
                color = palette.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
            }
            if (book.canFetchOnline || isSavingOffline) {
              IconButton(
                onClick = onSaveOffline,
                enabled = !isOfflineSaved && !isSavingOffline,
                modifier =
                  Modifier.minimumInteractiveComponentSize()
                    .testTag("reader_download_offline_button"),
              ) {
                when {
                  isSavingOffline ->
                    CircularProgressIndicator(
                      modifier = Modifier.size(20.dp),
                      color = palette.accent,
                      strokeWidth = 2.dp,
                    )
                  isOfflineSaved ->
                    Icon(
                      imageVector = Icons.Rounded.OfflinePin,
                      contentDescription = "Đã lưu Offline",
                      tint = palette.accent,
                    )
                  else ->
                    Icon(
                      imageVector = Icons.Rounded.DownloadForOffline,
                      contentDescription = "Tải về đọc Offline",
                      tint = palette.accent,
                    )
                }
              }
            }
            IconButton(
              onClick = onToggleNightMode,
              modifier =
                Modifier.minimumInteractiveComponentSize().testTag("reader_night_mode_button"),
            ) {
              Icon(
                imageVector =
                  if (preferences.parsedThemeMode.isNight) Icons.Rounded.LightMode
                  else Icons.Rounded.DarkMode,
                contentDescription = stringResource(id = R.string.reader_night_mode_toggle),
                tint = palette.accent,
              )
            }
            IconButton(
              onClick = onOpenAddBookmark,
              modifier =
                Modifier.minimumInteractiveComponentSize().testTag("reader_bookmark_button"),
            ) {
              Icon(
                imageVector = Icons.Rounded.BookmarkAdd,
                contentDescription = stringResource(id = R.string.reader_add_bookmark),
                tint = palette.textPrimary,
              )
            }
            IconButton(
              onClick = onOpenToc,
              modifier = Modifier.minimumInteractiveComponentSize().testTag("reader_toc_button"),
            ) {
              Icon(
                imageVector = Icons.AutoMirrored.Rounded.FormatListBulleted,
                contentDescription = stringResource(id = R.string.reader_toc_and_bookmarks),
                tint = palette.textPrimary,
              )
            }
          }
          HorizontalDivider(color = palette.border.copy(alpha = 0.7f))
        }
      }
    }

    // Floating Bottom HUD Dock
    AnimatedVisibility(
      visible = showHud,
      enter =
        fadeIn() +
          slideInVertically(
            animationSpec = spring(dampingRatio = 0.88f, stiffness = Spring.StiffnessMediumLow)
          ) { it },
      exit = fadeOut() + slideOutVertically { it },
      modifier = Modifier.align(Alignment.BottomCenter),
    ) {
      Surface(
        color = palette.surface.copy(alpha = 0.97f),
        shape = RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp),
        shadowElevation = 10.dp,
        modifier =
          Modifier.fillMaxWidth()
            .border(
              width = 1.dp,
              color = palette.border.copy(alpha = 0.7f),
              shape = RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp),
            ),
      ) {
        Column(
          modifier =
            Modifier.fillMaxWidth()
              .navigationBarsPadding()
              .padding(horizontal = 16.dp, vertical = 10.dp),
        ) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Text(
              text = "${currentUnitIndex + 1}/$totalUnits",
              style = MaterialTheme.typography.labelLarge,
              color = palette.accent,
              fontWeight = FontWeight.SemiBold,
              modifier = Modifier.widthIn(min = 48.dp),
            )
            if (totalUnits > 1) {
              Slider(
                value = currentUnitIndex.toFloat(),
                onValueChange = { target ->
                  scope.launch {
                    listState.scrollToItem(target.roundToInt().coerceIn(0, totalUnits - 1))
                  }
                },
                valueRange = 0f..(totalUnits - 1).toFloat(),
                colors =
                  SliderDefaults.colors(
                    thumbColor = palette.accent,
                    activeTrackColor = palette.accent,
                  ),
                modifier = Modifier.weight(1f).padding(horizontal = 8.dp),
              )
            } else {
              Spacer(modifier = Modifier.weight(1f))
            }
            Text(
              text = "${progressPercent.roundToInt()}%",
              style = MaterialTheme.typography.labelLarge,
              color = palette.textSecondary,
            )
            Spacer(modifier = Modifier.width(8.dp))
            IconButton(
              onClick = onOpenSettings,
              modifier =
                Modifier.minimumInteractiveComponentSize().testTag("reader_settings_button"),
            ) {
              Icon(
                imageVector = Icons.Rounded.Tune,
                contentDescription = stringResource(id = R.string.reader_settings),
                tint = palette.accent,
              )
            }
          }
        }
      }
    }
  }
}

@Composable
private fun PdfPageItem(
  renderer: PdfPageRenderer,
  pageIndex: Int,
  totalPages: Int,
  targetWidthPx: Int,
  colorFilter: ColorFilter?,
) {
  val palette = LocalReaderPalette.current
  val bitmapState by
    produceState<Bitmap?>(initialValue = null, renderer, pageIndex, targetWidthPx) {
      value = renderer.renderPage(pageIndex, targetWidthPx)
    }

  Surface(
    color = palette.surface,
    shape = RoundedCornerShape(10.dp),
    modifier =
      Modifier.fillMaxWidth()
        .border(1.dp, palette.border, RoundedCornerShape(10.dp)),
  ) {
    val bmp = bitmapState
    if (bmp == null || bmp.isRecycled) {
      Box(
        modifier = Modifier.fillMaxWidth().height(420.dp),
        contentAlignment = Alignment.Center,
      ) {
        CircularProgressIndicator(color = palette.accent, modifier = Modifier.size(28.dp))
      }
    } else {
      Column {
        Image(
          bitmap = bmp.asImageBitmap(),
          contentDescription = "Trang ${pageIndex + 1} / $totalPages",
          contentScale = ContentScale.FillWidth,
          colorFilter = colorFilter,
          modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)),
        )
        Text(
          text = "Trang ${pageIndex + 1} / $totalPages",
          style = MaterialTheme.typography.labelSmall,
          color = palette.textSecondary,
          textAlign = TextAlign.Center,
          modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
        )
      }
    }
  }
}

@Composable
private fun ArchiveStreamPageItem(
  decoder: ArchiveImageStreamDecoder,
  page: ReaderUnit.ImagePageRef,
  targetWidthPx: Int,
  colorFilter: ColorFilter?,
) {
  val palette = LocalReaderPalette.current
  val bitmapState by
    produceState<Bitmap?>(initialValue = null, decoder, page.entryName, targetWidthPx) {
      value = decoder.decodePageBitmap(page.entryName, targetWidthPx)
    }

  val bmp = bitmapState
  if (bmp == null || bmp.isRecycled) {
    Box(
      modifier = Modifier.fillMaxWidth().height(360.dp),
      contentAlignment = Alignment.Center,
    ) {
      CircularProgressIndicator(color = palette.accent, modifier = Modifier.size(28.dp))
    }
  } else {
    Image(
      bitmap = bmp.asImageBitmap(),
      contentDescription = page.title,
      contentScale = ContentScale.FillWidth,
      colorFilter = colorFilter,
      modifier = Modifier.fillMaxWidth(),
    )
  }
}

@Composable
private fun DownloadingOnlineNotice(
  book: CloudBook,
  bytesRead: Long,
  totalBytes: Long,
  onBack: () -> Unit,
) {
  val palette = LocalReaderPalette.current
  val fraction =
    if (totalBytes > 0L) (bytesRead.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f) else null
  Column(
    modifier = Modifier.fillMaxSize().padding(28.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.Center,
  ) {
    Surface(
      color = palette.surface,
      shape = RoundedCornerShape(22.dp),
      modifier =
        Modifier.widthIn(max = 460.dp)
          .fillMaxWidth()
          .border(1.dp, palette.border, RoundedCornerShape(22.dp)),
    ) {
      Column(
        modifier = Modifier.padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        Text(
          text = "Đang tải trực tiếp để đọc Online",
          style = MaterialTheme.typography.titleMedium,
          color = palette.accent,
          fontWeight = FontWeight.SemiBold,
        )
        Text(
          text = book.title,
          style = MaterialTheme.typography.titleLarge,
          color = palette.textPrimary,
          textAlign = TextAlign.Center,
          maxLines = 2,
          overflow = TextOverflow.Ellipsis,
        )
        if (fraction != null) {
          LinearProgressIndicator(
            progress = { fraction },
            color = palette.accent,
            trackColor = palette.surfaceHigh,
            modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)),
          )
        } else {
          LinearProgressIndicator(
            color = palette.accent,
            trackColor = palette.surfaceHigh,
            modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)),
          )
        }
        val detail =
          buildString {
            if (fraction != null) append("${(fraction * 100).roundToInt()}% • ")
            append(formatBytes(bytesRead))
            if (totalBytes > 0L) append(" / ${formatBytes(totalBytes)}")
          }
        Text(
          text = detail,
          style = MaterialTheme.typography.bodyMedium,
          color = palette.textSecondary,
        )
        Text(
          text = "Tệp chỉ được lưu tạm trong bộ nhớ đệm (tối đa 3 truyện gần nhất). Bạn có thể bấm nút tải trong trình đọc nếu muốn giữ Offline lâu dài.",
          style = MaterialTheme.typography.bodySmall,
          color = palette.textSecondary,
          textAlign = TextAlign.Center,
        )
        Spacer(modifier = Modifier.height(4.dp))
        OutlinedButton(onClick = onBack, modifier = Modifier.height(48.dp)) {
          Text("Quay lại tủ sách")
        }
      }
    }
  }
}

@Composable
private fun DriveAuthRequiredNotice(
  book: CloudBook,
  reason: String,
  onConnectDrive: () -> Unit,
  onBack: () -> Unit,
) {
  val palette = LocalReaderPalette.current
  Column(
    modifier = Modifier.fillMaxSize().padding(28.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.Center,
  ) {
    Surface(
      color = palette.surface,
      shape = RoundedCornerShape(22.dp),
      modifier =
        Modifier.widthIn(max = 460.dp)
          .fillMaxWidth()
          .border(1.dp, palette.border, RoundedCornerShape(22.dp)),
    ) {
      Column(
        modifier = Modifier.padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        Icon(
          imageVector = Icons.Rounded.AddToDrive,
          contentDescription = null,
          tint = palette.accent,
          modifier = Modifier.size(40.dp),
        )
        Text(
          text = book.title,
          style = MaterialTheme.typography.titleLarge,
          color = palette.textPrimary,
          textAlign = TextAlign.Center,
        )
        Text(
          text = reason,
          style = MaterialTheme.typography.bodyMedium,
          color = palette.textSecondary,
          textAlign = TextAlign.Center,
        )
        Button(
          onClick = onConnectDrive,
          colors = ButtonDefaults.buttonColors(containerColor = palette.accent),
          shape = RoundedCornerShape(14.dp),
          modifier = Modifier.fillMaxWidth().height(48.dp),
        ) {
          Text("Kết nối Google Drive")
        }
        OutlinedButton(
          onClick = onBack,
          shape = RoundedCornerShape(14.dp),
          modifier = Modifier.fillMaxWidth().height(48.dp),
        ) {
          Text("Quay lại tủ sách")
        }
      }
    }
  }
}

@Composable
private fun MissingFileNotice(
  book: CloudBook,
  onBack: () -> Unit,
) {
  val palette = LocalReaderPalette.current
  Column(
    modifier = Modifier.fillMaxSize().padding(28.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.Center,
  ) {
    Text(
      text = "Chưa có tệp “${book.fileName}” trên thiết bị này",
      style = MaterialTheme.typography.titleLarge,
      color = palette.textPrimary,
      textAlign = TextAlign.Center,
    )
    Spacer(modifier = Modifier.height(10.dp))
    Text(
      text = "Quay lại tủ sách và chạm vào truyện để chọn lại tệp từ Bộ nhớ máy hoặc Google Drive. Tiến độ và dấu trang đám mây của bạn vẫn được giữ nguyên.",
      style = MaterialTheme.typography.bodyMedium,
      color = palette.textSecondary,
      textAlign = TextAlign.Center,
    )
    Spacer(modifier = Modifier.height(20.dp))
    Button(onClick = onBack) { Text("Quay lại tủ sách") }
  }
}

private fun buildReaderColorFilter(mode: ReaderThemeMode): ColorFilter? =
  when (mode) {
    ReaderThemeMode.WARM_PAPER -> null
    ReaderThemeMode.SEPIA ->
      ColorFilter.colorMatrix(
        ColorMatrix(
          floatArrayOf(
            0.95f, 0f, 0f, 0f, 0f,
            0f, 0.90f, 0f, 0f, 0f,
            0f, 0f, 0.80f, 0f, 0f,
            0f, 0f, 0f, 1f, 0f,
          )
        )
      )
    ReaderThemeMode.NIGHT ->
      ColorFilter.colorMatrix(
        ColorMatrix(
          floatArrayOf(
            -0.84f, 0f, 0f, 0f, 232f,
            0f, -0.85f, 0f, 0f, 224f,
            0f, 0f, -0.87f, 0f, 212f,
            0f, 0f, 0f, 1f, 0f,
          )
        )
      )
    ReaderThemeMode.OLED ->
      ColorFilter.colorMatrix(
        ColorMatrix(
          floatArrayOf(
            -0.90f, 0f, 0f, 0f, 230f,
            0f, -0.90f, 0f, 0f, 222f,
            0f, 0f, -0.90f, 0f, 210f,
            0f, 0f, 0f, 1f, 0f,
          )
        )
      )
  }
