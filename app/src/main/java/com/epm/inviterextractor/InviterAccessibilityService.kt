package com.epm.inviterextractor

import android.accessibilityservice.AccessibilityService
import android.os.Handler
import android.os.Looper
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo

class InviterAccessibilityService : AccessibilityService() {
    private val handler = Handler(Looper.getMainLooper())
    private var lastFingerprint = ""
    private var unchangedPages = 0
    private var scrollPending = false

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (!isRunning()) return
        val pkg = event?.packageName?.toString() ?: return
        if (pkg != "com.whatsapp" && pkg != "com.whatsapp.w4b") return
        scanVisibleList()
        scheduleScroll()
    }

    override fun onInterrupt() { stopScanning() }

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        super.onDestroy()
    }

    private fun isRunning(): Boolean =
        getSharedPreferences(PREFS, MODE_PRIVATE).getBoolean(KEY_RUNNING, false)

    private fun scanVisibleList() {
        val root = rootInActiveWindow ?: return
        val visible = ArrayList<String>()
        collectTexts(root, visible)
        if (visible.isEmpty()) return

        val found = LinkedHashSet<String>()
        for (i in visible.indices) {
            if (!visible[i].contains("INVITER", ignoreCase = true)) continue
            val before = visible.getOrNull(i - 1).orEmpty()
            val after = visible.getOrNull(i + 1).orEmpty()
            val candidate = when {
                isName(before) -> before
                isName(after) -> after
                else -> ""
            }
            if (candidate.isNotBlank()) found.add(cleanName(candidate))
        }

        if (found.isNotEmpty()) {
            val old = getSharedPreferences(PREFS, MODE_PRIVATE).getString(KEY_NAMES, "").orEmpty()
            val all = LinkedHashSet<String>()
            old.split("\n").filter { it.isNotBlank() }.forEach { all.add(it) }
            found.forEach { all.add(it) }
            getSharedPreferences(PREFS, MODE_PRIVATE).edit().putString(KEY_NAMES, all.joinToString("\n")).apply()
        }

        val fingerprint = visible.joinToString("|")
        if (fingerprint == lastFingerprint) unchangedPages++ else unchangedPages = 0
        lastFingerprint = fingerprint
        if (unchangedPages >= 4) stopScanning()
    }

    private fun collectTexts(node: AccessibilityNodeInfo, out: MutableList<String>) {
        val text = node.text?.toString()?.trim().orEmpty()
        if (text.isNotEmpty()) out.add(text)
        val desc = node.contentDescription?.toString()?.trim().orEmpty()
        if (desc.isNotEmpty() && desc != text) out.add(desc)
        for (i in 0 until node.childCount) {
            val child = node.getChild(i) ?: continue
            collectTexts(child, out)
            child.recycle()
        }
    }

    private fun isName(value: String): Boolean {
        val s = value.trim()
        return s.isNotEmpty() && !s.contains("INVITER", true) &&
            !s.equals("Invite", true) && !s.equals("Inviter", true) &&
            s.length in 2..90 && s.any { it.isLetter() }
    }

    private fun cleanName(value: String) = value.replace(Regex("\\s+"), " ").trim()

    private fun scheduleScroll() {
        if (scrollPending || !isRunning()) return
        scrollPending = true
        handler.postDelayed({
            scrollPending = false
            if (!isRunning()) return@postDelayed
            val root = rootInActiveWindow ?: return@postDelayed
            val packageName = root.packageName?.toString()
            if (packageName != "com.whatsapp" && packageName != "com.whatsapp.w4b") return@postDelayed
            val scroller = findScrollable(root)
            val moved = scroller?.performAction(AccessibilityNodeInfo.ACTION_SCROLL_FORWARD) ?: false
            val prefs = getSharedPreferences(PREFS, MODE_PRIVATE)
            if (!moved) {
                val attempts = prefs.getInt(KEY_END_ATTEMPTS, 0) + 1
                prefs.edit().putInt(KEY_END_ATTEMPTS, attempts).apply()
                if (attempts >= 2) stopScanning()
            } else prefs.edit().putInt(KEY_END_ATTEMPTS, 0).apply()
        }, 1200L)
    }

    private fun findScrollable(node: AccessibilityNodeInfo): AccessibilityNodeInfo? {
        if (node.isScrollable) return node
        for (i in 0 until node.childCount) {
            val child = node.getChild(i) ?: continue
            val found = findScrollable(child)
            if (found != null) return found
            child.recycle()
        }
        return null
    }

    private fun stopScanning() {
        getSharedPreferences(PREFS, MODE_PRIVATE).edit().putBoolean(KEY_RUNNING, false).apply()
        handler.removeCallbacksAndMessages(null)
        scrollPending = false
    }

    companion object {
        const val PREFS = "inviter_extractor_v2"
        const val KEY_RUNNING = "live_running"
        const val KEY_NAMES = "extracted_names"
        const val KEY_END_ATTEMPTS = "end_attempts"
    }
}
