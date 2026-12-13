package com.fuyutsuki.todolist.domain.export

import com.fuyutsuki.todolist.domain.model.DateRange
import com.fuyutsuki.todolist.domain.model.ExportOptions
import com.fuyutsuki.todolist.domain.model.ExportRangePreset
import com.fuyutsuki.todolist.domain.model.TodoItem
import java.time.LocalDate
import java.time.LocalDateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AiMarkdownExporterTest {
  private val exporter = AiMarkdownExporter()
  private val generatedAt = LocalDateTime.of(2026, 4, 5, 9, 8, 7, 123_000_000)

  @Test
  fun presetsUseIsoWeeksAndCalendarBoundaries() {
    val today = date("2026-05-20")
    assertPreset(ExportRangePreset.THIS_WEEK, today, "2026-05-18")
    assertPreset(ExportRangePreset.THIS_MONTH, today, "2026-05-01")
    assertPreset(ExportRangePreset.THIS_QUARTER, today, "2026-04-01")
    assertPreset(ExportRangePreset.THIS_YEAR, today, "2026-01-01")
    assertPreset(ExportRangePreset.CUSTOM, today, "2026-04-21")

    val newYear = date("2026-01-01")
    assertPreset(ExportRangePreset.THIS_WEEK, newYear, "2025-12-29")
    assertPreset(ExportRangePreset.THIS_MONTH, newYear, "2026-01-01")
    assertPreset(ExportRangePreset.THIS_QUARTER, newYear, "2026-01-01")
    assertPreset(ExportRangePreset.THIS_YEAR, newYear, "2026-01-01")
    assertPreset(ExportRangePreset.CUSTOM, newYear, "2025-12-03")

    assertPreset(ExportRangePreset.THIS_QUARTER, date("2026-06-30"), "2026-04-01")
    assertPreset(ExportRangePreset.THIS_QUARTER, date("2026-07-01"), "2026-07-01")
    assertPreset(ExportRangePreset.THIS_QUARTER, date("2026-10-01"), "2026-10-01")
    assertPreset(ExportRangePreset.THIS_MONTH, date("2024-02-29"), "2024-02-01")
  }

  @Test
  fun reportFiltersAndSortsTimelineAndIncludesMetricsAndAnnotations() {
    val start = date("2026-03-30")
    val end = date("2026-04-05")
    val completed = listOf(
      task(9, "周日完成", "2026-04-05", "2026-04-05", completedAt = 8),
      task(4, "补齐测试", "2026-03-30", "2026-03-30", updatedAt = 20),
      task(1, "整理\n笔记", "2026-03-28", "2026-03-30", completedAt = 20),
      task(2, "确认需求", "2026-03-30", "2026-03-30", completedAt = 10),
      task(5, "发布版本", "2026-04-01", "2026-04-01", completedAt = 50),
      task(6, "范围之前", "2026-03-29", "2026-03-29"),
      task(7, "范围之后", "2026-04-06", "2026-04-06"),
      task(8, "状态未完成", "2026-04-01"),
    )
    val pending = listOf(
      task(10, "下次复盘", "2026-03-31").copy(isPinned = true, pinnedAt = 21),
      task(11, "发送周报", "2026-04-05"),
    )

    val report = exporter.generate(ExportOptions(start, end), completed, pending, generatedAt)

    assertEquals("liubai-review-2026-03-30_to_2026-04-05.md", report.fileName)
    assertEquals(5, report.completedCount)
    assertEquals(2, report.pendingCount)
    assertEquals(3, report.activeDays)
    val markdown = report.markdown
    assertTrue(
      markdown.startsWith(
        """
        ---
        type: todo-review-export
        app: 留白
        range_start: 2026-03-30
        range_end: 2026-04-05
        generated_at: 2026-04-05T09:08:07
        completed_total: 5
        pending_total: 2
        active_days: 3
        avg_per_active_day: 1.7
        rollover_completed_count: 1
        ---
        """.trimIndent() + "\n",
      ),
    )
    assertInOrder(
      markdown,
      "# 任务回顾档案（2026-03-30 至 2026-04-05）",
      "## 1. 数据概览",
      "跨日完成：1 项（20.0%）",
      "最忙的一天：2026-03-30（完成 3 项）",
      "## 2. 按时间线完成记录",
      "### 2026-03",
      "#### 2026-03-30（周一）",
      "- [x] 确认需求\n",
      "- [x] 整理 笔记（创建于 03-28，历时 2 天）\n",
      "- [x] 补齐测试\n",
      "### 2026-04",
      "#### 2026-04-01（周三）",
      "- [x] 发布版本\n",
      "#### 2026-04-05（周日）",
      "- [x] 周日完成\n",
      "## 3. 当前未完成事项",
      "- [ ] 下次复盘 [置顶]（创建于 2026-03-31）\n",
      "- [ ] 发送周报\n",
      "## 4. AI 复盘分析提示词",
      "```text",
      "季度或年度复盘",
      "关键里程碑",
      "跨日结转与执行阻力",
      "下一周期",
      "```",
    )
    listOf("范围之前", "范围之后", "状态未完成").forEach { assertFalse(markdown.contains(it)) }
  }

  @Test
  fun tiedBusiestDaysUseTheEarliestDate() {
    val start = date("2026-04-01")
    val end = date("2026-04-02")
    val completed = listOf(
      task(1, "第二天", "2026-04-02", "2026-04-02"),
      task(2, "第一天", "2026-04-01", "2026-04-01"),
    )

    val markdown = exporter.generate(ExportOptions(start, end), completed, emptyList(), generatedAt).markdown

    assertTrue(markdown.contains("最忙的一天：2026-04-01（完成 1 项）"))
    assertFalse(markdown.contains("最忙的一天：2026-04-02"))
  }

  @Test
  fun optionalSectionsCanBeOmittedIndependently() {
    val day = date("2026-04-05")
    val pending = listOf(task(1, "隐藏的待办", "2026-04-05"))
    val options = ExportOptions(day, day)

    val promptOnly = exporter.generate(options.copy(includePendingTasks = false), emptyList(), pending, generatedAt)
    assertEquals(0, promptOnly.pendingCount)
    assertTrue(promptOnly.markdown.contains("pending_total: 0"))
    assertFalse(promptOnly.markdown.contains("当前未完成事项"))
    assertFalse(promptOnly.markdown.contains("隐藏的待办"))
    assertTrue(promptOnly.markdown.contains("## 3. AI 复盘分析提示词"))
    assertEquals("liubai-review-2026-04-05.md", promptOnly.fileName)

    val pendingOnly = exporter.generate(options.copy(includeAiPrompt = false), emptyList(), pending, generatedAt)
    assertEquals(1, pendingOnly.pendingCount)
    assertTrue(pendingOnly.markdown.contains("## 3. 当前未完成事项"))
    assertTrue(pendingOnly.markdown.contains("- [ ] 隐藏的待办"))
    assertFalse(pendingOnly.markdown.contains("AI 复盘分析提示词"))

    val neither = exporter.generate(
      options.copy(includePendingTasks = false, includeAiPrompt = false),
      emptyList(),
      pending,
      generatedAt,
    )
    assertEquals(0, neither.pendingCount)
    assertFalse(neither.markdown.contains("## 3."))
  }

  @Test
  fun emptyReportNormalizesInvertedDatesAndUsesZeroMetrics() {
    val start = date("2026-04-01")
    val end = date("2026-04-05")
    val report = exporter.generate(ExportOptions(end, start), emptyList(), emptyList(), generatedAt)

    assertEquals("liubai-review-2026-04-01_to_2026-04-05.md", report.fileName)
    assertEquals(0, report.completedCount)
    assertEquals(0, report.pendingCount)
    assertEquals(0, report.activeDays)
    assertInOrder(
      report.markdown,
      "range_start: 2026-04-01",
      "range_end: 2026-04-05",
      "active_days: 0",
      "avg_per_active_day: 0.0",
      "rollover_completed_count: 0",
      "跨日完成：0 项（0.0%）",
      "该时间段内暂无已完成记录。",
      "当前无未完成事项。",
    )
    assertFalse(report.markdown.contains("最忙的一天"))
    assertFalse(report.markdown.contains("### "))
  }

  private fun assertPreset(preset: ExportRangePreset, today: LocalDate, expectedStart: String) {
    assertEquals(DateRange(date(expectedStart), today), DateRange.forPreset(preset, today))
  }

  private fun assertInOrder(markdown: String, vararg fragments: String) {
    var position = 0
    for (fragment in fragments) {
      val next = markdown.indexOf(fragment, position)
      assertTrue("Missing or out of order: $fragment", next >= position)
      position = next + fragment.length
    }
  }

  private fun task(
    id: Long,
    content: String,
    created: String,
    completed: String? = null,
    completedAt: Long? = null,
    updatedAt: Long = 0L,
  ) = TodoItem(
    id = id,
    content = content,
    createdDate = date(created),
    completedDate = completed?.let(::date),
    completedAt = completedAt,
    createdAt = 0L,
    updatedAt = updatedAt,
  )

  private fun date(value: String): LocalDate = LocalDate.parse(value)
}
