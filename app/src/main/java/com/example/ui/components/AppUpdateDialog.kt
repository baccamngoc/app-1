package com.example.ui.components

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DownloadForOffline
import androidx.compose.material.icons.rounded.OpenInBrowser
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.BuildConfig
import com.example.ui.theme.LocalReaderPalette
import com.example.update.ReleaseUpdateInfo
import com.example.viewmodel.AppUpdateState
import java.io.File
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppUpdateSheet(
  configuredRepo: String,
  updateState: AppUpdateState,
  onSaveRepo: (String) -> Unit,
  onCheckUpdate: () -> Unit,
  onDownloadAndInstall: (ReleaseUpdateInfo) -> Unit,
  onOpenInstallPermissionSettings: () -> Unit,
  onTriggerInstallNow: (ReleaseUpdateInfo, File) -> Unit,
  onOpenReleasesPage: (String) -> Unit,
  onShareReleasesLink: (String) -> Unit,
  onShareInstalledApk: () -> Unit,
  onDismiss: () -> Unit,
) {
  val palette = LocalReaderPalette.current
  var repoInput by remember(configuredRepo) { mutableStateOf(configuredRepo) }
  val normalizedPreview = repoInput.trim()

  ModalBottomSheet(
    onDismissRequest = onDismiss,
    containerColor = palette.surface,
  ) {
    Column(
      modifier =
        Modifier.fillMaxWidth()
          .verticalScroll(rememberScrollState())
          .padding(horizontal = 24.dp, vertical = 12.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(
          imageVector = Icons.Rounded.SystemUpdate,
          contentDescription = null,
          tint = palette.accent,
          modifier = Modifier.size(24.dp),
        )
        Spacer(modifier = Modifier.width(10.dp))
        Column {
          Text(
            text = "Cập nhật qua GitHub Releases",
            style = MaterialTheme.typography.titleLarge,
            color = palette.textPrimary,
          )
          Text(
            text = "Phiên bản hiện tại: v${BuildConfig.VERSION_NAME} (Build ${BuildConfig.VERSION_CODE})",
            style = MaterialTheme.typography.bodyMedium,
            color = palette.textSecondary,
          )
        }
      }

      Surface(
        color = palette.background,
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth().border(1.dp, palette.border, RoundedCornerShape(16.dp)),
      ) {
        Column(
          modifier = Modifier.padding(14.dp),
          verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          Text(
            text = "Kho lưu trữ GitHub phát hành APK",
            style = MaterialTheme.typography.titleSmall,
            color = palette.textPrimary,
            fontWeight = FontWeight.SemiBold,
          )
          OutlinedTextField(
            value = repoInput,
            onValueChange = { repoInput = it },
            label = { Text("owner/repo hoặc link GitHub") },
            placeholder = { Text("vd: tenban/muc-giay") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().testTag("github_repo_input"),
          )
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            Button(
              onClick = { onSaveRepo(normalizedPreview) },
              enabled = normalizedPreview.isNotBlank(),
              colors = ButtonDefaults.buttonColors(containerColor = palette.accent),
              shape = RoundedCornerShape(12.dp),
              modifier = Modifier.weight(1f).height(48.dp).testTag("save_check_update_button"),
            ) {
              Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
              Spacer(modifier = Modifier.width(6.dp))
              Text("Lưu & Kiểm tra")
            }
            if (configuredRepo.isNotBlank()) {
              OutlinedButton(
                onClick = { onShareReleasesLink("https://github.com/$configuredRepo/releases") },
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.height(48.dp).testTag("share_apk_releases_button"),
              ) {
                Icon(Icons.Rounded.Share, contentDescription = "Chia sẻ link tải APK", modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Chia sẻ")
              }
            }
          }
        }
      }

      when (updateState) {
        AppUpdateState.Idle -> {
          if (configuredRepo.isNotBlank()) {
            OutlinedButton(
              onClick = onCheckUpdate,
              shape = RoundedCornerShape(14.dp),
              modifier = Modifier.fillMaxWidth().height(48.dp),
            ) {
              Text("Kiểm tra bản phát hành mới nhất")
            }
          }
        }

        AppUpdateState.Checking -> {
          Surface(
            color = palette.background,
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.fillMaxWidth(),
          ) {
            Row(
              modifier = Modifier.padding(16.dp),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              CircularProgressIndicator(
                modifier = Modifier.size(22.dp),
                color = palette.accent,
                strokeWidth = 2.5.dp,
              )
              Spacer(modifier = Modifier.width(12.dp))
              Text(
                text = "Đang kiểm tra bản mới trên GitHub…",
                style = MaterialTheme.typography.bodyMedium,
                color = palette.textPrimary,
              )
            }
          }
        }

        is AppUpdateState.UpToDate -> {
          Surface(
            color = palette.background,
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.fillMaxWidth().border(1.dp, palette.border, RoundedCornerShape(16.dp)),
          ) {
            Row(
              modifier = Modifier.padding(16.dp),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Icon(
                imageVector = Icons.Rounded.CheckCircle,
                contentDescription = null,
                tint = palette.accent,
                modifier = Modifier.size(24.dp),
              )
              Spacer(modifier = Modifier.width(12.dp))
              Text(
                text = "Bạn đang dùng bản mới nhất (v${updateState.versionName} • Build ${updateState.versionCode}).",
                style = MaterialTheme.typography.bodyMedium,
                color = palette.textPrimary,
              )
            }
          }
        }

        is AppUpdateState.UpdateAvailable -> {
          val info = updateState.info
          UpdateInfoCard(
            info = info,
            badgeText =
              if (updateState.alreadyDownloaded) "Đã tải sẵn tệp mới — không cần tải lại"
              else "Phiên bản mới sẵn sàng",
          )
          Button(
            onClick = { onDownloadAndInstall(info) },
            colors = ButtonDefaults.buttonColors(containerColor = palette.accent),
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth().height(50.dp).testTag("download_install_update_button"),
          ) {
            Icon(Icons.Rounded.DownloadForOffline, contentDescription = null)
            Spacer(modifier = Modifier.width(8.dp))
            Text(
              if (updateState.alreadyDownloaded) "Cài đặt đè ngay (Đã tải sẵn)"
              else "Tải APK & Cài đặt (Giữ nguyên dữ liệu)",
            )
          }
          OutlinedButton(
            onClick = { onOpenReleasesPage(info.releasePageUrl) },
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth().height(48.dp),
          ) {
            Icon(Icons.Rounded.OpenInBrowser, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(8.dp))
            Text("Mở trang GitHub Releases")
          }
        }

        is AppUpdateState.Downloading -> {
          val frac =
            if (updateState.totalBytes > 0L) {
              (updateState.bytesRead.toFloat() / updateState.totalBytes.toFloat()).coerceIn(0f, 1f)
            } else null
          Surface(
            color = palette.background,
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.fillMaxWidth().border(1.dp, palette.border, RoundedCornerShape(16.dp)),
          ) {
            Column(
              modifier = Modifier.padding(16.dp),
              verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              Text(
                text = "Đang tải ${updateState.info.apkFileName}…",
                style = MaterialTheme.typography.titleMedium,
                color = palette.textPrimary,
              )
              if (frac != null) {
                LinearProgressIndicator(
                  progress = { frac },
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
              val pct = if (frac != null) "${(frac * 100).roundToInt()}% • " else ""
              val sizes =
                if (updateState.totalBytes > 0L) {
                  "${formatBytes(updateState.bytesRead)} / ${formatBytes(updateState.totalBytes)}"
                } else {
                  formatBytes(updateState.bytesRead)
                }
              Text(
                text = "$pct$sizes",
                style = MaterialTheme.typography.bodyMedium,
                color = palette.textSecondary,
              )
            }
          }
        }

        is AppUpdateState.NeedsInstallPermission -> {
          Surface(
            color = palette.background,
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.fillMaxWidth().border(1.dp, palette.border, RoundedCornerShape(16.dp)),
          ) {
            Column(
              modifier = Modifier.padding(16.dp),
              verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
              Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.Security, contentDescription = null, tint = palette.accent)
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                  text = "Cần cấp quyền cài đặt bản cập nhật",
                  style = MaterialTheme.typography.titleMedium,
                  color = palette.textPrimary,
                )
              }
              Text(
                text = "Tệp ${updateState.info.apkFileName} đã tải xong. Hãy bật “Cho phép từ nguồn này” trong Cài đặt Android để cài đè giữ nguyên toàn bộ truyện & dấu trang.",
                style = MaterialTheme.typography.bodyMedium,
                color = palette.textSecondary,
              )
              Button(
                onClick = onOpenInstallPermissionSettings,
                colors = ButtonDefaults.buttonColors(containerColor = palette.accent),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth().height(48.dp).testTag("open_install_permission_button"),
              ) {
                Text("Mở Cài đặt & Tiếp tục cài")
              }
            }
          }
        }

        is AppUpdateState.ReadyToInstall -> {
          UpdateInfoCard(
            info = updateState.info,
            badgeText = "Sẵn sàng cài đặt đè (giữ nguyên toàn bộ dữ liệu)",
          )
          Button(
            onClick = { onTriggerInstallNow(updateState.info, updateState.apkFile) },
            colors = ButtonDefaults.buttonColors(containerColor = palette.accent),
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth().height(50.dp).testTag("launch_apk_installer_button"),
          ) {
            Icon(Icons.Rounded.SystemUpdate, contentDescription = null)
            Spacer(modifier = Modifier.width(8.dp))
            Text("Mở trình cài đặt Android")
          }
        }

        is AppUpdateState.Error -> {
          Surface(
            color = palette.background,
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.fillMaxWidth().border(1.dp, MaterialTheme.colorScheme.error, RoundedCornerShape(16.dp)),
          ) {
            Column(
              modifier = Modifier.padding(16.dp),
              verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              Text(
                text = updateState.message,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.error,
              )
              if (configuredRepo.isNotBlank()) {
                TextButton(onClick = { onOpenReleasesPage("https://github.com/$configuredRepo/releases") }) {
                  Text("Mở trực tiếp trên trình duyệt")
                }
              }
            }
          }
        }
      }

      HorizontalDivider(color = palette.border)
      OutlinedButton(
        onClick = onShareInstalledApk,
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier.fillMaxWidth().height(48.dp).testTag("update_sheet_share_apk_button"),
      ) {
        Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(18.dp))
        Spacer(modifier = Modifier.width(8.dp))
        Text("Gửi trực tiếp tệp APK (.apk) đang cài")
      }
      Text(
        text = "Cài đè trực tiếp không cần xóa app: dữ liệu truyện Offline, tiến độ đọc và dấu trang được giữ nguyên.",
        style = MaterialTheme.typography.bodySmall,
        color = palette.textSecondary,
      )
      Spacer(modifier = Modifier.height(12.dp))
    }
  }
}

@Composable
private fun UpdateInfoCard(
  info: ReleaseUpdateInfo,
  badgeText: String,
) {
  val palette = LocalReaderPalette.current
  Surface(
    color = palette.background,
    shape = RoundedCornerShape(16.dp),
    modifier = Modifier.fillMaxWidth().border(1.dp, palette.border, RoundedCornerShape(16.dp)),
  ) {
    Column(
      modifier = Modifier.padding(16.dp),
      verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      Text(
        text = badgeText,
        style = MaterialTheme.typography.labelLarge,
        color = palette.accent,
        fontWeight = FontWeight.Bold,
      )
      Text(
        text = "Mực Giấy v${info.versionName} (Build ${info.versionCode})",
        style = MaterialTheme.typography.titleMedium,
        color = palette.textPrimary,
      )
      if (info.sizeBytes > 0L) {
        Text(
          text = "Dung lượng gói APK: ${formatBytes(info.sizeBytes)}",
          style = MaterialTheme.typography.bodyMedium,
          color = palette.textSecondary,
        )
      }
      if (info.releaseNotes.isNotBlank()) {
        Text(
          text = info.releaseNotes,
          style = MaterialTheme.typography.bodyMedium,
          color = palette.textPrimary,
        )
      }
    }
  }
}
