package com.fuyutsuki.todolist

import android.app.Application
import com.fuyutsuki.todolist.data.local.TodoDatabase
import com.fuyutsuki.todolist.data.repository.RoomTodoRepository
import com.fuyutsuki.todolist.data.sync.OkHttpSyncGateway
import com.fuyutsuki.todolist.data.sync.SharedPreferencesSyncSessionStore
import com.fuyutsuki.todolist.data.sync.SyncManager
import com.fuyutsuki.todolist.domain.clock.DateProvider
import com.fuyutsuki.todolist.domain.clock.SystemDateProvider
import com.fuyutsuki.todolist.domain.export.AiMarkdownExporter
import com.fuyutsuki.todolist.domain.repository.TodoRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

class AppContainer(application: Application) {
  val dateProvider: DateProvider = SystemDateProvider
  private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
  private val database: TodoDatabase = TodoDatabase.getInstance(application)

  val syncManager: SyncManager = SyncManager(
    dao = database.todoDao(),
    gateway = OkHttpSyncGateway(),
    sessionStore = SharedPreferencesSyncSessionStore(application),
    dateProvider = dateProvider,
    scope = appScope,
  )

  val repository: TodoRepository = RoomTodoRepository(
    dao = database.todoDao(),
    dateProvider = dateProvider,
    onLocalMutation = { syncManager.scheduleDebouncedSync() },
  )

  val exporter: AiMarkdownExporter = AiMarkdownExporter()
}

class LiubaiApplication : Application() {
  lateinit var container: AppContainer
    private set

  override fun onCreate() {
    super.onCreate()
    container = AppContainer(this)
  }
}
