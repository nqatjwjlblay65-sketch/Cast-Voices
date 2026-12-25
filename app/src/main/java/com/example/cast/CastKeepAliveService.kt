package com.example.cast

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.wifi.WifiManager
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.model.CastProtocol
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/**
 * Foreground media playback service that keeps active DLNA casting sessions alive
 * when the user switches apps, locks the screen, or when the Activity is destroyed.
 * (Chromecast sessions are additionally managed by Google Cast SDK's built-in service.)
 */
class CastKeepAliveService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var stateObserverJob: Job? = null
    private var wakeLock: PowerManager.WakeLock? = null
    private var wifiLock: WifiManager.WifiLock? = null

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
        acquireLocks()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val coordinator = CastSessionHolder.get(applicationContext)

        when (intent?.action) {
            ACTION_PLAY_PAUSE -> coordinator.togglePlayPause()
            ACTION_SEEK_BACK -> coordinator.seekBackward(10_000L)
            ACTION_SEEK_FORWARD -> coordinator.seekForward(10_000L)
            ACTION_STOP -> {
                coordinator.disconnect()
                stopForegroundAndSelf()
                return START_NOT_STICKY
            }
        }

        val snapshot = coordinator.uiState.value
        val notification = buildNotification(
            deviceName = snapshot.connectedDevice?.name ?: getString(R.string.app_name),
            mediaTitle = snapshot.activeCastMedia?.title ?: getString(R.string.player_unknown_media),
            isPlaying = snapshot.isRemotePlaying,
        )

        val fgType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
        } else {
            0
        }
        ServiceCompat.startForeground(this, NOTIFICATION_ID, notification, fgType)

        observeCoordinator(coordinator)
        return START_STICKY
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        // Keep the DLNA TV session running when the user leaves or swipes the app away.
        val state = CastSessionHolder.get(applicationContext).uiState.value
        if (state.connectedDevice?.protocol != CastProtocol.DLNA) {
            stopForegroundAndSelf()
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        stateObserverJob?.cancel()
        serviceScope.cancel()
        releaseLocks()
        super.onDestroy()
    }

    private fun observeCoordinator(coordinator: UnifiedCastCoordinator) {
        if (stateObserverJob?.isActive == true) return
        stateObserverJob = serviceScope.launch {
            coordinator.uiState
                .map { state ->
                    Triple(
                        state.connectedDevice?.takeIf { it.protocol == CastProtocol.DLNA }?.name,
                        state.activeCastMedia?.title,
                        state.isRemotePlaying,
                    )
                }
                .distinctUntilChanged()
                .collect { (dlnaDeviceName, mediaTitle, isPlaying) ->
                    if (dlnaDeviceName == null) {
                        stopForegroundAndSelf()
                    } else {
                        val notification = buildNotification(
                            deviceName = dlnaDeviceName,
                            mediaTitle = mediaTitle ?: getString(R.string.player_unknown_media),
                            isPlaying = isPlaying,
                        )
                        val manager = getSystemService(NotificationManager::class.java)
                        manager?.notify(NOTIFICATION_ID, notification)
                    }
                }
        }
    }

    private fun buildNotification(
        deviceName: String,
        mediaTitle: String,
        isPlaying: Boolean,
    ): Notification {
        val openIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_OPEN_PLAYER, true)
        }
        val contentPendingIntent = PendingIntent.getActivity(
            this,
            0,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val seekBackIntent = servicePendingIntent(ACTION_SEEK_BACK, 1)
        val playPauseIntent = servicePendingIntent(ACTION_PLAY_PAUSE, 2)
        val seekForwardIntent = servicePendingIntent(ACTION_SEEK_FORWARD, 3)
        val stopIntent = servicePendingIntent(ACTION_STOP, 4)

        val playPauseIcon = if (isPlaying) android.R.drawable.ic_media_pause else android.R.drawable.ic_media_play
        val playPauseLabel = getString(if (isPlaying) R.string.player_pause else R.string.player_play)

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_cast_notification)
            .setContentTitle(mediaTitle)
            .setContentText(getString(R.string.player_casting_to, deviceName))
            .setContentIntent(contentPendingIntent)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .addAction(android.R.drawable.ic_media_rew, getString(R.string.player_seek_back), seekBackIntent)
            .addAction(playPauseIcon, playPauseLabel, playPauseIntent)
            .addAction(android.R.drawable.ic_media_ff, getString(R.string.player_seek_forward), seekForwardIntent)
            .addAction(android.R.drawable.ic_menu_close_clear_cancel, getString(R.string.cast_disconnect_btn), stopIntent)
            .build()
    }

    private fun servicePendingIntent(action: String, requestCode: Int): PendingIntent {
        val intent = Intent(this, CastKeepAliveService::class.java).apply {
            this.action = action
        }
        return PendingIntent.getService(
            this,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    private fun stopForegroundAndSelf() {
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun acquireLocks() {
        try {
            val pm = getSystemService(PowerManager::class.java)
            wakeLock = pm?.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "CastVoices::DlnaCastWakeLock")
                ?.apply {
                    setReferenceCounted(false)
                    acquire(6 * 60 * 60 * 1000L) // Safety cap: 6 hours
                }
        } catch (_: Exception) {
        }
        try {
            val wm = applicationContext.getSystemService(WifiManager::class.java)
            val mode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                WifiManager.WIFI_MODE_FULL_LOW_LATENCY
            } else {
                @Suppress("DEPRECATION")
                WifiManager.WIFI_MODE_FULL_HIGH_PERF
            }
            wifiLock = wm?.createWifiLock(mode, "CastVoices::DlnaCastWifiLock")
                ?.apply {
                    setReferenceCounted(false)
                    acquire()
                }
        } catch (_: Exception) {
        }
    }

    private fun releaseLocks() {
        try {
            if (wakeLock?.isHeld == true) wakeLock?.release()
        } catch (_: Exception) {
        }
        wakeLock = null
        try {
            if (wifiLock?.isHeld == true) wifiLock?.release()
        } catch (_: Exception) {
        }
        wifiLock = null
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = getSystemService(NotificationManager::class.java) ?: return
            if (manager.getNotificationChannel(CHANNEL_ID) == null) {
                val channel = NotificationChannel(
                    CHANNEL_ID,
                    getString(R.string.notification_channel_name),
                    NotificationManager.IMPORTANCE_LOW,
                ).apply {
                    description = getString(R.string.notification_channel_desc)
                    setShowBadge(false)
                }
                manager.createNotificationChannel(channel)
            }
        }
    }

    companion object {
        const val CHANNEL_ID = "cast_voices_cast_session"
        const val EXTRA_OPEN_PLAYER = "extra_open_player"
        private const val NOTIFICATION_ID = 4102
        private const val ACTION_PLAY_PAUSE = "com.example.cast.action.PLAY_PAUSE"
        private const val ACTION_SEEK_BACK = "com.example.cast.action.SEEK_BACK"
        private const val ACTION_SEEK_FORWARD = "com.example.cast.action.SEEK_FORWARD"
        private const val ACTION_STOP = "com.example.cast.action.STOP"

        fun start(context: Context) {
            val intent = Intent(context.applicationContext, CastKeepAliveService::class.java)
            try {
                ContextCompat.startForegroundService(context.applicationContext, intent)
            } catch (_: Exception) {
            }
        }

        fun stop(context: Context) {
            val intent = Intent(context.applicationContext, CastKeepAliveService::class.java)
            try {
                context.applicationContext.stopService(intent)
            } catch (_: Exception) {
            }
        }
    }
}
