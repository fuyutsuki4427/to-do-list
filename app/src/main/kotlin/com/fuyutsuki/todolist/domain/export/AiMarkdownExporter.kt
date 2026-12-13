package com.fuyutsuki.todolist.domain.export

import com.fuyutsuki.todolist.domain.model.ExportOptions
import com.fuyutsuki.todolist.domain.model.ExportReport
import com.fuyutsuki.todolist.domain.model.TodoItem
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale

class AiMarkdownExporter {
  fun generate(
    options: ExportOptions,
    completedItems: List<TodoItem>,
    pendingItems: List<TodoItem>,
    generatedAt: LocalDateTime,
  ): ExportReport {
    val start = minOf(options.startDate, options.endDate)
    val end = maxOf(options.startDate, options.endDate)
    val completed = completedItems
      .mapNotNull { item -> item.completedDate?.let { date -> date to item } }
      .filter { (date, _) -> date in start..end }
      .sortedWith(compareBy({ it.first }, { it.second.completedAt ?: it.second.updatedAt }, { it.second.id }))
    val byDay = completed.groupBy({ it.first }, { it.second })
    val completedCount = completed.size
    val activeDays = byDay.size
    val average = decimal(if (activeDays == 0) 0.0 else completedCount.toDouble() / activeDays)
    val rolloverCount = completed.count { (_, item) -> item.completionDurationDays() > 0 }
    val rolloverRate = decimal(if (completedCount == 0) 0.0 else 100.0 * rolloverCount / completedCount)
    // The sorted timeline makes the first maximum the earliest busiest day.
    val busiestDay = byDay.maxByOrNull { it.value.size }
    val pendingCount = if (options.includePendingTasks) pendingItems.size else 0

    val markdown = buildString {
      appendLine("---")
      appendLine("type: todo-review-export")
      appendLine("app: 留白")
      appendLine("range_start: $start")
      appendLine("range_end: $end")
      appendLine("generated_at: ${generatedAt.format(timestampFormat)}")
      appendLine("completed_total: $completedCount")
      appendLine("pending_total: $pendingCount")
      appendLine("active_days: $activeDays")
      appendLine("avg_per_active_day: $average")
      appendLine("rollover_completed_count: $rolloverCount")
      appendLine("---")
      appendLine()
      appendLine("# 任务回顾档案（$start 至 $end）")
      appendLine()
      appendLine("## 1. 数据概览")
      appendLine()
      appendLine("- 完成事项：$completedCount 项")
      if (options.includePendingTasks) appendLine("- 当前未完成事项：$pendingCount 项")
      appendLine("- 活跃天数：$activeDays 天")
      appendLine("- 每个活跃日平均完成：$average 项")
      appendLine("- 跨日完成：$rolloverCount 项（$rolloverRate%）")
      if (busiestDay != null) {
        appendLine("- 最忙的一天：${busiestDay.key}（完成 ${busiestDay.value.size} 项）")
      }
      appendLine()
      appendLine("## 2. 按时间线完成记录")
      if (byDay.isEmpty()) {
        appendLine()
        appendLine("该时间段内暂无已完成记录。")
      }

      val byMonth = byDay.entries.groupBy { YearMonth.from(it.key) }
      for ((month, days) in byMonth) {
        appendLine()
        appendLine("### $month")
        for ((date, items) in days) {
          appendLine()
          appendLine("#### $date（${weekdays[date.dayOfWeek.ordinal]}）")
          appendLine()
          for (item in items) {
            append("- [x] ${item.content.lineSequence().joinToString(" ")}")
            val duration = item.completionDurationDays()
            if (duration > 0) {
              append("（创建于 ${item.createdDate.format(monthDayFormat)}，历时 $duration 天）")
            }
            appendLine()
          }
        }
      }

      if (options.includePendingTasks) {
        appendLine()
        appendLine("## 3. 当前未完成事项")
        appendLine()
        if (pendingItems.isEmpty()) appendLine("当前无未完成事项。")
        for (item in pendingItems) {
          append("- [ ] ${item.content.lineSequence().joinToString(" ")}")
          if (item.isPinned) append(" [置顶]")
          if (item.createdDate.isBefore(end)) append("（创建于 ${item.createdDate}）")
          appendLine()
        }
      }

      if (options.includeAiPrompt) {
        val section = if (options.includePendingTasks) 4 else 3
        appendLine()
        appendLine("## $section. AI 复盘分析提示词")
        appendLine()
        appendLine("```text")
        appendLine("请根据这份任务记录撰写季度或年度复盘，区分记录中的事实与推断。")
        appendLine("1. 归纳主要投入方向与反复出现的主题。")
        appendLine("2. 梳理已完成的关键里程碑及其影响。")
        appendLine("3. 识别反复出现的跨日结转与执行阻力，并结合记录举例。")
        appendLine("4. 为下一周期提出具体、可执行的建议，并给出优先级。")
        appendLine("```")
      }
    }

    val fileName = if (start == end) "liubai-review-$start.md" else "liubai-review-${start}_to_$end.md"
    return ExportReport(fileName, markdown, completedCount, pendingCount, activeDays)
  }

  private fun decimal(value: Double): String = String.format(Locale.ROOT, "%.1f", value)

  private companion object {
    val timestampFormat: DateTimeFormatter = DateTimeFormatter.ofPattern("uuuu-MM-dd'T'HH:mm:ss", Locale.ROOT)
    val monthDayFormat: DateTimeFormatter = DateTimeFormatter.ofPattern("MM-dd", Locale.ROOT)
    val weekdays = listOf("周一", "周二", "周三", "周四", "周五", "周六", "周日")
  }
}
