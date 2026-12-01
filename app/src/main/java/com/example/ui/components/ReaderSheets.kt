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
import androidx.compose.foundation.lazy.items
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
import com.example.model.CloudBookmark
import com.example.model.CloudReaderPreferences
import com.example.model.ReaderFontFamily
import com.example.model.ReaderThemeMode
import com.example.ui.theme.LocalReaderPalette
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
        text = "Tùy chỉnh đọc & Chế độ ban đêm",
        style = MaterialTheme.typography.titleLarge,
        color = palette.textPrimary,
      )

      // Theme swatches
      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
          text = "Nền giấy & Chế độ ban đêm",
          style = MaterialTheme.typography.labelLarge,
          color = palette.textSecondary,
        )
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          ReaderThemeMode.entries.forEach { mode ->
            val modePalette = mode.toPalette()
            val selected = mode == currentTheme
            Column(
              modifier =
                Modifier.weight(1f)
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
            ) {
              Box(
                modifier = Modifier.size(22.dp).clip(CircleShape).background(modePalette.accent),
                contentAlignment = Alignment.Center,
              ) {
                if (selected) {
                  Icon(
                    imageVector = Icons.Rounded.Check,
                    contentDescription = null,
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
            FilterChip(
              selected = font == currentFont,
              onClick = { onSelectFont(font) },
              label = { Text(font.displayName) },
            )
          }
        }
      }

      SliderSettingRow(
        label = "Cỡ chữ",
        valueText = "${preferences.fontSizeSp} sp",
        value = preferences.fontSizeSp.toFloat(),
        range = 14f..32f,
        onValueChangeFinished = { onFontSizeChange(it.roundToInt()) },
      )

      SliderSettingRow(
        label = "Giãn dòng",
        valueText = "${String.format("%.1f", preferences.lineHeightPercent / 100.0)}x",
        value = preferences.lineHeightPercent.toFloat(),
        range = 120f..220f,
        onValueChangeFinished = { onLineHeightChange(it.roundToInt()) },
      )

      SliderSettingRow(
        label = "Lề trang hai bên",
        valueText = "${preferences.horizontalMarginDp} dp",
        value = preferences.horizontalMarginDp.toFloat(),
        range = 8f..40f,
        onValueChangeFinished = { onMarginChange(it.roundToInt()) },
      )

      SliderSettingRow(
        label = "Lọc ánh sáng xanh (Vàng ấm)",
        valueText = "${preferences.warmFilterPercent}%",
        value = preferences.warmFilterPercent.toFloat(),
        range = 0f..50f,
        onValueChangeFinished = { onWarmFilterChange(it.roundToInt()) },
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
  onValueChangeFinished: (Float) -> Unit,
) {
  val palette = LocalReaderPalette.current
  var sliderPos by remember(value) { mutableStateOf(value) }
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
      value = sliderPos,
      onValueChange = { sliderPos = it },
      valueRange = range,
      onValueChangeFinished = { onValueChangeFinished(sliderPos) },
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
    Column(modifier = Modifier.fillMaxWidth().heightIn(min = 320.dp, max = 540.dp)) {
      TabRow(
        selectedTabIndex = selectedTab,
        containerColor = palette.surface,
        contentColor = palette.accent,
      ) {
        Tab(
          selected = selectedTab == 0,
          onClick = { selectedTab = 0 },
          text = { Text("Mục lục (${unitTitles.size})") },
        )
        Tab(
          selected = selectedTab == 1,
          onClick = { selectedTab = 1 },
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
                modifier = Modifier.width(38.dp),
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
            items(bookmarks, key = { it.id }) { bm ->
              Surface(
                color = palette.background,
                shape = RoundedCornerShape(14.dp),
                modifier =
                  Modifier.fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp)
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
                  IconButton(onClick = { onDeleteBookmark(bm.id) }) {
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
      Button(onClick = { onConfirm(note) }) {
        Text("Lưu dấu trang")
      }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) {
        Text("Hủy")
      }
    },
  )
}
