package com.epm.inviterextractor

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.Gravity
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions

class MainActivity : AppCompatActivity() {
    private lateinit var status: TextView
    private lateinit var results: TextView
    private lateinit var count: TextView
    private lateinit var unreadable: TextView
    private val handler = Handler(Looper.getMainLooper())
    private val prefs by lazy { getSharedPreferences(InviterAccessibilityService.PREFS, MODE_PRIVATE) }

    private val refreshLoop = object : Runnable {
        override fun run() {
            refresh()
            handler.postDelayed(this, 900L)
        }
    }

    private val imagePicker = registerForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) runOcr(uri)
    }
    private val exportPicker = registerForActivityResult(ActivityResultContracts.CreateDocument("text/plain")) { uri ->
        if (uri != null) writeExport(uri, false)
    }
    private val csvPicker = registerForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
        if (uri != null) writeExport(uri, true)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        buildScreen()
        refresh()
    }

    override fun onResume() {
        super.onResume()
        handler.removeCallbacks(refreshLoop)
        handler.post(refreshLoop)
    }

    override fun onPause() {
        handler.removeCallbacks(refreshLoop)
        super.onPause()
    }

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        super.onDestroy()
    }

    private fun buildScreen() {
        val scroll = ScrollView(this)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(22, 26, 22, 26)
            setBackgroundColor(0xFFF5F6FA.toInt())
        }
        scroll.addView(root)
        setContentView(scroll)

        root.addView(TextView(this).apply {
            text = "WhatsApp Inviter Extractor V2"
            textSize = 23f
            setTextColor(0xFF172033.toInt())
            gravity = Gravity.CENTER
            setPadding(0, 8, 0, 18)
        })
        root.addView(label("Sistèm ibrid: Accessibility + OCR ekran otomatik. Rezilta yo rete sou telefòn ou."))
        root.addView(label("Etap 1: aktive sèvis la. Etap 2: ale sou lis INVITER WhatsApp la. Etap 3: retounen isit la epi peze Start."))
        status = label("Estati: Pare")
        root.addView(status)
        count = label("Total non inik: 0")
        root.addView(count)
        unreadable = label("Antre ki pa lizib: 0")
        root.addView(unreadable)

        addButton(root, "1. Louvri paramèt Accessibility") {
            startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
        }
        addButton(root, "Start Live Extraction") {
            if (!isAccessibilityEnabled()) {
                toast("Aktive WhatsApp Inviter Extractor nan Accessibility anvan.")
                startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
            } else {
                prefs.edit()
                    .putBoolean(InviterAccessibilityService.KEY_RUNNING, true)
                    .putString(InviterAccessibilityService.KEY_STATUS, "Ap tann WhatsApp")
                    .putLong(InviterAccessibilityService.KEY_SCROLL_DELAY, currentDelay())
                    .apply()
                toast("Live Extraction kòmanse. Ale sou lis INVITER la.")
                refresh()
            }
        }
        addButton(root, "Pause") {
            prefs.edit().putBoolean(InviterAccessibilityService.KEY_RUNNING, false)
                .putString(InviterAccessibilityService.KEY_STATUS, "An poz").apply()
            refresh()
        }
        addButton(root, "Resume") {
            if (isAccessibilityEnabled()) {
                prefs.edit().putBoolean(InviterAccessibilityService.KEY_RUNNING, true)
                    .putString(InviterAccessibilityService.KEY_STATUS, "Reprann analiz la").apply()
                refresh()
            } else toast("Aktive Accessibility anvan.")
        }
        addButton(root, "Stop") {
            prefs.edit().putBoolean(InviterAccessibilityService.KEY_RUNNING, false)
                .putString(InviterAccessibilityService.KEY_STATUS, "Kanpe pa itilizatè").apply()
            refresh()
        }
        addButton(root, "Chanje vitès defile (Rapid / Nòmal / Dousman)") {
            val next = when (currentDelay()) {
                900L -> 1700L
                1700L -> 2800L
                else -> 900L
            }
            prefs.edit().putLong(InviterAccessibilityService.KEY_SCROLL_DELAY, next).apply()
            toast("Vitès aktyèl: " + speedLabel())
        }
        addButton(root, "Ekstrè yon screenshot oswa foto") { imagePicker.launch("image/*") }
        addButton(root, "Kopye tout non") { copyNames() }
        addButton(root, "Ekspòte TXT") { exportPicker.launch("inviter_names.txt") }
        addButton(root, "Ekspòte CSV") { csvPicker.launch("inviter_names.csv") }
        addButton(root, "Efase sèlman rezilta yo") {
            prefs.edit().remove(InviterAccessibilityService.KEY_NAMES)
                .putInt(InviterAccessibilityService.KEY_UNREADABLE, 0).apply()
            refresh()
        }

        results = TextView(this).apply {
            textSize = 15f
            setTextColor(0xFF172033.toInt())
            setPadding(14, 18, 14, 18)
            setBackgroundColor(0xFFFFFFFF.toInt())
            text = "Rezilta yo ap parèt la."
        }
        root.addView(results, LinearLayout.LayoutParams(-1, -2).apply { topMargin = 16 })
        root.addView(label("OCR otomatik la sèvi ak screenshot sèvis Accessibility Android la. Si Android oswa WhatsApp bloke kaptire ekran an, sèvis la kontinye eseye li tèks Accessibility la. Ou ka enpòte screenshot manyèlman tou."))
    }

    private fun label(value: String) = TextView(this).apply {
        text = value
        textSize = 14f
        setTextColor(0xFF344054.toInt())
        setPadding(4, 8, 4, 8)
    }

    private fun addButton(parent: LinearLayout, text: String, action: () -> Unit) {
        parent.addView(Button(this).apply {
            this.text = text
            isAllCaps = false
            setOnClickListener { action() }
        }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = 4; bottomMargin = 4 })
    }

    private fun currentDelay() = prefs.getLong(InviterAccessibilityService.KEY_SCROLL_DELAY, 1700L)
    private fun speedLabel() = when (currentDelay()) {
        900L -> "Rapid"
        2800L -> "Dousman"
        else -> "Nòmal"
    }

    private fun isAccessibilityEnabled(): Boolean {
        val expected = packageName + "/" + InviterAccessibilityService::class.java.name
        val enabled = Settings.Secure.getString(contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES).orEmpty()
        return enabled.split(':').any { it.equals(expected, true) }
    }

    private fun refresh() {
        val names = getNames()
        count.text = "Total non inik: " + names.size
        unreadable.text = "Antre ki pa lizib: " + prefs.getInt(InviterAccessibilityService.KEY_UNREADABLE, 0)
        results.text = if (names.isEmpty()) "Pa gen non ekstrè ankò." else
            names.mapIndexed { i, name -> (i + 1).toString() + ". " + name }.joinToString("\n")
        val running = prefs.getBoolean(InviterAccessibilityService.KEY_RUNNING, false)
        val detail = prefs.getString(InviterAccessibilityService.KEY_STATUS, "Pare").orEmpty()
        status.text = if (running) "Estati: Ap travay. " + detail else "Estati: " + detail
    }

    private fun getNames(): List<String> =
        prefs.getString(InviterAccessibilityService.KEY_NAMES, "").orEmpty()
            .lines().map { it.trim() }.filter { it.isNotEmpty() }.distinctBy { it.lowercase() }

    private fun copyNames() {
        val text = getNames().joinToString("\n")
        if (text.isBlank()) { toast("Pa gen non pou kopye."); return }
        val clipboard = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        clipboard.setPrimaryClip(ClipData.newPlainText("INVITER names", text))
        toast("Non yo kopye.")
    }

    private fun runOcr(uri: Uri) {
        try {
            val image = InputImage.fromFilePath(this, uri)
            val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
            recognizer.process(image)
                .addOnSuccessListener { visionText ->
                    val lines = visionText.textBlocks.flatMap { block -> block.lines.map { it.text.trim() } }
                    val found = LinkedHashSet<String>()
                    var unread = 0
                    for (i in lines.indices) {
                        if (!lines[i].contains("INVITER", true)) continue
                        val inline = clean(lines[i].replace(Regex("(?i)INVITER"), ""))
                        val candidate = when {
                            isName(inline) -> inline
                            isName(lines.getOrNull(i - 1).orEmpty()) -> lines[i - 1]
                            isName(lines.getOrNull(i + 1).orEmpty()) -> lines[i + 1]
                            else -> null
                        }
                        if (candidate != null) found.add(clean(candidate)) else unread++
                    }
                    mergeNames(found)
                    prefs.edit().putInt(InviterAccessibilityService.KEY_UNREADABLE,
                        prefs.getInt(InviterAccessibilityService.KEY_UNREADABLE, 0) + unread).apply()
                    refresh()
                    toast("OCR fini. " + found.size + " non jwenn.")
                }
                .addOnFailureListener { toast("OCR pa reyisi: " + it.localizedMessage) }
                .addOnCompleteListener { recognizer.close() }
        } catch (e: Exception) {
            toast("Pa kapab li foto a: " + e.localizedMessage)
        }
    }

    private fun mergeNames(newNames: Collection<String>) {
        val all = LinkedHashMap<String, String>()
        getNames().forEach { all.putIfAbsent(it.lowercase(), it) }
        newNames.forEach { name ->
            val cleanName = clean(name)
            if (isName(cleanName)) all.putIfAbsent(cleanName.lowercase(), cleanName)
        }
        prefs.edit().putString(InviterAccessibilityService.KEY_NAMES, all.values.joinToString("\n")).apply()
    }

    private fun clean(value: String) = value.replace(Regex("\\s+"), " ").trim()
    private fun isName(value: String) = value.length in 2..90 &&
        value.any { it.isLetter() } && !value.contains("INVITER", true) &&
        !value.equals("Invite", true)

    private fun writeExport(uri: Uri, csv: Boolean) {
        try {
            val names = getNames()
            val content = if (csv) "Name\n" + names.joinToString("\n") {
                "\"" + it.replace("\"", "\"\"") + "\""
            } else names.joinToString("\n")
            contentResolver.openOutputStream(uri)?.use { it.write(content.toByteArray(Charsets.UTF_8)) }
            toast("Ekspòtasyon fini.")
        } catch (e: Exception) {
            toast("Erè ekspòtasyon: " + e.localizedMessage)
        }
    }

    private fun toast(message: String) = Toast.makeText(this, message, Toast.LENGTH_LONG).show()
}
