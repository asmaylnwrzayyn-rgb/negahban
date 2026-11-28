package com.negahban.app

import android.accessibilityservice.AccessibilityService
import android.app.admin.DeviceAdminReceiver
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.Display
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.widget.Toast
import org.tensorflow.lite.Interpreter
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.Executors

class BlockerService : AccessibilityService() {

    private var regex: Regex? = null
    private var loadedVersion = -1L
    private var lastScan = 0L
    private var lastBlock = 0L
    private var lastGuard = 0L
    private var lastShot = 0L
    @Volatile private var shotBusy = false
    @Volatile private var checker: ImageChecker? = null
    private val worker = Executors.newSingleThreadExecutor()
    private val main = Handler(Looper.getMainLooper())

    private val skipPackages = setOf("com.anthropic.claude", "com.android.systemui")
    private val guardPackages = listOf("settings", "packageinstaller", "permissioncontroller", "securitycenter", "launcher", "home")
    private val dangerWords = listOf(
        "uninstall", "force stop", "clear data", "clear storage", "deactivate",
        "حذف نصب", "توقف اجباری", "پاک کردن داده", "پاک کردن حافظه", "پاک کردن فضا", "غیرفعال کردن"
    )

    override fun onServiceConnected() {
        try { reload() } catch (e: Throwable) { }
        worker.execute {
            try { checker = ImageChecker(this) } catch (e: Throwable) { }
        }
    }

    private fun reload() {
        val v = Prefs.version(this)
        if (v != loadedVersion || regex == null) {
            loadedVersion = v
            regex = Words.buildRegex(Prefs.getWords(this))
        }
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        try {
            handle(event)
        } catch (e: Throwable) {
        }
    }

    private fun handle(event: AccessibilityEvent?) {
        if (event == null) return
        val pkg = event.packageName?.toString() ?: return
        if (pkg == packageName || pkg in skipPackages) return

        val now = SystemClock.uptimeMillis()
        if (event.eventType == AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED && now - lastScan < 500) return
        lastScan = now

        val sb = StringBuilder()
        event.text?.forEach { if (it != null) sb.append(it).append(' ') }
        val root = try { rootInActiveWindow } catch (e: Throwable) { null }
        if (root != null) collect(root, sb, 0, IntArray(1))
        var raw = sb.toString()
        if (raw.length > 30000) raw = raw.substring(0, 30000)
        val text = Words.normalize(raw)

        if (guardPackages.any { pkg.contains(it) }) {
            if (!Prefs.isUnlocked(this) && isDangerous(text)) guard()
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
        val now = SystemClock.uptimeMillis()
        if (shotBusy || now - lastShot < 1500) return
        lastShot = now
        shotBusy = true
        try {
            takeScreenshot(Display.DEFAULT_DISPLAY, worker, object : AccessibilityService.TakeScreenshotCallback {
                override fun onSuccess(result: AccessibilityService.ScreenshotResult) {
                    try {
                        val hb = result.hardwareBuffer
                        val hw = Bitmap.wrapHardwareBuffer(hb, result.colorSpace)
                        val bmp = hw?.copy(Bitmap.Config.ARGB_8888, false)
                        hb.close()
                        if (bmp != null && c.isNsfw(bmp)) main.post { block() }
                    } catch (e: Throwable) {
                    } finally {
                        shotBusy = false
                    }
                }

                override fun onFailure(errorCode: Int) {
                    shotBusy = false
                }
            })
        } catch (e: Throwable) {
            shotBusy = false
        }
    }

    private fun isDangerous(text: String): Boolean {
        val t = text.lowercase()
        val label = getString(R.string.app_name).lowercase()
        if (!t.contains(label)) return false
        return dangerWords.any { t.contains(it) } ||
            t.contains("use $label") || t.contains("استفاده از $label")
    }

    private fun guard() {
        val now = SystemClock.uptimeMillis()
        if (now - lastGuard < 1500) return
        lastGuard = now
        performGlobalAction(GLOBAL_ACTION_HOME)
        try {
            Toast.makeText(this, "برای این کار، اول در برنامه نگهبان رمز را وارد کنید", Toast.LENGTH_LONG).show()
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

    private fun collect(node: AccessibilityNodeInfo, sb: StringBuilder, depth: Int, count: IntArray) {
        if (depth > 40 || count[0] > 2000 || sb.length > 30000) return
        count[0]++
        try {
            node.text?.let { sb.append(it).append(' ') }
            node.contentDescription?.let { sb.append(it).append(' ') }
            val n =
