
package com.epm.inviterextractor

import android.app.Activity
import android.graphics.Typeface
import android.net.Uri
import android.os.Bundle
import android.view.Gravity
import android.view.ViewGroup
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.ScrollView
import android.widget.TextView
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.Text
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import java.util.Locale

class MainActivity : ComponentActivity() {

    private lateinit var resultView: TextView
    private lateinit var statusView: TextView
    private lateinit var countView: TextView
    private lateinit var progress: ProgressBar

    private val extracted = linkedMapOf<String, String>()
    private val unreadable = mutableListOf<String>()

    private var processedImages = 0
    private var pendingImages = 0
    private var imageQueue: List<Uri> = emptyList()
    private var nextImageIndex = 0

    private val imagePicker =
        registerForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->

            if (uris.isNullOrEmpty()) return@registerForActivityResult

            extracted.clear()
            unreadable.clear()

            processedImages = 0
            pendingImages = uris.size
            imageQueue = uris
            nextImageIndex = 0

            countView.text = "Non inik: 0"
            resultView.text = ""
            statusView.text = "Analiz ap kòmanse..."
            progress.visibility = ProgressBar.VISIBLE

            processNextImage()
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(28, 32, 28, 24)
            layoutParams = ViewGroup.LayoutParams(-1, -1)
        }

        val title = TextView(this).apply {
            text = "WhatsApp INVITER Extractor"
            textSize = 23f
            setTypeface(null, Typeface.BOLD)
        }

        root.addView(title)

        val subtitle = TextView(this).apply {
            text = "Chwazi screenshot WhatsApp yo. Aplikasyon an ap chèche non ki asosye ak INVITER."
            textSize = 14f
            setPadding(0, 12, 0, 18)
        }

        root.addView(subtitle)

        val chooseButton = Button(this).apply {
            text = "CHWAZI SCREENSHOT YO"
            setOnClickListener {
                imagePicker.launch(arrayOf("image/*"))
            }
        }

        root.addView(chooseButton, matchWrap())

        statusView = TextView(this).apply {
            text = "Pare pou analize."
            textSize = 14f
            setPadding(0, 14, 0, 4)
        }

        root.addView(statusView)

        progress = ProgressBar(this).apply {
            visibility = ProgressBar.GONE
        }

        root.addView(progress)

        countView = TextView(this).apply {
            text = "Non inik: 0"
            textSize = 16f
            setTypeface(null, Typeface.BOLD)
            setPadding(0, 12, 0, 8)
        }

        root.addView(countView)

        val scroll = ScrollView(this)

        resultView = TextView(this).apply {
            textSize = 15f
            setTextIsSelectable(true)
            setPadding(12, 12, 12, 12)
            text = "Rezilta yo ap parèt isit la."
        }

        scroll.addView(resultView)
        root.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))

        val actions = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
        }

        val copyButton = Button(this).apply {
            text = "KOPYE LIS LA"

            setOnClickListener {
                val text = buildOutput()

                val clipboard =
                    getSystemService(Activity.CLIPBOARD_SERVICE) as android.content.ClipboardManager

                clipboard.setPrimaryClip(
                    android.content.ClipData.newPlainText("INVITER names", text)
                )

                statusView.text =
                    "Lis la kopye. Ou ka kole li nan Excel oswa Google Sheets."
            }
        }

        val clearButton = Button(this).apply {
            text = "NETWAYE"

            setOnClickListener {
                extracted.clear()
                unreadable.clear()
                processedImages = 0
                pendingImages = 0
                imageQueue = emptyList()
                nextImageIndex = 0

                resultView.text = "Rezilta yo ap parèt isit la."
                countView.text = "Non inik: 0"
                statusView.text = "Pare pou analize."
                progress.visibility = ProgressBar.GONE
            }
        }

        actions.addView(copyButton, LinearLayout.LayoutParams(0, -2, 1f))
        actions.addView(clearButton, LinearLayout.LayoutParams(0, -2, 1f))

        root.addView(actions)

        setContentView(root)
    }

    private fun matchWrap() =
        LinearLayout.LayoutParams(-1, -2)

    private fun processNextImage() {

        if (nextImageIndex >= imageQueue.size) return

        val imageNumber = nextImageIndex + 1
        val uri = imageQueue[nextImageIndex]

        nextImageIndex++

        analyzeImage(uri, imageNumber)
    }

    private fun analyzeImage(uri: Uri, imageNumber: Int) {

        try {
            val image = InputImage.fromFilePath(this, uri)

            val recognizer =
                TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)

            recognizer.process(image)

                .addOnSuccessListener { visionText ->

                    processRecognizedText(visionText, imageNumber)

                    processedImages++
                    finishOneImage()

                    recognizer.close()
                }

                .addOnFailureListener { error ->

                    unreadable.add(
                        "Imaj $imageNumber: OCR pa t kapab li imaj la (${error.localizedMessage ?: "erè"})."
                    )

                    processedImages++
                    finishOneImage()

                    recognizer.close()
                }

        } catch (e: Exception) {

            unreadable.add(
                "Imaj $imageNumber: fichye a pa t kapab louvri."
            )

            processedImages++
            finishOneImage()
        }
    }

    private data class OcrLine(
        val text: String,
        val box: android.graphics.Rect
    )

    private fun processRecognizedText(
        visionText: Text,
        imageNumber: Int
    ) {

        val lines = mutableListOf<OcrLine>()

        for (block in visionText.textBlocks) {
            for (line in block.lines) {

                val box = line.boundingBox ?: continue

                lines.add(
                    OcrLine(line.text.trim(), box)
                )
            }
        }

        val ordered = lines.sortedWith(
            compareBy<OcrLine> { it.box.centerY() }
                .thenBy { it.box.left }
        )

        val inviterLines = ordered.filter {
            Regex("\\bINVITER\\b", RegexOption.IGNORE_CASE)
                .containsMatchIn(it.text)
        }

        if (inviterLines.isEmpty()) return

        for (statusLine in inviterLines) {

            val remainder = statusLine.text
                .replace(
                    Regex("\\bINVITER\\b", RegexOption.IGNORE_CASE),
                    " "
                )
                .replace(
                    Regex("[|•·,:;\\-]+"),
                    " "
                )
                .replace(
                    Regex("\\s+"),
                    " "
                )
                .trim()

            val candidate = if (remainder.isNotBlank()) {

                remainder

            } else {

                val nearby = ordered

                    .filter {
                        it !== statusLine &&
                            !Regex(
                                "\\bINVITER\\b",
                                RegexOption.IGNORE_CASE
                            ).containsMatchIn(it.text)
                    }

                    .map {
                        it to kotlin.math.abs(
                            it.box.centerY() - statusLine.box.centerY()
                        )
                    }

                    .filter { (line, dy) ->
                        dy.toDouble() <= maxOf(
                            35.0,
                            statusLine.box.height() * 0.9
                        ) && looksLikeName(line.text)
                    }

                    .minByOrNull { (_, dy) -> dy }

                    ?.first
                    ?.text

                nearby.orEmpty()
            }

            if (candidate.isBlank() || !looksLikeName(candidate)) {

                unreadable.add(
                    "Imaj $imageNumber: yon etikèt INVITER parèt, men non an pa ase klè pou konfime."
                )

                continue
            }

            val cleaned = candidate.trim()
                .replace(Regex("\\s+"), " ")

            val key = cleaned.lowercase(Locale.ROOT)

            if (!extracted.containsKey(key)) {
                extracted[key] = cleaned
            }
        }
    }

    private fun looksLikeName(value: String): Boolean {

        val text = value.trim()

        if (text.length < 2 || text.length > 90) return false

        if (text.contains("http", ignoreCase = true)) return false

        if (Regex("^[0-9+() .-]+$").matches(text)) return false

        if (
            Regex(
                "^(INVITER|ONLINE|OFFLINE|SEARCH|CONTACTS?)$",
                RegexOption.IGNORE_CASE
            ).matches(text)
        ) return false

        return text.any { it.isLetter() }
    }

    private fun finishOneImage() {

        pendingImages--

        if (pendingImages > 0) {

            statusView.text =
                "Analiz fini pou $processedImages imaj. Rès: $pendingImages"

            processNextImage()
            return
        }

        progress.visibility = ProgressBar.GONE

        countView.text = "Non inik: ${extracted.size}"

        statusView.text =
            "Analiz fini. Imaj trete: $processedImages"

        resultView.text = buildOutput()
    }

    private fun buildOutput(): String {

        val names = extracted.values.toList()

        val unreadableText =
            if (unreadable.isEmpty()) {
                "UNREADABLE ENTRIES: NONE"
            } else {
                "UNREADABLE ENTRIES\n" +
                    unreadable.joinToString("\n")
            }

        return buildString {

            append("EXTRACTED NAMES\n\n")

            append(names.joinToString("\n"))

            append("\n\nTOTAL UNIQUE NAMES: ${names.size}\n\n")

            append(unreadableText)
        }
    }
}
