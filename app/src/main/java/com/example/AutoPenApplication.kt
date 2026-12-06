package com.example

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import android.os.Build
import com.example.core.AutoPenGraph

class AutoPenApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        createNotificationChannels()
        AutoPenGraph.init(this)
    }

    private fun createNotificationChannels() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = getSystemService(NotificationManager::class.java) ?: return
            val recChannel = NotificationChannel(
                CHANNEL_RECORDING,
                getString(R.string.recording_channel_name),
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = getString(R.string.recording_channel_desc)
                setShowBadge(false)
            }
            val syncChannel = NotificationChannel(
                CHANNEL_SYNC,
                getString(R.string.sync_channel_name),
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = getString(R.string.sync_channel_desc)
                setShowBadge(false)
            }
            manager.createNotificationChannel(recChannel)
            manager.createNotificationChannel(syncChannel)
        }
    }

    companion object {
        const val CHANNEL_RECORDING = "autopen_recording"
        const val CHANNEL_SYNC = "autopen_sync"
    }
}
