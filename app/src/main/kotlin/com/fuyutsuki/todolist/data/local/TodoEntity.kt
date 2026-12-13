package com.fuyutsuki.todolist.data.local

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.fuyutsuki.todolist.domain.model.TodoItem
import java.time.LocalDate

@Entity(
  tableName = "todos",
  indices = [Index("completed_date"), Index("created_date"), Index("is_pinned")],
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
  )
}

fun TodoItem.toEntity(): TodoEntity = TodoEntity(
  id = id,
  content = content,
  createdDate = createdDate.toString(),
  isPinned = isPinned,
  pinnedAt = pinnedAt,
  completedDate = completedDate?.toString(),
  completedAt = completedAt,
  createdAt = createdAt,
  updatedAt = updatedAt,
)
