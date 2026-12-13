package com.fuyutsuki.todolist.domain.sync

import kotlinx.serialization.Serializable

@Serializable
data class ServerHealth(val allowRegistration: Boolean, val inviteRequired: Boolean)

data class SyncSession(
  val serverUrl: String,
  val token: String,
  val userId: String,
  val username: String,
  val cursor: Long = 0L,
  val lastSyncedAt: Long? = null,
)

sealed interface SyncState {
  data object Idle : SyncState
  data object Syncing : SyncState
  data class Synced(val syncedAt: Long) : SyncState
  data class Error(val message: String, val unauthorized: Boolean = false) : SyncState
}

data class SyncStatus(
  val session: SyncSession?,
  val state: SyncState = SyncState.Idle,
  val pendingCount: Int = 0,
)

sealed interface SyncResult<out T> {
  data class Success<T>(val data: T) : SyncResult<T>
  data class Failure(
    val message: String,
    val code: String? = null,
    val isUnauthorized: Boolean = false,
  ) : SyncResult<Nothing>
}

@Serializable
data class SyncTodoPayload(
  val syncId: String,
  val content: String,
  val createdDate: String,
  val isPinned: Boolean,
  val pinnedAt: Long? = null,
  val completedDate: String? = null,
  val completedAt: Long? = null,
  val createdAt: Long,
  val updatedAt: Long,
  val deletedAt: Long? = null,
)

@Serializable
data class SyncPullResponse(
  val cursor: Long,
  val serverTime: Long,
  val changes: List<SyncTodoPayload>,
)
