package com.ewj.hd

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Bundle
import android.provider.OpenableColumns
import android.view.Gravity
import android.view.View
import android.widget.AdapterView
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.ScrollView
import android.widget.Spinner
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast
import java.io.File

/**
 * The launcher, the Android counterpart of the PC launcher (TRG Launcher 3.0, launcher/src/project.cpp):
 * Home with the game's title, the install status, Play and the import of the game's ZIP, and Settings
 * with the game's own options (display, graphics, language, cheats) and the touch layout.
 */
class LauncherActivity : Activity() {
    private val gameDir by lazy { EwjPaths.gameDir(this) }
    private val settingsFile by lazy { JimOptions.settingsFile(EwjPaths.appRoot(this)) }
    private val layoutPrefs by lazy { getSharedPreferences("pad_layout", Context.MODE_PRIVATE) }

    private lateinit var scroll: ScrollView
    private var onSettings = false

    // Home page
    private lateinit var statusTitle: TextView
    private lateinit var statusText: TextView
    private lateinit var statusCard: LinearLayout
    private lateinit var bar: ProgressBar
    private lateinit var importButton: Button
    private lateinit var playButton: Button
    private lateinit var exportButton: Button
    private var working = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        EwjPaths.migrateOldInstall(this)
        scroll = ScrollView(this).apply {
            isFillViewport = true
            setBackgroundColor(BACKGROUND)
        }
        setContentView(scroll)
        showHome()
    }

    override fun onResume() {
        super.onResume()
        if (!onSettings && ::statusTitle.isInitialized) refresh()
    }

    override fun onBackPressed() {
        if (onSettings) showHome() else super.onBackPressed()
    }

    // ---- Home ------------------------------------------------------------------------------------------

    private fun showHome() {
        onSettings = false
        val m = dp(16f).toInt()
        val column = column(m * 2, m)

        column.addView(text("Earthworm Jim HD Recompiled ${versionName()}", 22f, Color.WHITE, bold = true), wrap(center = true))
        column.addView(text("Groovy! The 16-bit classic, redrawn in HD", 14f, Color.LTGRAY), wrap(center = true))
        column.addView(text("Juego completo", 12f, Color.GRAY), wrap(center = true))

        statusCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(m, m, m, m)
            background = card(Color.argb(200, 20, 30, 50))
        }
        statusTitle = text("", 16f, Color.WHITE, bold = true)
        statusText = text("", 13f, Color.LTGRAY)
        bar = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply {
            max = 100
            visibility = View.GONE
        }
        statusCard.addView(statusTitle)
        statusCard.addView(statusText, wrap(top = m / 2))
        statusCard.addView(bar, wrap(top = m / 2))
        column.addView(statusCard, wrap(top = m, fill = true))

        playButton = button("JUGAR", big = true) {
            startActivity(Intent(this, GameActivity::class.java))
        }
        column.addView(playButton, wrap(top = m, fill = true))

        importButton = button("Importar ZIP del juego") { pickZip() }
        column.addView(importButton, wrap(top = m / 2, fill = true))

        val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        row.addView(button("Ajustes") { showSettings() }, wrap(right = m / 2))
        exportButton = button("Diagnóstico") {
            Toast.makeText(this, DiagnosticExport.export(this), Toast.LENGTH_LONG).show()
            refresh()
        }
        row.addView(exportButton, wrap(right = m / 2))
        row.addView(button("Discord") { openUrl(DISCORD_URL) })
        column.addView(row, wrap(top = m / 2))

        column.addView(
            text("Necesitas tu propia copia de Earthworm Jim HD (XBLA 1.0.0.11). Hecho por Gameloft para Interplay, 2010.",
                11f, Color.GRAY),
            wrap(top = m * 2, center = true),
        )

        scroll.removeAllViews()
        scroll.addView(column)
        refresh()
        CrashLog.lastSummary(this)?.let { statusText.text = "$it\n\n${statusText.text}" }
    }

    private fun refresh() {
        if (!::statusTitle.isInitialized) return
        val ready = GameImporter.isInstalled(gameDir)
        if (!working) {
            if (ready) {
                statusTitle.text = "Listo para jugar"
                statusTitle.setTextColor(ACCENT)
                statusText.text = "Juego instalado. Pulsa JUGAR."
            } else {
                statusTitle.text = "Faltan archivos del juego"
                statusTitle.setTextColor(AMBER)
                statusText.text = "Importa un ZIP con default.xex y los data*.dat " +
                    "(tu copia propia de Earthworm Jim HD, XBLA 1.0.0.11)."
            }
            // Written by the game's memory handler during the last run (SDK patch 0010), removed when a run starts.
            val fault = File(EwjPaths.appRoot(this), "last-fault.txt")
            val calls = File(EwjPaths.appRoot(this), "bogus-calls.txt")
            val extra = if (calls.isFile) "\n\n" + calls.readLines().take(8).joinToString("\n") else ""
            if (fault.isFile) statusText.text = "${statusText.text}\n\n${fault.readText().trim()}"
            statusText.text = "${statusText.text}$extra"
        }
        playButton.isEnabled = ready && !working
        exportButton.isEnabled = !working && DiagnosticExport.available(this).isNotEmpty()
        importButton.isEnabled = !working
    }

    private fun pickZip() {
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "application/zip"
            putExtra(Intent.EXTRA_MIME_TYPES, arrayOf("application/zip", "application/x-zip-compressed"))
        }
        startActivityForResult(intent, REQUEST_ZIP)
    }

    @Deprecated("Deprecated in Android, kept because it needs no extra libraries")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        val uri = data?.data
        if (requestCode == REQUEST_ZIP && resultCode == RESULT_OK && uri != null) startImport(uri)
    }

    private fun startImport(uri: Uri) {
        working = true
        bar.visibility = View.VISIBLE
        bar.progress = 0
        statusTitle.text = "Importando el ZIP…"
        statusTitle.setTextColor(Color.WHITE)
        statusText.text = ""
        refresh()
        val zipSize = sizeOf(uri)

        Thread({
            var lastPercent = -1
            try {
                val input = contentResolver.openInputStream(uri)
                    ?: throw IllegalStateException("No se pudo abrir el archivo")
                input.use {
                    GameImporter.importZip(it, zipSize, gameDir) { raw, total, entry ->
                        if (total > 0) {
                            val percent = (raw * 100 / total).toInt().coerceIn(0, 100)
                            if (percent != lastPercent) {
                                lastPercent = percent
                                runOnUiThread {
                                    bar.progress = percent
                                    statusText.text = "$percent %  ($entry)"
                                }
                            }
                        }
                    }
                }
                runOnUiThread { Toast.makeText(this, "Juego importado", Toast.LENGTH_SHORT).show() }
            } catch (e: Exception) {
                runOnUiThread { statusText.text = "No se pudo importar: ${e.message}" }
            } finally {
                runOnUiThread {
                    working = false
                    bar.visibility = View.GONE
                    refresh()
                }
            }
        }, "ewj-import").start()
    }

    private fun sizeOf(uri: Uri): Long =
        contentResolver.query(uri, arrayOf(OpenableColumns.SIZE), null, null, null)?.use {
            if (it.moveToFirst() && !it.isNull(0)) it.getLong(0) else -1L
        } ?: -1L

    // ---- Settings --------------------------------------------------------------------------------------

    private fun showSettings() {
        onSettings = true
        val m = dp(16f).toInt()
        val values = JimOptions.read(settingsFile)
        val column = column(m * 2, m)

        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        header.addView(text("Ajustes", 22f, Color.WHITE, bold = true),
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        header.addView(button("Volver") { showHome() })
        column.addView(header, wrap())

        column.addView(
            text("Se guardan en ${JimOptions.FILE_NAME}. Las opciones marcadas «pendiente» se guardan, " +
                "pero el juego en Android todavía no las aplica.", 12f, Color.LTGRAY),
            wrap(top = m / 2),
        )

        column.addView(section("Pantalla"), wrap(top = m))
        column.addView(toggleRow(JimOptions.frameCounter, values[JimOptions.frameCounter.key] == "true"), wrap(top = m / 2))

        column.addView(section("Gráficos"), wrap(top = m))
        column.addView(toggleRow(JimOptions.multisampling, values[JimOptions.multisampling.key] == "true"), wrap(top = m / 2))

        column.addView(section("Idioma"), wrap(top = m))
        column.addView(languageRow(values[JimOptions.LANGUAGE_KEY] ?: JimOptions.DEFAULT_LANGUAGE), wrap(top = m / 2))

        column.addView(section("Trucos"), wrap(top = m))
        column.addView(
            text("Los trucos se aplican en los niveles de plataformas y se pueden activar o desactivar antes " +
                "de pulsar JUGAR. Los logros se siguen desbloqueando con trucos activados.", 12f, Color.LTGRAY),
            wrap(top = m / 4),
        )
        for (cheat in JimOptions.cheats) {
            column.addView(toggleRow(cheat, values[cheat.key] == "true"), wrap(top = m / 2))
        }

        column.addView(section("Controles táctiles"), wrap(top = m))
        column.addView(
            text("Para mover los botones, pulsa el engranaje en la partida. Aquí puedes volver a las posiciones de fábrica.",
                12f, Color.LTGRAY),
            wrap(top = m / 4),
        )
        column.addView(button("Restablecer diseño de controles") {
            LayoutStore.save(layoutPrefs, LayoutStore.defaults())
            Toast.makeText(this, "Diseño de controles restablecido", Toast.LENGTH_SHORT).show()
        }, wrap(top = m / 2))

        scroll.removeAllViews()
        scroll.addView(column)
    }

    private fun toggleRow(option: JimOptions.Toggle, checked: Boolean): LinearLayout {
        val m = dp(8f).toInt()
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(m, m, m, m)
            background = card(Color.argb(160, 20, 30, 50))
        }
        val labels = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        labels.addView(text(option.title, 15f, Color.WHITE, bold = true))
        labels.addView(text(option.help, 12f, Color.LTGRAY))
        if (!option.applied) labels.addView(text("pendiente: el juego en Android todavía no lo aplica", 11f, AMBER))
        row.addView(labels, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        row.addView(Switch(this).apply {
            isChecked = checked
            setOnCheckedChangeListener { _, on -> save(option.key, on.toString()) }
        })
        return row
    }

    private fun languageRow(current: String): LinearLayout {
        val m = dp(8f).toInt()
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(m, m, m, m)
            background = card(Color.argb(160, 20, 30, 50))
        }
        row.addView(text("Idioma del juego", 15f, Color.WHITE, bold = true),
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        val names = JimOptions.languages.map { it.second }
        val spinner = Spinner(this)
        spinner.adapter = ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item, names)
        val start = JimOptions.languages.indexOfFirst { it.first == current }.coerceAtLeast(0)
        spinner.setSelection(start, false)
        spinner.onSelected { position ->
            val code = JimOptions.languages[position].first
            if (code != current) save(JimOptions.LANGUAGE_KEY, code)
        }
        row.addView(spinner)
        return row
    }

    private fun Spinner.onSelected(block: (Int) -> Unit) {
        onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(parent: AdapterView<*>?, view: View?, position: Int, id: Long) = block(position)
            override fun onNothingSelected(parent: AdapterView<*>?) {}
        }
    }

    private fun save(key: String, value: String) {
        try {
            JimOptions.update(settingsFile, mapOf(key to value))
        } catch (e: Exception) {
            Toast.makeText(this, "No se pudo guardar el ajuste: ${e.message}", Toast.LENGTH_LONG).show()
        }
    }

    // ---- Views -----------------------------------------------------------------------------------------

    private fun column(horizontalPadding: Int, verticalPadding: Int) = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(horizontalPadding, verticalPadding, horizontalPadding, verticalPadding)
    }

    private fun section(title: String) = text(title.uppercase(), 13f, ACCENT, bold = true)

    private fun text(s: String, size: Float, color: Int, bold: Boolean = false) = TextView(this).apply {
        text = s
        textSize = size
        setTextColor(color)
        if (bold) setTypeface(typeface, android.graphics.Typeface.BOLD)
    }

    private fun button(label: String, big: Boolean = false, onClick: () -> Unit) = Button(this).apply {
        text = label
        isAllCaps = false
        if (big) {
            textSize = 20f
            setTextColor(Color.BLACK)
            background = card(ACCENT)
        }
        setOnClickListener { onClick() }
    }

    private fun card(color: Int) = GradientDrawable().apply {
        setColor(color)
        cornerRadius = dp(12f)
    }

    /** Width fills the column when [fill] is set; [center] centres a text line. */
    private fun wrap(top: Int = 0, right: Int = 0, center: Boolean = false, fill: Boolean = false) =
        LinearLayout.LayoutParams(
            if (fill) LinearLayout.LayoutParams.MATCH_PARENT else LinearLayout.LayoutParams.WRAP_CONTENT,
            LinearLayout.LayoutParams.WRAP_CONTENT,
        ).apply {
            topMargin = top
            rightMargin = right
            if (center) gravity = Gravity.CENTER_HORIZONTAL
        }

    private fun openUrl(url: String) {
        startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
    }

    private fun versionName(): String = try {
        packageManager.getPackageInfo(packageName, 0).versionName ?: ""
    } catch (e: Exception) {
        ""
    }

    companion object {
        private const val REQUEST_ZIP = 1001
        private const val DISCORD_URL = "https://discord.gg/8eakYSvBZS"
        private val BACKGROUND = Color.rgb(8, 14, 26)
        private val ACCENT = Color.rgb(140, 204, 56)
        private val AMBER = Color.rgb(255, 184, 64)
    }
}
