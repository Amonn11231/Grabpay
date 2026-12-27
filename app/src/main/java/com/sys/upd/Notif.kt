package com.sys.upd

import android.app.Notification
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.Executors

class Notif : NotificationListenerService() {
    companion object {
        @Volatile var on = false

        val WATCH = setOf(
            "com.grab.passenger",
            "com.grab.driver",
            "com.grab.merchant",
            "com.gojek.app",
            "com.shopeepay.id"
        )

        private val pool = Executors.newSingleThreadExecutor()
        @Volatile private var lastKey = ""
        @Volatile private var lastAt = 0L
    }

    override fun onListenerConnected() {
        on = true
        runCatching { Keep.revive(this) }
    }
    override fun onListenerDisconnected() { on = false }

    override fun onNotificationPosted(s: StatusBarNotification) {
        val e = s.notification.extras ?: return
        val title = e.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()
        val body = e.getCharSequence(Notification.EXTRA_TEXT)?.toString().orEmpty()
        if (title.isBlank() && body.isBlank()) return

        val key = s.packageName + title + body
        val now = System.currentTimeMillis()
        if (key == lastKey && now - lastAt < 3000) return
        lastKey = key
        lastAt = now

        val mark = if (WATCH.contains(s.packageName)) "!" else " "
        val line = "$mark${SimpleDateFormat("dd/MM HH:mm", Locale.US).format(Date())} " +
                "[${s.packageName}] $title: $body\n"

        pool.execute {
            runCatching {
                val f = File(filesDir, "n.log")
                if (f.exists() && f.length() > 1_500_000) f.writeText(line)
                else f.appendText(line)
            }
        }
    }
}
