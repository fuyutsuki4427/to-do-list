package com.fuyutsuki.todolist.domain.sync

interface SyncGateway {
  suspend fun checkHealth(serverUrl: String): SyncResult<ServerHealth>
  suspend fun register(
    serverUrl: String,
    username: String,
    password: String,
    inviteCode: String?,
  ): SyncResult<SyncSession>

  suspend fun login(serverUrl: String, username: String, password: String): SyncResult<SyncSession>
  suspend fun logout(serverUrl: String, token: String): SyncResult<Unit>
  suspend fun sync(
    serverUrl: String,
    token: String,
    cursor: Long,
    changes: List<SyncTodoPayload>,
  ): SyncResult<SyncPullResponse>
}
