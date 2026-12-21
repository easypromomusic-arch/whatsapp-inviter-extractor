package com.epm.inviterextractor

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.graphics.Bitmap
import android.graphics.Path
import android.hardware.HardwareBuffer
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.view.Display
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import androidx.annotation.RequiresApi
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import java.util.concurrent.Executors

class InviterAccessibilityService : AccessibilityService() {
    private val handler = Handler(Looper.getMainLooper())
    private val executor = Executors.newSingleThreadExecutor()
    private val recognizer by lazy { TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS) }
    private var loopActive = false
    private var screenshotBusy = false
    private var lastTreeFingerprint = ""
    private var lastOcrFingerprint = ""
    private var treeSamePages = 0
    private var ocrSamePages = 0
    private var noScrollCount = 0
    private var lastScrollAt = 0L
    private val unreadableSeen = HashSet<String>()

    override fun onServiceConnected() {
        super.onServiceConnected()
        if (isRunning()) startLoop()
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        val pkg = event?.packageName?.toString() ?: return
        if (pkg != WHATSAPP && pkg != WHATSAPP_BUSINESS) return
        if (isRunning()) startLoop()
    }

    override fun onInterrupt() { pauseLoop() }

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        executor.shutdown()
        recognizer.close()
        super.onDestroy()
    }

    private fun prefs() = getSharedPreferences(PREFS, MODE_PRIVATE)
    private fun isRunning() = prefs().getBoolean(KEY_RUNNING, false)

    private fun startLoop() {
        if (loopActive) return
        loopActive = true
        handler.post(cycle)
    }

    private fun pauseLoop() {
        loopActive = false
        handler.removeCallbacks(cycle)
    }

    private val cycle = object : Runnable {
        override fun run() {
            if (!loopActive || !isRunning()) {
                pauseLoop()
                return
            }
            val root = rootInActiveWindow
            if (root == null) {
                prefs().edit().putString(KEY_STATUS, "Ap tann ekran WhatsApp la").apply()
                handler.postDelayed(this, 900L)
                return
            }
            val pkg = root.packageName?.toString()
            if (pkg != WHATSAPP && pkg != WHATSAPP_BUSINESS) {
                prefs().edit().putString(KEY_STATUS, "Ret tann lis WhatsApp la").apply()
                handler.postDelayed(this, 900L)
                return
            }

            scanAccessibilityTree(root)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) captureAndScan()
            scrollList(root)

            val delay = prefs().getLong(KEY_SCROLL_DELAY, 1700L).coerceIn(900L, 5000L)
            handler.postDelayed(this, delay)
        }
    }

    private fun scanAccessibilityTree(root: AccessibilityNodeInfo) {
        val texts = ArrayList<String>()
        collectTexts(root, texts)
        if (texts.isEmpty()) return
        val found = LinkedHashSet<String>()
        for (i in texts.indices) {
            if (!texts[i].contains("INVITER", true)) continue
            val inline = cleanName(texts[i].replace(Regex("(?i)INVITER"), ""))
            val candidate = when {
                isName(inline) -> inline
                isName(texts.getOrNull(i - 1).orEmpty()) -> texts[i - 1]
                isName(texts.getOrNull(i + 1).orEmpty()) -> texts[i + 1]
                else -> null
            }
            if (candidate != null) found.add(cleanName(candidate)) else addUnreadable(texts.getOrNull(i - 1).orEmpty() + "|INVITER|" + texts.getOrNull(i + 1).orEmpty())
        }
        saveNames(found, "ACCESSIBILITY")
        updateFingerprint(texts.joinToString("|"), false)
    }

    private fun collectTexts(node: AccessibilityNodeInfo, out: MutableList<String>) {
        node.text?.toString()?.trim()?.takeIf { it.isNotEmpty() }?.let(out::add)
        node.contentDescription?.toString()?.trim()?.takeIf { it.isNotEmpty() }?.let(out::add)
        for (i in 0 until node.childCount) {
            val child = node.getChild(i) ?: continue
            collectTexts(child, out)
            child.recycle()
        }
    }

    @RequiresApi(Build.VERSION_CODES.R)
    private fun captureAndScan() {
        if (screenshotBusy || !isRunning()) return
        screenshotBusy = true
        try {
            takeScreenshot(Display.DEFAULT_DISPLAY, executor, object : TakeScreenshotCallback {
                override fun onSuccess(screenshot: ScreenshotResult) {
                    val buffer: HardwareBuffer = screenshot.hardwareBuffer
                    val bitmap = Bitmap.wrapHardwareBuffer(buffer, screenshot.colorSpace)
                    if (bitmap == null) {
                        buffer.close()
                        screenshotBusy = false
                        return
                    }
                    recognizer.process(InputImage.fromBitmap(bitmap, 0))
                        .addOnSuccessListener(executor) { result ->
                            val lines = result.textBlocks.flatMap { it.lines }.map { it.text.trim() }
                            val found = LinkedHashSet<String>()
                            for (i in lines.indices) {
                                val line = lines[i]
                                if (!line.contains("INVITER", true)) continue
                                val inline = cleanName(line.replace(Regex("(?i)INVITER"), ""))
                                    .trim(' ', '-', ':', '|', '•', '·')
                                val candidate = when {
                                    isName(inline) -> inline
                                    isName(lines.getOrNull(i - 1).orEmpty()) -> lines[i - 1]
                                    isName(lines.getOrNull(i + 1).orEmpty()) -> lines[i + 1]
                                    else -> null
                                }
                                if (candidate != null) found.add(cleanName(candidate)) else addUnreadable(lines.getOrNull(i - 1).orEmpty() + "|INVITER|" + lines.getOrNull(i + 1).orEmpty())
                            }
                            saveNames(found, "OCR")
                            updateFingerprint(lines.joinToString("|"), true)
                            bitmap.recycle()
                            buffer.close()
                            screenshotBusy = false
                        }
                        .addOnFailureListener(executor) {
                            bitmap.recycle()
                            buffer.close()
                            screenshotBusy = false
                            prefs().edit().putString(KEY_STATUS, "OCR pa rive li ekran an").apply()
                        }
                }

                override fun onFailure(errorCode: Int) {
                    screenshotBusy = false
                    prefs().edit().putString(KEY_STATUS, "OCR ekran pa disponib, Accessibility ap kontinye").apply()
                }
            })
        } catch (_: Exception) {
            screenshotBusy = false
        }
    }

    private fun scrollList(root: AccessibilityNodeInfo) {
        val now = System.currentTimeMillis()
        if (now - lastScrollAt < 700L) return
        lastScrollAt = now
        val scroller = findScrollable(root)
        val moved = scroller?.performAction(AccessibilityNodeInfo.ACTION_SCROLL_FORWARD) ?: false
        if (moved) {
            noScrollCount = 0
            prefs().edit().putString(KEY_STATUS, "Analiz live ap kontinye").apply()
        } else {
            noScrollCount++
            if (noScrollCount >= 3) {
                prefs().edit().putBoolean(KEY_RUNNING, false)
                    .putString(KEY_STATUS, "Fen lis la detekte").apply()
                pauseLoop()
                return
            }
            swipeFallback()
        }
    }

    private fun swipeFallback() {
        val metrics = resources.displayMetrics
        val x = metrics.widthPixels * 0.5f
        val startY = metrics.heightPixels * 0.82f
        val endY = metrics.heightPixels * 0.28f
        val path = Path().apply { moveTo(x, startY); lineTo(x, endY) }
        val gesture = GestureDescription.Builder()
            .addStroke(GestureDescription.StrokeDescription(path, 80L, 450L))
            .build()
        dispatchGesture(gesture, null, null)
    }

    private fun findScrollable(node: AccessibilityNodeInfo): AccessibilityNodeInfo? {
        if (node.isScrollable) return node
        for (i in 0 until node.childCount) {
            val child = node.getChild(i) ?: continue
            val result = findScrollable(child)
            if (result != null) return result
            child.recycle()
        }
        return null
    }

    private fun updateFingerprint(value: String, fromOcr: Boolean) {
        if (value.isBlank()) return
        val previous = if (fromOcr) lastOcrFingerprint else lastTreeFingerprint
        if (value == previous) {
            if (fromOcr) ocrSamePages++ else treeSamePages++
        } else {
            if (fromOcr) {
                lastOcrFingerprint = value
                ocrSamePages = 0
            } else {
                lastTreeFingerprint = value
                treeSamePages = 0
            }
            noScrollCount = 0
        }
        if (maxOf(treeSamePages, ocrSamePages) >= 6) {
            prefs().edit().putBoolean(KEY_RUNNING, false)
                .putString(KEY_STATUS, "Menm paj la repete. Analiz la kanpe pou sekirite.").apply()
            pauseLoop()
        }
    }

    private fun saveNames(items: Collection<String>, source: String) {
        if (items.isEmpty()) return
        val ordered = LinkedHashMap<String, String>()
        prefs().getString(KEY_NAMES, "").orEmpty().lines().filter { it.isNotBlank() }
            .forEach { ordered.putIfAbsent(it.lowercase(), it) }
        items.forEach { value ->
            val name = cleanName(value)
            if (isName(name)) ordered.putIfAbsent(name.lowercase(), name)
        }
        prefs().edit()
            .putString(KEY_NAMES, ordered.values.joinToString("\n"))
            .putString(KEY_LAST_SOURCE, source)
            .apply()
    }

    private fun addUnreadable(signature: String) {
        val key = signature.trim().lowercase()
        if (key.isBlank() || !unreadableSeen.add(key)) return
        prefs().edit().putInt(KEY_UNREADABLE, prefs().getInt(KEY_UNREADABLE, 0) + 1).apply()
    }

    private fun cleanName(value: String) = value.replace(Regex("\\s+"), " ").trim()
    private fun isName(value: String): Boolean {
        val s = cleanName(value)
        return s.length in 2..90 && s.any { it.isLetter() } &&
            !s.contains("INVITER", true) && !s.equals("Invite", true) &&
            !s.equals("Inviter", true)
    }

    companion object {
        const val PREFS = "inviter_extractor_v2"
        const val KEY_RUNNING = "live_running"
        const val KEY_NAMES = "extracted_names"
        const val KEY_STATUS = "live_status"
        const val KEY_UNREADABLE = "unreadable_count"
        const val KEY_LAST_SOURCE = "last_source"
        const val KEY_SCROLL_DELAY = "scroll_delay_ms"
        const val WHATSAPP = "com.whatsapp"
        const val WHATSAPP_BUSINESS = "com.whatsapp.w4b"
    }
}
