package com.fuyutsuki.todolist.ui.archive

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fuyutsuki.todolist.domain.model.TodoItem
import com.fuyutsuki.todolist.domain.sync.SyncState
import com.fuyutsuki.todolist.domain.sync.SyncStatus
import com.fuyutsuki.todolist.ui.icons.ChevronIcon
import com.fuyutsuki.todolist.ui.icons.CloseIcon
import com.fuyutsuki.todolist.ui.icons.ExportIcon
import com.fuyutsuki.todolist.ui.icons.SearchIcon
import com.fuyutsuki.todolist.ui.icons.SyncIcon
import com.fuyutsuki.todolist.ui.theme.LiubaiThemeTokens
import com.fuyutsuki.todolist.ui.today.chineseWeekday
import java.time.LocalDate
import java.time.YearMonth

@Composable
fun ArchiveScreen(
  uiState: ArchiveUiState,
  syncStatus: SyncStatus,
  onBack: () -> Unit,
  onPreviousMonth: () -> Unit,
  onNextMonth: () -> Unit,
  onSelectDate: (LocalDate) -> Unit,
  onJumpToToday: () -> Unit,
  onSearchQueryChange: (String) -> Unit,
  onClearSearch: () -> Unit,
  onInspectDateFromSearch: (LocalDate) -> Unit,
  onOpenSync: () -> Unit,
  onOpenExport: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val colors = LiubaiThemeTokens.colors

  Column(
    modifier = modifier
      .fillMaxSize()
      .background(colors.background)
      .statusBarsPadding()
      .navigationBarsPadding(),
  ) {
    ArchiveTopBar(
      syncStatus = syncStatus,
      onBack = onBack,
      onOpenSync = onOpenSync,
      onOpenExport = onOpenExport,
    )

    ArchiveSearchBar(
      query = uiState.searchQuery,
      onQueryChange = onSearchQueryChange,
      onClear = onClearSearch,
      modifier = Modifier.padding(horizontal = 24.dp, vertical = 6.dp),
    )

    Spacer(modifier = Modifier.height(10.dp))

    AnimatedContent(
      targetState = uiState.isSearching,
      transitionSpec = {
        fadeIn(tween(240, easing = FastOutSlowInEasing)) togetherWith
          fadeOut(tween(180, easing = FastOutSlowInEasing))
      },
      modifier = Modifier
        .weight(1f)
        .fillMaxWidth(),
      label = "calendarOrSearch",
    ) { isSearching ->
      if (isSearching) {
        SearchResultsList(
          query = uiState.searchQuery.trim(),
          results = uiState.searchResults,
          onSelectCompletedDate = onInspectDateFromSearch,
        )
      } else {
        CalendarAndDayHistory(
          today = uiState.today,
          displayedMonth = uiState.displayedMonth,
          selectedDate = uiState.selectedDate,
          monthCompletedCounts = uiState.monthCompletedCounts,
          selectedDateItems = uiState.selectedDateItems,
          onPreviousMonth = onPreviousMonth,
          onNextMonth = onNextMonth,
          onSelectDate = onSelectDate,
          onJumpToToday = onJumpToToday,
        )
      }
    }
  }
}

@Composable
private fun ArchiveTopBar(
  syncStatus: SyncStatus,
  onBack: () -> Unit,
  onOpenSync: () -> Unit,
  onOpenExport: () -> Unit,
) {
  val colors = LiubaiThemeTokens.colors
  val isSignedIn = syncStatus.session != null
  val syncLabel = when {
    !isSignedIn -> "同步"
    syncStatus.state is SyncState.Syncing -> "同步中"
    syncStatus.state is SyncState.Error -> "异常"
    else -> syncStatus.session.username
  }

  Row(
    modifier = Modifier
      .fillMaxWidth()
      .padding(start = 12.dp, end = 20.dp, top = 16.dp, bottom = 12.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.SpaceBetween,
  ) {
    Row(verticalAlignment = Alignment.CenterVertically) {
      Box(
        modifier = Modifier
          .size(44.dp)
          .clip(CircleShape)
          .clickable(
            interactionSource = remember { MutableInteractionSource() },
            indication = ripple(bounded = true, color = colors.inkPrimary),
            onClick = onBack,
          ),
        contentAlignment = Alignment.Center,
      ) {
        ChevronIcon(color = colors.inkPrimary, pointingRight = false, size = 18.dp)
      }
      Spacer(modifier = Modifier.width(4.dp))
      Text(
        text = "回顾",
        style = MaterialTheme.typography.titleMedium.copy(
          fontWeight = FontWeight.Normal,
          letterSpacing = 1.sp,
        ),
        color = colors.inkPrimary,
      )
    }

    Row(
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Row(
        modifier = Modifier
          .clip(RoundedCornerShape(18.dp))
          .border(0.75.dp, colors.hairline, RoundedCornerShape(18.dp))
          .background(colors.surface)
          .clickable(
            interactionSource = remember { MutableInteractionSource() },
            indication = ripple(color = colors.inkPrimary.copy(alpha = 0.08f)),
            onClick = onOpenSync,
          )
          .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        SyncIcon(
          color = if (isSignedIn) colors.inkPrimary else colors.inkSecondary,
          size = 14.dp,
        )
        Text(
          text = syncLabel,
          style = MaterialTheme.typography.labelMedium,
          color = if (isSignedIn) colors.inkPrimary else colors.inkSecondary,
        )
        if (isSignedIn) {
          Box(
            modifier = Modifier
              .size(5.dp)
              .clip(CircleShape)
              .background(
                if (syncStatus.state is SyncState.Error) colors.inkTertiary else colors.inkPrimary,
              ),
          )
        }
      }

      Row(
        modifier = Modifier
          .clip(RoundedCornerShape(18.dp))
          .border(0.75.dp, colors.hairline, RoundedCornerShape(18.dp))
          .background(colors.surface)
          .clickable(
            interactionSource = remember { MutableInteractionSource() },
            indication = ripple(color = colors.inkPrimary.copy(alpha = 0.08f)),
            onClick = onOpenExport,
          )
          .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        ExportIcon(color = colors.inkPrimary, size = 15.dp)
        Text(
          text = "导出",
          style = MaterialTheme.typography.labelMedium,
          color = colors.inkPrimary,
        )
      }
    }
  }
}

@Composable
private fun ArchiveSearchBar(
  query: String,
  onQueryChange: (String) -> Unit,
  onClear: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val colors = LiubaiThemeTokens.colors
  Row(
    modifier = modifier
      .fillMaxWidth()
      .height(44.dp)
      .clip(RoundedCornerShape(12.dp))
      .background(colors.surface)
      .border(0.75.dp, colors.hairline, RoundedCornerShape(12.dp))
      .padding(horizontal = 14.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(10.dp),
  ) {
    SearchIcon(color = colors.inkTertiary, size = 16.dp)
    Box(
      modifier = Modifier.weight(1f),
      contentAlignment = Alignment.CenterStart,
    ) {
      if (query.isEmpty()) {
        Text(
          text = "搜索关键词，检索过往记录",
          style = MaterialTheme.typography.bodyMedium,
          color = colors.inkTertiary,
        )
      }
      BasicTextField(
        value = query,
        onValueChange = onQueryChange,
        modifier = Modifier.fillMaxWidth(),
        singleLine = true,
        textStyle = MaterialTheme.typography.bodyMedium.copy(color = colors.inkPrimary),
        cursorBrush = SolidColor(colors.inkPrimary),
      )
    }
    AnimatedVisibility(
      visible = query.isNotEmpty(),
      enter = fadeIn(tween(150)),
      exit = fadeOut(tween(150)),
    ) {
      Box(
        modifier = Modifier
          .size(28.dp)
          .clip(CircleShape)
          .clickable(onClick = onClear),
        contentAlignment = Alignment.Center,
      ) {
        CloseIcon(color = colors.inkSecondary, size = 14.dp)
      }
    }
  }
}

@Composable
private fun CalendarAndDayHistory(
  today: LocalDate,
  displayedMonth: YearMonth,
  selectedDate: LocalDate,
  monthCompletedCounts: Map<LocalDate, Int>,
  selectedDateItems: List<TodoItem>,
  onPreviousMonth: () -> Unit,
  onNextMonth: () -> Unit,
  onSelectDate: (LocalDate) -> Unit,
  onJumpToToday: () -> Unit,
) {
  val colors = LiubaiThemeTokens.colors
  val showTodayShortcut = selectedDate != today || displayedMonth != YearMonth.from(today)

  Column(modifier = Modifier.fillMaxSize()) {
    // Month switcher header
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 24.dp, vertical = 10.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.SpaceBetween,
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        Text(
          text = "${displayedMonth.year}年 ${displayedMonth.monthValue}月",
          style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Medium),
          color = colors.inkPrimary,
        )
        AnimatedVisibility(
          visible = showTodayShortcut,
          enter = fadeIn(tween(200)),
          exit = fadeOut(tween(150)),
        ) {
          Text(
            text = "回今日",
            style = MaterialTheme.typography.labelSmall,
            color = colors.inkSecondary,
            modifier = Modifier
              .clip(RoundedCornerShape(10.dp))
              .background(colors.surfaceSubtle)
              .clickable(onClick = onJumpToToday)
              .padding(horizontal = 8.dp, vertical = 4.dp),
          )
        }
      }

      Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Box(
          modifier = Modifier
            .size(36.dp)
            .clip(CircleShape)
            .clickable(onClick = onPreviousMonth),
          contentAlignment = Alignment.Center,
        ) {
          ChevronIcon(color = colors.inkSecondary, pointingRight = false, size = 16.dp)
        }
        Box(
          modifier = Modifier
            .size(36.dp)
            .clip(CircleShape)
            .clickable(onClick = onNextMonth),
          contentAlignment = Alignment.Center,
        ) {
          ChevronIcon(color = colors.inkSecondary, pointingRight = true, size = 16.dp)
        }
      }
    }

    // Weekday headers (Monday first)
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 20.dp, vertical = 6.dp),
    ) {
      listOf("一", "二", "三", "四", "五", "六", "日").forEach { label ->
        Text(
          text = label,
          style = MaterialTheme.typography.labelSmall,
          color = colors.inkTertiary,
          textAlign = TextAlign.Center,
          modifier = Modifier.weight(1f),
        )
      }
    }

    // Month grid with smooth directional slide
    AnimatedContent(
      targetState = displayedMonth,
      transitionSpec = {
        val direction = if (targetState.isAfter(initialState)) 1 else -1
        (slideInHorizontally(tween(260, easing = FastOutSlowInEasing)) { direction * it / 4 } + fadeIn(tween(220))) togetherWith
          (slideOutHorizontally(tween(220, easing = FastOutSlowInEasing)) { -direction * it / 5 } + fadeOut(tween(180)))
      },
      label = "monthGridTransition",
    ) { month ->
      MonthCalendarGrid(
        yearMonth = month,
        today = today,
        selectedDate = selectedDate,
        completedCounts = monthCompletedCounts,
        onSelectDate = onSelectDate,
        modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp),
      )
    }

    Spacer(modifier = Modifier.height(12.dp))
    HorizontalDivider(
      modifier = Modifier.padding(horizontal = 24.dp),
      thickness = 0.75.dp,
      color = colors.hairline,
    )

    // Selected date header
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 24.dp, vertical = 14.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.SpaceBetween,
    ) {
      Text(
        text = "${selectedDate.year}年${selectedDate.monthValue}月${selectedDate.dayOfMonth}日 · ${chineseWeekday(selectedDate.dayOfWeek)}",
        style = MaterialTheme.typography.labelMedium,
        color = colors.inkSecondary,
      )
      Text(
        text = if (selectedDateItems.isEmpty()) "无记录" else "完成 ${selectedDateItems.size} 项",
        style = MaterialTheme.typography.labelSmall,
        color = colors.inkTertiary,
      )
    }

    // Selected day's completed tasks
    AnimatedContent(
      targetState = selectedDate to selectedDateItems,
      transitionSpec = {
        fadeIn(tween(220, easing = FastOutSlowInEasing)) togetherWith
          fadeOut(tween(160, easing = FastOutSlowInEasing))
      },
      modifier = Modifier
        .weight(1f)
        .fillMaxWidth(),
      label = "dayHistoryList",
    ) { (_, items) ->
      if (items.isEmpty()) {
        Box(
          modifier = Modifier
            .fillMaxSize()
            .padding(bottom = 32.dp),
          contentAlignment = Alignment.Center,
        ) {
          Text(
            text = "这一天留白",
            style = MaterialTheme.typography.bodyMedium.copy(letterSpacing = 1.5.sp),
            color = colors.inkTertiary,
          )
        }
      } else {
        LazyColumn(
          modifier = Modifier.fillMaxSize(),
          contentPadding = PaddingValues(bottom = 32.dp),
        ) {
          items(items = items, key = { it.id }) { item ->
            HistoryTodoRow(item = item)
          }
        }
      }
    }
  }
}

@Composable
private fun MonthCalendarGrid(
  yearMonth: YearMonth,
  today: LocalDate,
  selectedDate: LocalDate,
  completedCounts: Map<LocalDate, Int>,
  onSelectDate: (LocalDate) -> Unit,
  modifier: Modifier = Modifier,
) {
  val colors = LiubaiThemeTokens.colors
  val firstDay = yearMonth.atDay(1)
  val leadingBlanks = firstDay.dayOfWeek.value - 1 // Monday = 1 -> 0 blanks
  val totalDays = yearMonth.lengthOfMonth()
  val totalCells = leadingBlanks + totalDays
  val rowCount = (totalCells + 6) / 7

  Column(
    modifier = modifier.fillMaxWidth(),
    verticalArrangement = Arrangement.spacedBy(2.dp),
  ) {
    for (row in 0 until rowCount) {
      Row(modifier = Modifier.fillMaxWidth()) {
        for (col in 0 until 7) {
          val index = row * 7 + col
          val dayNumber = index - leadingBlanks + 1
          if (dayNumber in 1..totalDays) {
            val date = yearMonth.atDay(dayNumber)
            val isSelected = date == selectedDate
            val isToday = date == today
            val count = completedCounts[date] ?: 0
            val cellBg by animateColorAsState(
              targetValue = if (isSelected) colors.accentFill else colors.background,
              animationSpec = tween(200),
              label = "dayBg",
            )
            val cellInk by animateColorAsState(
              targetValue = when {
                isSelected -> colors.accentOnFill
                date.isAfter(today) -> colors.inkTertiary
                else -> colors.inkPrimary
              },
              animationSpec = tween(200),
              label = "dayInk",
            )

            Box(
              modifier = Modifier
                .weight(1f)
                .aspectRatio(1.12f)
                .padding(2.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(cellBg)
                .then(
                  if (isToday && !isSelected) {
                    Modifier.border(0.9.dp, colors.inkSecondary.copy(alpha = 0.55f), RoundedCornerShape(10.dp))
                  } else {
                    Modifier
                  },
                )
                .clickable(
                  interactionSource = remember { MutableInteractionSource() },
                  indication = ripple(bounded = true, color = colors.inkPrimary),
                  onClick = { onSelectDate(date) },
                ),
              contentAlignment = Alignment.Center,
            ) {
              Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
              ) {
                Text(
                  text = dayNumber.toString(),
                  style = MaterialTheme.typography.bodyMedium.copy(
                    fontWeight = if (isSelected || isToday) FontWeight.Medium else FontWeight.Normal,
                  ),
                  color = cellInk,
                )
                Spacer(modifier = Modifier.height(3.dp))
                Box(
                  modifier = Modifier
                    .size(if (count >= 3) 4.dp else 3.dp)
                    .alpha(
                      when {
                        count == 0 -> 0f
                        isSelected -> 0.85f
                        count >= 3 -> 0.9f
                        else -> 0.45f
                      },
                    )
                    .clip(CircleShape)
                    .background(if (isSelected) colors.accentOnFill else colors.inkPrimary),
                )
              }
            }
          } else {
            Spacer(
              modifier = Modifier
                .weight(1f)
                .aspectRatio(1.12f),
            )
          }
        }
      }
    }
  }
}

@Composable
private fun HistoryTodoRow(item: TodoItem) {
  val colors = LiubaiThemeTokens.colors
  val duration = remember(item.createdDate, item.completedDate) { item.completionDurationDays() }

  Column(modifier = Modifier.fillMaxWidth()) {
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 24.dp, vertical = 14.dp),
      verticalAlignment = Alignment.Top,
      horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Box(
        modifier = Modifier
          .padding(top = 9.dp)
          .size(4.dp)
          .clip(CircleShape)
          .background(colors.inkSecondary),
      )
      Column(
        modifier = Modifier.weight(1f),
        verticalArrangement = Arrangement.spacedBy(4.dp),
      ) {
        Text(
          text = item.content,
          style = MaterialTheme.typography.bodyLarge,
          color = colors.inkPrimary,
        )
        if (duration > 0) {
          Text(
            text = "创建于 ${item.createdDate.monthValue}月${item.createdDate.dayOfMonth}日 · 历时 $duration 天完成",
            style = MaterialTheme.typography.labelSmall,
            color = colors.inkTertiary,
          )
        }
      }
    }
    HorizontalDivider(
      modifier = Modifier.padding(start = 40.dp, end = 24.dp),
      thickness = 0.5.dp,
      color = colors.hairline.copy(alpha = 0.65f),
    )
  }
}

@Composable
private fun SearchResultsList(
  query: String,
  results: List<TodoItem>,
  onSelectCompletedDate: (LocalDate) -> Unit,
) {
  val colors = LiubaiThemeTokens.colors

  if (results.isEmpty()) {
    Box(
      modifier = Modifier
        .fillMaxSize()
        .padding(bottom = 48.dp),
      contentAlignment = Alignment.Center,
    ) {
      Text(
        text = "未找到包含“$query”的记录",
        style = MaterialTheme.typography.bodyMedium,
        color = colors.inkTertiary,
      )
    }
  } else {
    LazyColumn(
      modifier = Modifier.fillMaxSize(),
      contentPadding = PaddingValues(top = 6.dp, bottom = 32.dp),
    ) {
      item(key = "search_count") {
        Text(
          text = "找到 ${results.size} 条相关记录",
          style = MaterialTheme.typography.labelSmall,
          color = colors.inkTertiary,
          modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp),
        )
      }
      items(items = results, key = { it.id }) { item ->
        val completedDate = item.completedDate
        val statusText = if (completedDate != null) {
          val duration = item.completionDurationDays()
          if (duration > 0) {
            "${completedDate} 完成 · 历时 $duration 天"
          } else {
            "${completedDate} 完成"
          }
        } else {
          "待办中 · 创建于 ${item.createdDate}"
        }

        Column(
          modifier = Modifier
            .fillMaxWidth()
            .then(
              if (completedDate != null) {
                Modifier.clickable { onSelectCompletedDate(completedDate) }
              } else {
                Modifier
              },
            ),
        ) {
          Column(
            modifier = Modifier
              .fillMaxWidth()
              .padding(horizontal = 24.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp),
          ) {
            Text(
              text = highlightKeyword(
                text = item.content,
                keyword = query,
                highlightBackground = colors.highlightTint,
              ),
              style = MaterialTheme.typography.bodyLarge,
              color = colors.inkPrimary,
            )
            Text(
              text = statusText,
              style = MaterialTheme.typography.labelSmall,
              color = colors.inkTertiary,
            )
          }
          HorizontalDivider(
            modifier = Modifier.padding(horizontal = 24.dp),
            thickness = 0.5.dp,
            color = colors.hairline.copy(alpha = 0.65f),
          )
        }
      }
    }
  }
}

private fun highlightKeyword(
  text: String,
  keyword: String,
  highlightBackground: androidx.compose.ui.graphics.Color,
) = buildAnnotatedString {
  append(text)
  if (keyword.isEmpty()) return@buildAnnotatedString
  val lowerText = text.lowercase()
  val lowerKeyword = keyword.lowercase()
  var startIndex = lowerText.indexOf(lowerKeyword)
  while (startIndex >= 0) {
    val endIndex = startIndex + lowerKeyword.length
    addStyle(
      style = SpanStyle(
        fontWeight = FontWeight.SemiBold,
        background = highlightBackground,
      ),
      start = startIndex,
      end = endIndex,
    )
    startIndex = lowerText.indexOf(lowerKeyword, startIndex = endIndex)
  }
}
