package com.fuyutsuki.todolist.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface TodoDao {
  @Query(
    """
    SELECT * FROM todos
    WHERE completed_date IS NULL OR completed_date = :todayIso
    ORDER BY CASE WHEN completed_date IS NULL THEN 0 ELSE 1 END ASC,
      CASE WHEN completed_date IS NULL THEN is_pinned ELSE 0 END DESC,
      CASE WHEN completed_date IS NULL THEN COALESCE(pinned_at, 0) ELSE 0 END DESC,
      CASE WHEN completed_date IS NULL THEN created_at ELSE COALESCE(completed_at, 0) END DESC,
      id DESC
    """,
  )
  fun observeTodayTodos(todayIso: String): Flow<List<TodoEntity>>

  @Query(
    """
    SELECT * FROM todos WHERE completed_date = :dateIso
    ORDER BY COALESCE(completed_at, updated_at) DESC, id DESC
    """,
  )
  fun observeCompletedByDate(dateIso: String): Flow<List<TodoEntity>>

  @Query(
    """
    SELECT completed_date AS date_iso, COUNT(*) AS count FROM todos
    WHERE completed_date BETWEEN :startIso AND :endIso
    GROUP BY completed_date
    """,
  )
  fun observeCompletedCountsInRange(startIso: String, endIso: String): Flow<List<CompletedDateCount>>

  @Query(
    """
    SELECT * FROM todos WHERE content LIKE :escapedPattern ESCAPE '\'
    ORDER BY CASE WHEN completed_date IS NULL THEN 0 ELSE 1 END ASC,
      COALESCE(completed_date, created_date) DESC, updated_at DESC, id DESC
    """,
  )
  fun observeSearchTodos(escapedPattern: String): Flow<List<TodoEntity>>

  @Query(
    """
    SELECT * FROM todos WHERE completed_date BETWEEN :startIso AND :endIso
    ORDER BY completed_date ASC, COALESCE(completed_at, updated_at) ASC, id ASC
    """,
  )
  suspend fun getCompletedInRange(startIso: String, endIso: String): List<TodoEntity>

  @Query(
    """
    SELECT * FROM todos WHERE completed_date IS NULL
    ORDER BY is_pinned DESC, COALESCE(pinned_at, 0) DESC, created_at ASC, id ASC
    """,
  )
  suspend fun getActivePendingTodos(): List<TodoEntity>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insert(entity: TodoEntity): Long

  @Query("SELECT * FROM todos WHERE id = :id")
  suspend fun getById(id: Long): TodoEntity?

  @Update
  suspend fun update(entity: TodoEntity): Int

  @Transaction
  suspend fun updateById(id: Long, transform: (TodoEntity) -> TodoEntity?): Boolean {
    val entity = getById(id) ?: return false
    val updated = transform(entity) ?: return false
    return update(updated) > 0
  }

  @Query("DELETE FROM todos WHERE id = :id")
  suspend fun deleteById(id: Long): Int
}
