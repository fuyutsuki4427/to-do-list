package com.fuyutsuki.todolist

import android.app.Application
import com.fuyutsuki.todolist.data.local.TodoDatabase
import com.fuyutsuki.todolist.data.repository.RoomTodoRepository
import com.fuyutsuki.todolist.domain.clock.DateProvider
import com.fuyutsuki.todolist.domain.clock.SystemDateProvider
import com.fuyutsuki.todolist.domain.export.AiMarkdownExporter
import com.fuyutsuki.todolist.domain.repository.TodoRepository

class AppContainer(application: Application) {
  val dateProvider: DateProvider = SystemDateProvider
  private val database: TodoDatabase = TodoDatabase.getInstance(application)
  val repository: TodoRepository = RoomTodoRepository(database.todoDao(), dateProvider)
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
