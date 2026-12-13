package com.fuyutsuki.todolist.ui.export

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fuyutsuki.todolist.domain.model.ExportRangePreset
import com.fuyutsuki.todolist.ui.theme.LiubaiThemeTokens
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private enum class PickingDateField { START, END }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExportSheet(
  uiState: ExportUiState,
  onSelectPreset: (ExportRangePreset) -> Unit,
  onStartDatePicked: (LocalDate) -> Unit,
  onEndDatePicked: (LocalDate) -> Unit,
  onTogglePending: (Boolean) -> Unit,
  onToggleAiPrompt: (Boolean) -> Unit,
  onDismiss: () -> Unit,
) {
  val colors = LiubaiThemeTokens.colors
  val context = LocalContext.current
  val haptic = LocalHapticFeedback.current
  val scope = rememberCoroutineScope()
  val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

  var pickingField by remember { mutableStateOf<PickingDateField?>(null) }
  var feedbackText by remember { mutableStateOf<String?>(null) }

  val saveDocumentLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.CreateDocument("text/markdown"),
  ) { uri ->
    val markdown = uiState.report?.markdown ?: return@rememberLauncherForActivityResult
    if (uri != null) {
      runCatching {
        context.contentResolver.openOutputStream(uri)?.use { stream ->
          stream.write(markdown.toByteArray(Charsets.UTF_8))
        }
      }.onSuccess {
        feedbackText = "已保存 Markdown 文件"
      }.onFailure {
        feedbackText = "保存失败，请重试"
      }
    }
  }

  LaunchedEffect(feedbackText) {
    if (feedbackText != null) {
      delay(2_000L)
      feedbackText = null
    }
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
        .padding(horizontal = 24.dp, vertical = 14.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
          Text(
            text = "导出 AI 复盘档案",
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Medium),
            color = colors.inkPrimary,
          )
          Text(
            text = "结构化 Markdown，可直接投喂给 AI 写季度或年度总结",
            style = MaterialTheme.typography.labelSmall,
            color = colors.inkTertiary,
          )
        }
      }

      Spacer(modifier = Modifier.height(16.dp))

      // Preset selector pills
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        presetEntries.forEach { (preset, label) ->
          val selected = uiState.preset == preset
          val bg by animateColorAsState(
            targetValue = if (selected) colors.accentFill else colors.background,
            animationSpec = tween(180),
            label = "presetBg",
          )
          val ink by animateColorAsState(
            targetValue = if (selected) colors.accentOnFill else colors.inkSecondary,
            animationSpec = tween(180),
            label = "presetInk",
          )
          Text(
            text = label,
            style = MaterialTheme.typography.labelMedium.copy(
              fontWeight = if (selected) FontWeight.Medium else FontWeight.Normal,
            ),
            color = ink,
            modifier = Modifier
              .clip(RoundedCornerShape(10.dp))
              .background(bg)
              .border(
                width = 0.75.dp,
                color = if (selected) colors.accentFill else colors.hairline,
                shape = RoundedCornerShape(10.dp),
              )
              .clickable { onSelectPreset(preset) }
              .padding(horizontal = 13.dp, vertical = 8.dp),
          )
        }
      }

      Spacer(modifier = Modifier.height(14.dp))

      // Start & End date chips
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        DateRangePill(
          label = "起始",
          date = uiState.startDate,
          onClick = { pickingField = PickingDateField.START },
          modifier = Modifier.weight(1f),
        )
        Text(
          text = "—",
          style = MaterialTheme.typography.bodyMedium,
          color = colors.inkTertiary,
        )
        DateRangePill(
          label = "截止",
          date = uiState.endDate,
          onClick = { pickingField = PickingDateField.END },
          modifier = Modifier.weight(1f),
        )
      }

      Spacer(modifier = Modifier.height(14.dp))

      // Minimalist option switches
      OptionToggleRow(
        title = "附带当前未完成事项",
        checked = uiState.includePendingTasks,
        onCheckedChange = onTogglePending,
      )
      HorizontalDivider(thickness = 0.5.dp, color = colors.hairline.copy(alpha = 0.7f))
      OptionToggleRow(
        title = "附带 AI 复盘提示词",
        checked = uiState.includeAiPrompt,
        onCheckedChange = onToggleAiPrompt,
      )

      Spacer(modifier = Modifier.height(14.dp))

      // Live summary + Markdown preview
      val report = uiState.report
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(
          text = "预览",
          style = MaterialTheme.typography.labelSmall,
          color = colors.inkSecondary,
        )
        Text(
          text = if (report != null) {
            "完成 ${report.completedCount} 项 · 活跃 ${report.activeDays} 天"
          } else {
            "生成中…"
          },
          style = MaterialTheme.typography.labelSmall,
          color = colors.inkTertiary,
        )
      }

      Spacer(modifier = Modifier.height(8.dp))

      Box(
        modifier = Modifier
          .fillMaxWidth()
          .heightIn(min = 120.dp, max = 188.dp)
          .clip(RoundedCornerShape(12.dp))
          .background(colors.background)
          .border(0.75.dp, colors.hairline, RoundedCornerShape(12.dp))
          .verticalScroll(rememberScrollState())
          .padding(14.dp),
      ) {
        Text(
          text = report?.markdown ?: "",
          style = MaterialTheme.typography.bodyMedium.copy(
            fontFamily = FontFamily.Monospace,
            fontSize = 11.5.sp,
            lineHeight = 17.sp,
          ),
          color = colors.inkSecondary,
        )
      }

      Spacer(modifier = Modifier.height(18.dp))

      // Action buttons
      val hasReport = report != null
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        // Primary: Copy Markdown
        Box(
          modifier = Modifier
            .weight(1.35f)
            .height(46.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(colors.accentFill)
            .clickable(enabled = hasReport) {
              val markdown = report?.markdown ?: return@clickable
              val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
              clipboard.setPrimaryClip(ClipData.newPlainText("留白任务回顾", markdown))
              haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
              scope.launch { feedbackText = "已复制 Markdown" }
            },
          contentAlignment = Alignment.Center,
        ) {
          AnimatedContent(
            targetState = feedbackText ?: "复制 Markdown",
            transitionSpec = { fadeIn(tween(180)) togetherWith fadeOut(tween(150)) },
            label = "copyLabel",
          ) { label ->
            Text(
              text = label,
              style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
              color = colors.accentOnFill,
            )
          }
        }

        // Secondary: Save .md file
        Box(
          modifier = Modifier
            .weight(1f)
            .height(46.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(colors.background)
            .border(0.75.dp, colors.hairline, RoundedCornerShape(12.dp))
            .clickable(enabled = hasReport) {
              val fileName = report?.fileName ?: return@clickable
              saveDocumentLauncher.launch(fileName)
            },
          contentAlignment = Alignment.Center,
        ) {
          Text(
            text = "保存 .md",
            style = MaterialTheme.typography.bodyMedium,
            color = colors.inkPrimary,
          )
        }

        // Secondary: Share
        Box(
          modifier = Modifier
            .weight(0.75f)
            .height(46.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(colors.background)
            .border(0.75.dp, colors.hairline, RoundedCornerShape(12.dp))
            .clickable(enabled = hasReport) {
              val markdown = report?.markdown ?: return@clickable
              val shareIntent = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_SUBJECT, "留白任务回顾（${uiState.startDate} 至 ${uiState.endDate}）")
                putExtra(Intent.EXTRA_TEXT, markdown)
              }
              context.startActivity(Intent.createChooser(shareIntent, "分享任务回顾"))
            },
          contentAlignment = Alignment.Center,
        ) {
          Text(
            text = "分享",
            style = MaterialTheme.typography.bodyMedium,
            color = colors.inkPrimary,
          )
        }
      }

      Spacer(modifier = Modifier.height(6.dp))
    }
  }

  pickingField?.let { field ->
    val initialDate = if (field == PickingDateField.START) uiState.startDate else uiState.endDate
    val pickerState = rememberDatePickerState(
      initialSelectedDateMillis = initialDate.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(),
    )
    DatePickerDialog(
      onDismissRequest = { pickingField = null },
      confirmButton = {
        TextButton(
          onClick = {
            pickerState.selectedDateMillis?.let { millis ->
              val picked = Instant.ofEpochMilli(millis).atZone(ZoneOffset.UTC).toLocalDate()
              if (field == PickingDateField.START) {
                onStartDatePicked(picked)
              } else {
                onEndDatePicked(picked)
              }
            }
            pickingField = null
          },
        ) {
          Text("确定", color = colors.inkPrimary)
        }
      },
      dismissButton = {
        TextButton(onClick = { pickingField = null }) {
          Text("取消", color = colors.inkSecondary)
        }
      },
    ) {
      DatePicker(state = pickerState)
    }
  }
}

@Composable
private fun DateRangePill(
  label: String,
  date: LocalDate,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val colors = LiubaiThemeTokens.colors
  Column(
    modifier = modifier
      .clip(RoundedCornerShape(10.dp))
      .background(colors.background)
      .border(0.75.dp, colors.hairline, RoundedCornerShape(10.dp))
      .clickable(onClick = onClick)
      .padding(horizontal = 12.dp, vertical = 9.dp),
    verticalArrangement = Arrangement.spacedBy(2.dp),
  ) {
    Text(
      text = label,
      style = MaterialTheme.typography.labelSmall,
      color = colors.inkTertiary,
    )
    Text(
      text = date.toString(),
      style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
      color = colors.inkPrimary,
    )
  }
}

@Composable
private fun OptionToggleRow(
  title: String,
  checked: Boolean,
  onCheckedChange: (Boolean) -> Unit,
) {
  val colors = LiubaiThemeTokens.colors
  Row(
    modifier = Modifier
      .fillMaxWidth()
      .clickable { onCheckedChange(!checked) }
      .padding(vertical = 8.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.SpaceBetween,
  ) {
    Text(
      text = title,
      style = MaterialTheme.typography.bodyMedium,
      color = colors.inkPrimary,
    )
    Switch(
      checked = checked,
      onCheckedChange = onCheckedChange,
      colors = SwitchDefaults.colors(
        checkedThumbColor = colors.accentOnFill,
        checkedTrackColor = colors.accentFill,
        uncheckedThumbColor = colors.inkSecondary,
        uncheckedTrackColor = colors.surfaceSubtle,
        uncheckedBorderColor = colors.hairline,
      ),
    )
  }
}

private val presetEntries = listOf(
  ExportRangePreset.THIS_WEEK to "本周",
  ExportRangePreset.THIS_MONTH to "本月",
  ExportRangePreset.THIS_QUARTER to "本季度",
  ExportRangePreset.THIS_YEAR to "今年",
  ExportRangePreset.CUSTOM to "自定义",
)
