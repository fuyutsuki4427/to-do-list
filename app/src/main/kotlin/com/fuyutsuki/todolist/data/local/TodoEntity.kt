package com.fuyutsuki.todolist.data.local

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.fuyutsuki.todolist.domain.model.TodoItem
import java.time.LocalDate
import java.util.UUID

@Entity(
  tableName = "todos",
  indices = [
    Index("completed_date"),
    Index("created_date"),
    Index("is_pinned"),
    Index(value = ["sync_id"], unique = true),
    Index("deleted_at"),
    Index("dirty"),
  ],
)
data class TodoEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0L,
  val content: String,
  @ColumnInfo(name = "created_date") val createdDate: String,
  @ColumnInfo(name = "is_pinned") val isPinned: Boolean = false,
  @ColumnInfo(name = "pinned_at") val pinnedAt: Long? = null,
  @ColumnInfo(name = "completed_date") val completedDate: String? = null,
  @ColumnInfo(name = "completed_at") val completedAt: Long? = null,
  @ColumnInfo(name = "created_at") val createdAt: Long,
  @ColumnInfo(name = "updated_at") val updatedAt: Long,
  @ColumnInfo(name = "sync_id", defaultValue = "''") val syncId: String,
  @ColumnInfo(name = "deleted_at") val deletedAt: Long? = null,
  @ColumnInfo(name = "dirty", defaultValue = "1") val dirty: Boolean = true,
) {
  fun toDomain(): TodoItem = TodoItem(
    id = id,
    content = content,
    createdDate = LocalDate.parse(createdDate),
    isPinned = isPinned,
    pinnedAt = pinnedAt,
    completedDate = completedDate?.let(LocalDate::parse),
    completedAt = completedAt,
    createdAt = createdAt,
    updatedAt = updatedAt,
    syncId = syncId,
    deletedAt = deletedAt,
  )
}

fun TodoItem.toEntity(
  syncIdGenerator: () -> String = { UUID.randomUUID().toString() },
  dirty: Boolean = true,
): TodoEntity = TodoEntity(
  id = id,
  content = content,
  createdDate = createdDate.toString(),
  isPinned = isPinned,
  pinnedAt = pinnedAt,
  completedDate = completedDate?.toString(),
  completedAt = completedAt,
  createdAt = createdAt,
  updatedAt = updatedAt,
  syncId = syncId.ifBlank { syncIdGenerator() },
  deletedAt = deletedAt,
  dirty = dirty,
)
