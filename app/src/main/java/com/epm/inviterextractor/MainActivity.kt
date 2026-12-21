package com.epm.inviterextractor

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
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
    private val prefs by lazy { getSharedPreferences(InviterAccessibilityService.PREFS, MODE_PRIVATE) }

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
        refresh()
    }

    private fun buildScreen() {
        val scroll = ScrollView(this)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(24, 28, 24, 28)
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
        root.addView(label("Ekstrè non ki gen etikèt INVITER. Rezilta yo rete sou telefòn ou."))
        root.addView(label("Live Extraction mande pèmisyon Accessibility. Aktive sèvis la sèlman lè ou vle analize lis WhatsApp la."))
        status = label("Estati: Pare")
        root.addView(status)
        count = label("Total non inik: 0")
        root.addView(count)

        addButton(root, "1. Aktive sèvis Live Extraction") {
            startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
        }
        addButton(root, "Start Live Extraction") {
            if (!isAccessibilityEnabled()) {
                toast("Tanpri aktive sèvis la anvan.")
                startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
            } else {
                prefs.edit().putBoolean(InviterAccessibilityService.KEY_RUNNING, true)
                    .putInt(InviterAccessibilityService.KEY_END_ATTEMPTS, 0).apply()
                toast("Live Extraction aktive. Ale sou lis INVITER la nan WhatsApp.")
                refresh()
            }
        }
        addButton(root, "Pause") {
            prefs.edit().putBoolean(InviterAccessibilityService.KEY_RUNNING, false).apply()
            refresh()
        }
        addButton(root, "Resume") {
            if (isAccessibilityEnabled()) {
                prefs.edit().putBoolean(InviterAccessibilityService.KEY_RUNNING, true).apply()
                refresh()
            } else toast("Aktive sèvis Accessibility la dabò.")
        }
        addButton(root, "Stop") {
            prefs.edit().putBoolean(InviterAccessibilityService.KEY_RUNNING, false).apply()
            refresh()
        }
        addButton(root, "Ekstrè apati foto / Screenshot") { imagePicker.launch("image/*") }
        addButton(root, "Kopye tout non") { copyNames() }
        addButton(root, "Ekspòte TXT") { exportPicker.launch("inviter_names.txt") }
        addButton(root, "Ekspòte CSV") { csvPicker.launch("inviter_names.csv") }
        addButton(root, "Efase rezilta yo") {
            prefs.edit().remove(InviterAccessibilityService.KEY_NAMES).apply()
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
        root.addView(label("WhatsApp ka pa bay tout tèks yo atravè Accessibility. Si sa rive, sèvi ak Screenshot OCR."))
    }

    private fun label(value: String) = TextView(this).apply {
        text = value
        textSize = 15f
        setTextColor(0xFF344054.toInt())
        setPadding(4, 9, 4, 9)
    }

    private fun addButton(parent: LinearLayout, text: String, action: () -> Unit) {
        parent.addView(Button(this).apply {
            this.text = text
            isAllCaps = false
            setOnClickListener { action() }
        }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = 5; bottomMargin = 5 })
    }

    private fun isAccessibilityEnabled(): Boolean {
        val expected = packageName + "/" + InviterAccessibilityService::class.java.name
        val enabled = Settings.Secure.getString(contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES).orEmpty()
        return enabled.split(':').any { it.equals(expected, true) }
    }

    private fun refresh() {
        val names = getNames()
        count.text = "Total non inik: " + names.size
        results.text = if (names.isEmpty()) "Pa gen non ekstrè ankò." else names.joinToString("\n")
        status.text = if (prefs.getBoolean(InviterAccessibilityService.KEY_RUNNING, false))
            "Estati: Live Extraction aktif. Louvri lis INVITER la nan WhatsApp."
        else "Estati: An poz / Pare"
    }

    private fun getNames(): List<String> =
        prefs.getString(InviterAccessibilityService.KEY_NAMES, "").orEmpty()
            .split("\n").map { it.trim() }.filter { it.isNotEmpty() }.distinct()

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
                    for (i in lines.indices) {
                        val line = lines[i]
                        if (!line.contains("INVITER", true)) continue
                        val same = line.replace(Regex("(?i)INVITER"), "").trim(' ', '-', ':', '|', '•')
                        val candidate = when {
                            same.length >= 2 -> same
                            i > 0 -> lines[i - 1]
                            i + 1 < lines.size -> lines[i + 1]
                            else -> ""
                        }
                        if (candidate.length in 2..90 && candidate.any { it.isLetter() }) found.add(candidate)
                    }
                    mergeNames(found)
                    refresh()
                    toast("OCR fini. " + found.size + " non detekte.")
                }
                .addOnFailureListener { toast("OCR pa reyisi: " + it.localizedMessage) }
                .addOnCompleteListener { recognizer.close() }
        } catch (e: Exception) {
            toast("Pa kapab li foto a: " + e.localizedMessage)
        }
    }

    private fun mergeNames(newNames: Collection<String>) {
        val all = LinkedHashSet<String>()
        getNames().forEach { all.add(it) }
        newNames.map { it.replace(Regex("\\s+"), " ").trim() }
            .filter { it.isNotBlank() }.forEach { all.add(it) }
        prefs.edit().putString(InviterAccessibilityService.KEY_NAMES, all.joinToString("\n")).apply()
    }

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
