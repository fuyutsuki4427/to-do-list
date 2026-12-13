package com.fuyutsuki.todolist.ui.today

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.fuyutsuki.todolist.domain.clock.DateProvider
import com.fuyutsuki.todolist.domain.model.TodoItem
import com.fuyutsuki.todolist.domain.repository.TodoRepository
import java.time.LocalDate
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class TodayUiState(
  val today: LocalDate,
  val activeItems: List<TodoItem> = emptyList(),
  val completedTodayItems: List<TodoItem> = emptyList(),
  val recentlyDeleted: TodoItem? = null,
) {
  val isEmpty: Boolean get() = activeItems.isEmpty() && completedTodayItems.isEmpty()
}

@OptIn(ExperimentalCoroutinesApi::class)
class TodayViewModel(
  private val repository: TodoRepository,
  dateProvider: DateProvider,
) : ViewModel() {

  private val dateMonitor = TodayDateMonitor(dateProvider, viewModelScope)
  private val recentlyDeleted = MutableStateFlow<TodoItem?>(null)
  private var undoDismissJob: Job? = null

  private val todayTodos = dateMonitor.today.flatMapLatest { date ->
    repository.observeTodayTodos(date)
  }

  val uiState: StateFlow<TodayUiState> = combine(
    dateMonitor.today,
    todayTodos,
    recentlyDeleted,
  ) { today, todos, deleted ->
    val (completed, active) = todos.partition { it.isCompleted }
    TodayUiState(
      today = today,
      activeItems = active,
      completedTodayItems = completed,
      recentlyDeleted = deleted,
    )
  }.stateIn(
    scope = viewModelScope,
    started = SharingStarted.WhileSubscribed(5_000L),
    initialValue = TodayUiState(today = dateMonitor.today.value),
  )

  fun refreshDate() {
    dateMonitor.refresh()
  }

  fun addTodo(content: String) {
    val trimmed = content.trim()
    if (trimmed.isEmpty()) return
    viewModelScope.launch {
      repository.addTodo(trimmed, dateMonitor.today.value)
    }
  }

  fun togglePin(id: Long) {
    viewModelScope.launch {
      repository.togglePin(id)
    }
  }

  fun toggleComplete(id: Long) {
    viewModelScope.launch {
      repository.toggleComplete(id, dateMonitor.today.value)
    }
  }

  fun updateContent(id: Long, content: String) {
    val trimmed = content.trim()
    if (trimmed.isEmpty()) return
    viewModelScope.launch {
      repository.updateContent(id, trimmed)
    }
  }

  fun deleteTodo(item: TodoItem) {
    viewModelScope.launch {
      if (repository.deleteTodo(item.id)) {
        recentlyDeleted.value = item
        undoDismissJob?.cancel()
        undoDismissJob = viewModelScope.launch {
          delay(4_200L)
          if (recentlyDeleted.value?.id == item.id) {
            recentlyDeleted.value = null
          }
        }
      }
    }
  }

  fun undoDelete() {
    val item = recentlyDeleted.value ?: return
    undoDismissJob?.cancel()
    recentlyDeleted.value = null
    viewModelScope.launch {
      repository.restoreTodo(item)
    }
  }

  fun dismissUndo() {
    undoDismissJob?.cancel()
    recentlyDeleted.value = null
  }

  companion object {
    fun factory(
      repository: TodoRepository,
      dateProvider: DateProvider,
    ): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
      @Suppress("UNCHECKED_CAST")
      override fun <T : ViewModel> create(modelClass: Class<T>): T =
        TodayViewModel(repository, dateProvider) as T
    }
  }
}
