package com.fuyutsuki.todolist

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.fuyutsuki.todolist.ui.archive.ArchiveScreen
import com.fuyutsuki.todolist.ui.archive.ArchiveViewModel
import com.fuyutsuki.todolist.ui.export.ExportSheet
import com.fuyutsuki.todolist.ui.export.ExportViewModel
import com.fuyutsuki.todolist.ui.sync.AccountSyncSheet
import com.fuyutsuki.todolist.ui.sync.AccountSyncViewModel
import com.fuyutsuki.todolist.ui.theme.LiubaiTheme
import com.fuyutsuki.todolist.ui.theme.LiubaiThemeTokens
import com.fuyutsuki.todolist.ui.today.TodayScreen
import com.fuyutsuki.todolist.ui.today.TodayViewModel

private enum class LiubaiRoute { TODAY, ARCHIVE }

class MainActivity : ComponentActivity() {
  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    val container = (application as LiubaiApplication).container

    setContent {
      val darkTheme = isSystemInDarkTheme()
      LaunchedEffect(darkTheme) {
        val barStyle = if (darkTheme) {
          SystemBarStyle.dark(Color.TRANSPARENT)
        } else {
          SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
        }
        enableEdgeToEdge(statusBarStyle = barStyle, navigationBarStyle = barStyle)
      }

      LiubaiTheme(darkTheme = darkTheme) {
        LiubaiApp(container = container)
      }
    }
  }
}

@Composable
private fun LiubaiApp(container: AppContainer) {
  val todayViewModel: TodayViewModel = viewModel(
    factory = TodayViewModel.factory(container.repository, container.dateProvider),
  )
  val archiveViewModel: ArchiveViewModel = viewModel(
    factory = ArchiveViewModel.factory(container.repository, container.dateProvider),
  )
  val exportViewModel: ExportViewModel = viewModel(
    factory = ExportViewModel.factory(container.repository, container.exporter, container.dateProvider),
  )
  val accountSyncViewModel: AccountSyncViewModel = viewModel(
    factory = AccountSyncViewModel.factory(container.syncManager),
  )

  val todayState by todayViewModel.uiState.collectAsStateWithLifecycle()
  val archiveState by archiveViewModel.uiState.collectAsStateWithLifecycle()
  val exportState by exportViewModel.uiState.collectAsStateWithLifecycle()
  val syncUiState by accountSyncViewModel.uiState.collectAsStateWithLifecycle()

  var currentRoute by rememberSaveable { mutableStateOf(LiubaiRoute.TODAY) }
  var showExportSheet by rememberSaveable { mutableStateOf(false) }
  var showSyncSheet by rememberSaveable { mutableStateOf(false) }

  // Refresh today's date & trigger silent sync whenever returning to foreground
  val lifecycleOwner = LocalLifecycleOwner.current
  DisposableEffect(lifecycleOwner) {
    val observer = LifecycleEventObserver { _, event ->
      if (event == Lifecycle.Event.ON_RESUME) {
        todayViewModel.refreshDate()
        archiveViewModel.refreshToday()
        container.syncManager.scheduleDebouncedSync(delayMs = 300L)
      }
    }
    lifecycleOwner.lifecycle.addObserver(observer)
    onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
  }

  BackHandler(enabled = currentRoute == LiubaiRoute.ARCHIVE) {
    if (archiveState.isSearching) {
      archiveViewModel.clearSearch()
    } else {
      currentRoute = LiubaiRoute.TODAY
    }
  }

  Surface(
    modifier = Modifier.fillMaxSize(),
    color = LiubaiThemeTokens.colors.background,
  ) {
    AnimatedContent(
      targetState = currentRoute,
      transitionSpec = {
        if (targetState == LiubaiRoute.ARCHIVE) {
          (slideInHorizontally(tween(320, easing = FastOutSlowInEasing)) { it / 5 } +
            fadeIn(tween(280, easing = FastOutSlowInEasing))) togetherWith
            (slideOutHorizontally(tween(260, easing = FastOutSlowInEasing)) { -it / 8 } +
              fadeOut(tween(200)))
        } else {
          (slideInHorizontally(tween(300, easing = FastOutSlowInEasing)) { -it / 6 } +
            fadeIn(tween(260, easing = FastOutSlowInEasing))) togetherWith
            (slideOutHorizontally(tween(260, easing = FastOutSlowInEasing)) { it / 5 } +
              fadeOut(tween(200)))
        }
      },
      label = "mainRouteTransition",
    ) { route ->
      when (route) {
        LiubaiRoute.TODAY -> TodayScreen(
          uiState = todayState,
          onAddTodo = todayViewModel::addTodo,
          onTogglePin = todayViewModel::togglePin,
          onToggleComplete = todayViewModel::toggleComplete,
          onUpdateContent = todayViewModel::updateContent,
          onDeleteTodo = todayViewModel::deleteTodo,
          onUndoDelete = todayViewModel::undoDelete,
          onOpenArchive = {
            archiveViewModel.refreshToday()
            currentRoute = LiubaiRoute.ARCHIVE
          },
        )

        LiubaiRoute.ARCHIVE -> ArchiveScreen(
          uiState = archiveState,
          syncStatus = syncUiState.syncStatus,
          onBack = { currentRoute = LiubaiRoute.TODAY },
          onPreviousMonth = archiveViewModel::previousMonth,
          onNextMonth = archiveViewModel::nextMonth,
          onSelectDate = archiveViewModel::selectDate,
          onJumpToToday = archiveViewModel::jumpToToday,
          onSearchQueryChange = archiveViewModel::updateSearchQuery,
          onClearSearch = archiveViewModel::clearSearch,
          onInspectDateFromSearch = archiveViewModel::inspectDateFromSearch,
          onOpenSync = { showSyncSheet = true },
          onOpenExport = {
            exportViewModel.refreshReport()
            showExportSheet = true
          },
        )
      }
    }
  }

  if (showExportSheet) {
    ExportSheet(
      uiState = exportState,
      onSelectPreset = exportViewModel::selectPreset,
      onStartDatePicked = exportViewModel::updateStartDate,
      onEndDatePicked = exportViewModel::updateEndDate,
      onTogglePending = exportViewModel::toggleIncludePending,
      onToggleAiPrompt = exportViewModel::toggleIncludeAiPrompt,
      onDismiss = { showExportSheet = false },
    )
  }

  if (showSyncSheet) {
    AccountSyncSheet(
      uiState = syncUiState,
      onServerUrlChange = accountSyncViewModel::updateServerUrl,
      onCheckServer = accountSyncViewModel::checkServer,
      onModeChange = accountSyncViewModel::setRegisterMode,
      onUsernameChange = accountSyncViewModel::updateUsername,
      onPasswordChange = accountSyncViewModel::updatePassword,
      onInviteCodeChange = accountSyncViewModel::updateInviteCode,
      onSubmitAuth = accountSyncViewModel::submitAuth,
      onSyncNow = accountSyncViewModel::syncNow,
      onLogout = accountSyncViewModel::logout,
      onDismiss = { showSyncSheet = false },
    )
  }
}
