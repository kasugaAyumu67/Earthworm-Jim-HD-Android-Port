package com.ewj.hd

import android.app.Activity
import android.app.AlertDialog
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.view.Gravity
import android.view.SurfaceHolder
import android.view.SurfaceView
import android.view.View
import android.view.WindowInsets
import android.view.WindowInsetsController
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.Toast
import java.io.File

class MainActivity : Activity() {
    private lateinit var pad: TouchControls

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        hideSystemBars()
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        if (!hasVulkan11()) {
            AlertDialog.Builder(this)
                .setTitle("GPU no compatible")
                .setMessage("Earthworm Jim HD necesita Vulkan 1.1 o superior (por ejemplo Mali-G52 o más reciente).")
                .setPositiveButton("Salir") { _, _ -> finish() }
                .setCancelable(false)
                .show()
        }

        val root = FrameLayout(this).apply { setBackgroundColor(Color.BLACK) }

        // The game is always 16:9 and centered. The side bars are free for controls.
        val frame = AspectFrame(this, 16f / 9f)
        frame.addView(
            SurfaceView(this).apply { holder.addCallback(GameCallback()) },
            matchParent()
        )
        root.addView(frame, matchParent())

        // Touch layer over the whole screen, so controls can sit in the bars.
        pad = TouchControls(this) { buttons, lx, ly -> NativeBridge.pad(buttons, lx, ly) }
        root.addView(pad, matchParent())

        val editor = EditorPanel(this, pad).apply { visibility = View.GONE }
        val m = dp(8f).toInt()
        root.addView(
            editor,
            FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT,
                FrameLayout.LayoutParams.WRAP_CONTENT,
                Gravity.TOP or Gravity.START
            ).apply {
                topMargin = m
                leftMargin = m
            }
        )
        pad.onEditingChanged = { on -> editor.visibility = if (on) View.VISIBLE else View.GONE }

        setContentView(root)
    }

    override fun onBackPressed() {
        if (pad.editing) pad.editing = false else super.onBackPressed()
    }

    private fun matchParent() = FrameLayout.LayoutParams(
        FrameLayout.LayoutParams.MATCH_PARENT,
        FrameLayout.LayoutParams.MATCH_PARENT
    )

    private fun hasVulkan11(): Boolean =
        packageManager.systemAvailableFeatures
            .firstOrNull { it.name == "android.hardware.vulkan.version" }
            ?.let { it.version >= 0x401000 } ?: false

    @Suppress("DEPRECATION")
    private fun hideSystemBars() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            window.attributes = window.attributes.apply {
                layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            window.setDecorFitsSystemWindows(false)
            window.insetsController?.apply {
                hide(WindowInsets.Type.systemBars())
                systemBarsBehavior = WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            }
        } else {
            window.decorView.systemUiVisibility = (View.SYSTEM_UI_FLAG_FULLSCREEN
                or View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                or View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY)
        }
    }

    private inner class GameCallback : SurfaceHolder.Callback {
        override fun surfaceCreated(holder: SurfaceHolder) {
            if (!NativeBridge.load()) {
                Toast.makeText(
                    this@MainActivity,
                    "Falta libearthworm_jim_hd.so (ver docs/ANDROID.md)",
                    Toast.LENGTH_LONG
                ).show()
                return
            }
            val gameDir = File(filesDir, "game").absolutePath
            val surface = holder.surface
            Thread({ NativeBridge.start(surface, gameDir) }, "ewj-main").start()
        }

        override fun surfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) {}
        override fun surfaceDestroyed(holder: SurfaceHolder) {}
    }
}
