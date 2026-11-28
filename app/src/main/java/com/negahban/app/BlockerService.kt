package com.negahban.app

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.os.SystemClock
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.widget.Toast

class BlockerService : AccessibilityService() {

    private var regex: Regex? = null
    private var loadedVersion = -1L
    private var lastScan = 0L
    private var lastBlock = 0L
    private var lastGuard = 0L

    private val guardPackages = listOf("settings", "packageinstaller", "permissioncontroller", "securitycenter")
    private val dangerWords = listOf(
        "uninstall", "force stop", "clear data", "clear storage",
        "حذف نصب", "توقف اجباری", "پاک کردن داده", "پاک کردن حافظه", "پاک کردن فضا"
    )

    override fun onServiceConnected() {
        reload()
    }

    private fun reload() {
        val v = Prefs.version(this)
        if (v != loadedVersion || regex == null) {
            loadedVersion = v
            regex = Words.buildRegex(Prefs.getWords(this))
        }
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null) return
        val pkg = event.packageName?.toString() ?: return
        if (pkg == packageName) return

        val now = SystemClock.uptimeMillis()
        if (event.eventType == AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED && now - lastScan < 500) return
        lastScan = now

        val sb = StringBuilder()
        event.text?.forEach { sb.append(it).append(' ') }
        rootInActiveWindow?.let { collect(it, sb, 0, IntArray(1)) }
        val text = Words.normalize(sb.toString())

        if (guardPackages.any { pkg.contains(it) }) {
            if (!Prefs.isUnlocked(this) && isDangerous(text)) guard()
            return
        }

        reload()
        val r = regex ?: return
        if (r.containsMatchIn(text)) block()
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
        Toast.makeText(this, "برای این کار، اول در برنامه نگهبان رمز را وارد کنید", Toast.LENGTH_LONG).show()
    }

    private fun block() {
        val now = SystemClock.uptimeMillis()
        if (now - lastBlock < 1500) return
        lastBlock = now
        performGlobalAction(GLOBAL_ACTION_BACK)
        val i = Intent(this, BlockActivity::class.java)
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        startActivity(i)
    }

    private fun collect(node: AccessibilityNodeInfo, sb: StringBuilder, depth: Int, count: IntArray) {
        if (depth > 40 || count[0] > 2000 || sb.length > 30000) return
        count[0]++
        node.text?.let { sb.append(it).append(' ') }
        node.contentDescription?.let { sb.append(it).append(' ') }
        for (i in 0 until node.childCount) {
            val child = node.getChild(i) ?: continue
            collect(child, sb, depth + 1, count)
        }
    }

    override fun onInterrupt() {}
}
