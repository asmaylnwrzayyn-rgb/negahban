package com.negahban.app

import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.SystemClock
import android.provider.Settings

class WatchService : Service() {
    companion object {
        @Volatile var heartbeat = 0L

        fun start(c: Context) {
            try { c.startForegroundService(Intent(c, WatchService::class.java)) } catch (e: Throwable) { }
            try {
                val am = c.getSystemService(Context.ALARM_SERVICE) as AlarmManager
                val pi = PendingIntent.getBroadcast(c, 1, Intent(c, WakeReceiver::class.java),
                    PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
                am.setInexactRepeating(AlarmManager.ELAPSED_REALTIME_WAKEUP,
                    SystemClock.elapsedRealtime() + 60000, 15 * 60000L, pi)
            } catch (e: Throwable) { }
        }

        fun canFix(c: Context): Boolean =
            c.checkSelfPermission("android.permission.WRITE_SECURE_SETTINGS") == PackageManager.PERMISSION_GRANTED
    }

    private val h = Handler(Looper.getMainLooper())
    private var startedAt = 0L
    private var lastFix = 0L

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        startedAt = SystemClock.uptimeMillis()
        try {
            val nm = getSystemService(NotificationManager::class.java)
            nm.createNotificationChannel(NotificationChannel("watch", "نگهبان", NotificationManager.IMPORTANCE_MIN))
            val n = Notification.Builder(this, "watch")
                .setContentTitle("🛡️ نگهبان فعال است")
                .setSmallIcon(android.R.drawable.ic_lock_lock)
                .setOngoing(true)
                .build()
            startForeground(7, n)
        } catch (e: Throwable) { }
        h.post(loop)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int = START_STICKY

    private val loop = object : Runnable {
        override fun run() {
            try { check() } catch (e: Throwable) { }
            h.postDelayed(this, 5000)
        }
    }

    private fun check() {
        if (!canFix(this) || Prefs.isUnlocked(this)) return
        val now = SystemClock.uptimeMillis()
        if (now - lastFix < 60000) return
        val me = ComponentName(this, BlockerService::class.java).flattenToString()
        val cr = contentResolver
        val list = (Settings.Secure.getString(cr, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES) ?: "")
            .split(':').filter { it.isNotBlank() }
        val others = list.filter { !it.startsWith("$packageName/") }
        val enabled = others.size != list.size
        val dead = now - heartbeat > 30000 && now - startedAt > 30000
        if (enabled && !dead) return
        lastFix = now
        if (enabled) {
            Settings.Secure.putString(cr, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES, others.joinToString(":"))
            h.postDelayed({ turnOn(others, me) }, 1500)
        } else {
            turnOn(others, me)
        }
    }

    private fun turnOn(others: List<String>, me: String) {
        try {
            val cr = contentResolver
            Settings.Secure.putString(cr, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES, (others + me).joinToString(":"))
            Settings.Secure.putInt(cr, Settings.Secure.ACCESSIBILITY_ENABLED, 1)
        } catch (e: Throwable) { }
    }

    override fun onDestroy() {
        h.removeCallbacksAndMessages(null)
        super.onDestroy()
    }
}

class WakeReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) {
        WatchService.start(c)
    }
}
