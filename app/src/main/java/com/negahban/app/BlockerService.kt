package com.negahban.app

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.graphics.Bitmap
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import android.view.Display
import android.view.accessibility.AccessibilityEvent
import android.widget.Toast
import java.util.concurrent.Executors

class BlockerService : AccessibilityService() {
    private var regex: Regex? = null
    private var ver = -1L
    private var lastScan = 0L
    private var lastBlock = 0L
    private var lastGuard = 0L
    private var lastShot = 0L
    @Volatile private var busy = false
    @Volatile private var checker: ImageChecker? = null
    private val worker = Executors.newSingleThreadExecutor()
    private val main = Handler(Looper.getMainLooper())

    override fun onServiceConnected() {
        try { reload() } catch (e: Throwable) { }
        worker.execute { try { checker = ImageChecker(this) } catch (e: Throwable) { } }
    }

    private fun reload() {
        val v = Prefs.version(this)
        if (v != ver || regex == null) {
            ver = v
            regex = Words.buildRegex(Prefs.getWords(this))
        }
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        try { handle(event) } catch (e: Throwable) { }
    }

    private fun handle(event: AccessibilityEvent?) {
        if (event == null) return
        val pkg = event.packageName?.toString() ?: return
        if (pkg == packageName || pkg in ScreenText.skip) return
        val now = SystemClock.uptimeMillis()
        if (event.eventType == AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED && now - lastScan < 1000) return
        lastScan = now

        val text = ScreenText.read(event, try { rootInActiveWindow } catch (e: Throwable) { null })

        if (ScreenText.guard.any { pkg.contains(it) }) {
            val label = getString(R.string.app_name)
            if (!Prefs.isUnlocked(this) && ScreenText.isDangerous(text, label)) guard()
            return
        }
        reload()
        val r = regex
        if (r != null && r.containsMatchIn(text)) {
            block()
            return
        }
        checkImages()
    }

    private fun checkImages() {
        if (Build.VERSION.SDK_INT < 30) return
        val c = checker ?: return
        if (!c.ready) return
        val pm = getSystemService(POWER_SERVICE) as PowerManager
        if (!pm.isInteractive) return
        val now = SystemClock.uptimeMillis()
        if (busy || now - lastShot < 3000) return
        lastShot = now
        busy = true
        try {
            takeScreenshot(Display.DEFAULT_DISPLAY, worker, object : TakeScreenshotCallback {
                override fun onSuccess(result: ScreenshotResult) {
                    try {
                        val hb = result.hardwareBuffer
                        val hw = Bitmap.wrapHardwareBuffer(hb, result.colorSpace)
                        val bmp = hw?.copy(Bitmap.Config.ARGB_8888, false)
                        hw?.recycle()
                        hb.close()
                        if (bmp != null) {
                            val bad = c.isNsfw(bmp)
                            bmp.recycle()
                            if (bad) main.post { block() }
                        }
                    } catch (e: Throwable) {
                    } finally {
                        busy = false
                    }
                }
                override fun onFailure(errorCode: Int) { busy = false }
            })
        } catch (e: Throwable) {
            busy = false
        }
    }

    private fun guard() {
        val now = SystemClock.uptimeMillis()
        if (now - lastGuard < 1500) return
        lastGuard = now
        performGlobalAction(GLOBAL_ACTION_HOME)
        try {
            Toast.makeText(this, "اول در نگهبان رمز را وارد کنید", Toast.LENGTH_LONG).show()
        } catch (e: Throwable) { }
    }

    private fun block() {
        val now = SystemClock.uptimeMillis()
        if (now - lastBlock < 1500) return
        lastBlock = now
        performGlobalAction(GLOBAL_ACTION_BACK)
        try {
            val i = Intent(this, BlockActivity::class.java)
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            startActivity(i)
        } catch (e: Throwable) {
            performGlobalAction(GLOBAL_ACTION_HOME)
        }
    }

    override fun onInterrupt() {}
}
