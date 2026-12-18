package com.negahban.app

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.accessibility.AccessibilityEvent
import android.widget.Toast

class BlockerService : AccessibilityService() {
    private var regex: Regex? = null
    private var ver = -1L
    private var lastScan = 0L
    private var lastBlock = 0L
    private var lastGuard = 0L
    private var hotUntil = 0L
    private var polling = false
    private val main = Handler(Looper.getMainLooper())

    override fun onServiceConnected() {
        try { reload() } catch (e: Throwable) { }
        main.post(beat)
        WatchService.start(this)
    }

    private val beat = object : Runnable {
        override fun run() {
            WatchService.heartbeat = SystemClock.uptimeMillis()
            main.postDelayed(this, 10000)
        }
    }

    override fun onDestroy() {
        WatchService.heartbeat = 0L
        main.removeCallbacksAndMessages(null)
        super.onDestroy()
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
        if (event.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) rescanSoon()
        val quick = event.eventType == AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED ||
            event.eventType == AccessibilityEvent.TYPE_VIEW_SCROLLED
        if (quick && now - lastScan < 250) return
        lastScan = now

        val text = ScreenText.read(event, try { rootInActiveWindow } catch (e: Throwable) { null })

        if (ScreenText.guard.any { pkg.contains(it) }) {
            val label = getString(R.string.app_name)
            if (!Prefs.isUnlocked(this) && ScreenText.isDangerous(text, label)) guard()
            return
        }
        reload()
        val r = regex
        if (r != null && r.containsMatchIn(text)) block()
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

    // A page can show its words late, so look again a few times after a window opens.
    private fun rescanSoon() {
        for (d in longArrayOf(250, 700, 1500, 3000)) main.postDelayed({ scanNow() }, d)
    }

    private fun scanNow() {
        try {
            val root = rootInActiveWindow ?: return
            val pkg = root.packageName?.toString() ?: return
            if (pkg == packageName || pkg in ScreenText.skip) return
            if (ScreenText.guard.any { pkg.contains(it) }) return
            reload()
            val r = regex ?: return
            if (r.containsMatchIn(ScreenText.readRoot(root))) block()
        } catch (e: Throwable) { }
    }

    // After a block, watch the screen closely for two minutes.
    private val poll = object : Runnable {
        override fun run() {
            if (SystemClock.uptimeMillis() < hotUntil) {
                scanNow()
                main.postDelayed(this, 400)
            } else {
                polling = false
            }
        }
    }

    private fun block() {
        hotUntil = SystemClock.uptimeMillis() + 120000
        if (!polling) {
            polling = true
            main.postDelayed(poll, 400)
        }
        val now = SystemClock.uptimeMillis()
        if (now - lastBlock < 300) return
        lastBlock = now
        // Leave the page at once (home), not just one step back, so the page cannot stay open.
        performGlobalAction(GLOBAL_ACTION_HOME)
        try {
            val i = Intent(this, BlockActivity::class.java)
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            startActivity(i)
        } catch (e: Throwable) { }
    }

    override fun onInterrupt() {}
}
