package com.fuyutsuki.todolist.data.repository

import com.fuyutsuki.todolist.data.local.CompletedDateCount
import com.fuyutsuki.todolist.data.local.TodoDao
import com.fuyutsuki.todolist.data.local.TodoEntity
import com.fuyutsuki.todolist.domain.clock.DateProvider
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.YearMonth
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RoomTodoRepositoryTest {
  private val today = LocalDate.of(2026, 4, 30)
  private val clock = TestDateProvider(today)
  private val dao = FakeTodoDao()
  private val repository = RoomTodoRepository(dao, clock)

  @Test
  fun rejectsBlankContentAndTrimsSuccessfulWrites() = runBlocking {
    assertEquals(-1L, repository.addTodo(" \t\n", today))
    assertTrue(repository.observeTodayTodos(today).first().isEmpty())

    val id = repository.addTodo("  Draft notes  ", today)
    val initial = repository.observeTodayTodos(today).first().single()
    assertEquals("Draft notes", initial.content)
    assertEquals(today, initial.createdDate)
    assertEquals(clock.now, initial.createdAt)
    assertEquals(clock.now, initial.updatedAt)

    clock.now++
    assertFalse(repository.updateContent(id, "  "))
    assertFalse(repository.updateContent(id + 1, "Missing"))
    assertEquals(initial, repository.observeTodayTodos(today).first().single())
    assertTrue(repository.updateContent(id, "  Review notes  "))
    assertEquals(
      initial.copy(content = "Review notes", updatedAt = clock.now),
      repository.observeTodayTodos(today).first().single(),
    )
  }

  @Test
  fun mostRecentlyPinnedTaskLeadsAndUnpinRestoresCreationOrder() = runBlocking {
    val first = repository.addTodo("First", today)
    clock.now++
    val second = repository.addTodo("Second", today)
    clock.now++
    val third = repository.addTodo("Third", today)
    assertEquals(listOf(third, second, first), idsForToday())

    clock.now++
    assertTrue(repository.togglePin(first))
    assertEquals(listOf(first, third, second), idsForToday())
    assertEquals(clock.now, repository.observeTodayTodos(today).first().first().pinnedAt)

    clock.now++
    assertTrue(repository.togglePin(second))
    assertEquals(listOf(second, first, third), idsForToday())

    clock.now++
    assertTrue(repository.togglePin(second))
    assertEquals(listOf(first, third, second), idsForToday())
    val unpinned = repository.observeTodayTodos(today).first().last()
    assertFalse(unpinned.isPinned)
    assertNull(unpinned.pinnedAt)
    assertEquals(clock.now, unpinned.updatedAt)

    assertTrue(repository.toggleComplete(second, today))
    assertFalse(repository.togglePin(second))
    assertFalse(repository.togglePin(third + 1))
    assertEquals(listOf(first, third, second), idsForToday())
  }

  @Test
  fun completingClearsPinAndReopeningRestoresActiveStatus() = runBlocking {
    val older = repository.addTodo("Older", today)
    clock.now++
    val newer = repository.addTodo("Newer", today)
    assertTrue(repository.togglePin(newer))
    clock.now++

    assertTrue(repository.toggleComplete(newer, today))
    assertEquals(listOf(older, newer), idsForToday())
    val completed = repository.observeCompletedByDate(today).first().single()
    assertEquals(newer, completed.id)
    assertEquals(today, completed.completedDate)
    assertEquals(clock.now, completed.completedAt)
    assertEquals(clock.now, completed.updatedAt)
    assertFalse(completed.isPinned)
    assertNull(completed.pinnedAt)

    clock.now++
    assertTrue(repository.toggleComplete(newer, today))
    assertEquals(listOf(newer, older), idsForToday())
    assertTrue(repository.observeCompletedByDate(today).first().isEmpty())
    val reopened = repository.observeTodayTodos(today).first().first()
    assertFalse(reopened.isCompleted)
    assertFalse(reopened.isPinned)
    assertNull(reopened.completedAt)
    assertEquals(clock.now, reopened.updatedAt)
    assertFalse(repository.toggleComplete(newer + 1, today))
  }

  @Test
  fun unfinishedTasksRollOverAndCompletionsMoveToHistoryTheNextDay() = runBlocking {
    val carry = repository.addTodo("Carry", today)
    val completeToday = repository.addTodo("Finish today", today)
    assertTrue(repository.toggleComplete(completeToday, today))
    val tomorrow = today.plusDays(1)
    val later = today.plusDays(3)
    assertEquals(0, repository.observeTodayTodos(today).first().first().rolloverDays(today))
    assertEquals(1, repository.observeTodayTodos(tomorrow).first().single().rolloverDays(tomorrow))
    assertEquals(3, repository.observeTodayTodos(later).first().single().rolloverDays(later))
    assertEquals(completeToday, repository.observeCompletedByDate(today).first().single().id)
    assertTrue(repository.observeCompletedByDate(tomorrow).first().isEmpty())

    assertTrue(repository.toggleComplete(carry, later))
    val completed = repository.observeTodayTodos(later).first().single()
    assertEquals(today, completed.createdDate)
    assertEquals(later, completed.completedDate)
    assertEquals(0, completed.rolloverDays(later.plusDays(1)))
    assertEquals(3, completed.completionDurationDays())
    assertTrue(repository.observeTodayTodos(later.plusDays(1)).first().isEmpty())
    assertEquals(completed, repository.observeCompletedByDate(later).first().single())
  }

  @Test
  fun monthCountsAndCompletedRangeUseInclusiveCompletionDates() = runBlocking {
    val month = YearMonth.of(2026, 4)
    val start = month.atDay(1)
    val end = month.atEndOfMonth()
    val first = repository.addTodo("First", start.minusDays(1))
    val second = repository.addTodo("Second", start)
    val third = repository.addTodo("Third", start)
    val nextMonth = repository.addTodo("Outside month", end)
    val previousMonth = repository.addTodo("Previous month", start.minusDays(1))
    repository.addTodo("Pending", start)

    repository.toggleComplete(second, start)
    clock.now++
    repository.toggleComplete(first, start)
    repository.toggleComplete(third, end)
    repository.toggleComplete(nextMonth, end.plusDays(1))
    repository.toggleComplete(previousMonth, start.minusDays(1))

    assertEquals(mapOf(start to 2, end to 1), repository.observeMonthCompletedCounts(month).first())
    assertEquals(
      listOf(second, first, third),
      repository.getCompletedInRange(start, end).map { it.id },
    )
    assertEquals(listOf(first, second), repository.observeCompletedByDate(start).first().map { it.id })
    assertTrue(repository.observeMonthCompletedCounts(month.plusMonths(2)).first().isEmpty())
  }

  @Test
  fun searchTrimsQueriesOrdersStatusesAndTreatsMetacharactersLiterally() = runBlocking {
    val oldActive = repository.addTodo("Budget 50% Q_1 C:\\draft", today.minusDays(1))
    val completed = repository.addTodo("Budget complete", today)
    val newerActive = repository.addTodo("BUDGET 500 QX1 C:draft", today)
    repository.toggleComplete(completed, today)

    assertEquals(listOf(newerActive, oldActive, completed), searchIds("  udGET  "))
    assertTrue(searchIds(" \t ").isEmpty())
    assertTrue(searchIds("absent").isEmpty())
    assertEquals(listOf(oldActive), searchIds("%"))
    assertEquals(listOf(oldActive), searchIds("Q_1"))
    assertEquals(listOf(oldActive), searchIds("C:\\draft"))
    assertEquals(listOf(oldActive), searchIds("50% Q_1"))
  }

  @Test
  fun deleteAndRestorePreserveAllFieldsAndPendingExportOrder() = runBlocking {
    val oldest = repository.addTodo("Oldest", today.minusDays(3))
    clock.now++
    val newest = repository.addTodo("Newest", today)
    clock.now++
    val pinned = repository.addTodo("Pinned", today.minusDays(1))
    clock.now++
    val finished = repository.addTodo("Finished", today)
    repository.toggleComplete(finished, today)
    assertTrue(repository.togglePin(pinned))
    val snapshot = repository.getActivePendingTodos().first()

    assertEquals(listOf(pinned, oldest, newest), repository.getActivePendingTodos().map { it.id })
    assertEquals(today.minusDays(1), snapshot.createdDate)
    assertTrue(snapshot.isPinned)
    assertTrue(repository.deleteTodo(pinned))
    assertFalse(repository.deleteTodo(pinned))
    assertEquals(listOf(oldest, newest), repository.getActivePendingTodos().map { it.id })

    clock.now++
    assertEquals(pinned, repository.restoreTodo(snapshot))
    assertEquals(snapshot.copy(updatedAt = clock.now), repository.getActivePendingTodos().first())
    assertEquals(pinned, repository.restoreTodo(snapshot.copy(content = "Restored over existing row")))
    assertEquals(
      snapshot.copy(content = "Restored over existing row", updatedAt = clock.now),
      repository.getActivePendingTodos().first(),
    )

    val completed = repository.observeCompletedByDate(today).first().single()
    assertTrue(repository.deleteTodo(finished))
    assertEquals(finished, repository.restoreTodo(completed))
    assertEquals(completed.copy(updatedAt = clock.now), repository.observeCompletedByDate(today).first().single())
  }

  @Test
  fun softDeletedRowsRemainDirtyAndAreExcludedFromEveryNormalRead() = runBlocking {
    val pending = repository.addTodo("Delete pending", today)
    val completed = repository.addTodo("Delete completed", today)
    assertTrue(repository.toggleComplete(completed, today))
    val priorRow = checkNotNull(dao.getById(completed))
    dao.markSyncedIfUnchanged(priorRow.syncId, priorRow.updatedAt)

    clock.now++
    assertTrue(repository.deleteTodo(pending))
    assertTrue(repository.deleteTodo(completed))
    val tombstone = checkNotNull(dao.getById(completed))
    assertEquals(priorRow.copy(deletedAt = clock.now, updatedAt = clock.now, dirty = true), tombstone)
    assertEquals(listOf(pending, completed), dao.getDirtyTodos().map { it.id })
    assertEquals(2, dao.observePendingSyncCount().first())

    assertFalse(repository.updateContent(completed, "Changed"))
    assertFalse(repository.toggleComplete(completed, today))
    assertFalse(repository.togglePin(pending))
    assertFalse(repository.deleteTodo(completed))
    assertEquals(tombstone, dao.getById(completed))
    assertTrue(repository.observeTodayTodos(today).first().isEmpty())
    assertTrue(repository.observeCompletedByDate(today).first().isEmpty())
    assertTrue(repository.observeMonthCompletedCounts(YearMonth.from(today)).first().isEmpty())
    assertTrue(repository.observeSearchTodos("Delete").first().isEmpty())
    assertTrue(repository.getCompletedInRange(today, today).isEmpty())
    assertTrue(repository.getActivePendingTodos().isEmpty())
  }

  @Test
  fun localMutationsNotifyOnlyAfterSuccessfulWritesAndRestoreKeepsSyncIdentity() = runBlocking {
    var mutations = 0
    var generatedIds = 0
    val notifyingRepository = RoomTodoRepository(
      dao,
      clock,
      onLocalMutation = { mutations++ },
      syncIdGenerator = { "local-${++generatedIds}" },
    )

    assertEquals(-1L, notifyingRepository.addTodo(" ", today))
    val id = notifyingRepository.addTodo("Original", today)
    assertEquals(1, mutations)
    assertEquals("local-1", dao.getById(id)?.syncId)
    assertFalse(notifyingRepository.updateContent(id, " "))
    assertFalse(notifyingRepository.updateContent(id + 1, "Missing"))

    assertTrue(notifyingRepository.updateContent(id, "Edited"))
    assertEquals(2, mutations)
    assertTrue(notifyingRepository.togglePin(id))
    assertEquals(3, mutations)
    assertTrue(notifyingRepository.toggleComplete(id, today))
    assertEquals(4, mutations)
    assertFalse(notifyingRepository.togglePin(id))
    assertTrue(notifyingRepository.deleteTodo(id))
    assertFalse(notifyingRepository.deleteTodo(id))
    assertEquals(5, mutations)

    val tombstone = checkNotNull(dao.getById(id)).toDomain()
    clock.now++
    assertEquals(id, notifyingRepository.restoreTodo(tombstone))
    val restored = checkNotNull(dao.getById(id))
    assertEquals(tombstone.copy(deletedAt = null, updatedAt = clock.now), restored.toDomain())
    assertTrue(restored.dirty)
    assertEquals(6, mutations)
    assertEquals(1, generatedIds)

    val legacyId = notifyingRepository.restoreTodo(tombstone.copy(id = 0L, syncId = " "))
    assertEquals("local-2", dao.getById(legacyId)?.syncId)
    assertEquals(7, mutations)
  }

  private suspend fun idsForToday(): List<Long> =
    repository.observeTodayTodos(today).first().map { it.id }

  private suspend fun searchIds(query: String): List<Long> =
    repository.observeSearchTodos(query).first().map { it.id }
}

internal class TestDateProvider(private val date: LocalDate) : DateProvider {
  var now = 100L

  override fun today(): LocalDate = date
  override fun nowMillis(): Long = now
  override fun nowDateTime(): LocalDateTime = date.atStartOfDay()
}

internal class FakeTodoDao : TodoDao {
  private val rows = MutableStateFlow<Map<Long, TodoEntity>>(emptyMap())
  private var nextId = 1L

  override fun observeTodayTodos(todayIso: String): Flow<List<TodoEntity>> = rows.map { current ->
    current.values.filter { it.deletedAt == null && (it.completedDate == null || it.completedDate == todayIso) }
      .sortedWith(
        compareBy<TodoEntity> { it.completedDate != null }
          .thenByDescending { it.completedDate == null && it.isPinned }
          .thenByDescending { if (it.completedDate == null) it.pinnedAt ?: 0L else 0L }
          .thenByDescending { if (it.completedDate == null) it.createdAt else it.completedAt ?: 0L }
          .thenByDescending { it.id },
      )
  }

  override fun observeCompletedByDate(dateIso: String): Flow<List<TodoEntity>> = rows.map { current ->
    current.values.filter { it.deletedAt == null && it.completedDate == dateIso }
      .sortedWith(compareByDescending<TodoEntity> { it.completedAt ?: it.updatedAt }.thenByDescending { it.id })
  }

  override fun observeCompletedCountsInRange(
    startIso: String,
    endIso: String,
  ): Flow<List<CompletedDateCount>> = rows.map { current ->
    current.values.filter { it.deletedAt == null }
      .mapNotNull { it.completedDate?.takeIf { date -> date in startIso..endIso } }
      .groupingBy { it }
      .eachCount()
      .map { (date, count) -> CompletedDateCount(date, count) }
  }

  override fun observeSearchTodos(escapedPattern: String): Flow<List<TodoEntity>> {
    val matcher = likeRegex(escapedPattern)
    return rows.map { current ->
      current.values.filter { it.deletedAt == null && matcher.matches(it.content) }
        .sortedWith(
          compareBy<TodoEntity> { it.completedDate != null }
            .thenByDescending { it.completedDate ?: it.createdDate }
            .thenByDescending { it.updatedAt }
            .thenByDescending { it.id },
        )
    }
  }

  override suspend fun getCompletedInRange(startIso: String, endIso: String): List<TodoEntity> =
    rows.value.values.filter { it.deletedAt == null && it.completedDate?.let { date -> date in startIso..endIso } == true }
      .sortedWith(compareBy({ it.completedDate }, { it.completedAt ?: it.updatedAt }, { it.id }))

  override suspend fun getActivePendingTodos(): List<TodoEntity> =
    rows.value.values.filter { it.deletedAt == null && it.completedDate == null }
      .sortedWith(
        compareByDescending<TodoEntity> { it.isPinned }
          .thenByDescending { it.pinnedAt ?: 0L }
          .thenBy { it.createdAt }
          .thenBy { it.id },
      )

  override suspend fun insert(entity: TodoEntity): Long {
    val id = if (entity.id == 0L) nextId else entity.id
    nextId = maxOf(nextId, id + 1)
    rows.value = rows.value.filterValues { it.syncId != entity.syncId } + (id to entity.copy(id = id))
    return id
  }

  override suspend fun getById(id: Long): TodoEntity? = rows.value[id]

  override suspend fun update(entity: TodoEntity): Int {
    if (entity.id !in rows.value) return 0
    rows.value = rows.value + (entity.id to entity)
    return 1
  }

  override suspend fun softDeleteById(id: Long, deletedAt: Long, updatedAt: Long): Int {
    val entity = getById(id) ?: return 0
    if (entity.deletedAt != null) return 0
    return update(entity.copy(deletedAt = deletedAt, updatedAt = updatedAt, dirty = true))
  }

  override suspend fun getDirtyTodos(): List<TodoEntity> =
    rows.value.values.filter { it.dirty }.sortedWith(compareBy({ it.updatedAt }, { it.id }))

  override fun observePendingSyncCount(): Flow<Int> = rows.map { current -> current.values.count { it.dirty } }

  override suspend fun getBySyncId(syncId: String): TodoEntity? =
    rows.value.values.firstOrNull { it.syncId == syncId }

  override suspend fun markSyncedIfUnchanged(syncId: String, pushedUpdatedAt: Long): Int {
    val entity = getBySyncId(syncId) ?: return 0
    if (entity.updatedAt > pushedUpdatedAt) return 0
    return update(entity.copy(dirty = false))
  }

  override suspend fun markAllActiveAsDirty(): Int {
    val active = rows.value.values.filter { it.deletedAt == null }
    rows.value = rows.value + active.associate { it.id to it.copy(dirty = true) }
    return active.size
  }

  private fun likeRegex(pattern: String): Regex {
    val regex = buildString {
      append("(?is)") // SQLite LIKE folds ASCII case and matches line breaks.
      val characters = pattern.iterator()
      while (characters.hasNext()) {
        when (val character = characters.nextChar()) {
          '%' -> append(".*")
          '_' -> append('.')
          '\\' -> append(Regex.escape(characters.nextChar().toString()))
          else -> append(Regex.escape(character.toString()))
        }
      }
    }
    return Regex(regex)
  }
}
