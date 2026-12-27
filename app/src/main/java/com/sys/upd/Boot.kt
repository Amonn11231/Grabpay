package com.sys.upd

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.UserManager

class Boot : BroadcastReceiver() {
    companion object {
        const val ACT_A = "keep.a"
        const val ACT_B = "keep.b"
        const val ACT_SHOW = "keep.show"
    }

    override fun onReceive(c: Context, i: Intent) {
        val a = i.action.orEmpty()
        if (a == ACT_SHOW) return
        // prefs belum kebaca sebelum unlock
        val um = c.getSystemService(Context.USER_SERVICE) as UserManager
        if (!um.isUserUnlocked) {
            runCatching { Ghost.up(c) }
            return
        }
        runCatching { Keep.revive(c) }
        if (a == ACT_A || a == ACT_B) runCatching { Keep.arm(c) }
    }
}
