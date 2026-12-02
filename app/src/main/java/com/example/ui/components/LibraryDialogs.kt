package com.example.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Login
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Smartphone
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.BuildConfig
import com.example.model.CloudBook
import com.example.model.StorageStats
import com.example.ui.theme.LocalReaderPalette
import com.google.firebase.auth.FirebaseUser

@Composable
fun RenameBookDialog(
  book: CloudBook,
  onConfirm: (title: String, author: String) -> Unit,
  onDismiss: () -> Unit,
) {
  var title by remember(book.id) { mutableStateOf(book.title) }
  var author by remember(book.id) { mutableStateOf(book.author) }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("Chỉnh sửa thông tin truyện", style = MaterialTheme.typography.titleLarge) },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        OutlinedTextField(
          value = title,
          onValueChange = { if (it.length <= 200) title = it },
          label = { Text("Tên truyện") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
          value = author,
          onValueChange = { if (it.length <= 150) author = it },
          label = { Text("Tác giả") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth(),
        )
      }
    },
    confirmButton = {
      Button(
        onClick = { onConfirm(title, author) },
        enabled = title.trim().isNotEmpty(),
        modifier = Modifier.heightIn(min = 48.dp),
      ) {
        Text("Lưu")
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AccountProfileSheet(
  user: FirebaseUser?,
  totalBooks: Int,
  localBooks: Int,
  storageStats: StorageStats,
  configuredUpdateRepo: String,
  isNightMode: Boolean,
  isSigningIn: Boolean = false,
  onToggleNightMode: () -> Unit,
  onClearOnlineCache: () -> Unit,
  onClearAllOffline: () -> Unit,
  onOpenAppUpdate: () -> Unit,
  onShareApkReleases: () -> Unit,
  onShareInstalledApk: () -> Unit,
  onSignInWithGoogle: () -> Unit,
  onLegacySignInWithGoogle: (() -> Unit)? = null,
  onSignOut: () -> Unit,
  onDismiss: () -> Unit,
) {
  val palette = LocalReaderPalette.current
  var confirmClearOffline by remember { mutableStateOf(false) }

  if (confirmClearOffline) {
    AlertDialog(
      onDismissRequest = { confirmClearOffline = false },
      title = { Text("Xóa toàn bộ tệp Offline?") },
      text = {
        Text(
          "Các tệp truyện đã tải về máy sẽ bị xóa để giải phóng ${formatBytes(storageStats.offlineBytes)}. Danh sách truyện, tiến độ đọc, dấu trang và liên kết Drive vẫn được giữ nguyên."
        )
      },
      confirmButton = {
        Button(
          onClick = {
            confirmClearOffline = false
            onClearAllOffline()
          },
          colors =
            ButtonDefaults.buttonColors(
              containerColor = MaterialTheme.colorScheme.error,
              contentColor = MaterialTheme.colorScheme.onError,
            ),
        ) {
          Text("Xóa bản Offline")
        }
      },
      dismissButton = {
        TextButton(onClick = { confirmClearOffline = false }) {
          Text("Hủy")
        }
      },
    )
  }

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
      Text(
        text = if (user == null) "Chế độ máy & Dung lượng" else "Tài khoản & Dung lượng",
        style = MaterialTheme.typography.titleLarge,
        color = palette.textPrimary,
      )
      Surface(
        color = palette.background,
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth(),
      ) {
        Column(modifier = Modifier.padding(16.dp)) {
          Text(
            text =
              when {
                user == null -> "Độc giả trên máy (Chưa đăng nhập)"
                !user.displayName.isNullOrBlank() -> user.displayName!!
                else -> "Độc giả Thư Viện"
              },
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            color = palette.textPrimary,
          )
          if (user != null && !user.email.isNullOrBlank()) {
            Text(
              text = user.email!!,
              style = MaterialTheme.typography.bodyMedium,
              color = palette.textSecondary,
            )
          } else if (user == null) {
            Text(
              text = "Đọc tệp trên máy & dán link không cần tài khoản",
              style = MaterialTheme.typography.bodyMedium,
              color = palette.textSecondary,
            )
          }
          Spacer(modifier = Modifier.height(10.dp))
          Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
              imageVector = if (user == null) Icons.Rounded.Smartphone else Icons.Rounded.CloudDone,
              contentDescription = null,
              tint = palette.accent,
              modifier = Modifier.size(18.dp),
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
              text =
                if (user == null) {
                  "$totalBooks đầu truyện • $localBooks bản lưu Offline"
                } else {
                  "Đã đồng bộ $totalBooks đầu truyện • $localBooks bản Offline"
                },
              style = MaterialTheme.typography.bodyMedium,
              color = palette.textPrimary,
            )
          }
        }
      }

      // Storage & Cache Manager card
      Surface(
        color = palette.background,
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth(),
      ) {
        Column(
          modifier = Modifier.padding(16.dp),
          verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
              Icon(
                imageVector = Icons.Rounded.Storage,
                contentDescription = null,
                tint = palette.accent,
                modifier = Modifier.size(18.dp),
              )
              Spacer(modifier = Modifier.width(8.dp))
              Text(
                text = "Quản lý dung lượng",
                style = MaterialTheme.typography.titleMedium,
                color = palette.textPrimary,
                fontWeight = FontWeight.SemiBold,
              )
            }
            Text(
              text = formatBytes(storageStats.totalBytes),
              style = MaterialTheme.typography.labelLarge,
              color = palette.accent,
              fontWeight = FontWeight.Bold,
            )
          }

          StorageMetricRow(
            label = "Truyện tải Offline (${storageStats.offlineBookCount})",
            value = formatBytes(storageStats.offlineBytes),
          )
          StorageMetricRow(
            label = "Bộ nhớ đệm Online (${storageStats.onlineCacheCount}/3 gần nhất)",
            value = formatBytes(storageStats.onlineCacheBytes),
          )
          StorageMetricRow(
            label = "Ảnh bìa & tệp tạm",
            value = formatBytes(storageStats.coversAndTempBytes),
          )

          Spacer(modifier = Modifier.height(4.dp))

          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            OutlinedButton(
              onClick = onClearOnlineCache,
              enabled = storageStats.onlineCacheBytes + storageStats.coversAndTempBytes > 0L,
              shape = RoundedCornerShape(12.dp),
              modifier = Modifier.weight(1f).height(48.dp).testTag("clear_online_cache_button"),
            ) {
              Icon(Icons.Rounded.CleaningServices, contentDescription = null, modifier = Modifier.size(16.dp))
              Spacer(modifier = Modifier.width(6.dp))
              Text("Xóa cache", maxLines = 1)
            }
            OutlinedButton(
              onClick = { confirmClearOffline = true },
              enabled = storageStats.offlineBytes > 0L,
              shape = RoundedCornerShape(12.dp),
              modifier = Modifier.weight(1f).height(48.dp).testTag("clear_all_offline_button"),
            ) {
              Icon(Icons.Rounded.DeleteSweep, contentDescription = null, modifier = Modifier.size(16.dp))
              Spacer(modifier = Modifier.width(6.dp))
              Text("Xóa Offline", maxLines = 1)
            }
          }
        }
      }

      // App version & GitHub APK auto-updater card
      Surface(
        color = palette.background,
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth(),
      ) {
        Column(
          modifier = Modifier.padding(16.dp),
          verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
              Icon(
                imageVector = Icons.Rounded.SystemUpdate,
                contentDescription = null,
                tint = palette.accent,
                modifier = Modifier.size(18.dp),
              )
              Spacer(modifier = Modifier.width(8.dp))
              Text(
                text = "Phiên bản & Cập nhật GitHub",
                style = MaterialTheme.typography.titleMedium,
                color = palette.textPrimary,
                fontWeight = FontWeight.SemiBold,
              )
            }
            Text(
              text = "v${BuildConfig.VERSION_NAME}",
              style = MaterialTheme.typography.labelLarge,
              color = palette.accent,
              fontWeight = FontWeight.Bold,
            )
          }
          Text(
            text =
              if (configuredUpdateRepo.isNotBlank()) "Repo: $configuredUpdateRepo (Cài đè giữ dữ liệu)"
              else "Chưa gắn repo GitHub — bấm để cấu hình kiểm tra APK mới",
            style = MaterialTheme.typography.bodySmall,
            color = palette.textSecondary,
          )
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            OutlinedButton(
              onClick = onOpenAppUpdate,
              shape = RoundedCornerShape(12.dp),
              modifier = Modifier.weight(1f).height(48.dp).testTag("check_update_button"),
            ) {
              Icon(Icons.Rounded.SystemUpdate, contentDescription = null, modifier = Modifier.size(16.dp))
              Spacer(modifier = Modifier.width(6.dp))
              Text("Kiểm tra bản mới", maxLines = 1)
            }
            if (configuredUpdateRepo.isNotBlank()) {
              OutlinedButton(
                onClick = onShareApkReleases,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.height(48.dp).testTag("share_apk_from_profile_button"),
              ) {
                Icon(Icons.Rounded.Share, contentDescription = "Chia sẻ link GitHub Releases", modifier = Modifier.size(16.dp))
              }
            }
          }
          OutlinedButton(
            onClick = onShareInstalledApk,
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth().height(48.dp).testTag("share_installed_apk_button"),
          ) {
            Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text("Gửi file APK (.apk) cho máy khác", maxLines = 1)
          }
        }
      }

      HorizontalDivider(color = palette.border)

      OutlinedButton(
        onClick = onToggleNightMode,
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier.fillMaxWidth().height(48.dp),
      ) {
        Icon(
          imageVector = if (isNightMode) Icons.Rounded.LightMode else Icons.Rounded.DarkMode,
          contentDescription = null,
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(if (isNightMode) "Chuyển sang Giấy Ấm ban ngày" else "Bật Chế độ Đọc Ban Đêm")
      }

      if (user == null) {
        Button(
          onClick = onSignInWithGoogle,
          enabled = !isSigningIn,
          shape = RoundedCornerShape(14.dp),
          colors =
            ButtonDefaults.buttonColors(
              containerColor = palette.accent,
              contentColor = MaterialTheme.colorScheme.onPrimary,
            ),
          modifier = Modifier.fillMaxWidth().height(50.dp).testTag("guest_sign_in_button"),
        ) {
          if (isSigningIn) {
            CircularProgressIndicator(
              modifier = Modifier.size(20.dp),
              color = MaterialTheme.colorScheme.onPrimary,
              strokeWidth = 2.dp,
            )
            Spacer(modifier = Modifier.width(10.dp))
            Text("Đang kết nối Google…")
          } else {
            Icon(Icons.AutoMirrored.Rounded.Login, contentDescription = null)
            Spacer(modifier = Modifier.width(8.dp))
            Text("Đăng nhập Google (Mở Drive & Đồng bộ)")
          }
        }
        if (onLegacySignInWithGoogle != null) {
          TextButton(
            onClick = onLegacySignInWithGoogle,
            enabled = !isSigningIn,
            modifier =
              Modifier.fillMaxWidth()
                .heightIn(min = 48.dp)
                .testTag("profile_legacy_sign_in_button"),
          ) {
            Text(
              text = "Đăng nhập Google (Chế độ tương thích)",
              color = palette.accent,
            )
          }
        }
      } else {
        Button(
          onClick = onSignOut,
          shape = RoundedCornerShape(14.dp),
          colors =
            ButtonDefaults.buttonColors(
              containerColor = MaterialTheme.colorScheme.errorContainer,
              contentColor = MaterialTheme.colorScheme.onErrorContainer,
            ),
          modifier = Modifier.fillMaxWidth().height(48.dp).testTag("sign_out_button"),
        ) {
          Icon(Icons.AutoMirrored.Rounded.Logout, contentDescription = null)
          Spacer(modifier = Modifier.width(8.dp))
          Text("Đăng xuất khỏi Google")
        }
      }

      Spacer(modifier = Modifier.height(16.dp))
    }
  }
}

@Composable
private fun StorageMetricRow(label: String, value: String) {
  val palette = LocalReaderPalette.current
  Row(
    modifier = Modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.SpaceBetween,
  ) {
    Text(
      text = label,
      style = MaterialTheme.typography.bodyMedium,
      color = palette.textSecondary,
    )
    Text(
      text = value,
      style = MaterialTheme.typography.bodyMedium,
      color = palette.textPrimary,
      fontWeight = FontWeight.Medium,
    )
  }
}

fun formatBytes(bytes: Long): String =
  when {
    bytes <= 0L -> "0 B"
    bytes < 1024L -> "$bytes B"
    bytes < 1024L * 1024L -> "${bytes / 1024L} KB"
    else -> String.format("%.1f MB", bytes / (1024.0 * 1024.0))
  }
