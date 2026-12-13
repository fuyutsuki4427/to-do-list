package com.fuyutsuki.todolist.data.sync

import com.fuyutsuki.todolist.data.local.TodoEntity
import com.fuyutsuki.todolist.data.repository.FakeTodoDao
import com.fuyutsuki.todolist.data.repository.RoomTodoRepository
import com.fuyutsuki.todolist.data.repository.TestDateProvider
import com.fuyutsuki.todolist.domain.sync.ServerHealth
import com.fuyutsuki.todolist.domain.sync.SyncGateway
import com.fuyutsuki.todolist.domain.sync.SyncPullResponse
import com.fuyutsuki.todolist.domain.sync.SyncResult
import com.fuyutsuki.todolist.domain.sync.SyncSession
import com.fuyutsuki.todolist.domain.sync.SyncSessionStore
import com.fuyutsuki.todolist.domain.sync.SyncState
import com.fuyutsuki.todolist.domain.sync.SyncTodoPayload
import java.time.LocalDate
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class SyncManagerTest {
  private val today = LocalDate.of(2026, 4, 30)
  private val clock = TestDateProvider(today)
  private val dao = FakeTodoDao()
  private val repository = RoomTodoRepository(dao, clock)
  private val store = MemorySessionStore()
  private val gateway = FakeGateway()

  @Test
  fun registrationMarksExistingActiveRowsDirtyAndImmediatelySyncs() = runTest {
    dao.insert(todo("offline-clean"))
    dao.insert(todo("old-tombstone").copy(deletedAt = 20L))
    val manager = SyncManager(dao, gateway, store, clock, backgroundScope)

    val result = manager.register("  $serverUrl///  ", "tester", "test-password", "test-invite")

    assertTrue(result is SyncResult.Success)
    assertEquals(listOf(serverUrl, "tester", "test-password", "test-invite"), gateway.registration)
    assertEquals(listOf("offline-clean"), gateway.pushes.single().changes.map { it.syncId })
    assertEquals(0L, gateway.pushes.single().cursor)
    assertEquals(serverUrl, manager.savedServerUrl.value)
    assertEquals(serverUrl, store.lastUrl)
    assertEquals(1L, store.current?.cursor)
    assertEquals(clock.now, store.current?.lastSyncedAt)
  }

  @Test
  fun loginImmediatelySyncsAndHealthCheckRemembersNormalizedAddress() = runTest {
    dao.insert(todo("offline-clean"))
    val manager = SyncManager(dao, gateway, store, clock, backgroundScope)

    assertEquals(SyncResult.Success(ServerHealth(true, false)), manager.checkServer(" $serverUrl/ "))
    assertEquals(serverUrl, gateway.healthUrl)
    assertEquals(serverUrl, store.lastUrl)
    assertEquals(SyncResult.Success(session), manager.login(serverUrl, "tester", "test-password"))
    assertEquals(listOf(serverUrl, "tester", "test-password"), gateway.loginArguments)
    assertEquals(listOf("offline-clean"), gateway.pushes.single().changes.map { it.syncId })
    assertTrue(dao.getDirtyTodos().isEmpty())
  }

  @Test
  fun syncPushesDirtyRowsAndTombstonesThenAppliesRemoteDeltasAndAdvancesCursor() = runTest {
    store.current = session.copy(cursor = 4L)
    val added = dao.insert(todo("local-new").copy(dirty = true))
    val deleted = dao.insert(todo("local-delete").copy(dirty = true, updatedAt = 12L, deletedAt = 12L))
    val updatedRemotely = dao.insert(todo("remote-update"))
    val deletedRemotely = dao.insert(todo("remote-delete"))
    gateway.respond = {
      SyncResult.Success(
        SyncPullResponse(
          cursor = 8L,
          serverTime = 25L,
          changes = listOf(
            payload("remote-new"),
            payload("remote-update").copy(content = "Updated remotely"),
            payload("remote-delete").copy(deletedAt = 25L),
          ),
        ),
      )
    }
    val manager = SyncManager(dao, gateway, store, clock, backgroundScope)

    runCurrent()
    assertEquals(2, manager.status.value.pendingCount)
    assertEquals(SyncResult.Success(Unit), manager.syncNow())
    runCurrent()

    val push = gateway.pushes.single()
    assertEquals(4L, push.cursor)
    assertEquals(listOf("local-new", "local-delete"), push.changes.map { it.syncId })
    assertNull(push.changes.first().deletedAt)
    assertEquals(12L, push.changes.last().deletedAt)
    assertEquals(12L, dao.getById(deleted)?.deletedAt)
    assertFalse(checkNotNull(dao.getById(added)).dirty)
    assertEquals("Updated remotely", dao.getById(updatedRemotely)?.content)
    assertEquals(25L, dao.getById(deletedRemotely)?.deletedAt)
    val newRemote = checkNotNull(dao.getBySyncId("remote-new"))
    assertTrue(newRemote.id > 0L)
    assertFalse(newRemote.dirty)
    assertEquals(0, manager.status.value.pendingCount)
    assertEquals(SyncState.Synced(clock.now), manager.status.value.state)
    assertEquals(session.copy(cursor = 8L, lastSyncedAt = clock.now), store.current)
    assertEquals(store.current, manager.status.value.session)

    assertEquals(SyncResult.Success(Unit), manager.syncNow())
    assertEquals(8L, gateway.pushes.last().cursor)
    assertTrue(gateway.pushes.last().changes.isEmpty())
  }

  @Test
  fun syncPreservesAnEditMadeWhileTheRequestIsInFlightAndPushesItNextTime() = runTest {
    store.current = session
    val id = dao.insert(todo("same-id").copy(dirty = true))
    val requestStarted = CompletableDeferred<Unit>()
    val releaseResponse = CompletableDeferred<Unit>()
    gateway.respond = {
      requestStarted.complete(Unit)
      releaseResponse.await()
      SyncResult.Success(SyncPullResponse(1L, 25L, listOf(payload("same-id"))))
    }
    val manager = SyncManager(dao, gateway, store, clock, backgroundScope)
    val syncing = async { manager.syncNow() }
    requestStarted.await()
    runCurrent()
    assertEquals(SyncState.Syncing, manager.status.value.state)

    assertTrue(repository.updateContent(id, "Newer local edit"))
    releaseResponse.complete(Unit)
    assertEquals(SyncResult.Success(Unit), syncing.await())
    val remaining = dao.getDirtyTodos().single()
    assertEquals(id, remaining.id)
    assertEquals("Newer local edit", remaining.content)
    assertEquals(clock.now, remaining.updatedAt)
    assertEquals(10L, gateway.pushes.single().changes.single().updatedAt)

    gateway.respond = { SyncResult.Success(SyncPullResponse(2L, 125L, emptyList())) }
    assertEquals(SyncResult.Success(Unit), manager.syncNow())
    assertEquals("Newer local edit", gateway.pushes.last().changes.single().content)
    assertTrue(dao.getDirtyTodos().isEmpty())
  }

  @Test
  fun unauthorizedSyncKeepsPendingRowsAndLogoutClearsSessionWithoutDeletingTodos() = runTest {
    store.current = session
    store.lastUrl = serverUrl
    val id = dao.insert(todo("local").copy(dirty = true))
    val beforeSync = dao.getById(id)
    val unauthorized = SyncResult.Failure("登录状态已失效，请重新登录", "unauthorized", true)
    gateway.respond = { unauthorized }
    gateway.logoutResult = SyncResult.Failure("offline")
    val manager = SyncManager(dao, gateway, store, clock, backgroundScope)

    assertEquals(unauthorized, manager.syncNow())
    runCurrent()
    assertEquals(SyncState.Error(unauthorized.message, unauthorized = true), manager.status.value.state)
    assertEquals(1, manager.status.value.pendingCount)
    assertEquals(session, store.current)

    manager.scheduleDebouncedSync()
    manager.logout()
    advanceTimeBy(2_000L)
    runCurrent()
    assertEquals(1, gateway.pushes.size)
    assertEquals(serverUrl to session.token, gateway.logoutArguments)
    assertNull(store.current)
    assertNull(manager.status.value.session)
    assertEquals(SyncState.Idle, manager.status.value.state)
    assertEquals(serverUrl, manager.savedServerUrl.value)
    assertEquals(serverUrl, store.lastUrl)
    assertEquals(beforeSync, dao.getById(id))
    assertEquals(SyncResult.Failure("尚未登录"), manager.syncNow())
    assertEquals(SyncState.Idle, manager.status.value.state)
  }

  @Test
  fun debounceCoalescesPendingRequestsAndOnlySchedulesWhenSignedIn() = runTest {
    val signedOut = SyncManager(dao, gateway, store, clock, backgroundScope)
    signedOut.scheduleDebouncedSync()
    advanceTimeBy(1_500L)
    runCurrent()
    assertTrue(gateway.pushes.isEmpty())

    store.current = session
    val signedIn = SyncManager(dao, gateway, store, clock, backgroundScope)
    signedIn.scheduleDebouncedSync()
    advanceTimeBy(1_000L)
    signedIn.scheduleDebouncedSync()
    advanceTimeBy(1_499L)
    runCurrent()
    assertTrue(gateway.pushes.isEmpty())
    advanceTimeBy(1L)
    runCurrent()
    assertEquals(1, gateway.pushes.size)
  }

  private fun todo(syncId: String): TodoEntity = TodoEntity(
    content = syncId,
    createdDate = today.toString(),
    createdAt = 10L,
    updatedAt = 10L,
    syncId = syncId,
    dirty = false,
  )

  private fun payload(syncId: String): SyncTodoPayload = SyncTodoPayload(
    syncId = syncId,
    content = syncId,
    createdDate = today.toString(),
    isPinned = false,
    createdAt = 10L,
    updatedAt = 25L,
  )

  private class MemorySessionStore : SyncSessionStore {
    var current: SyncSession? = null
    var lastUrl = ""

    override fun loadSession(): SyncSession? = current
    override fun saveSession(session: SyncSession?) {
      current = session
    }
    override fun loadLastServerUrl(): String = lastUrl
    override fun saveLastServerUrl(url: String) {
      lastUrl = url
    }
  }

  private class FakeGateway : SyncGateway {
    data class Push(val cursor: Long, val changes: List<SyncTodoPayload>)

    val pushes = mutableListOf<Push>()
    var healthUrl: String? = null
    var registration: List<String?>? = null
    var loginArguments: List<String>? = null
    var logoutArguments: Pair<String, String>? = null
    var logoutResult: SyncResult<Unit> = SyncResult.Success(Unit)
    var respond: suspend (Push) -> SyncResult<SyncPullResponse> = {
      SyncResult.Success(SyncPullResponse(it.cursor + 1, 25L, emptyList()))
    }

    override suspend fun checkHealth(serverUrl: String): SyncResult<ServerHealth> {
      healthUrl = serverUrl
      return SyncResult.Success(ServerHealth(true, false))
    }

    override suspend fun register(
      serverUrl: String,
      username: String,
      password: String,
      inviteCode: String?,
    ): SyncResult<SyncSession> {
      registration = listOf(serverUrl, username, password, inviteCode)
      return SyncResult.Success(session)
    }

    override suspend fun login(serverUrl: String, username: String, password: String): SyncResult<SyncSession> {
      loginArguments = listOf(serverUrl, username, password)
      return SyncResult.Success(session)
    }

    override suspend fun logout(serverUrl: String, token: String): SyncResult<Unit> {
      logoutArguments = serverUrl to token
      return logoutResult
    }

    override suspend fun sync(
      serverUrl: String,
      token: String,
      cursor: Long,
      changes: List<SyncTodoPayload>,
    ): SyncResult<SyncPullResponse> {
      assertEquals(session.serverUrl, serverUrl)
      assertEquals(session.token, token)
      val push = Push(cursor, changes)
      pushes += push
      return respond(push)
    }
  }

  private companion object {
    val serverUrl = okhttp3.HttpUrl.Builder().scheme("https").host("localhost").build().toString().trimEnd('/')
    val session = SyncSession(serverUrl, "test-token", "user-id", "tester")
  }
}
