package com.fuyutsuki.todolist.ui.today

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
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
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fuyutsuki.todolist.domain.model.TodoItem
import com.fuyutsuki.todolist.ui.icons.ArrowUpIcon
import com.fuyutsuki.todolist.ui.icons.CalendarIcon
import com.fuyutsuki.todolist.ui.icons.CloseIcon
import com.fuyutsuki.todolist.ui.icons.PlusIcon
import com.fuyutsuki.todolist.ui.icons.TrashIcon
import com.fuyutsuki.todolist.ui.theme.LiubaiThemeTokens
import java.time.DayOfWeek
import java.time.LocalDate

@Composable
fun TodayScreen(
  uiState: TodayUiState,
  onAddTodo: (String) -> Unit,
  onTogglePin: (Long) -> Unit,
  onToggleComplete: (Long) -> Unit,
  onUpdateContent: (Long, String) -> Unit,
  onDeleteTodo: (TodoItem) -> Unit,
  onUndoDelete: () -> Unit,
  onOpenArchive: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val colors = LiubaiThemeTokens.colors
  var isComposing by rememberSaveable { mutableStateOf(false) }
  var draftText by rememberSaveable { mutableStateOf("") }
  var editingItem by remember { mutableStateOf<TodoItem?>(null) }

  BackHandler(enabled = isComposing) {
    draftText = ""
    isComposing = false
  }

  Box(
    modifier = modifier
      .fillMaxSize()
      .background(colors.background)
      .statusBarsPadding(),
  ) {
    Column(modifier = Modifier.fillMaxSize()) {
      TodayHeader(
        today = uiState.today,
        activeCount = uiState.activeItems.size,
        completedCount = uiState.completedTodayItems.size,
        onOpenArchive = onOpenArchive,
      )

      HorizontalDivider(
        modifier = Modifier.padding(horizontal = 24.dp),
        thickness = 0.75.dp,
        color = colors.hairline,
      )

      Box(
        modifier = Modifier
          .weight(1f)
          .fillMaxWidth(),
      ) {
        AnimatedContent(
          targetState = uiState.isEmpty,
          transitionSpec = {
            fadeIn(tween(300, easing = FastOutSlowInEasing)) togetherWith
              fadeOut(tween(220, easing = FastOutSlowInEasing))
          },
          label = "todayEmptyOrList",
        ) { isEmpty ->
          if (isEmpty) {
            TodayEmptyState(
              modifier = Modifier
                .fillMaxSize()
                .padding(bottom = 96.dp),
            )
          } else {
            LazyColumn(
              modifier = Modifier.fillMaxSize(),
              contentPadding = PaddingValues(top = 12.dp, bottom = 128.dp),
            ) {
              items(
                items = uiState.activeItems,
                key = { it.id },
              ) { item ->
                SwipeableTodoRow(
                  item = item,
                  today = uiState.today,
                  onTap = { onTogglePin(item.id) },
                  onDoubleTap = { editingItem = item },
                  onLongPress = { onToggleComplete(item.id) },
                  onDelete = { onDeleteTodo(item) },
                  modifier = Modifier.animateItem(
                    fadeInSpec = tween(260, easing = FastOutSlowInEasing),
                    fadeOutSpec = tween(200, easing = FastOutSlowInEasing),
                    placementSpec = spring(
                      dampingRatio = 0.86f,
                      stiffness = Spring.StiffnessMediumLow,
                    ),
                  ),
                )
              }

              if (uiState.completedTodayItems.isNotEmpty()) {
                item(key = "completed_section_header") {
                  CompletedSectionDivider(
                    count = uiState.completedTodayItems.size,
                    hasActiveAbove = uiState.activeItems.isNotEmpty(),
                    modifier = Modifier.animateItem(
                      fadeInSpec = tween(260),
                      fadeOutSpec = tween(200),
                      placementSpec = spring(
                        dampingRatio = 0.86f,
                        stiffness = Spring.StiffnessMediumLow,
                      ),
                    ),
                  )
                }

                items(
                  items = uiState.completedTodayItems,
                  key = { it.id },
                ) { item ->
                  SwipeableTodoRow(
                    item = item,
                    today = uiState.today,
                    onTap = { /* Completed items ignore single tap; long press restores */ },
                    onDoubleTap = null,
                    onLongPress = { onToggleComplete(item.id) },
                    onDelete = { onDeleteTodo(item) },
                    modifier = Modifier.animateItem(
                      fadeInSpec = tween(260, easing = FastOutSlowInEasing),
                      fadeOutSpec = tween(200, easing = FastOutSlowInEasing),
                      placementSpec = spring(
                        dampingRatio = 0.86f,
                        stiffness = Spring.StiffnessMediumLow,
                      ),
                    ),
                  )
                }
              }
            }
          }
        }
      }
    }

    // Bottom docked undo toast + minimalist composer
    Column(
      modifier = Modifier
        .align(Alignment.BottomCenter)
        .fillMaxWidth()
        .navigationBarsPadding()
        .imePadding()
        .padding(horizontal = 24.dp, vertical = 16.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
    ) {
      AnimatedVisibility(
        visible = uiState.recentlyDeleted != null,
        enter = slideInVertically(tween(260, easing = FastOutSlowInEasing)) { it / 2 } + fadeIn(tween(220)),
        exit = slideOutVertically(tween(200)) { it / 2 } + fadeOut(tween(180)),
      ) {
        UndoPill(
          onUndo = onUndoDelete,
          modifier = Modifier.padding(bottom = 12.dp),
        )
      }

      TodoComposerBar(
        isExpanded = isComposing,
        text = draftText,
        onTextChange = { draftText = it },
        onExpand = { isComposing = true },
        onCollapse = {
          draftText = ""
          isComposing = false
        },
        onSubmit = { submitted ->
          val trimmed = submitted.trim()
          if (trimmed.isNotEmpty()) {
            onAddTodo(trimmed)
            draftText = ""
          }
        },
      )
    }
  }

  editingItem?.let { item ->
    EditTodoSheet(
      initialContent = item.content,
      onDismiss = { editingItem = null },
      onSave = { updated ->
        onUpdateContent(item.id, updated)
        editingItem = null
      },
    )
  }
}

@Composable
private fun TodayHeader(
  today: LocalDate,
  activeCount: Int,
  completedCount: Int,
  onOpenArchive: () -> Unit,
) {
  val colors = LiubaiThemeTokens.colors
  val dateTitle = "${today.monthValue}月${today.dayOfMonth}日"
  val weekdayText = chineseWeekday(today.dayOfWeek)
  val statusCaption = when {
    activeCount == 0 && completedCount == 0 -> "$weekdayText · 留白"
    activeCount == 0 -> "$weekdayText · 已完成 $completedCount"
    completedCount == 0 -> "$weekdayText · $activeCount 待办"
    else -> "$weekdayText · $activeCount 待办 · 已完成 $completedCount"
  }

  Row(
    modifier = Modifier
      .fillMaxWidth()
      .padding(start = 24.dp, end = 16.dp, top = 28.dp, bottom = 20.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.SpaceBetween,
  ) {
    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
      Text(
        text = dateTitle,
        style = MaterialTheme.typography.headlineMedium,
        color = colors.inkPrimary,
      )
      AnimatedContent(
        targetState = statusCaption,
        transitionSpec = {
          fadeIn(tween(240)) togetherWith fadeOut(tween(180))
        },
        label = "statusCaption",
      ) { caption ->
        Text(
          text = caption,
          style = MaterialTheme.typography.labelMedium,
          color = colors.inkSecondary,
        )
      }
    }

    Box(
      modifier = Modifier
        .size(44.dp)
        .clip(CircleShape)
        .clickable(
          interactionSource = remember { MutableInteractionSource() },
          indication = ripple(bounded = true, color = colors.inkPrimary),
          onClick = onOpenArchive,
        ),
      contentAlignment = Alignment.Center,
    ) {
      CalendarIcon(color = colors.inkPrimary, size = 20.dp)
    }
  }
}

@OptIn(ExperimentalFoundationApi::class, ExperimentalMaterial3Api::class)
@Composable
private fun SwipeableTodoRow(
  item: TodoItem,
  today: LocalDate,
  onTap: () -> Unit,
  onDoubleTap: (() -> Unit)?,
  onLongPress: () -> Unit,
  onDelete: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val colors = LiubaiThemeTokens.colors
  val haptic = LocalHapticFeedback.current
  val dismissState = rememberSwipeToDismissBoxState()

  SwipeToDismissBox(
    state = dismissState,
    modifier = modifier.fillMaxWidth(),
    enableDismissFromStartToEnd = false,
    enableDismissFromEndToStart = true,
    onDismiss = { value ->
      if (value == SwipeToDismissBoxValue.EndToStart) {
        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        onDelete()
      }
    },
    backgroundContent = {
      val iconScale by animateFloatAsState(
        targetValue = if (dismissState.targetValue == SwipeToDismissBoxValue.EndToStart) 1.08f else 0.86f,
        animationSpec = spring(stiffness = Spring.StiffnessMedium),
        label = "trashScale",
      )
      val iconColor by animateColorAsState(
        targetValue = if (dismissState.targetValue == SwipeToDismissBoxValue.EndToStart) {
          colors.inkPrimary
        } else {
          colors.inkSecondary
        },
        animationSpec = tween(180),
        label = "trashColor",
      )
      Box(
        modifier = Modifier
          .fillMaxSize()
          .background(colors.swipeWash)
          .padding(horizontal = 28.dp),
        contentAlignment = Alignment.CenterEnd,
      ) {
        TrashIcon(
          color = iconColor,
          modifier = Modifier.scale(iconScale),
          size = 18.dp,
        )
      }
    },
  ) {
    val pinnedBarHeight by animateDpAsState(
      targetValue = if (item.isPinned && !item.isCompleted) 18.dp else 0.dp,
      animationSpec = spring(dampingRatio = 0.85f, stiffness = Spring.StiffnessMedium),
      label = "pinnedBarHeight",
    )
    val pinnedBarAlpha by animateFloatAsState(
      targetValue = if (item.isPinned && !item.isCompleted) 1f else 0f,
      animationSpec = tween(220),
      label = "pinnedBarAlpha",
    )
    val rolloverDays = remember(item.createdDate, item.completedDate, today) {
      item.rolloverDays(today)
    }

    Column(
      modifier = Modifier
        .fillMaxWidth()
        .background(colors.background)
        .combinedClickable(
          interactionSource = remember { MutableInteractionSource() },
          indication = ripple(color = colors.inkPrimary.copy(alpha = 0.08f)),
          onClick = {
            if (!item.isCompleted) {
              haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
              onTap()
            }
          },
          onDoubleClick = onDoubleTap?.let { handler ->
            {
              haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
              handler()
            }
          },
          onLongClick = {
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            onLongPress()
          },
        ),
    ) {
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .padding(horizontal = 24.dp, vertical = 17.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        // Ultra-subtle left pinned bar (morphs smoothly in/out)
        Box(
          modifier = Modifier
            .width(12.dp)
            .height(20.dp),
          contentAlignment = Alignment.CenterStart,
        ) {
          Box(
            modifier = Modifier
              .width(2.dp)
              .height(pinnedBarHeight)
              .alpha(pinnedBarAlpha)
              .clip(CircleShape)
              .background(colors.pinnedIndicator),
          )
        }

        Column(
          modifier = Modifier.weight(1f),
          verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
          AnimatedStrikethroughText(
            text = item.content,
            isCompleted = item.isCompleted,
            activeColor = colors.inkPrimary,
            completedColor = colors.inkTertiary,
            strikeColor = colors.strikeLine,
            style = MaterialTheme.typography.bodyLarge,
            fontWeight = if (item.isPinned && !item.isCompleted) FontWeight.Medium else FontWeight.Normal,
          )

          if (rolloverDays > 0) {
            Text(
              text = if (rolloverDays == 1) "自昨日顺延" else "顺延 $rolloverDays 天",
              style = MaterialTheme.typography.labelSmall,
              color = colors.inkTertiary,
            )
          }
        }
      }

      HorizontalDivider(
        modifier = Modifier.padding(start = 36.dp, end = 24.dp),
        thickness = 0.5.dp,
        color = colors.hairline.copy(alpha = 0.72f),
      )
    }
  }
}

@Composable
private fun CompletedSectionDivider(
  count: Int,
  hasActiveAbove: Boolean,
  modifier: Modifier = Modifier,
) {
  val colors = LiubaiThemeTokens.colors
  Row(
    modifier = modifier
      .fillMaxWidth()
      .padding(
        start = 24.dp,
        end = 24.dp,
        top = if (hasActiveAbove) 28.dp else 10.dp,
        bottom = 8.dp,
      ),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    Text(
      text = "今日已完成 · $count",
      style = MaterialTheme.typography.labelSmall,
      color = colors.inkTertiary,
    )
    HorizontalDivider(
      modifier = Modifier.weight(1f),
      thickness = 0.5.dp,
      color = colors.hairline,
    )
  }
}

@Composable
private fun TodayEmptyState(modifier: Modifier = Modifier) {
  val colors = LiubaiThemeTokens.colors
  Column(
    modifier = modifier.padding(horizontal = 36.dp),
    verticalArrangement = Arrangement.Center,
    horizontalAlignment = Alignment.CenterHorizontally,
  ) {
    Box(
      modifier = Modifier
        .width(24.dp)
        .height(1.dp)
        .background(colors.inkTertiary.copy(alpha = 0.5f)),
    )
    Spacer(modifier = Modifier.height(18.dp))
    Text(
      text = "今日留白",
      style = MaterialTheme.typography.titleMedium.copy(
        fontWeight = FontWeight.Light,
        letterSpacing = 3.sp,
      ),
      color = colors.inkSecondary,
    )
    Spacer(modifier = Modifier.height(10.dp))
    Text(
      text = "单击置顶 · 长按完成 · 双击编辑 · 左滑删除",
      style = MaterialTheme.typography.labelSmall,
      color = colors.inkTertiary,
    )
  }
}

@Composable
private fun TodoComposerBar(
  isExpanded: Boolean,
  text: String,
  onTextChange: (String) -> Unit,
  onExpand: () -> Unit,
  onCollapse: () -> Unit,
  onSubmit: (String) -> Unit,
) {
  val colors = LiubaiThemeTokens.colors
  val focusRequester = remember { FocusRequester() }

  LaunchedEffect(isExpanded) {
    if (isExpanded) {
      focusRequester.requestFocus()
    }
  }

  AnimatedContent(
    targetState = isExpanded,
    transitionSpec = {
      fadeIn(tween(220, easing = FastOutSlowInEasing)) togetherWith
        fadeOut(tween(160, easing = FastOutSlowInEasing))
    },
    modifier = Modifier
      .fillMaxWidth()
      .animateContentSize(
        animationSpec = spring(
          dampingRatio = 0.88f,
          stiffness = Spring.StiffnessMediumLow,
        ),
      ),
    label = "composerTransition",
  ) { expanded ->
    if (!expanded) {
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .height(52.dp)
          .clip(RoundedCornerShape(14.dp))
          .background(colors.surface)
          .border(0.75.dp, colors.hairline, RoundedCornerShape(14.dp))
          .clickable(
            interactionSource = remember { MutableInteractionSource() },
            indication = ripple(color = colors.inkPrimary.copy(alpha = 0.08f)),
            onClick = onExpand,
          )
          .padding(horizontal = 18.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        PlusIcon(color = colors.inkSecondary, size = 16.dp)
        Text(
          text = "记下今日一事",
          style = MaterialTheme.typography.bodyMedium,
          color = colors.inkTertiary,
        )
      }
    } else {
      val canSubmit = text.trim().isNotEmpty()
      val submitBg by animateColorAsState(
        targetValue = if (canSubmit) colors.accentFill else colors.surfaceSubtle,
        animationSpec = tween(200),
        label = "submitBg",
      )
      val submitInk by animateColorAsState(
        targetValue = if (canSubmit) colors.accentOnFill else colors.inkTertiary,
        animationSpec = tween(200),
        label = "submitInk",
      )

      Row(
        modifier = Modifier
          .fillMaxWidth()
          .clip(RoundedCornerShape(16.dp))
          .background(colors.surface)
          .border(1.dp, colors.inkPrimary.copy(alpha = 0.22f), RoundedCornerShape(16.dp))
          .padding(start = 16.dp, end = 10.dp, top = 10.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Box(
          modifier = Modifier
            .weight(1f)
            .padding(vertical = 4.dp),
          contentAlignment = Alignment.CenterStart,
        ) {
          if (text.isEmpty()) {
            Text(
              text = "写下一件要做的事…",
              style = MaterialTheme.typography.bodyLarge,
              color = colors.inkTertiary,
            )
          }
          BasicTextField(
            value = text,
            onValueChange = { incoming ->
              if (incoming.contains('\n')) {
                val cleaned = incoming.replace("\r", "").replace("\n", "")
                if (cleaned.trim().isNotEmpty()) {
                  onSubmit(cleaned)
                } else {
                  onTextChange(cleaned)
                }
              } else {
                onTextChange(incoming)
              }
            },
            modifier = Modifier
              .fillMaxWidth()
              .focusRequester(focusRequester),
            textStyle = MaterialTheme.typography.bodyLarge.copy(color = colors.inkPrimary),
            cursorBrush = SolidColor(colors.inkPrimary),
            singleLine = true,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(
              onDone = {
                if (canSubmit) onSubmit(text) else onCollapse()
              },
            ),
          )
        }

        Spacer(modifier = Modifier.width(6.dp))

        Box(
          modifier = Modifier
            .size(34.dp)
            .clip(CircleShape)
            .clickable(onClick = onCollapse),
          contentAlignment = Alignment.Center,
        ) {
          CloseIcon(color = colors.inkTertiary, size = 14.dp)
        }

        Spacer(modifier = Modifier.width(4.dp))

        Box(
          modifier = Modifier
            .size(34.dp)
            .clip(CircleShape)
            .background(submitBg)
            .clickable(enabled = canSubmit) { onSubmit(text) },
          contentAlignment = Alignment.Center,
        ) {
          ArrowUpIcon(color = submitInk, size = 15.dp)
        }
      }
    }
  }
}

@Composable
private fun UndoPill(
  onUndo: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val colors = LiubaiThemeTokens.colors
  Row(
    modifier = modifier
      .clip(RoundedCornerShape(20.dp))
      .background(colors.accentFill)
      .padding(start = 16.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    Text(
      text = "已移除该待办",
      style = MaterialTheme.typography.labelMedium,
      color = colors.accentOnFill.copy(alpha = 0.82f),
    )
    Text(
      text = "撤销",
      style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Medium),
      color = colors.accentOnFill,
      modifier = Modifier
        .clip(RoundedCornerShape(12.dp))
        .clickable(onClick = onUndo)
        .padding(horizontal = 10.dp, vertical = 4.dp),
    )
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun EditTodoSheet(
  initialContent: String,
  onDismiss: () -> Unit,
  onSave: (String) -> Unit,
) {
  val colors = LiubaiThemeTokens.colors
  val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
  val focusRequester = remember { FocusRequester() }
  var fieldValue by remember(initialContent) {
    mutableStateOf(TextFieldValue(initialContent, TextRange(initialContent.length)))
  }
  val canSave = fieldValue.text.trim().isNotEmpty()

  LaunchedEffect(Unit) {
    focusRequester.requestFocus()
  }

  ModalBottomSheet(
    onDismissRequest = onDismiss,
    sheetState = sheetState,
    containerColor = colors.surface,
    contentColor = colors.inkPrimary,
    dragHandle = {
      Box(
        modifier = Modifier
          .padding(top = 12.dp, bottom = 4.dp)
          .width(32.dp)
          .height(3.dp)
          .clip(CircleShape)
          .background(colors.hairline),
      )
    },
    contentWindowInsets = { WindowInsets(0, 0, 0, 0) },
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .navigationBarsPadding()
        .imePadding()
        .padding(horizontal = 24.dp, vertical = 16.dp),
    ) {
      Text(
        text = "编辑待办",
        style = MaterialTheme.typography.labelMedium,
        color = colors.inkSecondary,
      )
      Spacer(modifier = Modifier.height(14.dp))
      BasicTextField(
        value = fieldValue,
        onValueChange = { incoming ->
          if (incoming.text.contains('\n')) {
            val cleaned = incoming.text.replace("\r", "").replace("\n", "")
            if (cleaned.trim().isNotEmpty()) {
              onSave(cleaned)
            }
          } else {
            fieldValue = incoming
          }
        },
        modifier = Modifier
          .fillMaxWidth()
          .clip(RoundedCornerShape(12.dp))
          .background(colors.background)
          .border(0.75.dp, colors.hairline, RoundedCornerShape(12.dp))
          .padding(horizontal = 16.dp, vertical = 14.dp)
          .focusRequester(focusRequester),
        textStyle = MaterialTheme.typography.bodyLarge.copy(color = colors.inkPrimary),
        cursorBrush = SolidColor(colors.inkPrimary),
        singleLine = true,
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
        keyboardActions = KeyboardActions(
          onDone = { if (canSave) onSave(fieldValue.text) },
        ),
      )
      Spacer(modifier = Modifier.height(18.dp))
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.End,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(
          text = "取消",
          style = MaterialTheme.typography.bodyMedium,
          color = colors.inkSecondary,
          modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onDismiss)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
          text = "保存",
          style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
          color = if (canSave) colors.accentOnFill else colors.inkTertiary,
          modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .background(if (canSave) colors.accentFill else colors.surfaceSubtle)
            .clickable(enabled = canSave) { onSave(fieldValue.text) }
            .padding(horizontal = 20.dp, vertical = 10.dp),
        )
      }
    }
  }
}

internal fun chineseWeekday(dayOfWeek: DayOfWeek): String = when (dayOfWeek) {
  DayOfWeek.MONDAY -> "周一"
  DayOfWeek.TUESDAY -> "周二"
  DayOfWeek.WEDNESDAY -> "周三"
  DayOfWeek.THURSDAY -> "周四"
  DayOfWeek.FRIDAY -> "周五"
  DayOfWeek.SATURDAY -> "周六"
  DayOfWeek.SUNDAY -> "周日"
}
