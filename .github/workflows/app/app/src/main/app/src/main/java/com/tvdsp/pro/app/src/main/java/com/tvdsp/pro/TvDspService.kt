package com.tvdsp.pro

import android.app.*
import android.content.*
import android.media.AudioManager
import android.media.AudioPlaybackConfiguration
import android.os.Build
import android.os.IBinder

class TvDspService : Service() {
    private lateinit var audioManager: AudioManager
    private lateinit var store: SettingsStore
    private val sessions = mutableMapOf<Int, DspSessionProcessor>()

    private val playbackCallback = object : AudioManager.AudioPlaybackCallback() {
        override fun onPlaybackConfigChanged(configs: MutableList<AudioPlaybackConfiguration>) {
            attachToConfigs(configs)
        }
    }

    override fun onCreate() {
        super.onCreate()
        store = SettingsStore(this)
        audioManager = getSystemService(Context.AUDIO_SERVICE) as AudioManager
        startForegroundNotification()
        audioManager.registerAudioPlaybackCallback(playbackCallback, null)
        attachToConfigs(audioManager.activePlaybackConfigurations)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val current = store.load()
        sessions.values.forEach { it.applySettings(current) }
        return START_STICKY
    }

    private fun attachToConfigs(configs: List<AudioPlaybackConfiguration>) {
        val current = store.load()
        configs.forEach { cfg ->
            try {
                val method = AudioPlaybackConfiguration::class.java.getMethod("getSessionId")
                val sessionId = method.invoke(cfg) as Int
                if (sessionId > 0) {
                    val proc = sessions.getOrPut(sessionId) { DspSessionProcessor(sessionId) }
                    proc.applySettings(current)
                }
            } catch (_: Exception) {}
        }
    }

    private fun startForegroundNotification() {
        val channelId = "tv_dsp_channel"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val ch = NotificationChannel(channelId, "TV DSP Engine", NotificationManager.IMPORTANCE_LOW)
            getSystemService(NotificationManager::class.java).createNotificationChannel(ch)
        }
        val notif = Notification.Builder(this, channelId)
            .setContentTitle("TV DSP Pro Active")
            .setContentText("Processing system audio")
            .setSmallIcon(android.R.drawable.ic_lock_silent_mode_off)
            .build()
        startForeground(101, notif)
    }

    override fun onDestroy() {
        audioManager.unregisterAudioPlaybackCallback(playbackCallback)
        sessions.values.forEach { it.release() }
        sessions.clear()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == Intent.ACTION_BOOT_COMPLETED || intent.action == Intent.ACTION_LOCKED_BOOT_COMPLETED) {
            try {
                val svc = Intent(context, TvDspService::class.java)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) context.startForegroundService(svc)
                else context.startService(svc)
            } catch (_: Exception) {}
        }
    }
}
