package com.fuyutsuki.todolist.domain.repository

import com.fuyutsuki.todolist.domain.model.TodoItem
import java.time.LocalDate
import java.time.YearMonth
import kotlinx.coroutines.flow.Flow

interface TodoRepository {
  fun observeTodayTodos(today: LocalDate): Flow<List<TodoItem>>
  fun observeCompletedByDate(date: LocalDate): Flow<List<TodoItem>>
  fun observeMonthCompletedCounts(yearMonth: YearMonth): Flow<Map<LocalDate, Int>>
  fun observeSearchTodos(query: String): Flow<List<TodoItem>>
  suspend fun getCompletedInRange(startDate: LocalDate, endDate: LocalDate): List<TodoItem>
  suspend fun getActivePendingTodos(): List<TodoItem>
  suspend fun addTodo(content: String, today: LocalDate): Long
  suspend fun updateContent(id: Long, content: String): Boolean
  suspend fun togglePin(id: Long): Boolean
  suspend fun toggleComplete(id: Long, today: LocalDate): Boolean
  suspend fun deleteTodo(id: Long): Boolean
  suspend fun restoreTodo(item: TodoItem): Long
}
