package com.fuyutsuki.todolist.domain.model

import java.time.LocalDate
import java.time.temporal.ChronoUnit

data class TodoItem(
  val id: Long = 0L,
  val content: String,
  val createdDate: LocalDate,
  val isPinned: Boolean = false,
  val pinnedAt: Long? = null,
  val completedDate: LocalDate? = null,
  val completedAt: Long? = null,
  val createdAt: Long,
  val updatedAt: Long,
  val syncId: String = "",
  val deletedAt: Long? = null,
) {
  val isCompleted: Boolean get() = completedDate != null

  fun rolloverDays(today: LocalDate): Int =
    if (!isCompleted && createdDate.isBefore(today)) {
      ChronoUnit.DAYS.between(createdDate, today).toInt().coerceAtLeast(0)
    } else {
      0
    }

  fun completionDurationDays(): Int =
    if (completedDate != null && createdDate.isBefore(completedDate)) {
      ChronoUnit.DAYS.between(createdDate, completedDate).toInt().coerceAtLeast(0)
    } else {
      0
    }
}
