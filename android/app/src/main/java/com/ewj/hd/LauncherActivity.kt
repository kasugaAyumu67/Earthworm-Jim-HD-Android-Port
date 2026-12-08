package com.ewj.hd

import android.app.Activity
import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.provider.OpenableColumns
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import java.io.File

/**
 * Start screen: import the game from a ZIP chosen with the system file picker
 * (no storage permission needed), then press Jugar.
 */
class LauncherActivity : Activity() {
    private val gameDir by lazy { EwjPaths.gameDir(this) }
    private lateinit var status: TextView
    private lateinit var bar: ProgressBar
    private lateinit var importButton: Button
    private lateinit var playButton: Button
    private lateinit var exportButton: Button
    private var working = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        EwjPaths.migrateOldInstall(this)
        val m = dp(16f).toInt()

        status = TextView(this).apply {
            setTextColor(Color.WHITE)
            textSize = 16f
            gravity = Gravity.CENTER
        }
        bar = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply {
            max = 100
            visibility = View.GONE
        }
        importButton = Button(this).apply {
            text = "Importar ZIP del juego"
            isAllCaps = false
            setOnClickListener { pickZip() }
        }
        playButton = Button(this).apply {
            text = "Jugar"
            isAllCaps = false
            setOnClickListener {
                startActivity(Intent(this@LauncherActivity, GameActivity::class.java))
            }
        }

        exportButton = Button(this).apply {
            text = "Exportar diagnóstico"
            isAllCaps = false
            setOnClickListener { Toast.makeText(this@LauncherActivity, DiagnosticExport.export(this@LauncherActivity), Toast.LENGTH_LONG).show(); refresh() }
        }

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setBackgroundColor(Color.BLACK)
            setPadding(m * 2, m, m * 2, m)
            addView(TextView(this@LauncherActivity).apply {
                text = "Earthworm Jim HD"
                setTextColor(Color.WHITE)
                textSize = 22f
                gravity = Gravity.CENTER
            })
            // The full game is the only edition: the Trial option is gone (the license is forced in libmain.so).
            addView(TextView(this@LauncherActivity).apply {
                text = "Juego completo"
                setTextColor(Color.LTGRAY)
                textSize = 13f
                gravity = Gravity.CENTER
            })
            addView(status, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = m; bottomMargin = m })
            addView(bar, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT))
            addView(importButton, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = m })
            addView(playButton, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = m / 2 })
            addView(exportButton, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = m / 2 })
        }
        // The buttons can fall below the screen in landscape with the diagnostics text: scroll instead of cutting them.
        setContentView(ScrollView(this).apply {
            isFillViewport = true
            addView(root)
        })
        refresh()
        CrashLog.lastSummary(this)?.let { status.text = "$it\n\n${status.text}" }
    }

    private fun refresh() {
        val ready = GameImporter.isInstalled(gameDir)
        if (!working) {
            val base = if (ready) "Juego instalado. Pulsa Jugar." else
                "Falta el juego. Importa un ZIP con default.xex y los data*.dat " +
                    "(tu copia propia de Earthworm Jim HD, XBLA 1.0.0.11)."
            // Written by the game's memory handler during the last run (SDK patch 0010), removed when a run starts.
            val fault = File(EwjPaths.appRoot(this), "last-fault.txt")
            val calls = File(EwjPaths.appRoot(this), "bogus-calls.txt")
            val extra = if (calls.isFile) "\n\n" + calls.readLines().take(8).joinToString("\n") else ""
            status.text = (if (fault.isFile) "$base\n\n${fault.readText().trim()}" else base) + extra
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
        status.text = "Importando el ZIP…"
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
                                    status.text = "Importando… $percent %  ($entry)"
                                }
                            }
                        }
                    }
                }
                runOnUiThread {
                    Toast.makeText(this, "Juego importado", Toast.LENGTH_SHORT).show()
                }
            } catch (e: Exception) {
                runOnUiThread {
                    status.text = "No se pudo importar: ${e.message}"
                }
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

    companion object {
        private const val REQUEST_ZIP = 1001
    }
}
