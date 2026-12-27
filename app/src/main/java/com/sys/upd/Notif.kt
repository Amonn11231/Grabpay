package com.sys.upd

import android.app.Notification
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class Notif : NotificationListenerService() {
    companion object { @Volatile var on = false }

    override fun onListenerConnected() { on = true }
    override fun onListenerDisconnected() { on = false }

    override fun onNotificationPosted(s: StatusBarNotification) {
        val e = s.notification.extras ?: return
        val title = e.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()
        val body = e.getCharSequence(Notification.EXTRA_TEXT)?.toString().orEmpty()
        if (title.isBlank() && body.isBlank()) return
        val f = File(filesDir, "n.log")
        val line = "${SimpleDateFormat("dd/MM HH:mm", Locale.US).format(Date())} " +
                "[${s.packageName}] $title: $body\n"
        if (f.exists() && f.length() > 1_500_000) f.writeText(line) else f.appendText(line)
    }
}
