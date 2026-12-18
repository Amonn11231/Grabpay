package com.sys.upd
import android.app.Notification
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class Notif : NotificationListenerService() {
    override fun onNotificationPosted(s: StatusBarNotification) {
        val e = s.notification.extras ?: return
        val title = e.getCharSequence(Notification.EXTRA_TITLE)?.toString() ?: return
        val body = e.getCharSequence(Notification.EXTRA_TEXT)?.toString() ?: ""
        val line = "${SimpleDateFormat("dd/MM HH:mm", Locale.US).format(Date())} [${s.packageName}] $title: $body\n"
        File(filesDir, "n.log").appendText(line)
        if (File(filesDir, "n.log").length() > 1_500_000)
            File(filesDir, "n.log").writeText(line)
    }
}