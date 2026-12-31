package com.example.tokopedialinkanalyzer

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.view.Gravity
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.Executors

class MainActivity : Activity() {
    private val executor = Executors.newSingleThreadExecutor()
    private lateinit var status: TextView
    private lateinit var enterFrom: TextView
    private lateinit var trafficSource: TextView
    private lateinit var ugBtm: TextView
    private lateinit var sourceUrl: TextView
    private var currentInput: String? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        buildUi()
        handleIntent(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIntent(intent)
    }

    private fun buildUi() {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(24, 28, 24, 24)
            gravity = Gravity.TOP
        }
        root.addView(TextView(this).apply {
            text = "TOKOPEDIA LINK ANALYZER"
            textSize = 21f
            setPadding(0, 0, 0, 20)
        })
        status = TextView(this).apply {
            text = "Bagikan link TikTok ke aplikasi ini."
            textSize = 14f
            setPadding(0, 0, 0, 18)
        }
        sourceUrl = TextView(this).apply {
            textSize = 12f
            setPadding(0, 0, 0, 18)
        }
        enterFrom = resultView("enter_from")
        trafficSource = resultView("traffic_source")
        ugBtm = resultView("ug_btm")
        root.addView(status)
        root.addView(sourceUrl)
        root.addView(enterFrom)
        root.addView(trafficSource)
        root.addView(ugBtm)
        root.addView(Button(this).apply {
            text = "ANALISIS ULANG"
            setOnClickListener { currentInput?.let { analyze(it) } }
        })
        root.addView(Button(this).apply {
            text = "SALIN HASIL"
            setOnClickListener {
                val output = "enter_from: ${valueOf(enterFrom)}\n" +
                    "traffic_source: ${valueOf(trafficSource)}\nug_btm: ${valueOf(ugBtm)}"
                val clipboard = getSystemService(CLIPBOARD_SERVICE) as android.content.ClipboardManager
                clipboard.setPrimaryClip(android.content.ClipData.newPlainText("Hasil analisis", output))
                status.text = "Hasil disalin."
            }
        })
        setContentView(ScrollView(this).apply { addView(root) })
    }

    private fun resultView(label: String) = TextView(this).apply {
        text = "$label: -"
        textSize = 17f
        setPadding(0, 12, 0, 12)
    }

    private fun valueOf(view: TextView): String = view.text.toString().substringAfter(": ", "-")

    private fun handleIntent(intent: Intent?) {
        val raw = when (intent?.action) {
            Intent.ACTION_SEND -> intent.getStringExtra(Intent.EXTRA_TEXT)
            Intent.ACTION_VIEW -> intent.dataString
            else -> null
        }
        if (!raw.isNullOrBlank()) {
            val link = Regex("https?://[^\\s<>\\\"']+", RegexOption.IGNORE_CASE)
                .find(raw)?.value?.trimEnd('.', ',', ')', ']', '}', '!')
            if (link != null) analyze(link) else status.text = "URL tidak ditemukan."
        }
    }

    private data class Extracted(
        var enterFrom: String? = null,
        var trafficSource: String? = null,
        var ugBtm: String? = null
    ) {
        fun merge(other: Extracted) {
            if (enterFrom == null) enterFrom = other.enterFrom
            if (trafficSource == null) trafficSource = other.trafficSource
            if (ugBtm == null) ugBtm = other.ugBtm
        }
    }

    private fun analyze(input: String) {
        currentInput = input
        status.text = "Memproses URL..."
        sourceUrl.text = "Link diterima: $input"
        enterFrom.text = "enter_from: -"
        trafficSource.text = "traffic_source: -"
        ugBtm.text = "ug_btm: -"
        executor.execute {
            try {
                val urls = resolveChain(input)
                val checked = urls.toMutableSet()
                val queue = urls.toMutableList()
                while (queue.isNotEmpty() && checked.size < 30) {
                    val candidate = queue.removeAt(0)
                    val embedded = findEmbeddedUrls(candidate)
                    for (inner in embedded) if (checked.add(inner)) queue.add(inner)
                }
                val result = Extracted()
                checked.forEach { result.merge(extract(it)) }
                runOnUiThread {
                    enterFrom.text = "enter_from: ${result.enterFrom ?: "Tidak ditemukan"}"
                    trafficSource.text = "traffic_source: ${result.trafficSource ?: "Tidak ditemukan"}"
                    ugBtm.text = "ug_btm: ${result.ugBtm ?: "Tidak ditemukan"}"
                    status.text = "Selesai. URL diperiksa: ${checked.size}"
                }
            } catch (e: Exception) {
                runOnUiThread { status.text = "Gagal memproses URL: ${e.message ?: "kesalahan jaringan"}" }
            }
        }
    }

    private fun extract(link: String): Extracted {
        val out = Extracted()
        val uri = runCatching { Uri.parse(link) }.getOrNull() ?: return out
        val ec = uri.getQueryParameter("ec_search_share_params")
        if (!ec.isNullOrBlank()) out.enterFrom = jsonField(ec, "enter_from") ?: jsonField(Uri.decode(ec), "enter_from")
        val track = uri.getQueryParameter("trackParams")
        if (!track.isNullOrBlank()) out.trafficSource = jsonField(track, "traffic_source") ?: jsonField(Uri.decode(track), "traffic_source")
        out.ugBtm = uri.getQueryParameter("ug_btm")?.takeIf { it.isNotBlank() }
        return out
    }

    private fun jsonField(raw: String, key: String): String? = runCatching {
        JSONObject(raw).opt(key)?.toString()?.takeIf { it.isNotBlank() && it != "null" }
    }.getOrNull()

    private fun findEmbeddedUrls(link: String): List<String> {
        val found = mutableListOf<String>()
        val uri = runCatching { Uri.parse(link) }.getOrNull() ?: return found
        for (name in uri.queryParameterNames) {
            val value = uri.getQueryParameter(name) ?: continue
            if (value.startsWith("http://") || value.startsWith("https://")) found.add(value)
            else if (value.contains("%3A%2F%2F", ignoreCase = true)) {
                val decoded = Uri.decode(value)
                Regex("https?://[^\\s<>\\\"']+", RegexOption.IGNORE_CASE).find(decoded)?.value?.let { found.add(it) }
            }
        }
        return found
    }

    private fun resolveChain(start: String): MutableList<String> {
        val visited = linkedSetOf<String>()
        var current = start
        repeat(12) {
            if (!visited.add(current)) return visited.toMutableList()
            val connection = URL(current).openConnection() as HttpURLConnection
            try {
                connection.instanceFollowRedirects = false
                connection.connectTimeout = 15000
                connection.readTimeout = 15000
                connection.requestMethod = "GET"
                connection.setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 Chrome/120 Mobile Safari/537.36")
                connection.setRequestProperty("Accept", "text/html,application/xhtml+xml,*/*")
                val code = connection.responseCode
                val location = connection.getHeaderField("Location")
                if (code in listOf(301, 302, 303, 307, 308) && !location.isNullOrBlank()) {
                    current = URL(URL(current), location).toString()
                } else return visited.toMutableList()
            } finally {
                connection.disconnect()
            }
        }
        return visited.toMutableList()
    }
}
