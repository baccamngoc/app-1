package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.CloudBookmark
import com.example.model.CloudReaderPreferences
import com.example.model.ReaderFontFamily
import com.example.model.ReaderThemeMode
import com.example.ui.theme.LocalReaderPalette
import com.example.ui.theme.toComposeFontFamily
import com.example.ui.theme.toPalette
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ReaderSettingsSheet(
  preferences: CloudReaderPreferences,
  onSelectTheme: (ReaderThemeMode) -> Unit,
  onSelectFont: (ReaderFontFamily) -> Unit,
  onFontSizeChange: (Int) -> Unit,
  onLineHeightChange: (Int) -> Unit,
  onMarginChange: (Int) -> Unit,
  onWarmFilterChange: (Int) -> Unit,
  onDismiss: () -> Unit,
) {
  val palette = LocalReaderPalette.current
  val currentTheme = preferences.parsedThemeMode
  val currentFont = preferences.parsedFontFamily

  var previewFontSize by remember(preferences.fontSizeSp) {
    mutableStateOf(preferences.fontSizeSp.toFloat())
  }
  var previewLineHeight by remember(preferences.lineHeightPercent) {
    mutableStateOf(preferences.lineHeightPercent.toFloat())
  }
  var previewMargin by remember(preferences.horizontalMarginDp) {
    mutableStateOf(preferences.horizontalMarginDp.toFloat())
  }
  var previewWarmFilter by remember(preferences.warmFilterPercent) {
    mutableStateOf(preferences.warmFilterPercent.toFloat())
  }

  ModalBottomSheet(
    onDismissRequest = onDismiss,
    containerColor = palette.surface,
  ) {
    Column(
      modifier =
        Modifier.fillMaxWidth()
          .verticalScroll(rememberScrollState())
          .padding(horizontal = 24.dp, vertical = 8.dp),
      verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
      Text(
        text = "Tùy chỉnh trang đọc & Ánh sáng",
        style = MaterialTheme.typography.titleLarge,
        color = palette.textPrimary,
      )

      // Live Reading Preview card so users see typography/theme adjustments instantaneously
      val warmStrength = (previewWarmFilter / 100f).coerceIn(0f, 0.45f)
      Surface(
        color = palette.background,
        shape = RoundedCornerShape(18.dp),
        modifier =
          Modifier.fillMaxWidth()
            .border(1.dp, palette.border, RoundedCornerShape(18.dp)),
      ) {
        Box(modifier = Modifier.fillMaxWidth()) {
          Column(
            modifier =
              Modifier.fillMaxWidth()
                .padding(horizontal = previewMargin.roundToInt().coerceIn(8, 40).dp, vertical = 14.dp),
          ) {
            Text(
              text = "XEM TRƯỚC TRANG SÁCH",
              style = MaterialTheme.typography.labelSmall,
              color = palette.accent,
              fontWeight = FontWeight.Bold,
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
              text = "Dưới ánh đèn ấm, từng dòng chữ hiện lên rõ ràng trên trang giấy dịu mắt để bạn đọc liền mạch hàng giờ.",
              fontFamily = currentFont.toComposeFontFamily(),
              fontSize = previewFontSize.roundToInt().coerceIn(14, 32).sp,
              lineHeight =
                (previewFontSize * (previewLineHeight / 100f)).coerceIn(18f, 68f).sp,
              color = palette.textPrimary,
              maxLines = 3,
              overflow = TextOverflow.Ellipsis,
            )
          }
          if (warmStrength > 0.01f) {
            Box(
              modifier =
                Modifier.matchParentSize()
                  .clip(RoundedCornerShape(18.dp))
                  .background(palette.amberFilterTint.copy(alpha = warmStrength * 0.42f))
            )
          }
        }
      }

      // Theme swatches
      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
          text = "Nền giấy & Chế độ ban đêm",
          style = MaterialTheme.typography.labelLarge,
          color = palette.textSecondary,
        )
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          ReaderThemeMode.entries.forEach { mode ->
            val modePalette = mode.toPalette()
            val selected = mode == currentTheme
            Column(
              modifier =
                Modifier.weight(1f)
                  .heightIn(min = 64.dp)
                  .clip(RoundedCornerShape(14.dp))
                  .background(modePalette.background)
                  .border(
                    width = if (selected) 2.dp else 1.dp,
                    color = if (selected) palette.accent else modePalette.border,
                    shape = RoundedCornerShape(14.dp),
                  )
                  .clickable { onSelectTheme(mode) }
                  .padding(vertical = 10.dp, horizontal = 6.dp)
                  .testTag("theme_swatch_${mode.name}"),
              horizontalAlignment = Alignment.CenterHorizontally,
              verticalArrangement = Arrangement.Center,
            ) {
              Box(
                modifier = Modifier.size(22.dp).clip(CircleShape).background(modePalette.accent),
                contentAlignment = Alignment.Center,
              ) {
                if (selected) {
                  Icon(
                    imageVector = Icons.Rounded.Check,
                    contentDescription = mode.displayName,
                    tint = modePalette.background,
                    modifier = Modifier.size(14.dp),
                  )
                }
              }
              Spacer(modifier = Modifier.height(6.dp))
              Text(
                text = mode.displayName,
                style = MaterialTheme.typography.labelSmall,
                color = modePalette.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
            }
          }
        }
      }

      // Font family selector
      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
          text = "Phông chữ đọc",
          style = MaterialTheme.typography.labelLarge,
          color = palette.textSecondary,
        )
        FlowRow(
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          ReaderFontFamily.entries.forEach { font ->
            val selected = font == currentFont
            FilterChip(
              selected = selected,
              onClick = { onSelectFont(font) },
              label = {
                Text(
                  text = font.displayName,
                  fontFamily = font.toComposeFontFamily(),
                )
              },
              colors =
                FilterChipDefaults.filterChipColors(
                  selectedContainerColor = palette.accent,
                  selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
                  containerColor = palette.background,
                  labelColor = palette.textPrimary,
                ),
              modifier = Modifier.heightIn(min = 48.dp),
            )
          }
        }
      }

      SliderSettingRow(
        label = "Cỡ chữ",
        valueText = "${previewFontSize.roundToInt()} sp",
        value = previewFontSize,
        range = 14f..32f,
        onValueChange = { previewFontSize = it },
        onValueChangeFinished = { onFontSizeChange(previewFontSize.roundToInt()) },
      )

      SliderSettingRow(
        label = "Giãn dòng",
        valueText = "${String.format("%.1f", previewLineHeight / 100.0)}x",
        value = previewLineHeight,
        range = 120f..220f,
        onValueChange = { previewLineHeight = it },
        onValueChangeFinished = { onLineHeightChange(previewLineHeight.roundToInt()) },
      )

      SliderSettingRow(
        label = "Lề trang hai bên",
        valueText = "${previewMargin.roundToInt()} dp",
        value = previewMargin,
        range = 8f..40f,
        onValueChange = { previewMargin = it },
        onValueChangeFinished = { onMarginChange(previewMargin.roundToInt()) },
      )

      SliderSettingRow(
        label = "Lọc ánh sáng xanh (Vàng ấm)",
        valueText = "${previewWarmFilter.roundToInt()}%",
        value = previewWarmFilter,
        range = 0f..50f,
        onValueChange = { previewWarmFilter = it },
        onValueChangeFinished = { onWarmFilterChange(previewWarmFilter.roundToInt()) },
      )

      Spacer(modifier = Modifier.height(16.dp))
    }
  }
}

@Composable
private fun SliderSettingRow(
  label: String,
  valueText: String,
  value: Float,
  range: ClosedFloatingPointRange<Float>,
  onValueChange: (Float) -> Unit,
  onValueChangeFinished: () -> Unit,
) {
  val palette = LocalReaderPalette.current
  Column {
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceBetween,
    ) {
      Text(label, style = MaterialTheme.typography.bodyMedium, color = palette.textPrimary)
      Text(
        valueText,
        style = MaterialTheme.typography.labelLarge,
        color = palette.accent,
        fontWeight = FontWeight.SemiBold,
      )
    }
    Slider(
      value = value,
      onValueChange = onValueChange,
      valueRange = range,
      onValueChangeFinished = onValueChangeFinished,
      colors = SliderDefaults.colors(thumbColor = palette.accent, activeTrackColor = palette.accent),
    )
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TocAndBookmarksSheet(
  unitTitles: List<String>,
  currentUnitIndex: Int,
  bookmarks: List<CloudBookmark>,
  onSelectUnit: (Int) -> Unit,
  onDeleteBookmark: (String) -> Unit,
  onDismiss: () -> Unit,
) {
  val palette = LocalReaderPalette.current
  var selectedTab by remember { mutableIntStateOf(0) }

  ModalBottomSheet(
    onDismissRequest = onDismiss,
    containerColor = palette.surface,
  ) {
    Column(modifier = Modifier.fillMaxWidth().heightIn(min = 320.dp, max = 560.dp)) {
      TabRow(
        selectedTabIndex = selectedTab,
        containerColor = palette.surface,
        contentColor = palette.accent,
      ) {
        Tab(
          selected = selectedTab == 0,
          onClick = { selectedTab = 0 },
          modifier = Modifier.heightIn(min = 48.dp),
          text = { Text("Mục lục (${unitTitles.size})") },
        )
        Tab(
          selected = selectedTab == 1,
          onClick = { selectedTab = 1 },
          modifier = Modifier.heightIn(min = 48.dp),
          text = { Text("Dấu trang (${bookmarks.size})") },
        )
      }

      if (selectedTab == 0) {
        LazyColumn(modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
          items(unitTitles.size) { index ->
            val isCurrent = index == currentUnitIndex
            Row(
              modifier =
                Modifier.fillMaxWidth()
                  .heightIn(min = 52.dp)
                  .clickable {
                    onSelectUnit(index)
                    onDismiss()
                  }
                  .background(
                    if (isCurrent) palette.accent.copy(alpha = 0.12f) else palette.surface
                  )
                  .padding(horizontal = 20.dp, vertical = 14.dp),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Text(
                text = "${index + 1}.",
                style = MaterialTheme.typography.labelLarge,
                color = if (isCurrent) palette.accent else palette.textSecondary,
                modifier = Modifier.width(40.dp),
              )
              Text(
                text = unitTitles[index],
                style = MaterialTheme.typography.bodyLarge,
                color = if (isCurrent) palette.accent else palette.textPrimary,
                fontWeight = if (isCurrent) FontWeight.SemiBold else FontWeight.Normal,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
              )
            }
            HorizontalDivider(color = palette.border.copy(alpha = 0.5f))
          }
        }
      } else {
        if (bookmarks.isEmpty()) {
          Box(
            modifier = Modifier.fillMaxWidth().padding(32.dp),
            contentAlignment = Alignment.Center,
          ) {
            Text(
              text = "Chưa có dấu trang nào. Nhấn biểu tượng đánh dấu trên thanh đọc để lưu lại đoạn hay.",
              style = MaterialTheme.typography.bodyMedium,
              color = palette.textSecondary,
            )
          }
        } else {
          LazyColumn(modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
            items(bookmarks.size, key = { bookmarks[it].id }) { idx ->
              val bm = bookmarks[idx]
              Surface(
                color = palette.background,
                shape = RoundedCornerShape(16.dp),
                modifier =
                  Modifier.fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp)
                    .border(1.dp, palette.border, RoundedCornerShape(16.dp))
                    .clickable {
                      onSelectUnit(bm.unitIndex.toInt())
                      onDismiss()
                    },
              ) {
                Row(
                  modifier = Modifier.padding(14.dp),
                  verticalAlignment = Alignment.Top,
                ) {
                  Icon(
                    imageVector = Icons.Rounded.Bookmark,
                    contentDescription = null,
                    tint = palette.accent,
                    modifier = Modifier.padding(top = 2.dp).size(20.dp),
                  )
                  Spacer(modifier = Modifier.width(10.dp))
                  Column(modifier = Modifier.weight(1f)) {
                    Text(
                      text = bm.unitTitle.ifBlank { "Phần ${bm.unitIndex + 1}" },
                      style = MaterialTheme.typography.labelLarge,
                      color = palette.accent,
                    )
                    if (bm.excerpt.isNotBlank()) {
                      Spacer(modifier = Modifier.height(4.dp))
                      Text(
                        text = "“${bm.excerpt}”",
                        style = MaterialTheme.typography.bodyMedium,
                        color = palette.textPrimary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                      )
                    }
                    if (bm.note.isNotBlank()) {
                      Spacer(modifier = Modifier.height(4.dp))
                      Text(
                        text = bm.note,
                        style = MaterialTheme.typography.bodyMedium,
                        color = palette.textSecondary,
                      )
                    }
                  }
                  IconButton(
                    onClick = { onDeleteBookmark(bm.id) },
                    modifier = Modifier.minimumInteractiveComponentSize(),
                  ) {
                    Icon(
                      imageVector = Icons.Rounded.DeleteOutline,
                      contentDescription = "Xóa dấu trang",
                      tint = palette.textSecondary,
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

@Composable
fun AddBookmarkDialog(
  unitTitle: String,
  excerpt: String,
  onConfirm: (note: String) -> Unit,
  onDismiss: () -> Unit,
) {
  var note by remember { mutableStateOf("") }
  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("Lưu dấu trang", style = MaterialTheme.typography.titleLarge) },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
          text = unitTitle,
          style = MaterialTheme.typography.labelLarge,
          color = MaterialTheme.colorScheme.primary,
        )
        if (excerpt.isNotBlank()) {
          Text(
            text = "“${excerpt.take(160)}”",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
        OutlinedTextField(
          value = note,
          onValueChange = { if (it.length <= 500) note = it },
          label = { Text("Ghi chú (tùy chọn)") },
          maxLines = 3,
          modifier = Modifier.fillMaxWidth(),
        )
      }
    },
    confirmButton = {
      Button(
        onClick = { onConfirm(note) },
        modifier = Modifier.heightIn(min = 48.dp),
      ) {
        Text("Lưu dấu trang")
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
