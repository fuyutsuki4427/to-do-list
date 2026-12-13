package com.fuyutsuki.todolist.domain.clock

import java.time.LocalDate
import java.time.LocalDateTime

interface DateProvider {
  fun today(): LocalDate
  fun nowMillis(): Long
  fun nowDateTime(): LocalDateTime
}

object SystemDateProvider : DateProvider {
  override fun today(): LocalDate = LocalDate.now()
  override fun nowMillis(): Long = System.currentTimeMillis()
  override fun nowDateTime(): LocalDateTime = LocalDateTime.now()
}
