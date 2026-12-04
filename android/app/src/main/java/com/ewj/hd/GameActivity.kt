package com.ewj.hd

import android.app.AlertDialog
import android.content.pm.ActivityInfo
import android.os.Build
import android.os.Bundle
import android.system.ErrnoException
import android.system.Os
import android.util.Log
import android.view.Gravity
import android.view.View
import android.view.WindowInsets
import android.view.WindowInsetsController
import android.view.WindowManager
import android.widget.FrameLayout
import org.libsdl.app.SDLActivity
import java.io.File

/**
 * The game runs in SDLActivity: SDL creates the window and the Vulkan surface, and the
 * SDK's SDL_main in libmain.so runs the game. This activity passes the game's folders,
 * keeps the screen on, and adds the touch controls over SDL's view.
 *
 * The game is 16:9 inside the screen (present_letterbox=true): the black bars on
 * ultrawide screens are where touch controls can go.
 */
class GameActivity : SDLActivity() {
    private lateinit var pad: TouchControls

    override fun onCreate(savedInstanceState: Bundle?) {
        val appRoot = File(filesDir, "ewj").apply { mkdirs() }
        try {
            // Settings, logs and the shader cache stay in the app's folder (the SDK reads this at startup).
            Os.setenv("REX_APP_FOLDER", appRoot.absolutePath, true)
        } catch (e: ErrnoException) {
            Log.w(TAG, "REX_APP_FOLDER not set", e)
        }
        requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        super.onCreate(savedInstanceState)
        hideSystemBars()
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        if (!NativeBridge.probeGpu()) {
            AlertDialog.Builder(this)
                .setTitle("GPU no compatible")
                .setMessage("Earthworm Jim HD necesita Vulkan 1.1 con descriptor indexing (por ejemplo " +
                    "Mali-G52 o posterior con su driver actual). Consulta MALI_PROBE en logcat.")
                .setPositiveButton("Salir") { _, _ -> finish() }
                .setCancelable(false)
                .show()
            return
        }

        pad = TouchControls(this) { buttons, lx, ly -> NativeBridge.pad(buttons, lx, ly) }
        addContentView(pad, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))

        val editor = EditorPanel(this, pad).apply { visibility = View.GONE }
        val m = dp(8f).toInt()
        addContentView(
            editor,
            FrameLayout.LayoutParams(FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT,
                Gravity.TOP or Gravity.START).apply {
                topMargin = m
                leftMargin = m
            }
        )
        pad.onEditingChanged = { on -> editor.visibility = if (on) View.VISIBLE else View.GONE }
    }

    /**
     * Arguments for the SDK, read by SDL before the game starts. --game_data_root is the folder the
     * importer fills (LauncherActivity); --app.root is the settings and saves folder.
     */
    override fun getArguments(): Array<String> = arrayOf(
        "--app.root=" + File(filesDir, "ewj").absolutePath,
        "--game_data_root=" + File(filesDir, "game").absolutePath,
        "--present_letterbox=true",
    )

    override fun onBackPressed() {
        if (::pad.isInitialized && pad.editing) pad.editing = false else super.onBackPressed()
    }

    private fun hideSystemBars() {
        window.attributes = window.attributes.apply {
            layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            window.setDecorFitsSystemWindows(false)
            window.insetsController?.apply {
                hide(WindowInsets.Type.systemBars())
                systemBarsBehavior = WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            }
        } else {
            @Suppress("DEPRECATION")
            window.decorView.systemUiVisibility = (View.SYSTEM_UI_FLAG_FULLSCREEN
                or View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY)
        }
    }

    companion object {
        private const val TAG = "EWJ"
    }
}
