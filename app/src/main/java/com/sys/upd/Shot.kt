package com.sys.upd

import android.content.Context
import android.graphics.Bitmap
import android.os.Build
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.concurrent.TimeUnit

object Shot {
    fun grab(c: Context): ByteArray? {
        if (Build.VERSION.SDK_INT >= 30) {
            Acc.inst?.shot()?.let { b ->
                val o = ByteArrayOutputStream()
                b.compress(Bitmap.CompressFormat.JPEG, 70, o)
                return o.toByteArray()
            }
        }
        val f = File(c.cacheDir, "s.png")
        return runCatching {
            val pr = ProcessBuilder("su", "-c", "screencap -p ${f.absolutePath}")
                .redirectErrorStream(true).start()
            if (!pr.waitFor(10, TimeUnit.SECONDS)) { pr.destroyForcibly(); null }
            else if (f.exists() && f.length() > 0) f.readBytes() else null
        }.getOrNull()
    }
}
