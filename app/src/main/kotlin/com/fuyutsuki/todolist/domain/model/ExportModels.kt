package com.fuyutsuki.todolist.domain.model

import java.time.DayOfWeek
import java.time.LocalDate

enum class ExportRangePreset { THIS_WEEK, THIS_MONTH, THIS_QUARTER, THIS_YEAR, CUSTOM }

data class DateRange(val startDate: LocalDate, val endDate: LocalDate) {
  companion object {
    fun forPreset(preset: ExportRangePreset, today: LocalDate): DateRange {
      val start = when (preset) {
        ExportRangePreset.THIS_WEEK -> today.with(DayOfWeek.MONDAY)
        ExportRangePreset.THIS_MONTH -> today.withDayOfMonth(1)
        ExportRangePreset.THIS_QUARTER ->
          LocalDate.of(today.year, ((today.monthValue - 1) / 3) * 3 + 1, 1)
        ExportRangePreset.THIS_YEAR -> today.withDayOfYear(1)
        ExportRangePreset.CUSTOM -> today.minusDays(29)
      }
      return DateRange(start, today)
    }
  }
}

data class ExportOptions(
  val startDate: LocalDate,
  val endDate: LocalDate,
  val includePendingTasks: Boolean = true,
  val includeAiPrompt: Boolean = true,
)

data class ExportReport(
  val fileName: String,
  val markdown: String,
  val completedCount: Int,
  val pendingCount: Int,
  val activeDays: Int,
)
