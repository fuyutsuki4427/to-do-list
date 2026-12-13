package com.fuyutsuki.todolist.data.sync

import com.fuyutsuki.todolist.data.local.TodoDao
import com.fuyutsuki.todolist.data.local.TodoEntity
import com.fuyutsuki.todolist.domain.clock.DateProvider
import com.fuyutsuki.todolist.domain.clock.SystemDateProvider
import com.fuyutsuki.todolist.domain.sync.ServerHealth
import com.fuyutsuki.todolist.domain.sync.SyncGateway
import com.fuyutsuki.todolist.domain.sync.SyncResult
import com.fuyutsuki.todolist.domain.sync.SyncSession
import com.fuyutsuki.todolist.domain.sync.SyncSessionStore
import com.fuyutsuki.todolist.domain.sync.SyncState
import com.fuyutsuki.todolist.domain.sync.SyncStatus
import com.fuyutsuki.todolist.domain.sync.SyncTodoPayload
import java.io.IOException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.job
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

class SyncManager(
  private val dao: TodoDao,
  private val gateway: SyncGateway,
  private val sessionStore: SyncSessionStore,
  private val dateProvider: DateProvider = SystemDateProvider,
  private val scope: CoroutineScope,
) {
  private val session = MutableStateFlow(sessionStore.loadSession())
  private val syncState = MutableStateFlow<SyncState>(SyncState.Idle)
  private val lastServerUrl = MutableStateFlow(sessionStore.loadLastServerUrl())
  private val syncMutex = Mutex()
  private val debounceLock = Any()
  private var debounceJob: Job? = null

  val status: StateFlow<SyncStatus> = combine(session, syncState, dao.observePendingSyncCount(), ::SyncStatus)
    .stateIn(scope, SharingStarted.Eagerly, SyncStatus(session.value))
  val savedServerUrl: StateFlow<String> = lastServerUrl.asStateFlow()

  fun scheduleDebouncedSync(delayMs: Long = 1_500L) {
    val job = synchronized(debounceLock) {
      debounceJob?.cancel()
      debounceJob = null
      if (session.value == null) return

      scope.launch(start = CoroutineStart.LAZY) {
        delay(delayMs)
        synchronized(debounceLock) {
          if (debounceJob !== coroutineContext.job) return@launch
          debounceJob = null
        }
        syncNow()
      }.also { debounceJob = it }
    }
    job.start()
  }

  suspend fun checkServer(serverUrl: String): SyncResult<ServerHealth> =
    gateway.checkHealth(saveServerUrl(serverUrl))

  suspend fun register(
    serverUrl: String,
    username: String,
    password: String,
    inviteCode: String?,
  ): SyncResult<SyncSession> = authenticate(serverUrl) { base ->
    gateway.register(base, username, password, inviteCode)
  }

  suspend fun login(serverUrl: String, username: String, password: String): SyncResult<SyncSession> =
    authenticate(serverUrl) { base -> gateway.login(base, username, password) }

  suspend fun logout() {
    cancelDebounce()
    syncMutex.withLock {
      try {
        session.value?.let { gateway.logout(it.serverUrl, it.token) }
      } catch (_: IOException) {
        // Local sign-out also works when the server cannot be reached.
      } finally {
        sessionStore.saveSession(null)
        session.value = null
        syncState.value = SyncState.Idle
        cancelDebounce()
      }
    }
  }

  suspend fun syncNow(): SyncResult<Unit> {
    if (session.value == null) return SyncResult.Failure("尚未登录")
    return syncMutex.withLock { syncWithCurrentSession() }
  }

  private suspend fun authenticate(
    serverUrl: String,
    request: suspend (String) -> SyncResult<SyncSession>,
  ): SyncResult<SyncSession> = syncMutex.withLock {
    val result = request(saveServerUrl(serverUrl))
    if (result is SyncResult.Success) {
      cancelDebounce()
      sessionStore.saveSession(result.data)
      session.value = result.data
      dao.markAllActiveAsDirty()
      syncWithCurrentSession()
    }
    result
  }

  private suspend fun syncWithCurrentSession(): SyncResult<Unit> {
    val current = session.value ?: return SyncResult.Failure("尚未登录")
    syncState.value = SyncState.Syncing
    return try {
      val dirty = dao.getDirtyTodos()
      val pushedVersions = dirty.associate { it.syncId to it.updatedAt }
      when (val result = gateway.sync(current.serverUrl, current.token, current.cursor, dirty.map { it.toPayload() })) {
        is SyncResult.Success -> {
          val response = result.data
          dao.applySyncResponse(pushedVersions, response.changes.map { it.toEntity() })
          val syncedAt = dateProvider.nowMillis()
          val updated = current.copy(cursor = response.cursor, lastSyncedAt = syncedAt)
          sessionStore.saveSession(updated)
          session.value = updated
          syncState.value = SyncState.Synced(syncedAt)
          SyncResult.Success(Unit)
        }
        is SyncResult.Failure -> failSync(result)
      }
    } catch (cancellation: CancellationException) {
      syncState.value = SyncState.Idle
      throw cancellation
    } catch (_: IOException) {
      failSync(SyncResult.Failure("无法连接服务器，请检查地址与网络"))
    } catch (_: Exception) {
      failSync(SyncResult.Failure("同步失败，请稍后再试"))
    }
  }

  private fun failSync(failure: SyncResult.Failure): SyncResult.Failure {
    syncState.value = SyncState.Error(failure.message, unauthorized = failure.isUnauthorized)
    return failure
  }

  private fun cancelDebounce() {
    synchronized(debounceLock) {
      debounceJob?.cancel()
      debounceJob = null
    }
  }

  private fun saveServerUrl(serverUrl: String): String {
    val normalized = normalizeServerUrl(serverUrl)
    sessionStore.saveLastServerUrl(normalized)
    lastServerUrl.value = normalized
    return normalized
  }

  private fun TodoEntity.toPayload(): SyncTodoPayload = SyncTodoPayload(
    syncId = syncId,
    content = content,
    createdDate = createdDate,
    isPinned = isPinned,
    pinnedAt = pinnedAt,
    completedDate = completedDate,
    completedAt = completedAt,
    createdAt = createdAt,
    updatedAt = updatedAt,
    deletedAt = deletedAt,
  )

  private fun SyncTodoPayload.toEntity(): TodoEntity = TodoEntity(
    content = content,
    createdDate = createdDate,
    isPinned = isPinned,
    pinnedAt = pinnedAt,
    completedDate = completedDate,
    completedAt = completedAt,
    createdAt = createdAt,
    updatedAt = updatedAt,
    syncId = syncId,
    deletedAt = deletedAt,
    dirty = false,
  )
}
