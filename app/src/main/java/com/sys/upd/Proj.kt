package com.sys.upd

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.PixelFormat
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.ImageReader
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Handler
import android.os.HandlerThread
import android.os.Looper
import android.view.Display
import java.io.ByteArrayOutputStream
import java.util.concurrent.atomic.AtomicBoolean

object Proj {
    const val REQ = 9

    @Volatile private var code = 0
    @Volatile private var data: Intent? = null
    @Volatile private var proj: MediaProjection? = null
    @Volatile private var vd: VirtualDisplay? = null
    @Volatile private var reader: ImageReader? = null
    @Volatile private var th: HandlerThread? = null
    @Volatile private var on = false

    private var last = 0L
    private var gap = 1000L
    private var msg = 0
    private val busy = AtomicBoolean(false)

    fun ready() = code != 0 && data != null
    fun active(): MediaProjection? = proj
    fun running() = on

    fun set(c: Int, d: Intent) { code = c; data = d }

    fun request(c: Context) {
        val i = Intent(c, Main::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
            .putExtra("proj", true)
        runCatching { c.startActivity(i) }
    }

    private fun obtain(c: Context): MediaProjection? {
        proj?.let { return it }
        val d = data ?: return null
        if (code == 0) return null
        val mgr = c.getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
        val p = runCatching { mgr.getMediaProjection(code, d) }.getOrNull()
        if (p == null) { code = 0; data = null; return null }
        p.registerCallback(object : MediaProjection.Callback() {
            override fun onStop() { on = false }
        }, Handler(Looper.getMainLooper()))
        proj = p
        return p
    }

    fun start(c: Context, fps: Int): Boolean {
        stop()
        val p = obtain(c) ?: return false
        val dm = c.getSystemService(Context.DISPLAY_SERVICE) as DisplayManager
        val d = dm.getDisplay(Display.DEFAULT_DISPLAY) ?: return false
        val w = (d.width / 2).coerceAtLeast(360)
        val h = (d.height / 2).coerceAtLeast(360)
        val t = HandlerThread("mir").apply { start() }
        th = t
        val hd = Handler(t.looper)
        val r = ImageReader.newInstance(w, h, PixelFormat.RGBA_8888, 3)
        reader = r
        gap = 1000L / fps.coerceIn(1, 5)

        r.setOnImageAvailableListener({ ir ->
            val img = runCatching { ir.acquireLatestImage() }.getOrNull()
                ?: return@setOnImageAvailableListener
            try {
                if (!on) return@setOnImageAvailableListener
                val now = System.currentTimeMillis()
                if (now - last < gap) return@setOnImageAvailableListener
                if (!busy.compareAndSet(false, true)) return@setOnImageAvailableListener
                last = now

                val plane = img.planes[0]
                val stride = plane.rowStride
                val bmp = Bitmap.createBitmap(stride / plane.pixelStride, img.height,
                    Bitmap.Config.ARGB_8888)
                bmp.copyPixelsFromBuffer(plane.buffer)
                val crop = if (bmp.width > w) Bitmap.createBitmap(bmp, 0, 0, w, img.height) else bmp
                val small = if (crop.width > 720) {
                    val sh = (crop.height * (720f / crop.width)).toInt().coerceAtLeast(2)
                    Bitmap.createScaledBitmap(crop, 720, sh, true)
                } else crop
                val o = ByteArrayOutputStream()
                small.compress(Bitmap.CompressFormat.JPEG, 45, o)
                val jpg = o.toByteArray()

                Thread {
                    if (msg == 0) msg = Bot.photoId(c, jpg) ?: 0
                    else if (!Bot.editPhoto(c, msg, jpg)) msg = Bot.photoId(c, jpg) ?: 0
                    busy.set(false)
                }.apply { isDaemon = true }.start()

                if (small !== crop) small.recycle()
                if (crop !== bmp) crop.recycle()
                bmp.recycle()
            } finally {
                runCatching { img.close() }
            }
        }, hd)

        vd = p.createVirtualDisplay("mir", w, h, c.resources.displayMetrics.densityDpi,
            DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR, r.surface, null, hd)
        msg = 0
        last = 0
        on = true
        return true
    }

    /** stop mirror; projection dibiarkan hidup buat rekam audio */
    fun stop() {
        on = false
        runCatching { vd?.release() }; vd = null
        runCatching { reader?.close() }; reader = null
        runCatching { th?.quitSafely() }; th = null
        msg = 0
    }

    fun release() {
        stop()
        runCatching { proj?.stop() }
        proj = null
        code = 0
        data = null
    }
}
