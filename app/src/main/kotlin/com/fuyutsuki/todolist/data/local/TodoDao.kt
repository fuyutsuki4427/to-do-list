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
    WHERE deleted_at IS NULL AND (completed_date IS NULL OR completed_date = :todayIso)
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
    SELECT * FROM todos WHERE deleted_at IS NULL AND completed_date = :dateIso
    ORDER BY COALESCE(completed_at, updated_at) DESC, id DESC
    """,
  )
  fun observeCompletedByDate(dateIso: String): Flow<List<TodoEntity>>

  @Query(
    """
    SELECT completed_date AS date_iso, COUNT(*) AS count FROM todos
    WHERE deleted_at IS NULL AND completed_date BETWEEN :startIso AND :endIso
    GROUP BY completed_date
    """,
  )
  fun observeCompletedCountsInRange(startIso: String, endIso: String): Flow<List<CompletedDateCount>>

  @Query(
    """
    SELECT * FROM todos WHERE deleted_at IS NULL AND content LIKE :escapedPattern ESCAPE '\'
    ORDER BY CASE WHEN completed_date IS NULL THEN 0 ELSE 1 END ASC,
      COALESCE(completed_date, created_date) DESC, updated_at DESC, id DESC
    """,
  )
  fun observeSearchTodos(escapedPattern: String): Flow<List<TodoEntity>>

  @Query(
    """
    SELECT * FROM todos WHERE deleted_at IS NULL AND completed_date BETWEEN :startIso AND :endIso
    ORDER BY completed_date ASC, COALESCE(completed_at, updated_at) ASC, id ASC
    """,
  )
  suspend fun getCompletedInRange(startIso: String, endIso: String): List<TodoEntity>

  @Query(
    """
    SELECT * FROM todos WHERE deleted_at IS NULL AND completed_date IS NULL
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

  @Query("UPDATE todos SET deleted_at = :deletedAt, updated_at = :updatedAt, dirty = 1 WHERE id = :id AND deleted_at IS NULL")
  suspend fun softDeleteById(id: Long, deletedAt: Long, updatedAt: Long): Int

  @Query("SELECT * FROM todos WHERE dirty = 1 ORDER BY updated_at ASC, id ASC")
  suspend fun getDirtyTodos(): List<TodoEntity>

  @Query("SELECT COUNT(*) FROM todos WHERE dirty = 1")
  fun observePendingSyncCount(): Flow<Int>

  @Query("SELECT * FROM todos WHERE sync_id = :syncId LIMIT 1")
  suspend fun getBySyncId(syncId: String): TodoEntity?

  @Query("UPDATE todos SET dirty = 0 WHERE sync_id = :syncId AND updated_at <= :pushedUpdatedAt")
  suspend fun markSyncedIfUnchanged(syncId: String, pushedUpdatedAt: Long): Int

  @Query("UPDATE todos SET dirty = 1 WHERE deleted_at IS NULL")
  suspend fun markAllActiveAsDirty(): Int

  @Transaction
  suspend fun applyRemoteChanges(remoteEntities: List<TodoEntity>) {
    for (remote in remoteEntities) {
      val existing = getBySyncId(remote.syncId)
      if (existing == null) {
        insert(remote.copy(id = 0L, dirty = false))
      } else if (!existing.dirty || remote.updatedAt >= existing.updatedAt) {
        update(remote.copy(id = existing.id, dirty = false))
      }
    }
  }

  @Transaction
  suspend fun applySyncResponse(pushedVersions: Map<String, Long>, remoteEntities: List<TodoEntity>) {
    for ((syncId, pushedAt) in pushedVersions) {
      markSyncedIfUnchanged(syncId, pushedAt)
    }
    applyRemoteChanges(remoteEntities)
  }
}
