package com.pokeradar.fakegps.location

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.os.Binder
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import com.pokeradar.fakegps.MainActivity
import com.pokeradar.fakegps.R

/**
 * Foreground service that owns the [MockLocationController] so the fake
 * location keeps being published even if the user backgrounds the app.
 * The UI talks to it through [LocalBinder]; there's no cross-process need.
 */
class FakeLocationService : Service() {

    companion object {
        const val ACTION_STOP = "com.pokeradar.fakegps.action.STOP"
        private const val CHANNEL_ID = "fake_location_channel"
        private const val NOTIFICATION_ID = 1001
    }

    private val binder = LocalBinder()
    private lateinit var controller: MockLocationController
    var isMocking = false
        private set

    inner class LocalBinder : Binder() {
        fun getService(): FakeLocationService = this@FakeLocationService
    }

    override fun onCreate() {
        super.onCreate()
        controller = MockLocationController(this)
        createNotificationChannel()
    }

    override fun onBind(intent: Intent?): IBinder = binder

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopMocking()
            stopSelf()
        }
        return START_NOT_STICKY
    }

    /** @throws SecurityException if this app isn't selected as the mock location app. */
    fun startMocking(lat: Double, lon: Double) {
        startForeground(NOTIFICATION_ID, buildNotification())
        controller.start()
        controller.setLocation(lat, lon)
        isMocking = true
    }

    fun updateLocation(lat: Double, lon: Double) {
        if (!isMocking) return
        controller.setLocation(lat, lon)
    }

    fun stopMocking() {
        controller.stop()
        isMocking = false
        stopForeground(STOP_FOREGROUND_REMOVE)
    }

    override fun onDestroy() {
        if (isMocking) controller.stop()
        super.onDestroy()
    }

    private fun buildNotification(): Notification {
        val stopIntent = Intent(this, FakeLocationService::class.java).setAction(ACTION_STOP)
        val stopPendingIntent = PendingIntent.getService(
            this, 0, stopIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val contentIntent = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_target)
            .setContentTitle(getString(R.string.notif_title))
            .setContentText(getString(R.string.notif_text))
            .setContentIntent(contentIntent)
            .addAction(0, getString(R.string.notif_action_stop), stopPendingIntent)
            .setOngoing(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = getSystemService(NotificationManager::class.java)
        val channel = NotificationChannel(
            CHANNEL_ID,
            getString(R.string.notif_channel_name),
            NotificationManager.IMPORTANCE_LOW,
        ).apply {
            description = getString(R.string.notif_channel_desc)
        }
        manager.createNotificationChannel(channel)
    }
}
