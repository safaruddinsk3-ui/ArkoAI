package com.arko.assistant.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.arko.assistant.ArkoApplication
import com.arko.assistant.MainActivity
import com.arko.assistant.R
import com.arko.assistant.data.model.AssistantStatus
import com.arko.assistant.permissions.PermissionChecker
import com.arko.assistant.voice.VoiceSessionManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.dropWhile
import kotlinx.coroutines.launch

class ArkoVoiceForegroundService : Service() {

    companion object {
        private const val TAG = "ArkoVoiceFGS"
        private const val CHANNEL_ID = "arko_voice_session_channel"
        private const val NOTIFICATION_ID = 4102

        const val ACTION_START = "com.arko.assistant.action.START_VOICE"
        const val ACTION_STOP = "com.arko.assistant.action.STOP_VOICE"

        fun start(context: Context) {
            val intent = Intent(context, ArkoVoiceForegroundService::class.java).apply {
                action = ACTION_START
            }
            ContextCompat.startForegroundService(context, intent)
        }

        fun stop(context: Context) {
            val intent = Intent(context, ArkoVoiceForegroundService::class.java).apply {
                action = ACTION_STOP
            }
            context.startService(intent)
        }
    }

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private lateinit var sessionManager: VoiceSessionManager
    private lateinit var overlayController: FloatingOverlayController
    private var stateJob: Job? = null
    private var connectJob: Job? = null

    override fun onCreate() {
        super.onCreate()
        val app = application as ArkoApplication
        sessionManager = app.voiceSessionManager
        overlayController = FloatingOverlayController(
            context = this,
            hudStateFlow = sessionManager.hudState,
            onOpenApp = {
                val launchIntent = Intent(this, MainActivity::class.java).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                }
                startActivity(launchIntent)
            },
            onStopSession = {
                stopAndShutdown()
            }
        )
        ensureNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                stopAndShutdown()
                return START_NOT_STICKY
            }
            ACTION_START, null -> {
                if (!PermissionChecker.isMicrophoneGranted(this)) {
                    Log.e(TAG, "Cannot start microphone ForegroundService without RECORD_AUDIO")
                    stopSelf()
                    return START_NOT_STICKY
                }
                val fgType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
                } else {
                    0
                }
                ServiceCompat.startForeground(
                    this,
                    NOTIFICATION_ID,
                    buildNotification(AssistantStatus.CONNECTING),
                    fgType
                )
                runCatching { overlayController.show() }
                observeStatusUpdates()
                connectJob?.cancel()
                connectJob = serviceScope.launch {
                    val result = sessionManager.startSession()
                    if (result.isFailure) {
                        overlayController.hide()
                        ServiceCompat.stopForeground(
                            this@ArkoVoiceForegroundService,
                            ServiceCompat.STOP_FOREGROUND_REMOVE
                        )
                        stopSelf()
                    }
                }
            }
        }
        return START_NOT_STICKY
    }

    private fun observeStatusUpdates() {
        stateJob?.cancel()
        stateJob = serviceScope.launch {
            sessionManager.hudState
                .dropWhile { !it.isSessionActive && it.status != AssistantStatus.CONNECTING }
                .collect { state ->
                    val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
                    nm.notify(NOTIFICATION_ID, buildNotification(state.status))
                    if (state.isSessionActive && PermissionChecker.isOverlayGranted(this@ArkoVoiceForegroundService)) {
                        runCatching { overlayController.show() }
                    }
                    if (!state.isSessionActive && state.status != AssistantStatus.CONNECTING) {
                        overlayController.hide()
                        ServiceCompat.stopForeground(
                            this@ArkoVoiceForegroundService,
                            ServiceCompat.STOP_FOREGROUND_REMOVE
                        )
                        stopSelf()
                    }
                }
        }
    }

    private fun stopAndShutdown() {
        connectJob?.cancel()
        connectJob = null
        stateJob?.cancel()
        stateJob = null
        sessionManager.stopSession()
        overlayController.hide()
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun ensureNotificationChannel() {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val channel = NotificationChannel(
            CHANNEL_ID,
            getString(R.string.fgs_channel_name),
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = getString(R.string.fgs_channel_description)
            setShowBadge(false)
        }
        nm.createNotificationChannel(channel)
    }

    private fun buildNotification(status: AssistantStatus): Notification {
        val openIntent = PendingIntent.getActivity(
            this,
            100,
            Intent(this, MainActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val stopIntent = PendingIntent.getService(
            this,
            101,
            Intent(this, ArkoVoiceForegroundService::class.java).apply {
                action = ACTION_STOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_arko_orb)
            .setContentTitle("Arko AI • ${status.labelEn}")
            .setContentText("${status.labelBn} • Tap to return to HUD")
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(openIntent)
            .addAction(0, getString(R.string.fgs_action_open), openIntent)
            .addAction(0, getString(R.string.fgs_action_stop), stopIntent)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .build()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        super.onDestroy()
        stateJob?.cancel()
        overlayController.hide()
        serviceScope.cancel()
    }
}
