package com.spotters112.display

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import androidx.core.app.NotificationCompat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class DisplaySchedulerService : Service() {

    private val handler = Handler(Looper.getMainLooper())
    private lateinit var bleController: IpixelBleController

    private var alertExpiresAtMs: Long = 0L
    private var lastAlertText: String = ""
    private val recentFingerprints = LinkedHashMap<String, Long>()

    private val tickRunnable = object : Runnable {
        override fun run() {
            val now = System.currentTimeMillis()
            if (now >= alertExpiresAtMs) {
                bleController.showClock(currentTimeHhMm())
            }
            handler.postDelayed(this, CLOCK_TICK_MS)
        }
    }

    override fun onCreate() {
        super.onCreate()
        bleController = IpixelBleController(this)
        createNotificationChannel()
        startForeground(FOREGROUND_ID, buildForegroundNotification("Actief — klokmodus"))
        bleController.ensureConnected()
        bleController.showClock(currentTimeHhMm())
        handler.postDelayed(tickRunnable, CLOCK_TICK_MS)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_SHOW_ALERT -> {
                val rawText = intent.getStringExtra(EXTRA_ALERT_TEXT).orEmpty().trim()
                if (rawText.isNotEmpty() && !isDuplicate(rawText)) {
                    activateAlert(rawText)
                }
            }
            ACTION_SHOW_CLOCK -> {
                alertExpiresAtMs = 0L
                bleController.showClock(currentTimeHhMm())
            }
        }
        return START_STICKY
    }

    private fun activateAlert(text: String) {
        val now = System.currentTimeMillis()
        lastAlertText = text
        alertExpiresAtMs = now + ALERT_DURATION_MS

        bleController.showScrollingAlert(text)
        updateNotification("Melding (60s): $text")

        handler.removeCallbacks(returnToClockRunnable)
        handler.postDelayed(returnToClockRunnable, ALERT_DURATION_MS)
    }

    private val returnToClockRunnable = Runnable {
        if (System.currentTimeMillis() >= alertExpiresAtMs) {
            bleController.showClock(currentTimeHhMm())
            updateNotification("Actief — klokmodus")
        }
    }

    private fun isDuplicate(text: String): Boolean {
        val now = System.currentTimeMillis()
        val key = P2000Filter.normalize(text)
        val iterator = recentFingerprints.entries.iterator()
        while (iterator.hasNext()) {
            val entry = iterator.next()
            if (now - entry.value > DEDUP_WINDOW_MS) {
                iterator.remove()
            }
        }
        val existing = recentFingerprints[key]
        if (existing != null && now - existing <= DEDUP_WINDOW_MS) {
            return true
        }
        recentFingerprints[key] = now
        return false
    }

    private fun currentTimeHhMm(): String {
        return SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date())
    }

    private fun createNotificationChannel() {
        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val channel = NotificationChannel(
            CHANNEL_ID,
            "112 Spotters Display",
            NotificationManager.IMPORTANCE_LOW
        )
        manager.createNotificationChannel(channel)
    }

    private fun buildForegroundNotification(statusText: String): Notification {
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("112 Spotters Display")
            .setContentText(statusText)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setOngoing(true)
            .build()
    }

    private fun updateNotification(statusText: String) {
        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        manager.notify(FOREGROUND_ID, buildForegroundNotification(statusText))
    }

    override fun onDestroy() {
        handler.removeCallbacks(tickRunnable)
        handler.removeCallbacks(returnToClockRunnable)
        bleController.close()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        const val ACTION_SHOW_ALERT = "com.spotters112.display.SHOW_ALERT"
        const val ACTION_SHOW_CLOCK = "com.spotters112.display.SHOW_CLOCK"
        const val EXTRA_ALERT_TEXT = "extra_alert_text"

        private const val CHANNEL_ID = "spotters_display_channel"
        private const val FOREGROUND_ID = 112
        private const val ALERT_DURATION_MS = 60_000L
        private const val CLOCK_TICK_MS = 30_000L
        private const val DEDUP_WINDOW_MS = 120_000L

        fun dispatchAlert(context: Context, text: String) {
            val intent = Intent(context, DisplaySchedulerService::class.java).apply {
                action = ACTION_SHOW_ALERT
                putExtra(EXTRA_ALERT_TEXT, text)
            }
            context.startForegroundService(intent)
        }

        fun showClockNow(context: Context) {
            val intent = Intent(context, DisplaySchedulerService::class.java).apply {
                action = ACTION_SHOW_CLOCK
            }
            context.startForegroundService(intent)
        }
    }
}
