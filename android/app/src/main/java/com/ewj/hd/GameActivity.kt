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
    private val TAG = "EWJ"

    override fun onCreate(savedInstanceState: Bundle?) {
        val appRoot = EwjPaths.appRoot(this).apply { mkdirs() }
        File(appRoot, "last-fault.txt").delete()
        File(appRoot, "bogus-calls.txt").delete()
        try {
            // Settings, logs and the shader cache stay in the app's folder (the SDK reads this at startup).
            Os.setenv("REX_APP_FOLDER", appRoot.absolutePath, true)
            // App processes have no HOME, and the SDK looks there for its data folder. The NFSMW and Rayman ports
            // (both on ReXGlue v0.10 for Android, which run on this phone) point it at the app's private storage.
            Os.setenv("HOME", filesDir.absolutePath, false)
            // SDL's event wait pushes a poll sentinel on every pass, so the UI thread spins a core. Rayman Origins
            // measured 100% -> ~0% with this off (docs/ANDROID_PERFORMANCE.md, finding 4 in its port).
            Os.setenv("SDL_POLL_SENTINEL", "0", true)
        } catch (e: ErrnoException) {
            Log.w(TAG, "environment for the game not set", e)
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
     * Libraries, in order: the C++ runtime, SDL3, the ReXGlue runtime, then the game (libmain.so, which holds SDL_main).
     * Same order as Sonic 4 Episode I (ReXGlue v0.10, android/app/.../GameActivity.java).
     */
    override fun getLibraries(): Array<String> = arrayOf("c++_shared", "SDL3", "rexruntime", "main")

    /**
     * The game folder and the save folder come from REX_APP_FOLDER (set in onCreate): the game reads them itself
     * (ewj/android_v010/main_android_v010.cpp, OnConfigurePaths). The only argument left is the 16:9 letterbox.
     */
    override fun getArguments(): Array<String> = arrayOf("--present_letterbox=true")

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

}
