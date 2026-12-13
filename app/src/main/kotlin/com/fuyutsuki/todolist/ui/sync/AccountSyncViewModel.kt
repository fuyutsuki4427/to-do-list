package com.fuyutsuki.todolist.ui.sync

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.fuyutsuki.todolist.data.sync.SyncManager
import com.fuyutsuki.todolist.domain.sync.ServerHealth
import com.fuyutsuki.todolist.domain.sync.SyncResult
import com.fuyutsuki.todolist.domain.sync.SyncStatus
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class AccountSyncFormState(
  val serverUrl: String = "",
  val username: String = "",
  val password: String = "",
  val inviteCode: String = "",
  val isRegisterMode: Boolean = false,
  val health: ServerHealth? = null,
  val isCheckingServer: Boolean = false,
  val isSubmitting: Boolean = false,
  val infoMessage: String? = null,
  val errorMessage: String? = null,
)

data class AccountSyncUiState(
  val syncStatus: SyncStatus,
  val form: AccountSyncFormState,
)

class AccountSyncViewModel(
  private val syncManager: SyncManager,
) : ViewModel() {

  private val formState = MutableStateFlow(
    AccountSyncFormState(serverUrl = syncManager.savedServerUrl.value),
  )

  val uiState: StateFlow<AccountSyncUiState> = combine(
    syncManager.status,
    formState,
    ::AccountSyncUiState,
  ).stateIn(
    scope = viewModelScope,
    started = SharingStarted.WhileSubscribed(5_000L),
    initialValue = AccountSyncUiState(
      syncStatus = syncManager.status.value,
      form = formState.value,
    ),
  )

  fun updateServerUrl(value: String) {
    formState.update {
      it.copy(
        serverUrl = value,
        health = null,
        infoMessage = null,
        errorMessage = null,
      )
    }
  }

  fun updateUsername(value: String) {
    formState.update { it.copy(username = value, errorMessage = null) }
  }

  fun updatePassword(value: String) {
    formState.update { it.copy(password = value, errorMessage = null) }
  }

  fun updateInviteCode(value: String) {
    formState.update { it.copy(inviteCode = value, errorMessage = null) }
  }

  fun setRegisterMode(register: Boolean) {
    formState.update {
      it.copy(
        isRegisterMode = register,
        errorMessage = null,
        infoMessage = null,
      )
    }
  }

  fun checkServer() {
    val url = formState.value.serverUrl.trim()
    if (url.isEmpty()) {
      formState.update { it.copy(errorMessage = "请先填写服务器地址") }
      return
    }
    viewModelScope.launch {
      formState.update {
        it.copy(isCheckingServer = true, errorMessage = null, infoMessage = null)
      }
      when (val result = syncManager.checkServer(url)) {
        is SyncResult.Success -> {
          val health = result.data
          val caption = when {
            !health.allowRegistration -> "已连通 · 服务端当前仅限登录"
            health.inviteRequired -> "已连通 · 注册需填写邀请码"
            else -> "已连通 · 可登录或注册"
          }
          formState.update {
            it.copy(
              isCheckingServer = false,
              health = health,
              isRegisterMode = if (!health.allowRegistration) false else it.isRegisterMode,
              infoMessage = caption,
              errorMessage = null,
            )
          }
        }
        is SyncResult.Failure -> {
          formState.update {
            it.copy(
              isCheckingServer = false,
              health = null,
              errorMessage = result.message,
            )
          }
        }
      }
    }
  }

  fun submitAuth() {
    val form = formState.value
    val url = form.serverUrl.trim()
    val username = form.username.trim()
    val password = form.password

    if (url.isEmpty()) {
      formState.update { it.copy(errorMessage = "请先填写服务器地址") }
      return
    }
    if (username.length < 3) {
      formState.update { it.copy(errorMessage = "用户名至少 3 个字符") }
      return
    }
    if (password.length < 8) {
      formState.update { it.copy(errorMessage = "密码至少 8 位") }
      return
    }

    viewModelScope.launch {
      formState.update { it.copy(isSubmitting = true, errorMessage = null, infoMessage = null) }
      val result = if (form.isRegisterMode) {
        syncManager.register(
          serverUrl = url,
          username = username,
          password = password,
          inviteCode = form.inviteCode.trim().ifEmpty { null },
        )
      } else {
        syncManager.login(
          serverUrl = url,
          username = username,
          password = password,
        )
      }
      when (result) {
        is SyncResult.Success -> {
          formState.update {
            it.copy(
              isSubmitting = false,
              password = "",
              inviteCode = "",
              errorMessage = null,
              infoMessage = null,
            )
          }
        }
        is SyncResult.Failure -> {
          formState.update {
            it.copy(
              isSubmitting = false,
              errorMessage = result.message,
            )
          }
        }
      }
    }
  }

  fun syncNow() {
    viewModelScope.launch {
      syncManager.syncNow()
    }
  }

  fun logout() {
    viewModelScope.launch {
      syncManager.logout()
      formState.update {
        it.copy(
          serverUrl = syncManager.savedServerUrl.value,
          password = "",
          inviteCode = "",
          errorMessage = null,
          infoMessage = null,
        )
      }
    }
  }

  companion object {
    fun factory(syncManager: SyncManager): ViewModelProvider.Factory =
      object : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T =
          AccountSyncViewModel(syncManager) as T
      }
  }
}
