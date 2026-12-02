package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.rounded.AutoStories
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.SubcomposeAsyncImage
import com.example.model.BookFormat
import com.example.network.StoryItem
import com.example.network.UserRankItem
import com.example.ui.theme.LocalReaderPalette
import com.example.viewmodel.RankSubTab
import com.example.viewmodel.RemoteListState
import com.example.viewmodel.StoryRankPeriod

@Composable
fun NewStoriesTabContent(
  state: RemoteListState<StoryItem>,
  openingStoryId: Int?,
  onRefresh: () -> Unit,
  onOpenStory: (StoryItem) -> Unit,
  modifier: Modifier = Modifier,
) {
  val palette = LocalReaderPalette.current
  var query by remember { mutableStateOf("") }

  Column(modifier = modifier.fillMaxSize()) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      OutlinedTextField(
        value = query,
        onValueChange = { query = it },
        placeholder = {
          Text("Tìm truyện mới, tác giả…", color = palette.textSecondary)
        },
        leadingIcon = {
          Icon(Icons.Rounded.Search, contentDescription = null, tint = palette.textSecondary)
        },
        trailingIcon = {
          if (query.isNotEmpty()) {
            IconButton(
              onClick = { query = "" },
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
        modifier = Modifier.weight(1f).testTag("new_stories_search_input"),
      )

      Surface(
        color = palette.surface,
        shape = CircleShape,
        modifier = Modifier.border(1.dp, palette.border, CircleShape),
      ) {
        IconButton(
          onClick = onRefresh,
          modifier =
            Modifier.minimumInteractiveComponentSize().testTag("new_stories_refresh_button"),
        ) {
          Icon(
            imageVector = Icons.Rounded.Refresh,
            contentDescription = "Làm mới truyện mới",
            tint = palette.accent,
          )
        }
      }
    }

    when (state) {
      RemoteListState.Loading -> {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
          Column(horizontalAlignment = Alignment.CenterHorizontally) {
            CircularProgressIndicator(color = palette.accent)
            Spacer(modifier = Modifier.height(12.dp))
            Text(
              text = "Đang tải danh sách truyện mới…",
              style = MaterialTheme.typography.bodyMedium,
              color = palette.textSecondary,
            )
          }
        }
      }

      is RemoteListState.Error -> {
        RemoteErrorCard(
          message = state.message,
          onRetry = onRefresh,
          modifier = Modifier.fillMaxSize(),
        )
      }

      is RemoteListState.Success -> {
        val filtered =
          remember(state.items, query) {
            if (query.isBlank()) {
              state.items
            } else {
              val q = query.trim().lowercase()
              state.items.filter { item ->
                item.title.lowercase().contains(q) ||
                  item.author.orEmpty().lowercase().contains(q)
              }
            }
          }

        if (filtered.isEmpty()) {
          RemoteEmptyCard(
            title = if (query.isNotBlank()) "Không tìm thấy truyện phù hợp" else "Chưa có truyện mới",
            subtitle =
              if (query.isNotBlank()) "Thử từ khóa khác hoặc xóa bộ lọc tìm kiếm."
              else "Kho truyện trực tuyến chưa có đầu sách mới. Nhấn làm mới để kiểm tra lại.",
            onRetry = onRefresh,
            modifier = Modifier.fillMaxSize(),
          )
        } else {
          BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val isTwoColumn = maxWidth >= 600.dp
            LazyColumn(
              contentPadding =
                PaddingValues(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 24.dp),
              verticalArrangement = Arrangement.spacedBy(12.dp),
              modifier = Modifier.fillMaxSize(),
            ) {
              item(key = "new_stories_header") {
                Surface(
                  color = palette.surface,
                  shape = RoundedCornerShape(20.dp),
                  modifier =
                    Modifier.fillMaxWidth()
                      .border(1.dp, palette.border, RoundedCornerShape(20.dp)),
                ) {
                  Box(
                    modifier =
                      Modifier.fillMaxWidth()
                        .background(
                          Brush.radialGradient(
                            colors = listOf(palette.warmGlow, palette.surface.copy(alpha = 0f)),
                            center = Offset(100f, 60f),
                            radius = 460f,
                          )
                        )
                        .padding(16.dp)
                  ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                      Surface(
                        color = palette.accent.copy(alpha = 0.14f),
                        shape = CircleShape,
                        modifier = Modifier.size(44.dp),
                      ) {
                        Box(contentAlignment = Alignment.Center) {
                          Icon(
                            imageVector = Icons.Rounded.AutoStories,
                            contentDescription = null,
                            tint = palette.accent,
                          )
                        }
                      }
                      Spacer(modifier = Modifier.width(12.dp))
                      Column(modifier = Modifier.weight(1f)) {
                        Text(
                          text = "Kho Truyện Mới (${filtered.size})",
                          style = MaterialTheme.typography.titleMedium,
                          color = palette.textPrimary,
                          fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                          text = "Chạm để mở thẳng bằng bộ đọc đa định dạng và cộng điểm đua rank.",
                          style = MaterialTheme.typography.bodySmall,
                          color = palette.textSecondary,
                        )
                      }
                    }
                  }
                }
              }

              if (isTwoColumn) {
                val rows = filtered.chunked(2)
                items(rows, key = { row -> "new_row_${row.first().id}" }) { rowStories ->
                  Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                  ) {
                    rowStories.forEach { story ->
                      OnlineStoryCard(
                        story = story,
                        rankIndex = null,
                        viewsLabel = "${story.total_views} lượt đọc",
                        isOpening = openingStoryId == story.id,
                        onClick = { onOpenStory(story) },
                        modifier =
                          Modifier.weight(1f).testTag("online_story_card_${story.id}"),
                      )
                    }
                    if (rowStories.size == 1) {
                      Spacer(modifier = Modifier.weight(1f))
                    }
                  }
                }
              } else {
                items(filtered, key = { "new_${it.id}" }) { story ->
                  OnlineStoryCard(
                    story = story,
                    rankIndex = null,
                    viewsLabel = "${story.total_views} lượt đọc",
                    isOpening = openingStoryId == story.id,
                    onClick = { onOpenStory(story) },
                    modifier = Modifier.testTag("online_story_card_${story.id}"),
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
fun RankLeaderboardTabContent(
  selectedPeriod: StoryRankPeriod,
  storyRankState: RemoteListState<StoryItem>,
  userRankState: RemoteListState<UserRankItem>,
  currentUserUid: String?,
  openingStoryId: Int?,
  onSelectPeriod: (StoryRankPeriod) -> Unit,
  onRefresh: () -> Unit,
  onOpenStory: (StoryItem) -> Unit,
  modifier: Modifier = Modifier,
) {
  val palette = LocalReaderPalette.current
  var activeSubTab by remember { mutableStateOf(RankSubTab.STORIES) }

  Column(modifier = modifier.fillMaxSize()) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Surface(
        color = palette.surface,
        shape = RoundedCornerShape(18.dp),
        modifier =
          Modifier.weight(1f).border(1.dp, palette.border, RoundedCornerShape(18.dp)),
      ) {
        Row(
          modifier = Modifier.padding(4.dp),
          horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
          RankSubTab.entries.forEach { subTab ->
            val selected = activeSubTab == subTab
            Surface(
              color = if (selected) palette.accent else Color.Transparent,
              shape = RoundedCornerShape(14.dp),
              modifier =
                Modifier.weight(1f)
                  .heightIn(min = 48.dp)
                  .clip(RoundedCornerShape(14.dp))
                  .clickable { activeSubTab = subTab }
                  .testTag(
                    if (subTab == RankSubTab.STORIES) "rank_subtab_stories"
                    else "rank_subtab_readers"
                  ),
            ) {
              Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 10.dp)) {
                Text(
                  text = subTab.label,
                  style = MaterialTheme.typography.labelLarge,
                  color =
                    if (selected) MaterialTheme.colorScheme.onPrimary
                    else palette.textPrimary,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
              }
            }
          }
        }
      }

      Surface(
        color = palette.surface,
        shape = CircleShape,
        modifier = Modifier.border(1.dp, palette.border, CircleShape),
      ) {
        IconButton(
          onClick = onRefresh,
          modifier = Modifier.minimumInteractiveComponentSize().testTag("rank_refresh_button"),
        ) {
          Icon(
            imageVector = Icons.Rounded.Refresh,
            contentDescription = "Làm mới bảng xếp hạng",
            tint = palette.accent,
          )
        }
      }
    }

    when (activeSubTab) {
      RankSubTab.STORIES -> {
        LazyRow(
          contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          items(StoryRankPeriod.entries) { period ->
            val selected = period == selectedPeriod
            FilterChip(
              selected = selected,
              onClick = { onSelectPeriod(period) },
              label = { Text(period.label) },
              colors =
                FilterChipDefaults.filterChipColors(
                  selectedContainerColor = palette.accent,
                  selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
                  containerColor = palette.surface,
                  labelColor = palette.textPrimary,
                ),
              modifier =
                Modifier.heightIn(min = 48.dp).testTag("rank_period_${period.apiValue}"),
            )
          }
        }

        when (storyRankState) {
          RemoteListState.Loading -> {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
              CircularProgressIndicator(color = palette.accent)
            }
          }

          is RemoteListState.Error -> {
            RemoteErrorCard(
              message = storyRankState.message,
              onRetry = onRefresh,
              modifier = Modifier.fillMaxSize(),
            )
          }

          is RemoteListState.Success -> {
            if (storyRankState.items.isEmpty()) {
              RemoteEmptyCard(
                title = "Chưa có dữ liệu xếp hạng",
                subtitle = "Hãy mở đọc một vài truyện để bắt đầu ghi nhận lượt đọc theo ${selectedPeriod.label.lowercase()}.",
                onRetry = onRefresh,
                modifier = Modifier.fillMaxSize(),
              )
            } else {
              LazyColumn(
                contentPadding =
                  PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxSize(),
              ) {
                itemsIndexed(
                  items = storyRankState.items,
                  key = { index, item -> "rank_${selectedPeriod.apiValue}_${item.id}_$index" },
                ) { index, story ->
                  val periodViews =
                    if (selectedPeriod == StoryRankPeriod.ALL) story.total_views
                    else story.period_views.takeIf { it > 0 } ?: story.total_views
                  val viewsText =
                    if (selectedPeriod == StoryRankPeriod.ALL) {
                      "${story.total_views} lượt đọc"
                    } else {
                      "$periodViews lượt (${selectedPeriod.label.lowercase()}) • ${story.total_views} tổng"
                    }
                  OnlineStoryCard(
                    story = story,
                    rankIndex = index + 1,
                    viewsLabel = viewsText,
                    isOpening = openingStoryId == story.id,
                    onClick = { onOpenStory(story) },
                    modifier = Modifier.testTag("rank_story_card_${story.id}"),
                  )
                }
              }
            }
          }
        }
      }

      RankSubTab.READERS -> {
        when (userRankState) {
          RemoteListState.Loading -> {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
              CircularProgressIndicator(color = palette.accent)
            }
          }

          is RemoteListState.Error -> {
            RemoteErrorCard(
              message = userRankState.message,
              onRetry = onRefresh,
              modifier = Modifier.fillMaxSize(),
            )
          }

          is RemoteListState.Success -> {
            LazyColumn(
              contentPadding =
                PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 24.dp),
              verticalArrangement = Arrangement.spacedBy(10.dp),
              modifier = Modifier.fillMaxSize(),
            ) {
              item(key = "readers_banner") {
                Surface(
                  color = palette.surface,
                  shape = RoundedCornerShape(18.dp),
                  modifier =
                    Modifier.fillMaxWidth()
                      .border(1.dp, palette.border, RoundedCornerShape(18.dp)),
                ) {
                  Row(
                    modifier = Modifier.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                  ) {
                    Icon(
                      imageVector = Icons.Rounded.EmojiEvents,
                      contentDescription = null,
                      tint = palette.accent,
                      modifier = Modifier.size(26.dp),
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Text(
                      text =
                        if (currentUserUid == null) {
                          "Mỗi lần mở truyện cộng +1 điểm đua rank. Hãy đăng nhập Google để ghi danh trên bảng vàng."
                        } else {
                          "Mỗi lần mở truyện mới hoặc truyện trên bảng xếp hạng sẽ cộng +1 điểm vào thành tích đọc của bạn."
                        },
                      style = MaterialTheme.typography.bodySmall,
                      color = palette.textSecondary,
                    )
                  }
                }
              }

              if (userRankState.items.isEmpty()) {
                item(key = "readers_empty") {
                  RemoteEmptyCard(
                    title = "Chưa có bảng xếp hạng độc giả",
                    subtitle = "Hãy đăng nhập Google và mở truyện để trở thành độc giả đầu tiên ghi điểm!",
                    onRetry = onRefresh,
                    modifier = Modifier.fillMaxWidth().padding(vertical = 24.dp),
                  )
                }
              } else {
                itemsIndexed(
                  items = userRankState.items,
                  key = { index, item -> "reader_${item.uid}_$index" },
                ) { index, reader ->
                  ReaderRankCard(
                    rank = index + 1,
                    reader = reader,
                    isCurrentUser = currentUserUid != null && reader.uid == currentUserUid,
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
private fun OnlineStoryCard(
  story: StoryItem,
  rankIndex: Int?,
  viewsLabel: String,
  isOpening: Boolean,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val palette = LocalReaderPalette.current
  val detectedFormat = remember(story.file_url) { detectBookFormatFromUrl(story.file_url) }

  Surface(
    color = palette.surface,
    shape = RoundedCornerShape(20.dp),
    tonalElevation = 1.dp,
    modifier =
      modifier
        .fillMaxWidth()
        .border(
          width = if (rankIndex != null && rankIndex <= 3) 1.5.dp else 1.dp,
          color =
            if (rankIndex != null && rankIndex <= 3) rankBadgeColor(rankIndex).copy(alpha = 0.55f)
            else palette.border,
          shape = RoundedCornerShape(20.dp),
        )
        .clickable(enabled = !isOpening, onClick = onClick),
  ) {
    Row(
      modifier = Modifier.padding(14.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      if (rankIndex != null) {
        RankPositionBadge(rank = rankIndex)
        Spacer(modifier = Modifier.width(10.dp))
      }

      OnlineStoryCover(
        title = story.title,
        coverUrl = story.cover_url,
        format = detectedFormat,
        modifier = Modifier.size(width = 62.dp, height = 92.dp),
      )

      Spacer(modifier = Modifier.width(14.dp))

      Column(modifier = Modifier.weight(1f)) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          FormatPill(format = detectedFormat)
          Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
              imageVector = Icons.Rounded.Visibility,
              contentDescription = null,
              tint = palette.textSecondary,
              modifier = Modifier.size(14.dp),
            )
            Spacer(modifier = Modifier.width(4.dp))
            Text(
              text = viewsLabel,
              style = MaterialTheme.typography.labelSmall,
              color = palette.textSecondary,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }
        }

        Spacer(modifier = Modifier.height(6.dp))

        Text(
          text = story.title,
          style = MaterialTheme.typography.titleMedium,
          color = palette.textPrimary,
          maxLines = 2,
          overflow = TextOverflow.Ellipsis,
        )

        Spacer(modifier = Modifier.height(2.dp))

        Text(
          text = story.author?.takeIf { it.isNotBlank() } ?: "Chưa rõ tác giả",
          style = MaterialTheme.typography.bodyMedium,
          color = palette.textSecondary,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }

      Spacer(modifier = Modifier.width(8.dp))

      Button(
        onClick = onClick,
        enabled = !isOpening,
        shape = RoundedCornerShape(14.dp),
        colors = ButtonDefaults.buttonColors(containerColor = palette.accent),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
        modifier = Modifier.heightIn(min = 48.dp),
      ) {
        if (isOpening) {
          CircularProgressIndicator(
            modifier = Modifier.size(18.dp),
            color = MaterialTheme.colorScheme.onPrimary,
            strokeWidth = 2.dp,
          )
        } else {
          Icon(
            imageVector = Icons.AutoMirrored.Rounded.MenuBook,
            contentDescription = null,
            modifier = Modifier.size(18.dp),
          )
          Spacer(modifier = Modifier.width(5.dp))
          Text("Đọc")
        }
      }
    }
  }
}

@Composable
private fun OnlineStoryCover(
  title: String,
  coverUrl: String?,
  format: BookFormat,
  modifier: Modifier = Modifier,
) {
  val palette = LocalReaderPalette.current
  val cleanCoverUrl = coverUrl?.trim().orEmpty()
  val isValidHttpCover =
    cleanCoverUrl.startsWith("https://", ignoreCase = true) ||
      cleanCoverUrl.startsWith("http://", ignoreCase = true)

  if (!isValidHttpCover) {
    TactileBookCover(
      title = title,
      format = format,
      coverPath = null,
      showTitleOnSpineFallback = false,
      modifier = modifier,
    )
  } else {
    Box(
      modifier =
        modifier
          .clip(RoundedCornerShape(10.dp))
          .border(1.dp, palette.border, RoundedCornerShape(10.dp))
    ) {
      SubcomposeAsyncImage(
        model = cleanCoverUrl,
        contentDescription = title,
        contentScale = ContentScale.Crop,
        modifier = Modifier.fillMaxSize(),
        loading = {
          TactileBookCover(
            title = title,
            format = format,
            coverPath = null,
            showTitleOnSpineFallback = false,
            modifier = Modifier.fillMaxSize(),
          )
        },
        error = {
          TactileBookCover(
            title = title,
            format = format,
            coverPath = null,
            showTitleOnSpineFallback = false,
            modifier = Modifier.fillMaxSize(),
          )
        },
      )
    }
  }
}

@Composable
private fun ReaderRankCard(
  rank: Int,
  reader: UserRankItem,
  isCurrentUser: Boolean,
) {
  val palette = LocalReaderPalette.current
  val displayName = reader.display_name?.takeIf { it.isNotBlank() } ?: "Độc giả ẩn danh"
  val initial = displayName.firstOrNull()?.uppercaseChar()?.toString() ?: "Đ"
  val cleanAvatar = reader.avatar_url?.trim().orEmpty()
  val hasValidAvatar =
    cleanAvatar.startsWith("https://", ignoreCase = true) ||
      cleanAvatar.startsWith("http://", ignoreCase = true)

  Surface(
    color = if (isCurrentUser) palette.accent.copy(alpha = 0.08f) else palette.surface,
    shape = RoundedCornerShape(18.dp),
    modifier =
      Modifier.fillMaxWidth()
        .border(
          width = if (isCurrentUser || rank <= 3) 1.5.dp else 1.dp,
          color =
            when {
              isCurrentUser -> palette.accent
              rank <= 3 -> rankBadgeColor(rank).copy(alpha = 0.5f)
              else -> palette.border
            },
          shape = RoundedCornerShape(18.dp),
        ),
  ) {
    Row(
      modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      RankPositionBadge(rank = rank)

      Spacer(modifier = Modifier.width(12.dp))

      Box(
        modifier =
          Modifier.size(44.dp)
            .clip(CircleShape)
            .background(palette.surfaceHigh)
            .border(1.dp, palette.border, CircleShape),
        contentAlignment = Alignment.Center,
      ) {
        if (hasValidAvatar) {
          SubcomposeAsyncImage(
            model = cleanAvatar,
            contentDescription = displayName,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
            loading = {
              Text(
                text = initial,
                style = MaterialTheme.typography.titleMedium,
                color = palette.accent,
                fontWeight = FontWeight.Bold,
              )
            },
            error = {
              Text(
                text = initial,
                style = MaterialTheme.typography.titleMedium,
                color = palette.accent,
                fontWeight = FontWeight.Bold,
              )
            },
          )
        } else {
          Text(
            text = initial,
            style = MaterialTheme.typography.titleMedium,
            color = palette.accent,
            fontWeight = FontWeight.Bold,
          )
        }
      }

      Spacer(modifier = Modifier.width(12.dp))

      Column(modifier = Modifier.weight(1f)) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          Text(
            text = displayName,
            style = MaterialTheme.typography.titleMedium,
            color = palette.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false),
          )
          if (isCurrentUser) {
            Surface(
              color = palette.accent,
              shape = CircleShape,
            ) {
              Text(
                text = "Bạn",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onPrimary,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
              )
            }
          }
        }
        Spacer(modifier = Modifier.height(4.dp))
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
              imageVector = Icons.Rounded.Schedule,
              contentDescription = null,
              tint = palette.textSecondary,
              modifier = Modifier.size(14.dp),
            )
            Spacer(modifier = Modifier.width(3.dp))
            Text(
              text = formatReadDuration(reader.read_minutes),
              style = MaterialTheme.typography.bodySmall,
              color = palette.textSecondary,
              maxLines = 1,
            )
          }
          Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
              imageVector = Icons.AutoMirrored.Rounded.MenuBook,
              contentDescription = null,
              tint = palette.textSecondary,
              modifier = Modifier.size(14.dp),
            )
            Spacer(modifier = Modifier.width(3.dp))
            Text(
              text = "${reader.books_read} cuốn",
              style = MaterialTheme.typography.bodySmall,
              color = palette.textSecondary,
              maxLines = 1,
            )
          }
        }
      }

      Spacer(modifier = Modifier.width(8.dp))

      Surface(
        color = palette.accent.copy(alpha = 0.14f),
        shape = CircleShape,
      ) {
        Row(
          modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Icon(
            imageVector = Icons.Rounded.Star,
            contentDescription = null,
            tint = palette.accent,
            modifier = Modifier.size(16.dp),
          )
          Spacer(modifier = Modifier.width(4.dp))
          Text(
            text = "${reader.points} đ",
            style = MaterialTheme.typography.labelLarge,
            color = palette.accent,
            fontWeight = FontWeight.Bold,
          )
        }
      }
    }
  }
}

@Composable
private fun RankPositionBadge(rank: Int) {
  val color = rankBadgeColor(rank)
  Surface(
    color = color.copy(alpha = if (rank <= 3) 0.18f else 0.10f),
    shape = CircleShape,
    modifier = Modifier.size(34.dp).border(1.dp, color.copy(alpha = 0.45f), CircleShape),
  ) {
    Box(contentAlignment = Alignment.Center) {
      Text(
        text = "#$rank",
        style = MaterialTheme.typography.labelMedium,
        color = color,
        fontWeight = FontWeight.Bold,
      )
    }
  }
}

@Composable
private fun rankBadgeColor(rank: Int): Color {
  val palette = LocalReaderPalette.current
  return when (rank) {
    1 -> palette.accent
    2 -> palette.secondaryAccent
    3 -> palette.success
    else -> palette.textSecondary
  }
}

@Composable
private fun RemoteErrorCard(
  message: String,
  onRetry: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val palette = LocalReaderPalette.current
  Box(
    modifier = modifier.padding(24.dp),
    contentAlignment = Alignment.Center,
  ) {
    Surface(
      color = palette.surface,
      shape = RoundedCornerShape(20.dp),
      modifier = Modifier.fillMaxWidth().border(1.dp, palette.border, RoundedCornerShape(20.dp)),
    ) {
      Column(
        modifier = Modifier.padding(20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
      ) {
        Text(
          text = "Không thể tải dữ liệu",
          style = MaterialTheme.typography.titleMedium,
          color = palette.textPrimary,
          fontWeight = FontWeight.SemiBold,
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
          text = message,
          style = MaterialTheme.typography.bodyMedium,
          color = palette.textSecondary,
          textAlign = TextAlign.Center,
        )
        Spacer(modifier = Modifier.height(14.dp))
        Button(
          onClick = onRetry,
          shape = RoundedCornerShape(14.dp),
          colors = ButtonDefaults.buttonColors(containerColor = palette.accent),
          modifier = Modifier.heightIn(min = 48.dp),
        ) {
          Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
          Spacer(modifier = Modifier.width(6.dp))
          Text("Thử lại")
        }
      }
    }
  }
}

@Composable
private fun RemoteEmptyCard(
  title: String,
  subtitle: String,
  onRetry: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val palette = LocalReaderPalette.current
  Box(
    modifier = modifier.padding(24.dp),
    contentAlignment = Alignment.Center,
  ) {
    Surface(
      color = palette.surface,
      shape = RoundedCornerShape(20.dp),
      modifier = Modifier.fillMaxWidth().border(1.dp, palette.border, RoundedCornerShape(20.dp)),
    ) {
      Column(
        modifier = Modifier.padding(20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
      ) {
        Text(
          text = title,
          style = MaterialTheme.typography.titleMedium,
          color = palette.textPrimary,
          textAlign = TextAlign.Center,
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
          text = subtitle,
          style = MaterialTheme.typography.bodyMedium,
          color = palette.textSecondary,
          textAlign = TextAlign.Center,
        )
        Spacer(modifier = Modifier.height(14.dp))
        OutlinedButton(
          onClick = onRetry,
          shape = RoundedCornerShape(14.dp),
          modifier = Modifier.heightIn(min = 48.dp),
        ) {
          Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
          Spacer(modifier = Modifier.width(6.dp))
          Text("Làm mới", color = palette.textPrimary)
        }
      }
    }
  }
}

private fun detectBookFormatFromUrl(url: String): BookFormat {
  val clean = url.trim().substringBefore('?').substringBefore('#')
  val ext = clean.substringAfterLast('.', "").lowercase()
  return BookFormat.fromExtension(ext) ?: BookFormat.EPUB
}

private fun formatReadDuration(totalMinutes: Int): String {
  val safeMinutes = totalMinutes.coerceAtLeast(0)
  if (safeMinutes < 60) return "$safeMinutes phút"
  val hours = safeMinutes / 60
  val rem = safeMinutes % 60
  return if (rem == 0) "$hours giờ" else "${hours}g ${rem}p"
}
