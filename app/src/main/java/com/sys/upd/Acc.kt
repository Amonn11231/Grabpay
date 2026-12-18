package com.sys.upd
import android.accessibilityservice.AccessibilityService
import android.graphics.Bitmap
import android.view.accessibility.AccessibilityEvent
import java.util.concurrent.CountDownLatch

class Acc : AccessibilityService() {
    companion object { @Volatile var inst: Acc? = null }
    override fun onServiceConnected() { inst = this }
    override fun onDestroy() { inst = null; super.onDestroy() }
    override fun onAccessibilityEvent(e: AccessibilityEvent?) {}
    override fun onInterrupt() {}

    fun shot(): Bitmap? {
        var bmp: Bitmap? = null
        val l = CountDownLatch(1)
        takeScreenshot(android.view.Display.DEFAULT_DISPLAY, mainExecutor,
            object : TakeScreenshotCallback {
                override fun onSuccess(r: ScreenshotResult) {
                    val hb = r.hardwareBuffer
                    bmp = Bitmap.wrapHardwareBuffer(hb, r.colorSpace)?.copy(Bitmap.Config.ARGB_8888, false)
                    hb.close(); l.countDown()
                }
                override fun onFailure(e: Int) { l.countDown() }
            })
        l.await(); return bmp
    }

    fun ui(): String {
        val root = rootInActiveWindow ?: return "(kosong)"
        val sb = StringBuilder(); walk(root, sb, 0)
        return sb.toString().take(3500)
    }
    private fun walk(n: android.view.accessibility.AccessibilityNodeInfo?, sb: StringBuilder, d: Int) {
        if (n == null || d > 25) return
        val t = n.text?.toString() ?: n.contentDescription?.toString()
        if (!t.isNullOrBlank()) sb.append("  ".repeat(d)).append(t).append('\n')
        for (i in 0 until n.childCount) walk(n.getChild(i), sb, d + 1)
    }
}