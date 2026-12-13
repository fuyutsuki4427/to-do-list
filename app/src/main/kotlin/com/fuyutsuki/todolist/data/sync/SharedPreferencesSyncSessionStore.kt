package com.fuyutsuki.todolist.data.sync

import android.content.Context
import com.fuyutsuki.todolist.domain.sync.SyncSession
import com.fuyutsuki.todolist.domain.sync.SyncSessionStore

class SharedPreferencesSyncSessionStore(context: Context) : SyncSessionStore {
  private val preferences = context.getSharedPreferences("liubai_sync_session", Context.MODE_PRIVATE)

  override fun loadSession(): SyncSession? {
    val values = preferences.all
    return SyncSession(
      serverUrl = values["serverUrl"] as? String ?: return null,
      token = values["token"] as? String ?: return null,
      userId = values["userId"] as? String ?: return null,
      username = values["username"] as? String ?: return null,
      cursor = values["cursor"] as? Long ?: 0L,
      lastSyncedAt = values["lastSyncedAt"] as? Long,
    )
  }

  override fun saveSession(session: SyncSession?) {
    val editor = preferences.edit()
    if (session == null) {
      editor.remove("serverUrl").remove("token").remove("userId").remove("username")
        .remove("cursor").remove("lastSyncedAt")
    } else {
      editor.putString("serverUrl", session.serverUrl).putString("token", session.token)
        .putString("userId", session.userId).putString("username", session.username)
        .putLong("cursor", session.cursor)
      val lastSyncedAt = session.lastSyncedAt
      if (lastSyncedAt == null) editor.remove("lastSyncedAt") else editor.putLong("lastSyncedAt", lastSyncedAt)
    }
    editor.apply()
  }

  override fun loadLastServerUrl(): String = preferences.getString("lastServerUrl", "").orEmpty()

  override fun saveLastServerUrl(url: String) {
    preferences.edit().putString("lastServerUrl", url).apply()
  }
}
