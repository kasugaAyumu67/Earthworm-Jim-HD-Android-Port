package com.ewj.hd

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
        val appRoot = EwjPaths.appRoot(this).apply { mkdirs() }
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

        // The Vulkan probe (NativeBridge.probeGpu) is not called here: it crashed with SIGSEGV
        // inside RunMaliProbe on a Xiaomi device. ReXGlue reports GPU problems itself.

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
     * Arguments for the SDK, read by SDL before the game starts. --game_data_root (title.game_root in the SDK,
     * command_line.cpp) is the folder with default.xex; the SDK has no default for it, so it must be given.
     * --app.root is the settings and saves folder.
     */
    // EXPERIMENTO (crash en rex::CLIArgList::Parse, scudo::deallocate): sin argumentos.
    // Si el crash desaparece, el disparador son los argumentos que SDL pasa a SDL_main.
    // Revertir con EWJ_ARGS_EXPERIMENT = false.
    override fun getArguments(): Array<String> = if (EWJ_ARGS_EXPERIMENT) arrayOf() else arrayOf(
        "--app.root=" + EwjPaths.appRoot(this).absolutePath,
        "--game_data_root=" + EwjPaths.gameDir(this).absolutePath,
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
        private const val EWJ_ARGS_EXPERIMENT = true
    }
}
