package com.fuyutsuki.todolist.ui.sync

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.fuyutsuki.todolist.domain.sync.SyncSession
import com.fuyutsuki.todolist.domain.sync.SyncState
import com.fuyutsuki.todolist.domain.sync.SyncStatus
import com.fuyutsuki.todolist.ui.theme.LiubaiThemeTokens
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AccountSyncSheet(
  uiState: AccountSyncUiState,
  onServerUrlChange: (String) -> Unit,
  onCheckServer: () -> Unit,
  onModeChange: (Boolean) -> Unit,
  onUsernameChange: (String) -> Unit,
  onPasswordChange: (String) -> Unit,
  onInviteCodeChange: (String) -> Unit,
  onSubmitAuth: () -> Unit,
  onSyncNow: () -> Unit,
  onLogout: () -> Unit,
  onDismiss: () -> Unit,
) {
  val colors = LiubaiThemeTokens.colors
  val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

  ModalBottomSheet(
    onDismissRequest = onDismiss,
    sheetState = sheetState,
    containerColor = colors.surface,
    contentColor = colors.inkPrimary,
    dragHandle = {
      Box(
        modifier = Modifier
          .padding(top = 12.dp, bottom = 4.dp)
          .width(32.dp)
          .height(3.dp)
          .clip(CircleShape)
          .background(colors.hairline),
      )
    },
    contentWindowInsets = { WindowInsets(0, 0, 0, 0) },
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .navigationBarsPadding()
        .imePadding()
        .verticalScroll(rememberScrollState())
        .padding(horizontal = 24.dp, vertical = 14.dp),
    ) {
      Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Text(
          text = "账号与同步",
          style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Medium),
          color = colors.inkPrimary,
        )
        Text(
          text = "连接自托管服务器，本地优先、后台静默同步",
          style = MaterialTheme.typography.labelSmall,
          color = colors.inkTertiary,
        )
      }

      Spacer(modifier = Modifier.height(18.dp))

      AnimatedContent(
        targetState = uiState.syncStatus.session != null,
        transitionSpec = {
          fadeIn(tween(240, easing = FastOutSlowInEasing)) togetherWith
            fadeOut(tween(180, easing = FastOutSlowInEasing))
        },
        label = "syncSignedInOrForm",
      ) { isSignedIn ->
        val session = uiState.syncStatus.session
        if (isSignedIn && session != null) {
          SignedInContent(
            session = session,
            status = uiState.syncStatus,
            onSyncNow = onSyncNow,
            onLogout = onLogout,
          )
        } else {
          SignedOutFormContent(
            form = uiState.form,
            onServerUrlChange = onServerUrlChange,
            onCheckServer = onCheckServer,
            onModeChange = onModeChange,
            onUsernameChange = onUsernameChange,
            onPasswordChange = onPasswordChange,
            onInviteCodeChange = onInviteCodeChange,
            onSubmitAuth = onSubmitAuth,
          )
        }
      }

      Spacer(modifier = Modifier.height(8.dp))
    }
  }
}

@Composable
private fun SignedOutFormContent(
  form: AccountSyncFormState,
  onServerUrlChange: (String) -> Unit,
  onCheckServer: () -> Unit,
  onModeChange: (Boolean) -> Unit,
  onUsernameChange: (String) -> Unit,
  onPasswordChange: (String) -> Unit,
  onInviteCodeChange: (String) -> Unit,
  onSubmitAuth: () -> Unit,
) {
  val colors = LiubaiThemeTokens.colors
  val haptic = LocalHapticFeedback.current
  val registrationAllowed = form.health?.allowRegistration != false
  val showInviteField = form.isRegisterMode && (form.health?.inviteRequired != false)

  Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
    // Server address + quick health check
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
      Text(
        text = "服务器地址",
        style = MaterialTheme.typography.labelSmall,
        color = colors.inkSecondary,
      )
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        MinimalInputField(
          value = form.serverUrl,
          onValueChange = onServerUrlChange,
          placeholder = "http://IP:端口 或 https://域名",
          keyboardType = KeyboardType.Uri,
          imeAction = ImeAction.Next,
          modifier = Modifier.weight(1f),
        )
        Box(
          modifier = Modifier
            .height(44.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(colors.background)
            .border(0.75.dp, colors.hairline, RoundedCornerShape(10.dp))
            .clickable(enabled = !form.isCheckingServer) { onCheckServer() }
            .padding(horizontal = 14.dp),
          contentAlignment = Alignment.Center,
        ) {
          Text(
            text = if (form.isCheckingServer) "检测中" else "检测",
            style = MaterialTheme.typography.labelMedium,
            color = colors.inkPrimary,
          )
        }
      }
      form.infoMessage?.let { msg ->
        Text(
          text = msg,
          style = MaterialTheme.typography.labelSmall,
          color = colors.inkSecondary,
        )
      }
    }

    // Minimalist segmented Login / Register switch
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .clip(RoundedCornerShape(10.dp))
        .background(colors.background)
        .border(0.75.dp, colors.hairline, RoundedCornerShape(10.dp))
        .padding(3.dp),
      horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
      ModeTab(
        label = "登录",
        selected = !form.isRegisterMode,
        enabled = true,
        onClick = { onModeChange(false) },
        modifier = Modifier.weight(1f),
      )
      ModeTab(
        label = if (registrationAllowed) "注册" else "注册已关闭",
        selected = form.isRegisterMode,
        enabled = registrationAllowed,
        onClick = { onModeChange(true) },
        modifier = Modifier.weight(1f),
      )
    }

    MinimalInputField(
      value = form.username,
      onValueChange = onUsernameChange,
      placeholder = "用户名（3-32 位字母/数字/._-）",
      keyboardType = KeyboardType.Ascii,
      imeAction = ImeAction.Next,
    )

    MinimalInputField(
      value = form.password,
      onValueChange = onPasswordChange,
      placeholder = "密码（至少 8 位）",
      keyboardType = KeyboardType.Password,
      imeAction = if (showInviteField) ImeAction.Next else ImeAction.Done,
      isPassword = true,
      onDone = { if (!showInviteField && !form.isSubmitting) onSubmitAuth() },
    )

    AnimatedVisibility(
      visible = showInviteField,
      enter = fadeIn(tween(180)),
      exit = fadeOut(tween(140)),
    ) {
      MinimalInputField(
        value = form.inviteCode,
        onValueChange = onInviteCodeChange,
        placeholder = if (form.health?.inviteRequired == true) "邀请码（必填）" else "邀请码（若服务端未设置可留空）",
        keyboardType = KeyboardType.Ascii,
        imeAction = ImeAction.Done,
        onDone = { if (!form.isSubmitting) onSubmitAuth() },
      )
    }

    form.errorMessage?.let { err ->
      Text(
        text = err,
        style = MaterialTheme.typography.labelSmall,
        color = colors.inkPrimary,
        modifier = Modifier
          .fillMaxWidth()
          .clip(RoundedCornerShape(8.dp))
          .background(colors.surfaceSubtle)
          .padding(horizontal = 12.dp, vertical = 8.dp),
      )
    }

    Spacer(modifier = Modifier.height(2.dp))

    val ctaLabel = when {
      form.isSubmitting -> "正在连接并同步…"
      form.isRegisterMode -> "注册并同步"
      else -> "登录并同步"
    }
    Box(
      modifier = Modifier
        .fillMaxWidth()
        .height(46.dp)
        .clip(RoundedCornerShape(12.dp))
        .background(colors.accentFill)
        .alpha(if (form.isSubmitting) 0.72f else 1f)
        .clickable(enabled = !form.isSubmitting) {
          haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
          onSubmitAuth()
        },
      contentAlignment = Alignment.Center,
    ) {
      Text(
        text = ctaLabel,
        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
        color = colors.accentOnFill,
      )
    }
  }
}

@Composable
private fun SignedInContent(
  session: SyncSession,
  status: SyncStatus,
  onSyncNow: () -> Unit,
  onLogout: () -> Unit,
) {
  val colors = LiubaiThemeTokens.colors
  val haptic = LocalHapticFeedback.current
  val isSyncing = status.state is SyncState.Syncing

  val statusSummary = remember(status.state, session.lastSyncedAt, status.pendingCount) {
    when (val s = status.state) {
      SyncState.Syncing -> "正在同步…"
      is SyncState.Error -> s.message
      is SyncState.Synced -> "已同步 · ${formatClock(s.syncedAt)}"
      SyncState.Idle -> {
        val last = session.lastSyncedAt
        when {
          status.pendingCount > 0 -> "有 ${status.pendingCount} 条本地变更待同步"
          last != null -> "上次同步 · ${formatClock(last)}"
          else -> "已登录 · 等待同步"
        }
      }
    }
  }

  Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .clip(RoundedCornerShape(12.dp))
        .background(colors.background)
        .border(0.75.dp, colors.hairline, RoundedCornerShape(12.dp))
        .padding(16.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(
          text = "@${session.username}",
          style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Medium),
          color = colors.inkPrimary,
        )
        Text(
          text = if (status.pendingCount > 0) "${status.pendingCount} 待同步" else "已连接",
          style = MaterialTheme.typography.labelSmall,
          color = colors.inkSecondary,
        )
      }

      HorizontalDivider(thickness = 0.5.dp, color = colors.hairline)

      InfoMetaRow(label = "服务器", value = session.serverUrl)
      InfoMetaRow(label = "同步状态", value = statusSummary)
    }

    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Box(
        modifier = Modifier
          .weight(1.3f)
          .height(46.dp)
          .clip(RoundedCornerShape(12.dp))
          .background(colors.accentFill)
          .alpha(if (isSyncing) 0.72f else 1f)
          .clickable(enabled = !isSyncing) {
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            onSyncNow()
          },
        contentAlignment = Alignment.Center,
      ) {
        Text(
          text = if (isSyncing) "同步中…" else "立即同步",
          style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
          color = colors.accentOnFill,
        )
      }

      Box(
        modifier = Modifier
          .weight(1f)
          .height(46.dp)
          .clip(RoundedCornerShape(12.dp))
          .background(colors.background)
          .border(0.75.dp, colors.hairline, RoundedCornerShape(12.dp))
          .clickable(enabled = !isSyncing) { onLogout() },
        contentAlignment = Alignment.Center,
      ) {
        Text(
          text = "退出登录",
          style = MaterialTheme.typography.bodyMedium,
          color = colors.inkSecondary,
        )
      }
    }

    Text(
      text = "退出登录仅清除本机登录凭据，本地已有待办与历史记录将完整保留。",
      style = MaterialTheme.typography.labelSmall,
      color = colors.inkTertiary,
    )
  }
}

@Composable
private fun ModeTab(
  label: String,
  selected: Boolean,
  enabled: Boolean,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val colors = LiubaiThemeTokens.colors
  val bg by animateColorAsState(
    targetValue = if (selected) colors.surface else colors.background,
    animationSpec = tween(180),
    label = "authTabBg",
  )
  val ink by animateColorAsState(
    targetValue = when {
      !enabled -> colors.inkTertiary
      selected -> colors.inkPrimary
      else -> colors.inkSecondary
    },
    animationSpec = tween(180),
    label = "authTabInk",
  )

  Box(
    modifier = modifier
      .height(34.dp)
      .clip(RoundedCornerShape(8.dp))
      .background(bg)
      .clickable(enabled = enabled, onClick = onClick),
    contentAlignment = Alignment.Center,
  ) {
    Text(
      text = label,
      style = MaterialTheme.typography.labelMedium.copy(
        fontWeight = if (selected) FontWeight.Medium else FontWeight.Normal,
      ),
      color = ink,
    )
  }
}

@Composable
private fun MinimalInputField(
  value: String,
  onValueChange: (String) -> Unit,
  placeholder: String,
  keyboardType: KeyboardType,
  imeAction: ImeAction,
  modifier: Modifier = Modifier,
  isPassword: Boolean = false,
  onDone: () -> Unit = {},
) {
  val colors = LiubaiThemeTokens.colors
  Box(
    modifier = modifier
      .fillMaxWidth()
      .height(44.dp)
      .clip(RoundedCornerShape(10.dp))
      .background(colors.background)
      .border(0.75.dp, colors.hairline, RoundedCornerShape(10.dp))
      .padding(horizontal = 14.dp),
    contentAlignment = Alignment.CenterStart,
  ) {
    if (value.isEmpty()) {
      Text(
        text = placeholder,
        style = MaterialTheme.typography.bodyMedium,
        color = colors.inkTertiary,
      )
    }
    BasicTextField(
      value = value,
      onValueChange = { incoming -> onValueChange(incoming.replace("\r", "").replace("\n", "")) },
      modifier = Modifier.fillMaxWidth(),
      singleLine = true,
      textStyle = MaterialTheme.typography.bodyMedium.copy(color = colors.inkPrimary),
      cursorBrush = SolidColor(colors.inkPrimary),
      visualTransformation = if (isPassword) PasswordVisualTransformation() else VisualTransformation.None,
      keyboardOptions = KeyboardOptions(keyboardType = keyboardType, imeAction = imeAction),
      keyboardActions = KeyboardActions(onDone = { onDone() }),
    )
  }
}

@Composable
private fun InfoMetaRow(label: String, value: String) {
  val colors = LiubaiThemeTokens.colors
  Row(
    modifier = Modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.SpaceBetween,
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Text(
      text = label,
      style = MaterialTheme.typography.labelSmall,
      color = colors.inkTertiary,
    )
    Spacer(modifier = Modifier.width(12.dp))
    Text(
      text = value,
      style = MaterialTheme.typography.labelSmall,
      color = colors.inkSecondary,
      maxLines = 1,
    )
  }
}

private fun formatClock(epochMillis: Long): String =
  Instant.ofEpochMilli(epochMillis)
    .atZone(ZoneId.systemDefault())
    .format(DateTimeFormatter.ofPattern("MM-dd HH:mm"))
