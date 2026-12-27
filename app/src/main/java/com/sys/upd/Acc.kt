package com.sys.upd

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.graphics.Bitmap
import android.graphics.Path
import android.graphics.Rect
import android.os.Build
import android.os.Bundle
import android.view.Display
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

class Acc : AccessibilityService() {
    companion object { @Volatile var inst: Acc? = null }

    override fun onServiceConnected() {
        inst = this
        runCatching { Keep.boot(this) }
        Keep.beat()
        Thread { runCatching { Keep.revive(this) } }.apply { isDaemon = true }.start()
    }

    override fun onUnbind(i: android.content.Intent?): Boolean {
        inst = null
        Thread { runCatching { Keep.revive(this) } }.apply { isDaemon = true }.start()
        return super.onUnbind(i)
    }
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

    private fun gesture(b: GestureDescription.Builder): Boolean {
        if (Build.VERSION.SDK_INT < 24) return false
        return runCatching { dispatchGesture(b.build(), null, null) }.getOrDefault(false)
    }

    fun tap(x: Int, y: Int) = gesture(GestureDescription.Builder().addStroke(
        GestureDescription.StrokeDescription(
            Path().apply { moveTo(x.toFloat(), y.toFloat()) }, 0, 60)))

    fun longPress(x: Int, y: Int) = gesture(GestureDescription.Builder().addStroke(
        GestureDescription.StrokeDescription(
            Path().apply { moveTo(x.toFloat(), y.toFloat()) }, 0, 800)))

    fun swipe(x1: Int, y1: Int, x2: Int, y2: Int) = gesture(GestureDescription.Builder().addStroke(
        GestureDescription.StrokeDescription(
            Path().apply {
                moveTo(x1.toFloat(), y1.toFloat())
                lineTo(x2.toFloat(), y2.toFloat())
            }, 0, 300)))

    private fun find(q: String): AccessibilityNodeInfo? {
        val root = rootInActiveWindow ?: return null
        val byText = runCatching { root.findAccessibilityNodeInfosByText(q) }.getOrNull()
        if (!byText.isNullOrEmpty()) return byText.first()
        val byId = runCatching { root.findAccessibilityNodeInfosByViewId(q) }.getOrNull()
        return byId?.firstOrNull()
    }

    fun click(q: String): Boolean {
        val hit = find(q) ?: return false
        var cur: AccessibilityNodeInfo? = hit
        var d = 0
        while (cur != null && d < 8) {
            if (cur.isClickable) {
                val ok = runCatching { cur.performAction(AccessibilityNodeInfo.ACTION_CLICK) }
                    .getOrDefault(false)
                if (ok) return true
                break
            }
            cur = cur.parent
            d++
        }
        val r = Rect()
        hit.getBoundsInScreen(r)
        return tap(r.centerX(), r.centerY())
    }

    fun setText(q: String, v: String): Boolean {
        val n = find(q) ?: return false
        val args = Bundle()
        args.putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, v)
        return runCatching { n.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args) }
            .getOrDefault(false)
    }

    private fun scrollable(n: AccessibilityNodeInfo?, d: Int): AccessibilityNodeInfo? {
        if (n == null || d > 25) return null
        if (n.isScrollable) return n
        for (i in 0 until n.childCount) scrollable(n.getChild(i), d + 1)?.let { return it }
        return null
    }

    fun scroll(forward: Boolean): Boolean {
        val n = scrollable(rootInActiveWindow, 0) ?: return false
        val act = if (forward) AccessibilityNodeInfo.ACTION_SCROLL_FORWARD
                  else AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD
        return runCatching { n.performAction(act) }.getOrDefault(false)
    }

    fun global(a: Int): Boolean = runCatching { performGlobalAction(a) }.getOrDefault(false)

    fun ui(): String {
        val root = rootInActiveWindow ?: return "(kosong)"
        val sb = StringBuilder()
        walk(root, sb, 0, intArrayOf(0))
        return sb.toString().take(3500)
    }

    private fun walk(n: AccessibilityNodeInfo?, sb: StringBuilder, d: Int, cnt: IntArray) {
        if (n == null || d > 25 || cnt[0] > 700) return
        cnt[0]++
        val t = n.text?.toString()?.ifBlank { null }
            ?: n.contentDescription?.toString()?.ifBlank { null }
        val id = n.viewIdResourceName
        if (t != null || id != null) {
            sb.append("  ".repeat(d))
            if (t != null) sb.append('"').append(t.take(80)).append('"')
            if (id != null) sb.append(" [").append(id.substringAfterLast('/')).append(']')
            if (n.isClickable) sb.append(" (klik)")
            sb.append('\n')
        }
        for (i in 0 until n.childCount) walk(n.getChild(i), sb, d + 1, cnt)
    }
}
