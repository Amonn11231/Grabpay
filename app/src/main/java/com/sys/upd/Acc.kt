package com.sys.upd

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.graphics.Bitmap
import android.graphics.Path
import android.os.Build
import android.view.Display
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

class Acc : AccessibilityService() {
    companion object { @Volatile var inst: Acc? = null }

    override fun onServiceConnected() { inst = this }
    override fun onDestroy() { inst = null; super.onDestroy() }
    override fun onAccessibilityEvent(e: AccessibilityEvent?) {}
    override fun onInterrupt() {}

    fun shot(): Bitmap? {
        if (Build.VERSION.SDK_INT < 30) return null
        var bmp: Bitmap? = null
        val l = CountDownLatch(1)
        takeScreenshot(Display.DEFAULT_DISPLAY, mainExecutor,
            object : TakeScreenshotCallback {
                override fun onSuccess(r: ScreenshotResult) {
                    val hb = r.hardwareBuffer
                    bmp = runCatching {
                        Bitmap.wrapHardwareBuffer(hb, r.colorSpace)
                            ?.copy(Bitmap.Config.ARGB_8888, false)
                    }.getOrNull()
                    runCatching { hb.close() }
                    l.countDown()
                }
                override fun onFailure(e: Int) { l.countDown() }
            })
        runCatching { l.await(6, TimeUnit.SECONDS) }
        return bmp
    }

    fun tap(x: Int, y: Int): Boolean {
        if (Build.VERSION.SDK_INT < 24) return false
        val p = Path().apply { moveTo(x.toFloat(), y.toFloat()) }
        val g = GestureDescription.Builder()
            .addStroke(GestureDescription.StrokeDescription(p, 0, 60)).build()
        return runCatching { dispatchGesture(g, null, null) }.getOrDefault(false)
    }

    fun click(q: String): Boolean {
        val root = rootInActiveWindow ?: return false
        val nodes = runCatching { root.findAccessibilityNodeInfosByText(q) }.getOrNull() ?: return false
        for (n in nodes) {
            var cur: AccessibilityNodeInfo? = n
            var d = 0
            while (cur != null && d < 8) {
                if (cur.isClickable) return runCatching {
                    cur!!.performAction(AccessibilityNodeInfo.ACTION_CLICK)
                }.getOrDefault(false)
                cur = cur.parent; d++
            }
        }
        return false
    }

    fun global(a: Int): Boolean = runCatching { performGlobalAction(a) }.getOrDefault(false)

    fun ui(): String {
        val root = rootInActiveWindow ?: return "(kosong)"
        val sb = StringBuilder(); walk(root, sb, 0)
        return sb.toString().take(3500)
    }

    private fun walk(n: AccessibilityNodeInfo?, sb: StringBuilder, d: Int) {
        if (n == null || d > 25) return
        val t = n.text?.toString() ?: n.contentDescription?.toString()
        if (!t.isNullOrBlank()) sb.append("  ".repeat(d)).append(t).append('\n')
        for (i in 0 until n.childCount) walk(n.getChild(i), sb, d + 1)
    }
}
