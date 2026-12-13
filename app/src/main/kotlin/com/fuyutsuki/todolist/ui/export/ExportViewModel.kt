package com.fuyutsuki.todolist.ui.export

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.fuyutsuki.todolist.domain.clock.DateProvider
import com.fuyutsuki.todolist.domain.export.AiMarkdownExporter
import com.fuyutsuki.todolist.domain.model.DateRange
import com.fuyutsuki.todolist.domain.model.ExportOptions
import com.fuyutsuki.todolist.domain.model.ExportRangePreset
import com.fuyutsuki.todolist.domain.model.ExportReport
import com.fuyutsuki.todolist.domain.repository.TodoRepository
import java.time.LocalDate
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class ExportUiState(
  val preset: ExportRangePreset,
  val startDate: LocalDate,
  val endDate: LocalDate,
  val includePendingTasks: Boolean = true,
  val includeAiPrompt: Boolean = true,
  val isLoading: Boolean = true,
  val report: ExportReport? = null,
)

class ExportViewModel(
  private val repository: TodoRepository,
  private val exporter: AiMarkdownExporter,
  private val dateProvider: DateProvider,
) : ViewModel() {

  private val initialRange = DateRange.forPreset(ExportRangePreset.THIS_QUARTER, dateProvider.today())

  private val _uiState = MutableStateFlow(
    ExportUiState(
      preset = ExportRangePreset.THIS_QUARTER,
      startDate = initialRange.startDate,
      endDate = initialRange.endDate,
    ),
  )
  val uiState: StateFlow<ExportUiState> = _uiState.asStateFlow()

  init {
    refreshReport()
  }

  fun selectPreset(preset: ExportRangePreset) {
    val range = DateRange.forPreset(preset, dateProvider.today())
    _uiState.update {
      it.copy(
        preset = preset,
        startDate = range.startDate,
        endDate = range.endDate,
      )
    }
    refreshReport()
  }

  fun updateStartDate(date: LocalDate) {
    _uiState.update { current ->
      val newEnd = if (date.isAfter(current.endDate)) date else current.endDate
      current.copy(
        preset = ExportRangePreset.CUSTOM,
        startDate = date,
        endDate = newEnd,
      )
    }
    refreshReport()
  }

  fun updateEndDate(date: LocalDate) {
    _uiState.update { current ->
      val newStart = if (date.isBefore(current.startDate)) date else current.startDate
      current.copy(
        preset = ExportRangePreset.CUSTOM,
        startDate = newStart,
        endDate = date,
      )
    }
    refreshReport()
  }

  fun toggleIncludePending(enabled: Boolean) {
    _uiState.update { it.copy(includePendingTasks = enabled) }
    refreshReport()
  }

  fun toggleIncludeAiPrompt(enabled: Boolean) {
    _uiState.update { it.copy(includeAiPrompt = enabled) }
    refreshReport()
  }

  fun refreshReport() {
    val snapshot = _uiState.value
    viewModelScope.launch {
      _uiState.update { it.copy(isLoading = true) }
      val completed = repository.getCompletedInRange(snapshot.startDate, snapshot.endDate)
      val pending = if (snapshot.includePendingTasks) {
        repository.getActivePendingTodos()
      } else {
        emptyList()
      }
      val report = exporter.generate(
        options = ExportOptions(
          startDate = snapshot.startDate,
          endDate = snapshot.endDate,
          includePendingTasks = snapshot.includePendingTasks,
          includeAiPrompt = snapshot.includeAiPrompt,
        ),
        completedItems = completed,
        pendingItems = pending,
        generatedAt = dateProvider.nowDateTime(),
      )
      _uiState.update { it.copy(isLoading = false, report = report) }
    }
  }

  companion object {
    fun factory(
      repository: TodoRepository,
      exporter: AiMarkdownExporter,
      dateProvider: DateProvider,
    ): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
      @Suppress("UNCHECKED_CAST")
      override fun <T : ViewModel> create(modelClass: Class<T>): T =
        ExportViewModel(repository, exporter, dateProvider) as T
    }
  }
}
