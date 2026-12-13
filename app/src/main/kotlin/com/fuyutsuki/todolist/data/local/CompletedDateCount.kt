package com.fuyutsuki.todolist.data.local

import androidx.room.ColumnInfo

data class CompletedDateCount(
  @ColumnInfo(name = "date_iso") val dateIso: String,
  @ColumnInfo(name = "count") val count: Int,
)
