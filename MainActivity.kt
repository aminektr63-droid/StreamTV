package com.amine.streamtv

import android.content.Intent
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.inputmethod.EditorInfo
import android.widget.Button
import android.widget.EditText
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit

class MainActivity : AppCompatActivity() {
    private val client = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .followRedirects(true).followSslRedirects(true).build()

    private var all = listOf<Channel>()
    private var filtered = listOf<Channel>()

    // mode: 0 = category, 1 = country, 2 = playlist group
    private var mode = 0
    private var selCat: String? = null
    private var selCountry: String? = null
    private var selGroup: String? = null
    private var showAll = false

    private lateinit var urlInput: EditText
    private lateinit var searchInput: EditText
    private lateinit var status: TextView
    private lateinit var modeButtons: List<Button>
    private lateinit var leftAdapter: SimpleAdapter<Pair<String?, Int>>
    private lateinit var channelAdapter: SimpleAdapter<Channel>

    private fun key(m: Int, c: Channel) = when (m) { 0 -> c.category; 1 -> c.country; else -> c.group }
    private fun sel(m: Int) = when (m) { 0 -> selCat; 1 -> selCountry; else -> selGroup }
    private fun setSel(m: Int, v: String?) { when (m) { 0 -> selCat = v; 1 -> selCountry = v; else -> selGroup = v } }

    // skip = which dimension to ignore (so its own list shows counts for the other filters)
    private fun passes(c: Channel, skip: Int) =
        (skip == 0 || selCat == null || c.category == selCat) &&
        (skip == 1 || selCountry == null || c.country == selCountry) &&
        (skip == 2 || selGroup == null || c.group == selGroup)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
        urlInput = findViewById(R.id.urlInput)
        searchInput = findViewById(R.id.searchInput)
        status = findViewById(R.id.status)
        modeButtons = listOf(R.id.modeCat, R.id.modeCountry, R.id.modeGroup).map { findViewById<Button>(it) }

        leftAdapter = SimpleAdapter(
            emptyList(),
            { (k, c) -> (if (k != null && k == sel(mode)) "● " else "") + (k ?: "All") + " ($c)" }
        ) { _, (k, _) ->
            setSel(mode, k)
            showAll = (k == null)
            refreshAll()
        }
        channelAdapter = SimpleAdapter(emptyList(), { it.name }) { pos, _ ->
            Repo.channels = filtered
            Repo.index = pos
            startActivity(Intent(this, PlayerActivity::class.java))
        }
        findViewById<RecyclerView>(R.id.groups).apply {
            layoutManager = LinearLayoutManager(this@MainActivity); adapter = leftAdapter
        }
        findViewById<RecyclerView>(R.id.channels).apply {
            layoutManager = LinearLayoutManager(this@MainActivity); adapter = channelAdapter
        }

        modeButtons.forEachIndexed { i, b ->
            b.setOnClickListener { mode = i; refreshAll() }
        }
        findViewById<Button>(R.id.loadBtn).setOnClickListener { load() }
        urlInput.setOnEditorActionListener { _, id, _ ->
            if (id == EditorInfo.IME_ACTION_GO || id == EditorInfo.IME_ACTION_DONE) { load(); true } else false
        }
        searchInput.addTextChangedListener(object : TextWatcher {
            override fun afterTextChanged(s: Editable?) { refreshChannels() }
            override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
        })

        val saved = getSharedPreferences("app", MODE_PRIVATE).getString("url", "") ?: ""
        if (saved.isNotBlank()) { urlInput.setText(saved); load() }
        refreshAll()
    }

    private fun load() {
        val url = urlInput.text.toString().trim()
        if (url.isEmpty()) { status.text = "Paste a link first"; return }
        getSharedPreferences("app", MODE_PRIVATE).edit().putString("url", url).apply()
        status.text = "Loading…"
        Thread {
            try {
                val req = Request.Builder().url(url)
                    .header("User-Agent", "Mozilla/5.0 (Linux; Android TV) StreamTV").build()
                val body = client.newCall(req).execute().use {
                    if (!it.isSuccessful) throw Exception("HTTP ${it.code}")
                    it.body?.string() ?: ""
                }
                val parsed = if (M3u.isPlaylist(body)) M3u.parse(body) else null
                runOnUiThread {
                    if (parsed != null) {
                        all = parsed
                        selCat = null; selCountry = null; selGroup = null; showAll = false
                        refreshAll()
                    } else {
                        // Not a channel list: treat the link as a single live stream
                        Repo.channels = listOf(Channel("Live stream", url, ""))
                        Repo.index = 0
                        status.text = "Playing single stream"
                        startActivity(Intent(this, PlayerActivity::class.java))
                    }
                }
            } catch (e: Exception) {
                runOnUiThread { status.text = "Could not load: ${e.message}" }
            }
        }.start()
    }

    private fun refreshAll() {
        modeButtons.forEachIndexed { i, b -> b.alpha = if (i == mode) 1f else 0.55f }
        val base = all.filter { passes(it, mode) }
        val counts: List<Pair<String, Int>> = base.groupingBy { key(mode, it) }.eachCount().toList()
        val sorted: List<Pair<String, Int>> = when (mode) {
            0 -> counts.sortedBy { val i = Classifier.categoryOrder.indexOf(it.first); if (i < 0) 99 else i }
            1 -> counts.sortedWith(
                compareBy<Pair<String, Int>>({ it.first == Classifier.OTHER_COUNTRY }, { -it.second }, { it.first })
            )
            else -> counts.sortedBy { it.first }
        }
        val left = listOf<Pair<String?, Int>>(Pair(null, base.size)) + sorted.map { Pair<String?, Int>(it.first, it.second) }
        leftAdapter.update(left)
        refreshChannels()
    }

    private fun refreshChannels() {
        val q = searchInput.text.toString().trim()
        val any = selCat != null || selCountry != null || selGroup != null || q.isNotEmpty() || showAll
        filtered = if (!any) emptyList()
        else all.filter { passes(it, -1) && (q.isEmpty() || it.name.contains(q, true)) }
        channelAdapter.update(filtered)

        status.text = when {
            all.isEmpty() -> status.text
            !any -> "${all.size} channels loaded · pick a category or country, or search"
            else -> {
                val parts = listOfNotNull(selCat, selCountry, selGroup)
                (if (parts.isEmpty()) "All" else parts.joinToString(" › ")) + " · ${filtered.size} channels"
            }
        }
    }
}
