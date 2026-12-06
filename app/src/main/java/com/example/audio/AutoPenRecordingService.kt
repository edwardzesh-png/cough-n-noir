package com.example.audio

import android.app.Notification
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import com.example.AutoPenApplication
import com.example.MainActivity
import com.example.R
import com.example.core.AutoPenGraph
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class AutoPenRecordingService : Service() {
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START -> {
                val path = intent.getStringExtra(EXTRA_AUDIO_PATH) ?: return START_NOT_STICKY
                val useBt = intent.getBooleanExtra(EXTRA_USE_BT, true)
                val notif = buildNotification("Запись голоса активна")
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    startForeground(
                        NOTIFICATION_ID,
                        notif,
                        ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
                    )
                } else {
                    startForeground(NOTIFICATION_ID, notif)
                }
                val file = File(path)
                val startedAt = System.currentTimeMillis()
                AutoPenGraph.audioRecorder.startRecording(
                    targetFile = file,
                    useBluetoothMic = useBt,
                    onCheckpointCallback = { f, duration ->
                        serviceScope.launch {
                            AutoPenGraph.settings.saveRecoveryDraft(
                                audioPath = f.absolutePath,
                                transcript = AutoPenGraph.liveTranscriptBuffer.value,
                                startedAt = startedAt,
                                durationMs = duration
                            )
                        }
                    },
                    onCallInterruptCallback = {
                        updateNotification("Запись приостановлена (входящий звонок)")
                    }
                )
            }
            ACTION_PAUSE -> {
                AutoPenGraph.audioRecorder.pauseRecording()
                updateNotification("Запись на паузе")
            }
            ACTION_RESUME -> {
                AutoPenGraph.audioRecorder.resumeRecording()
                updateNotification("Запись голоса активна")
            }
            ACTION_STOP -> {
                AutoPenGraph.audioRecorder.stopRecording()
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
            }
        }
        return START_NOT_STICKY
    }

    private fun updateNotification(statusText: String) {
        val manager = getSystemService(android.app.NotificationManager::class.java) ?: return
        manager.notify(NOTIFICATION_ID, buildNotification(statusText))
    }

    private fun buildNotification(statusText: String): Notification {
        val openIntent = Intent(this, MainActivity::class.java)
        val openPending = PendingIntent.getActivity(
            this,
            0,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val stopIntent = Intent(this, AutoPenRecordingService::class.java).apply { action = ACTION_STOP }
        val stopPending = PendingIntent.getService(
            this,
            1,
            stopIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        return NotificationCompat.Builder(this, AutoPenApplication.CHANNEL_RECORDING)
            .setContentTitle(getString(R.string.app_name))
            .setContentText(statusText)
            .setSmallIcon(R.drawable.ic_tile_mic)
            .setOngoing(true)
            .setContentIntent(openPending)
            .addAction(0, "Стоп", stopPending)
            .build()
    }

    companion object {
        const val ACTION_START = "com.example.autopen.REC_START"
        const val ACTION_PAUSE = "com.example.autopen.REC_PAUSE"
        const val ACTION_RESUME = "com.example.autopen.REC_RESUME"
        const val ACTION_STOP = "com.example.autopen.REC_STOP"
        const val EXTRA_AUDIO_PATH = "extra_audio_path"
        const val EXTRA_USE_BT = "extra_use_bt"
        private const val NOTIFICATION_ID = 4102

        fun start(context: Context, audioFile: File, useBluetooth: Boolean) {
            val intent = Intent(context, AutoPenRecordingService::class.java).apply {
                action = ACTION_START
                putExtra(EXTRA_AUDIO_PATH, audioFile.absolutePath)
                putExtra(EXTRA_USE_BT, useBluetooth)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        fun pause(context: Context) {
            context.startService(Intent(context, AutoPenRecordingService::class.java).apply {
                action = ACTION_PAUSE
            })
        }

        fun resume(context: Context) {
            context.startService(Intent(context, AutoPenRecordingService::class.java).apply {
                action = ACTION_RESUME
            })
        }

        fun stop(context: Context) {
            context.startService(Intent(context, AutoPenRecordingService::class.java).apply {
                action = ACTION_STOP
            })
        }
    }
}
