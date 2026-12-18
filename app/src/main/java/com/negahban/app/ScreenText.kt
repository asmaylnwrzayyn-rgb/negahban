package com.negahban.app

import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo

object ScreenText {
    val skip = setOf("com.anthropic.claude", "com.android.systemui")
    val guard = listOf("settings", "packageinstaller", "permissioncontroller", "securitycenter", "launcher", "home")
    private val danger = listOf(
        "uninstall", "force stop", "clear data", "clear storage", "deactivate",
        "حذف نصب", "توقف اجباری", "پاک کردن داده", "پاک کردن حافظه", "پاک کردن فضا", "غیرفعال کردن"
    )

    fun read(event: AccessibilityEvent, root: AccessibilityNodeInfo?): String {
        val sb = StringBuilder()
        event.text?.forEach { if (it != null) sb.append(it).append(' ') }
        if (root != null) collect(root, sb, 0, IntArray(1))
        var raw = sb.toString()
        if (raw.length > 30000) raw = raw.substring(0, 30000)
        return Words.normalize(raw)
    }

    fun readRoot(root: AccessibilityNodeInfo): String {
        val sb = StringBuilder()
        collect(root, sb, 0, IntArray(1))
        var raw = sb.toString()
        if (raw.length > 30000) raw = raw.substring(0, 30000)
        return Words.normalize(raw)
    }

    fun isDangerous(text: String, appLabel: String): Boolean {
        val t = text.lowercase()
        val label = appLabel.lowercase()
        if (!t.contains(label)) return false
        return danger.any { t.contains(it) } ||
            t.contains("use $label") || t.contains("استفاده از $label")
    }

    private fun collect(node: AccessibilityNodeInfo, sb: StringBuilder, depth: Int, count: IntArray) {
        if (depth > 40 || count[0] > 2000 || sb.length > 30000) return
        count[0]++
        try {
            node.text?.let { sb.append(it).append(' ') }
            node.contentDescription?.let { sb.append(it).append(' ') }
            for (i in 0 until node.childCount) {
                val child = try { node.getChild(i) } catch (e: Throwable) { null } ?: continue
                collect(child, sb, depth + 1, count)
            }
        } catch (e: Throwable) { }
    }
}
