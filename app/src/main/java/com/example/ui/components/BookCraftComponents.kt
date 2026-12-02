package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.model.BookFormat
import com.example.ui.theme.FormatDocxColor
import com.example.ui.theme.FormatEpubColor
import com.example.ui.theme.FormatMobiColor
import com.example.ui.theme.FormatPdfColor
import com.example.ui.theme.FormatTxtColor
import com.example.ui.theme.FormatZipColor
import com.example.ui.theme.LocalReaderPalette
import java.io.File

fun formatAccentColor(format: BookFormat): Color =
  when (format) {
    BookFormat.EPUB -> FormatEpubColor
    BookFormat.MOBI, BookFormat.AZW3 -> FormatMobiColor
    BookFormat.PDF -> FormatPdfColor
    BookFormat.DOCX, BookFormat.DOC -> FormatDocxColor
    BookFormat.ZIP, BookFormat.CBZ, BookFormat.SEVEN_Z, BookFormat.RAR -> FormatZipColor
    BookFormat.TXT, BookFormat.HTML -> FormatTxtColor
  }

/**
 * Tactile 2:3 book cover with subtle spine crease, paper edge depth, and zero layout shift.
 */
@Composable
fun TactileBookCover(
  title: String,
  format: BookFormat,
  coverPath: String?,
  modifier: Modifier = Modifier,
  showTitleOnSpineFallback: Boolean = false,
) {
  val palette = LocalReaderPalette.current
  val spineColor = formatAccentColor(format)
  val coverShape = RoundedCornerShape(topStart = 5.dp, bottomStart = 5.dp, topEnd = 11.dp, bottomEnd = 11.dp)

  Box(
    modifier =
      modifier
        .shadow(elevation = 4.dp, shape = coverShape, clip = false)
        .clip(coverShape)
        .background(palette.surfaceHigh)
        .border(0.75.dp, palette.border, coverShape),
  ) {
    if (!coverPath.isNullOrBlank() && File(coverPath).exists()) {
      AsyncImage(
        model = File(coverPath),
        contentDescription = title,
        contentScale = ContentScale.Crop,
        modifier = Modifier.fillMaxSize(),
      )
      // Subtle book spine crease & highlight on left edge
      Box(
        modifier =
          Modifier.fillMaxHeight()
            .width(8.dp)
            .background(
              Brush.horizontalGradient(
                colors =
                  listOf(
                    Color.Black.copy(alpha = 0.24f),
                    Color.White.copy(alpha = 0.18f),
                    Color.Transparent,
                  )
              )
            )
      )
    } else {
      Box(
        modifier =
          Modifier.fillMaxSize()
            .background(
              Brush.linearGradient(
                colors =
                  listOf(
                    spineColor,
                    spineColor.copy(alpha = 0.86f),
                  ),
                start = Offset.Zero,
                end = Offset(180f, 320f),
              )
            )
            .drawBehind {
              // Tactile spine groove on the left
              drawLine(
                color = Color.Black.copy(alpha = 0.22f),
                start = Offset(7.dp.toPx(), 0f),
                end = Offset(7.dp.toPx(), size.height),
                strokeWidth = 1.dp.toPx(),
              )
              drawLine(
                color = Color.White.copy(alpha = 0.22f),
                start = Offset(8.5.dp.toPx(), 0f),
                end = Offset(8.5.dp.toPx(), size.height),
                strokeWidth = 0.8.dp.toPx(),
              )
            },
      ) {
        Column(
          modifier =
            Modifier.fillMaxSize()
              .padding(start = 12.dp, end = 6.dp, top = 8.dp, bottom = 8.dp),
          horizontalAlignment = Alignment.CenterHorizontally,
          verticalArrangement = Arrangement.SpaceBetween,
        ) {
          Surface(
            color = Color.White.copy(alpha = 0.16f),
            shape = RoundedCornerShape(6.dp),
          ) {
            Text(
              text = format.label,
              style = MaterialTheme.typography.labelSmall,
              color = Color.White,
              fontWeight = FontWeight.Bold,
              maxLines = 1,
              modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp),
            )
          }

          if (showTitleOnSpineFallback) {
            Text(
              text = title,
              style = MaterialTheme.typography.bodySmall,
              color = Color.White.copy(alpha = 0.94f),
              fontWeight = FontWeight.SemiBold,
              maxLines = 3,
              overflow = TextOverflow.Ellipsis,
              modifier = Modifier.fillMaxWidth(),
            )
          } else {
            Icon(
              imageVector = Icons.AutoMirrored.Rounded.MenuBook,
              contentDescription = null,
              tint = Color.White.copy(alpha = 0.9f),
              modifier = Modifier.size(20.dp),
            )
          }

          Spacer(modifier = Modifier.height(2.dp))
        }
      }
    }
  }
}

/**
 * Clean vector editorial chapter separator (replaces emoji/glyph ornaments).
 */
@Composable
fun EditorialChapterDivider(
  accent: Color,
  border: Color,
  modifier: Modifier = Modifier,
) {
  Row(
    modifier = modifier.fillMaxWidth(),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    Box(
      modifier = Modifier.weight(1f).height(1.dp).background(border.copy(alpha = 0.75f))
    )
    Canvas(modifier = Modifier.size(10.dp)) {
      val cx = size.width / 2f
      val cy = size.height / 2f
      val r = size.minDimension / 2f
      val diamond =
        Path().apply {
          moveTo(cx, cy - r)
          lineTo(cx + r, cy)
          lineTo(cx, cy + r)
          lineTo(cx - r, cy)
          close()
        }
      drawPath(diamond, color = accent.copy(alpha = 0.85f))
    }
    Box(
      modifier = Modifier.weight(1f).height(1.dp).background(border.copy(alpha = 0.75f))
    )
  }
}
