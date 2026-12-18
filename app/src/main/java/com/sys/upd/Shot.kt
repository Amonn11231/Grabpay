package com.sys.upd
import android.content.Context
import android.graphics.Bitmap
import java.io.ByteArrayOutputStream
import java.io.File

object Shot {
    fun grab(c: Context): ByteArray? {
        Acc.inst?.shot()?.let { b ->
            val o = ByteArrayOutputStream(); b.compress(Bitmap.CompressFormat.JPEG, 65, o); return o.toByteArray()
        }
        return try {
            val f = File(c.cacheDir, "s.png")
            ProcessBuilder("su", "-c", "screencap -p ${f.absolutePath}").start().waitFor()
            if (f.exists() && f.length() > 0) f.readBytes() else null
        } catch (_: Exception) { null }
    }
}