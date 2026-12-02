package com.example.ui.components

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.CloudQueue
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DownloadForOffline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.OfflinePin
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.BookFormat
import com.example.model.LibraryBookUi
import com.example.ui.theme.LocalReaderPalette
import kotlin.math.roundToInt

/**
 * Featured Continue Reading Bookplate Hero Card with warm atmospheric glow,
 * tactile 2:3 book cover, spring-animated progress, and 1-tap Resume CTA.
 */
@Composable
fun ContinueReadingHeroCard(
  item: LibraryBookUi,
  onResumeClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val palette = LocalReaderPalette.current
  val book = item.cloud
  val pct = book.progressPercent.roundToInt().coerceIn(0, 100)
  val animatedProgress by
    animateFloatAsState(
      targetValue = (pct / 100f).coerceIn(0f, 1f),
      animationSpec = spring(dampingRatio = 0.88f, stiffness = Spring.StiffnessMediumLow),
      label = "hero_progress",
    )

  Surface(
    color = palette.surface,
    shape = RoundedCornerShape(24.dp),
    tonalElevation = 4.dp,
    shadowElevation = 2.dp,
    modifier =
      modifier
        .fillMaxWidth()
        .border(1.dp, palette.border, RoundedCornerShape(24.dp))
        .clickable(onClick = onResumeClick),
  ) {
    Box(
      modifier =
        Modifier.fillMaxWidth()
          .background(
            Brush.radialGradient(
              colors = listOf(palette.warmGlow, palette.surface.copy(alpha = 0f)),
              center = Offset(120f, 90f),
              radius = 520f,
            )
          )
    ) {
      Row(
        modifier = Modifier.padding(18.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        TactileBookCover(
          title = book.title,
          format = book.bookFormat,
          coverPath = item.coverPath,
          showTitleOnSpineFallback = true,
          modifier = Modifier.size(width = 82.dp, height = 122.dp),
        )
        Spacer(modifier = Modifier.width(16.dp))
        Column(modifier = Modifier.weight(1f)) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            Surface(
              color = palette.accent.copy(alpha = 0.14f),
              shape = CircleShape,
            ) {
              Text(
                text = stringResource(id = R.string.library_continue_reading).uppercase(),
                style = MaterialTheme.typography.labelSmall,
                color = palette.accent,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
              )
            }
            FormatPill(format = book.bookFormat)
          }

          Spacer(modifier = Modifier.height(8.dp))

          Text(
            text = book.title,
            style = MaterialTheme.typography.titleLarge,
            color = palette.textPrimary,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
          )
          Spacer(modifier = Modifier.height(2.dp))
          Text(
            text = book.author.ifBlank { "Không rõ tác giả" },
            style = MaterialTheme.typography.bodyMedium,
            color = palette.textSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )

          Spacer(modifier = Modifier.height(12.dp))

          LinearProgressIndicator(
            progress = { animatedProgress },
            color = palette.accent,
            trackColor = palette.surfaceHigh,
            modifier = Modifier.fillMaxWidth().height(7.dp).clip(RoundedCornerShape(4.dp)),
          )

          Spacer(modifier = Modifier.height(10.dp))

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
              style = MaterialTheme.typography.bodySmall,
              color = palette.textSecondary,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
              modifier = Modifier.weight(1f).padding(end = 10.dp),
            )
            Button(
              onClick = onResumeClick,
              shape = RoundedCornerShape(14.dp),
              colors = ButtonDefaults.buttonColors(containerColor = palette.accent),
              contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
              modifier = Modifier.heightIn(min = 48.dp).testTag("resume_reading_button"),
            ) {
              Icon(
                imageVector = Icons.AutoMirrored.Rounded.MenuBook,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
              )
              Spacer(modifier = Modifier.width(6.dp))
              Text(stringResource(id = R.string.library_resume_button))
            }
          }
        }
      }
    }
  }
}

/**
 * Bookshelf item card with 2:3 tactile cover/spine, progress bar,
 * clear storage indicator, and >=48dp action targets with >=8dp spacing.
 */
@Composable
fun BookShelfItemCard(
  item: LibraryBookUi,
  onClick: () -> Unit,
  onDownloadOffline: () -> Unit,
  onRemoveOffline: () -> Unit,
  onToggleFavorite: () -> Unit,
  onRename: () -> Unit,
  onDelete: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val palette = LocalReaderPalette.current
  val book = item.cloud
  val pct = book.progressPercent.roundToInt().coerceIn(0, 100)
  val animatedProgress by
    animateFloatAsState(
      targetValue = (pct / 100f).coerceIn(0f, 1f),
      animationSpec = spring(dampingRatio = 0.9f, stiffness = Spring.StiffnessMediumLow),
      label = "shelf_progress_${book.id}",
    )
  var menuExpanded by remember { mutableStateOf(false) }

  Surface(
    color = palette.surface,
    shape = RoundedCornerShape(20.dp),
    tonalElevation = 1.dp,
    modifier =
      modifier
        .fillMaxWidth()
        .border(1.dp, palette.border, RoundedCornerShape(20.dp))
        .clickable(onClick = onClick)
        .testTag("book_item_${book.id}"),
  ) {
    Row(
      modifier = Modifier.padding(14.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      TactileBookCover(
        title = book.title,
        format = book.bookFormat,
        coverPath = item.coverPath,
        showTitleOnSpineFallback = false,
        modifier = Modifier.size(width = 60.dp, height = 90.dp),
      )

      Spacer(modifier = Modifier.width(14.dp))

      Column(modifier = Modifier.weight(1f)) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          FormatPill(format = book.bookFormat)
          if (book.fileSizeBytes > 0L) {
            Text(
              text = formatBytes(book.fileSizeBytes),
              style = MaterialTheme.typography.labelSmall,
              color = palette.textSecondary,
              maxLines = 1,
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

        if (pct > 0 || book.currentUnitIndex > 0) {
          Spacer(modifier = Modifier.height(6.dp))
          LinearProgressIndicator(
            progress = { animatedProgress },
            color = palette.accent,
            trackColor = palette.surfaceHigh,
            modifier = Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(2.dp)),
          )
        }

        Spacer(modifier = Modifier.height(6.dp))

        when {
          item.hasOfflineFile -> {
            StatusBadgeRow(
              icon = Icons.Rounded.OfflinePin,
              text = "Offline • Phần ${book.currentUnitIndex + 1}/${book.totalUnits} • $pct%",
              color = palette.accent,
            )
          }
          item.hasOnlineCache -> {
            StatusBadgeRow(
              icon = Icons.Rounded.CloudQueue,
              text = "Đệm nhanh • Phần ${book.currentUnitIndex + 1}/${book.totalUnits} • $pct%",
              color = palette.accent,
            )
          }
          item.cloud.canFetchOnline -> {
            val onlineLabel =
              if (book.driveFileId.isNotBlank()) "Drive Online • Chạm đọc ngay"
              else "URL Online • Chạm đọc ngay"
            StatusBadgeRow(
              icon = Icons.Rounded.CloudQueue,
              text = onlineLabel,
              color = palette.secondaryAccent,
            )
          }
          else -> {
            StatusBadgeRow(
              icon = Icons.Rounded.CloudDownload,
              text = stringResource(id = R.string.library_missing_local),
              color = palette.secondaryAccent,
            )
          }
        }
      }

      Spacer(modifier = Modifier.width(8.dp))

      Column(
        horizontalAlignment = Alignment.End,
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          if (!item.hasOfflineFile && book.canFetchOnline) {
            IconButton(
              onClick = onDownloadOffline,
              modifier =
                Modifier.minimumInteractiveComponentSize()
                  .testTag("download_offline_${book.id}"),
            ) {
              Icon(
                imageVector = Icons.Rounded.DownloadForOffline,
                contentDescription = "Tải về đọc Offline",
                tint = palette.accent,
              )
            }
          }
          IconButton(
            onClick = onToggleFavorite,
            modifier = Modifier.minimumInteractiveComponentSize(),
          ) {
            Icon(
              imageVector = if (book.favorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
              contentDescription = if (book.favorite) "Bỏ yêu thích" else "Yêu thích",
              tint = if (book.favorite) palette.accent else palette.textSecondary,
            )
          }
        }

        Box {
          IconButton(
            onClick = { menuExpanded = true },
            modifier = Modifier.minimumInteractiveComponentSize(),
          ) {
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
private fun StatusBadgeRow(
  icon: androidx.compose.ui.graphics.vector.ImageVector,
  text: String,
  color: androidx.compose.ui.graphics.Color,
) {
  Row(verticalAlignment = Alignment.CenterVertically) {
    Icon(
      imageVector = icon,
      contentDescription = null,
      tint = color,
      modifier = Modifier.size(15.dp),
    )
    Spacer(modifier = Modifier.width(5.dp))
    Text(
      text = text,
      style = MaterialTheme.typography.labelSmall,
      color = color,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
    )
  }
}

@Composable
fun FormatPill(format: BookFormat) {
  val color = formatAccentColor(format)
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

@Composable
fun EmptyLibraryState(
  hasActiveFilter: Boolean,
  onPickSource: () -> Unit,
) {
  val palette = LocalReaderPalette.current
  Column(
    modifier = Modifier.fillMaxSize().padding(horizontal = 28.dp, vertical = 20.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.Center,
  ) {
    Surface(
      shape = RoundedCornerShape(24.dp),
      color = palette.surface,
      tonalElevation = 2.dp,
      modifier = Modifier.border(1.dp, palette.border, RoundedCornerShape(24.dp)),
    ) {
      Image(
        painter = painterResource(id = R.drawable.img_empty_bookshelf),
        contentDescription = stringResource(id = R.string.library_empty_title),
        contentScale = ContentScale.Crop,
        modifier = Modifier.size(width = 250.dp, height = 186.dp).clip(RoundedCornerShape(24.dp)),
      )
    }
    Spacer(modifier = Modifier.height(22.dp))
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
        modifier = Modifier.heightIn(min = 48.dp).testTag("empty_import_button"),
      ) {
        Icon(Icons.Rounded.Add, contentDescription = null)
        Spacer(modifier = Modifier.width(8.dp))
        Text("Mở truyện từ Máy hoặc Drive")
      }
    }
  }
}
