package com.fuyutsuki.todolist.ui.today

import com.fuyutsuki.todolist.domain.clock.DateProvider
import java.time.Duration
import java.time.LocalDate
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Emits the current local calendar date and automatically rolls forward right after midnight,
 * ensuring unfinished tasks stay in Today and yesterday's completed tasks archive smoothly.
 */
class TodayDateMonitor(
  private val dateProvider: DateProvider,
  scope: CoroutineScope,
) {
  private val _today = MutableStateFlow(dateProvider.today())
  val today: StateFlow<LocalDate> = _today.asStateFlow()

  init {
    scope.launch {
      while (isActive) {
        val now = dateProvider.nowDateTime()
        val nextMidnight = now.toLocalDate().plusDays(1).atStartOfDay().plusSeconds(1)
        val waitMillis = Duration.between(now, nextMidnight).toMillis().coerceAtLeast(1_000L)
        delay(waitMillis)
        refresh()
      }
    }
  }

  fun refresh() {
    val current = dateProvider.today()
    if (_today.value != current) {
      _today.value = current
    }
  }
}
