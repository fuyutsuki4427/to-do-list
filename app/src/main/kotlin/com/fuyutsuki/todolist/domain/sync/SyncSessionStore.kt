package com.fuyutsuki.todolist.domain.sync

interface SyncSessionStore {
  fun loadSession(): SyncSession?
  fun saveSession(session: SyncSession?)
  fun loadLastServerUrl(): String
  fun saveLastServerUrl(url: String)
}
