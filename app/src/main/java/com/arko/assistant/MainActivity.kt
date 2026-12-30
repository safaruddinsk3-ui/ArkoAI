package com.arko.assistant

import android.Manifest
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.arko.assistant.permissions.PermissionChecker
import com.arko.assistant.ui.hud.HudDashboardScreen
import com.arko.assistant.ui.permissions.PermissionsScreen
import com.arko.assistant.ui.theme.ArkoTheme
import com.arko.assistant.ui.viewmodel.MainHudViewModel

private object ArkoRoutes {
    const val PERMISSIONS = "permissions"
    const val HUD = "hud"
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        )
        setContent {
            ArkoTheme {
                ArkoAppRoot()
            }
        }
    }
}

@Composable
private fun ArkoAppRoot(
    viewModel: MainHudViewModel = viewModel()
) {
    val context = LocalContext.current
    val navController = rememberNavController()

    val hudState by viewModel.hudState.collectAsStateWithLifecycle()
    val permissions by viewModel.permissions.collectAsStateWithLifecycle()
    val tasks by viewModel.tasks.collectAsStateWithLifecycle()
    val headlines by viewModel.headlines.collectAsStateWithLifecycle()
    val hasApiKey by viewModel.hasApiKey.collectAsStateWithLifecycle()

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        viewModel.refreshPermissions()
    }

    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) {
        viewModel.refreshPermissions()
    }

    val notifPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) {
        viewModel.refreshPermissions()
    }

    val startDestination = if (permissions.allCoreGranted && hasApiKey) {
        ArkoRoutes.HUD
    } else {
        ArkoRoutes.PERMISSIONS
    }

    NavHost(
        navController = navController,
        startDestination = startDestination
    ) {
        composable(ArkoRoutes.PERMISSIONS) {
            PermissionsScreen(
                permissions = permissions,
                hasApiKey = hasApiKey,
                isUsingBuildConfigKey = viewModel.isUsingBuildConfigKey,
                onSaveApiKey = { key -> viewModel.saveApiKey(key) },
                onRequestMicrophone = {
                    micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                },
                onOpenOverlaySettings = {
                    context.startActivity(PermissionChecker.createOverlaySettingsIntent(context))
                },
                onOpenAccessibilitySettings = {
                    context.startActivity(PermissionChecker.createAccessibilitySettingsIntent())
                },
                onOpenAppDetails = {
                    context.startActivity(PermissionChecker.createAppDetailsSettingsIntent(context))
                },
                onRequestNotifications = {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                    } else {
                        context.startActivity(PermissionChecker.createAppNotificationSettingsIntent(context))
                    }
                },
                onRefresh = { viewModel.refreshPermissions() },
                onContinueToHud = {
                    navController.navigate(ArkoRoutes.HUD) {
                        popUpTo(ArkoRoutes.PERMISSIONS) { inclusive = true }
                    }
                }
            )
        }

        composable(ArkoRoutes.HUD) {
            HudDashboardScreen(
                hudState = hudState,
                permissions = permissions,
                tasks = tasks,
                headlines = headlines,
                hasApiKey = hasApiKey,
                onToggleSession = {
                    if (!permissions.canStartVoiceSession) {
                        micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                    } else {
                        viewModel.toggleSession()
                    }
                },
                onToggleMute = { viewModel.toggleMute() },
                onSendText = { text -> viewModel.sendTextCommand(text) },
                onRequestBriefing = {
                    if (!permissions.canStartVoiceSession) {
                        micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                    } else {
                        viewModel.requestSpokenBriefing()
                    }
                },
                onAddTask = { title, due, category, priority ->
                    viewModel.addTask(title, due, category, priority)
                },
                onToggleTask = { task -> viewModel.toggleTaskCompleted(task) },
                onDeleteTask = { id -> viewModel.deleteTask(id) },
                onCycleLanguage = { viewModel.cycleLanguagePreference() },
                onOpenPermissions = { navController.navigate(ArkoRoutes.PERMISSIONS) },
                onDismissError = { viewModel.dismissError() }
            )
        }
    }
}
