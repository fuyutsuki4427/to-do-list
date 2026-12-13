package com.fuyutsuki.todolist.ui.archive

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.fuyutsuki.todolist.domain.clock.DateProvider
import com.fuyutsuki.todolist.domain.model.TodoItem
import com.fuyutsuki.todolist.domain.repository.TodoRepository
import java.time.LocalDate
import java.time.YearMonth
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn

data class ArchiveUiState(
  val today: LocalDate,
  val displayedMonth: YearMonth,
  val selectedDate: LocalDate,
  val monthCompletedCounts: Map<LocalDate, Int> = emptyMap(),
  val selectedDateItems: List<TodoItem> = emptyList(),
  val searchQuery: String = "",
  val searchResults: List<TodoItem> = emptyList(),
) {
  val isSearching: Boolean get() = searchQuery.trim().isNotEmpty()
}

@OptIn(ExperimentalCoroutinesApi::class, FlowPreview::class)
class ArchiveViewModel(
  private val repository: TodoRepository,
  private val dateProvider: DateProvider,
) : ViewModel() {

  private val todayState = MutableStateFlow(dateProvider.today())
  private val displayedMonth = MutableStateFlow(YearMonth.from(todayState.value))
  private val selectedDate = MutableStateFlow(todayState.value)
  private val searchQuery = MutableStateFlow("")

  private val monthCounts = displayedMonth.flatMapLatest { month ->
    repository.observeMonthCompletedCounts(month)
  }

  private val selectedItems = selectedDate.flatMapLatest { date ->
    repository.observeCompletedByDate(date)
  }

  private val searchResults = searchQuery
    .debounce(140L)
    .flatMapLatest { query ->
      repository.observeSearchTodos(query)
    }

  private data class CalendarSlice(
    val today: LocalDate,
    val month: YearMonth,
    val selectedDate: LocalDate,
    val monthCounts: Map<LocalDate, Int>,
    val selectedItems: List<TodoItem>,
  )

  private val calendarSlice = combine(
    todayState,
    displayedMonth,
    selectedDate,
    monthCounts,
    selectedItems,
  ) { today, month, selected, counts, items ->
    CalendarSlice(today, month, selected, counts, items)
  }

  val uiState: StateFlow<ArchiveUiState> = combine(
    calendarSlice,
    searchQuery,
    searchResults,
  ) { calendar, query, results ->
    ArchiveUiState(
      today = calendar.today,
      displayedMonth = calendar.month,
      selectedDate = calendar.selectedDate,
      monthCompletedCounts = calendar.monthCounts,
      selectedDateItems = calendar.selectedItems,
      searchQuery = query,
      searchResults = results,
    )
  }.stateIn(
    scope = viewModelScope,
    started = SharingStarted.WhileSubscribed(5_000L),
    initialValue = ArchiveUiState(
      today = todayState.value,
      displayedMonth = displayedMonth.value,
      selectedDate = selectedDate.value,
    ),
  )

  fun refreshToday() {
    val latest = dateProvider.today()
    if (todayState.value != latest) {
      todayState.value = latest
    }
  }

  fun previousMonth() {
    displayedMonth.value = displayedMonth.value.minusMonths(1)
  }

  fun nextMonth() {
    displayedMonth.value = displayedMonth.value.plusMonths(1)
  }

  fun selectDate(date: LocalDate) {
    selectedDate.value = date
    val month = YearMonth.from(date)
    if (displayedMonth.value != month) {
      displayedMonth.value = month
    }
  }

  fun jumpToToday() {
    val today = dateProvider.today()
    todayState.value = today
    selectedDate.value = today
    displayedMonth.value = YearMonth.from(today)
  }

  fun updateSearchQuery(query: String) {
    searchQuery.value = query
  }

  fun clearSearch() {
    searchQuery.value = ""
  }

  fun inspectDateFromSearch(date: LocalDate) {
    searchQuery.value = ""
    selectDate(date)
  }

  companion object {
    fun factory(
      repository: TodoRepository,
      dateProvider: DateProvider,
    ): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
      @Suppress("UNCHECKED_CAST")
      override fun <T : ViewModel> create(modelClass: Class<T>): T =
        ArchiveViewModel(repository, dateProvider) as T
    }
  }
}
