package com.fuyutsuki.todolist.data.repository

import com.fuyutsuki.todolist.data.local.TodoDao
import com.fuyutsuki.todolist.data.local.TodoEntity
import com.fuyutsuki.todolist.data.local.toEntity
import com.fuyutsuki.todolist.domain.clock.DateProvider
import com.fuyutsuki.todolist.domain.clock.SystemDateProvider
import com.fuyutsuki.todolist.domain.model.TodoItem
import com.fuyutsuki.todolist.domain.repository.TodoRepository
import java.time.LocalDate
import java.time.YearMonth
import java.util.UUID
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map

class RoomTodoRepository(
  private val dao: TodoDao,
  private val dateProvider: DateProvider = SystemDateProvider,
  private val onLocalMutation: () -> Unit = {},
  private val syncIdGenerator: () -> String = { UUID.randomUUID().toString() },
) : TodoRepository {
  override fun observeTodayTodos(today: LocalDate): Flow<List<TodoItem>> =
    dao.observeTodayTodos(today.toString()).map { rows -> rows.map(TodoEntity::toDomain) }

  override fun observeCompletedByDate(date: LocalDate): Flow<List<TodoItem>> =
    dao.observeCompletedByDate(date.toString()).map { rows -> rows.map(TodoEntity::toDomain) }

  override fun observeMonthCompletedCounts(yearMonth: YearMonth): Flow<Map<LocalDate, Int>> =
    dao.observeCompletedCountsInRange(
      yearMonth.atDay(1).toString(),
      yearMonth.atEndOfMonth().toString(),
    ).map { rows -> rows.associate { LocalDate.parse(it.dateIso) to it.count } }

  override fun observeSearchTodos(query: String): Flow<List<TodoItem>> {
    val trimmed = query.trim()
    if (trimmed.isEmpty()) return flowOf(emptyList())

    val pattern = buildString {
      append('%')
      for (character in trimmed) {
        if (character == '\\' || character == '%' || character == '_') append('\\')
        append(character)
      }
      append('%')
    }
    return dao.observeSearchTodos(pattern).map { rows -> rows.map(TodoEntity::toDomain) }
  }

  override suspend fun getCompletedInRange(startDate: LocalDate, endDate: LocalDate): List<TodoItem> =
    dao.getCompletedInRange(startDate.toString(), endDate.toString()).map(TodoEntity::toDomain)

  override suspend fun getActivePendingTodos(): List<TodoItem> =
    dao.getActivePendingTodos().map(TodoEntity::toDomain)

  override suspend fun addTodo(content: String, today: LocalDate): Long {
    val trimmed = content.trim()
    if (trimmed.isEmpty()) return -1L

    val now = dateProvider.nowMillis()
    val id = dao.insert(
      TodoEntity(
        content = trimmed,
        createdDate = today.toString(),
        createdAt = now,
        updatedAt = now,
        syncId = syncIdGenerator(),
      ),
    )
    onLocalMutation()
    return id
  }

  override suspend fun updateContent(id: Long, content: String): Boolean {
    val trimmed = content.trim()
    if (trimmed.isEmpty()) return false

    return updateActiveTodo(id) { entity ->
      entity.copy(content = trimmed, updatedAt = dateProvider.nowMillis(), dirty = true)
    }
  }

  override suspend fun togglePin(id: Long): Boolean = updateActiveTodo(id) { entity ->
    if (entity.completedDate != null) return@updateActiveTodo null

    val now = dateProvider.nowMillis()
    val isPinned = !entity.isPinned
    entity.copy(isPinned = isPinned, pinnedAt = if (isPinned) now else null, updatedAt = now, dirty = true)
  }

  override suspend fun toggleComplete(id: Long, today: LocalDate): Boolean = updateActiveTodo(id) { entity ->
    val now = dateProvider.nowMillis()
    if (entity.completedDate == null) {
      entity.copy(
        completedDate = today.toString(),
        completedAt = now,
        isPinned = false,
        pinnedAt = null,
        updatedAt = now,
        dirty = true,
      )
    } else {
      entity.copy(completedDate = null, completedAt = null, updatedAt = now, dirty = true)
    }
  }

  override suspend fun deleteTodo(id: Long): Boolean {
    val now = dateProvider.nowMillis()
    val deleted = dao.softDeleteById(id, now, now) > 0
    if (deleted) onLocalMutation()
    return deleted
  }

  override suspend fun restoreTodo(item: TodoItem): Long {
    val restored = item.copy(deletedAt = null, updatedAt = dateProvider.nowMillis())
    val id = dao.insert(restored.toEntity(syncIdGenerator, dirty = true))
    onLocalMutation()
    return id
  }

  private suspend fun updateActiveTodo(
    id: Long,
    transform: (TodoEntity) -> TodoEntity?,
  ): Boolean {
    val updated = dao.updateById(id) { entity ->
      if (entity.deletedAt == null) transform(entity) else null
    }
    if (updated) onLocalMutation()
    return updated
  }
}
