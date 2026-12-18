package com.sys.upd
import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.net.*
import android.os.Build

class Boot : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) {
        Ghost.up(c)
        val am = c.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val pi = PendingIntent.getBroadcast(c, 7, Intent(c, Boot::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        am.set(AlarmManager.RTC_WAKEUP, System.currentTimeMillis() + 15 * 60_000L, pi)

        if (Build.VERSION.SDK_INT >= 24) {
            (c.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager)
                .registerDefaultNetworkCallback(object : ConnectivityManager.NetworkCallback() {
                    override fun onAvailable(n: Network) { Ghost.up(c) }
                })
        }
    }
}