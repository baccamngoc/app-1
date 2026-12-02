package com.example.ui.components

import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.Login
import androidx.compose.material.icons.rounded.AddToDrive
import androidx.compose.material.icons.rounded.CloudQueue
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.DownloadForOffline
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.FolderZip
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.drive.DriveBreadcrumb
import com.example.drive.DriveBrowseScope
import com.example.drive.DriveFileItem
import com.example.ui.theme.LocalReaderPalette

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ImportSourceSheet(
  isRelink: Boolean,
  isGuestMode: Boolean,
  onOpenDriveBrowser: () -> Unit,
  onOpenDriveLink: () -> Unit,
  onOpenDevicePicker: () -> Unit,
  onDismiss: () -> Unit,
) {
  val palette = LocalReaderPalette.current
  ModalBottomSheet(
    onDismissRequest = onDismiss,
    containerColor = palette.surface,
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 10.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Text(
        text = if (isRelink) "Gắn lại tệp truyện" else "Thêm truyện để đọc ngay",
        style = MaterialTheme.typography.titleLarge,
        color = palette.textPrimary,
      )
      Text(
        text = "Hỗ trợ MOBI, AZW3, EPUB, PDF, Word, TXT, HTML và đọc trực tiếp file nén ZIP, CBZ, 7Z, RAR không cần giải nén.",
        style = MaterialTheme.typography.bodyMedium,
        color = palette.textSecondary,
      )

      ImportSourceOptionCard(
        icon = Icons.Rounded.AddToDrive,
        title =
          if (isGuestMode) "Duyệt Google Drive trong app (Cần đăng nhập)"
          else "Duyệt Google Drive trong app (Khuyên dùng)",
        subtitle =
          if (isGuestMode) {
            "Đăng nhập Google để duyệt kho Drive cá nhân (2 tùy chọn bên dưới không cần đăng nhập)"
          } else {
            "Hiển thị đầy đủ thư mục và file MOBI, EPUB, ZIP, 7Z, RAR (khắc phục lỗi trống ở trình Drive hệ thống)"
          },
        tag = "source_drive_browser",
        onClick = {
          onDismiss()
          onOpenDriveBrowser()
        },
      )

      ImportSourceOptionCard(
        icon = Icons.Rounded.Link,
        title = "Dán link chia sẻ Google Drive / URL",
        subtitle = "Không cần đăng nhập — mở nhanh từ link drive.google.com chia sẻ hoặc URL tải trực tiếp",
        tag = "source_drive_link",
        onClick = {
          onDismiss()
          onOpenDriveLink()
        },
      )

      ImportSourceOptionCard(
        icon = Icons.Rounded.FolderOpen,
        title = "Chọn tệp từ Bộ nhớ máy",
        subtitle = "Không cần đăng nhập — duyệt tệp trong Download / Tài liệu trên điện thoại",
        tag = "source_device_saf",
        onClick = {
          onDismiss()
          onOpenDevicePicker()
        },
      )

      Spacer(modifier = Modifier.height(14.dp))
    }
  }
}

@Composable
private fun ImportSourceOptionCard(
  icon: ImageVector,
  title: String,
  subtitle: String,
  tag: String,
  onClick: () -> Unit,
) {
  val palette = LocalReaderPalette.current
  Surface(
    color = palette.background,
    shape = RoundedCornerShape(16.dp),
    modifier =
      Modifier.fillMaxWidth()
        .border(1.dp, palette.border, RoundedCornerShape(16.dp))
        .clickable(onClick = onClick)
        .testTag(tag),
  ) {
    Row(
      modifier = Modifier.padding(16.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Surface(
        color = palette.accent.copy(alpha = 0.14f),
        shape = RoundedCornerShape(12.dp),
      ) {
        Icon(
          imageVector = icon,
          contentDescription = null,
          tint = palette.accent,
          modifier = Modifier.padding(10.dp).size(24.dp),
        )
      }
      Spacer(modifier = Modifier.width(14.dp))
      Column(modifier = Modifier.weight(1f)) {
        Text(
          text = title,
          style = MaterialTheme.typography.titleMedium,
          color = palette.textPrimary,
          fontWeight = FontWeight.SemiBold,
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
          text = subtitle,
          style = MaterialTheme.typography.bodyMedium,
          color = palette.textSecondary,
        )
      }
      Icon(
        imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
        contentDescription = null,
        tint = palette.textSecondary,
      )
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GoogleDriveBrowserSheet(
  isGuestMode: Boolean,
  isSigningInForDrive: Boolean,
  accessToken: String?,
  browseScope: DriveBrowseScope,
  breadcrumbs: List<DriveBreadcrumb>,
  files: List<DriveFileItem>,
  searchQuery: String,
  isLoading: Boolean,
  isImporting: Boolean,
  errorMessage: String?,
  onSignInForDrive: () -> Unit,
  onLegacySignInForDrive: (() -> Unit)? = null,
  onRequestConnect: () -> Unit,
  onScopeChange: (DriveBrowseScope) -> Unit,
  onSearchQueryChange: (String) -> Unit,
  onSearchSubmit: () -> Unit,
  onRefresh: () -> Unit,
  onBreadcrumbClick: (Int) -> Unit,
  onFolderClick: (DriveFileItem) -> Unit,
  onFileClick: (DriveFileItem) -> Unit,
  onDownloadOfflineClick: (DriveFileItem) -> Unit,
  onSwitchToShareLink: () -> Unit,
  onDismiss: () -> Unit,
) {
  val palette = LocalReaderPalette.current
  val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

  LaunchedEffect(isGuestMode) {
    if (!isGuestMode && accessToken == null) {
      onRequestConnect()
    }
  }

  ModalBottomSheet(
    onDismissRequest = onDismiss,
    sheetState = sheetState,
    containerColor = palette.surface,
  ) {
    Column(
      modifier =
        Modifier.fillMaxWidth()
          .heightIn(min = 400.dp, max = 620.dp)
          .padding(horizontal = 18.dp, vertical = 8.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
          Icon(
            imageVector = Icons.Rounded.CloudQueue,
            contentDescription = null,
            tint = palette.accent,
          )
          Spacer(modifier = Modifier.width(8.dp))
          Text(
            text = "Google Drive của bạn",
            style = MaterialTheme.typography.titleLarge,
            color = palette.textPrimary,
          )
        }
        if (accessToken != null) {
          IconButton(onClick = onRefresh, enabled = !isLoading && !isImporting) {
            Icon(Icons.Rounded.Refresh, contentDescription = "Làm mới Drive", tint = palette.accent)
          }
        }
      }

      Spacer(modifier = Modifier.height(10.dp))

      if (isGuestMode) {
        Surface(
          color = palette.background,
          shape = RoundedCornerShape(16.dp),
          modifier = Modifier.fillMaxWidth().border(1.dp, palette.border, RoundedCornerShape(16.dp)),
        ) {
          Column(
            modifier = Modifier.padding(20.dp),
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
              text = "Đăng nhập Google để mở kho Drive cá nhân",
              style = MaterialTheme.typography.titleMedium,
              color = palette.textPrimary,
            )
            Text(
              text = "Để duyệt thư mục trong Google Drive riêng của bạn, hãy đăng nhập tài khoản Google. Nếu bạn có link chia sẻ công khai hoặc file trên máy, bạn có thể mở trực tiếp mà không cần đăng nhập.",
              style = MaterialTheme.typography.bodyMedium,
              color = palette.textSecondary,
            )
            if (!errorMessage.isNullOrBlank()) {
              Text(
                text = errorMessage,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.error,
              )
            }
            Button(
              onClick = onSignInForDrive,
              enabled = !isSigningInForDrive,
              shape = RoundedCornerShape(14.dp),
              colors = ButtonDefaults.buttonColors(containerColor = palette.accent),
              modifier =
                Modifier.fillMaxWidth().height(48.dp).testTag("drive_guest_sign_in_button"),
            ) {
              if (isSigningInForDrive) {
                CircularProgressIndicator(
                  modifier = Modifier.size(20.dp),
                  color = MaterialTheme.colorScheme.onPrimary,
                  strokeWidth = 2.dp,
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text("Đang đăng nhập Google…")
              } else {
                Icon(Icons.AutoMirrored.Rounded.Login, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text("Đăng nhập Google để mở Drive")
              }
            }
            if (onLegacySignInForDrive != null) {
              TextButton(
                onClick = onLegacySignInForDrive,
                enabled = !isSigningInForDrive,
                modifier =
                  Modifier.fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("drive_legacy_sign_in_button"),
              ) {
                Text(
                  text = "Đăng nhập Google (Chế độ tương thích)",
                  color = palette.accent,
                )
              }
            }
            OutlinedButton(
              onClick = onSwitchToShareLink,
              shape = RoundedCornerShape(14.dp),
              modifier =
                Modifier.fillMaxWidth().height(48.dp).testTag("fallback_share_link_button"),
            ) {
              Icon(Icons.Rounded.Link, contentDescription = null, modifier = Modifier.size(18.dp))
              Spacer(modifier = Modifier.width(8.dp))
              Text("Mở bằng Link chia sẻ (Không cần login)")
            }
          }
        }
        Spacer(modifier = Modifier.height(20.dp))
      } else if (accessToken == null) {
        Surface(
          color = palette.background,
          shape = RoundedCornerShape(16.dp),
          modifier = Modifier.fillMaxWidth().border(1.dp, palette.border, RoundedCornerShape(16.dp)),
        ) {
          Column(
            modifier = Modifier.padding(20.dp),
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
              text = "Cấp quyền đọc Google Drive",
              style = MaterialTheme.typography.titleMedium,
              color = palette.textPrimary,
            )
            Text(
              text = "Ứng dụng xin quyền chỉ đọc (drive.readonly) để mở thẳng truyện MOBI, AZW3, EPUB, ZIP, 7Z, RAR, PDF, Word từ Drive của bạn.",
              style = MaterialTheme.typography.bodyMedium,
              color = palette.textSecondary,
            )
            if (!errorMessage.isNullOrBlank()) {
              Text(
                text = errorMessage,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.error,
              )
            }
            Button(
              onClick = onRequestConnect,
              shape = RoundedCornerShape(14.dp),
              colors = ButtonDefaults.buttonColors(containerColor = palette.accent),
              modifier = Modifier.fillMaxWidth().height(48.dp).testTag("connect_drive_button"),
            ) {
              Text("Kết nối Google Drive")
            }
            OutlinedButton(
              onClick = onSwitchToShareLink,
              shape = RoundedCornerShape(14.dp),
              modifier = Modifier.fillMaxWidth().height(48.dp).testTag("fallback_share_link_button"),
            ) {
              Icon(Icons.Rounded.Link, contentDescription = null, modifier = Modifier.size(18.dp))
              Spacer(modifier = Modifier.width(8.dp))
              Text("Mở bằng Link chia sẻ Google Drive")
            }
          }
        }
        Spacer(modifier = Modifier.height(20.dp))
      } else {
        Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          OutlinedTextField(
            value = searchQuery,
            onValueChange = onSearchQueryChange,
            placeholder = { Text("Tìm truyện trên Drive…") },
            singleLine = true,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.weight(1f).testTag("drive_search_input"),
          )
          Button(
            onClick = onSearchSubmit,
            shape = RoundedCornerShape(14.dp),
            colors = ButtonDefaults.buttonColors(containerColor = palette.accent),
            modifier = Modifier.height(52.dp),
          ) {
            Icon(Icons.Rounded.Search, contentDescription = "Tìm trên Drive")
          }
        }

        Spacer(modifier = Modifier.height(8.dp))

        if (breadcrumbs.size <= 1 && searchQuery.isBlank()) {
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            DriveBrowseScope.entries.forEach { scopeOption ->
              FilterChip(
                selected = browseScope == scopeOption,
                onClick = { onScopeChange(scopeOption) },
                label = { Text(scopeOption.label) },
                modifier = Modifier.heightIn(min = 48.dp),
              )
            }
          }
          Spacer(modifier = Modifier.height(4.dp))
        }

        LazyRow(
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          contentPadding = PaddingValues(vertical = 2.dp),
        ) {
          itemsIndexed(breadcrumbs) { idx, crumb ->
            FilterChip(
              selected = idx == breadcrumbs.lastIndex,
              onClick = { onBreadcrumbClick(idx) },
              label = { Text(crumb.title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
              modifier = Modifier.heightIn(min = 48.dp),
            )
          }
        }

        Spacer(modifier = Modifier.height(6.dp))
        Text(
          text = "Chạm vào truyện để thêm & đọc Online ngay (không tải về máy) hoặc bấm biểu tượng tải xuống để lưu Offline.",
          style = MaterialTheme.typography.bodySmall,
          color = palette.textSecondary,
        )
        Spacer(modifier = Modifier.height(6.dp))
        HorizontalDivider(color = palette.border)

        if (!errorMessage.isNullOrBlank()) {
          Column(
            modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            Text(
              text = errorMessage,
              style = MaterialTheme.typography.bodyMedium,
              color = MaterialTheme.colorScheme.error,
            )
            OutlinedButton(
              onClick = onSwitchToShareLink,
              shape = RoundedCornerShape(12.dp),
              modifier = Modifier.fillMaxWidth(),
            ) {
              Icon(Icons.Rounded.Link, contentDescription = null, modifier = Modifier.size(18.dp))
              Spacer(modifier = Modifier.width(6.dp))
              Text("Chuyển sang Dán link chia sẻ Drive")
            }
          }
        }

        when {
          isLoading || isImporting -> {
            Box(
              modifier = Modifier.fillMaxWidth().weight(1f),
              contentAlignment = Alignment.Center,
            ) {
              Column(horizontalAlignment = Alignment.CenterHorizontally) {
                CircularProgressIndicator(color = palette.accent)
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                  text = if (isImporting) "Đang xử lý tệp từ Drive…" else "Đang đọc thư mục Drive…",
                  style = MaterialTheme.typography.bodyMedium,
                  color = palette.textSecondary,
                )
              }
            }
          }
          files.isEmpty() -> {
            Box(
              modifier = Modifier.fillMaxWidth().weight(1f).padding(20.dp),
              contentAlignment = Alignment.Center,
            ) {
              Text(
                text = "Không có thư mục hoặc tệp truyện (MOBI, AZW3, EPUB, PDF, ZIP, 7Z, RAR…) tại đây.",
                style = MaterialTheme.typography.bodyMedium,
                color = palette.textSecondary,
              )
            }
          }
          else -> {
            LazyColumn(
              modifier = Modifier.fillMaxWidth().weight(1f),
              contentPadding = PaddingValues(vertical = 8.dp),
              verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              items(files, key = { it.id }) { item ->
                Surface(
                  color = palette.background,
                  shape = RoundedCornerShape(14.dp),
                  modifier =
                    Modifier.fillMaxWidth()
                      .border(1.dp, palette.border, RoundedCornerShape(14.dp))
                      .clickable {
                        if (item.isFolder) onFolderClick(item) else onFileClick(item)
                      },
                ) {
                  Row(
                    modifier = Modifier.padding(start = 14.dp, end = 6.dp, top = 10.dp, bottom = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                  ) {
                    Icon(
                      imageVector =
                        when {
                          item.isFolder -> Icons.Rounded.Folder
                          item.format?.isArchive == true -> Icons.Rounded.FolderZip
                          else -> Icons.Rounded.Description
                        },
                      contentDescription = null,
                      tint = if (item.isFolder) palette.secondaryAccent else palette.accent,
                      modifier = Modifier.size(26.dp),
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                      Text(
                        text = item.name,
                        style = MaterialTheme.typography.bodyLarge,
                        color = palette.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                      )
                      val metaLine =
                        when {
                          item.isFolder -> "Thư mục"
                          item.isGoogleDoc -> "Google Docs • Đọc Online hoặc lưu DOCX"
                          else -> "${item.format?.label ?: "Tệp"} • ${formatBytes(item.sizeBytes)} • Online"
                        }
                      Text(
                        text = metaLine,
                        style = MaterialTheme.typography.bodyMedium,
                        color = palette.textSecondary,
                      )
                    }
                    if (!item.isFolder) {
                      IconButton(
                        onClick = { onDownloadOfflineClick(item) },
                        modifier =
                          Modifier.minimumInteractiveComponentSize()
                            .testTag("drive_download_offline_${item.id}"),
                      ) {
                        Icon(
                          imageVector = Icons.Rounded.DownloadForOffline,
                          contentDescription = "Tải về đọc Offline",
                          tint = palette.accent,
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

@Composable
fun DriveLinkImportDialog(
  onConfirm: (url: String, saveOfflineImmediately: Boolean) -> Unit,
  onDismiss: () -> Unit,
) {
  var urlInput by remember { mutableStateOf("") }
  var saveOffline by remember { mutableStateOf(false) }

  AlertDialog(
    onDismissRequest = onDismiss,
    icon = { Icon(Icons.Rounded.Link, contentDescription = null) },
    title = { Text("Mở truyện từ Link Google Drive / URL", style = MaterialTheme.typography.titleLarge) },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
          text = "Dán liên kết chia sẻ Google Drive (MOBI, AZW3, EPUB, ZIP, 7Z, RAR, CBZ, PDF, DOCX…) hoặc đường dẫn tải tệp trực tiếp.",
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        OutlinedTextField(
          value = urlInput,
          onValueChange = { urlInput = it },
          label = { Text("Liên kết Google Drive hoặc URL") },
          placeholder = { Text("https://drive.google.com/file/d/...") },
          singleLine = false,
          maxLines = 3,
          modifier = Modifier.fillMaxWidth().testTag("drive_link_input"),
        )
        Row(
          modifier =
            Modifier.fillMaxWidth()
              .clickable { saveOffline = !saveOffline }
              .padding(vertical = 4.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Checkbox(
            checked = saveOffline,
            onCheckedChange = { saveOffline = it },
          )
          Spacer(modifier = Modifier.width(6.dp))
          Text(
            text = "Tải lưu Offline ngay (mặc định chỉ thêm đọc Online)",
            style = MaterialTheme.typography.bodyMedium,
          )
        }
      }
    },
    confirmButton = {
      Button(
        onClick = { onConfirm(urlInput.trim(), saveOffline) },
        enabled = urlInput.trim().startsWith("http", ignoreCase = true),
        modifier = Modifier.heightIn(min = 48.dp).testTag("confirm_drive_link_button"),
      ) {
        Text(if (saveOffline) "Tải & Lưu Offline" else "Thêm & Đọc Online")
      }
    },
    dismissButton = {
      TextButton(
        onClick = onDismiss,
        modifier = Modifier.heightIn(min = 48.dp),
      ) {
        Text("Hủy")
      }
    },
  )
}
