package com.ewj.hd

import android.util.Log

/**
 * Calls into libmain.so, the game (ewj/src/android/android_jni.cpp).
 *
 * The game library is loaded here as well as by SDLActivity: loading it does not
 * start the game, and the GPU check needs it before SDLActivity runs the game.
 */
object NativeBridge {
    private val loaded: Boolean by lazy {
        runCatching { System.loadLibrary("main") }
            .onFailure { Log.e("EWJ", "libmain.so not loaded", it) }
            .isSuccess
    }

    /** Sends the touch controls' state: XInput button bits and sticks (-32767..32767, +Y up). */
    fun pad(buttons: Int, lx: Int, ly: Int) {
        if (loaded) setPad(buttons, 0, 0, lx, ly)
    }

    /** True when the GPU has the Vulkan features the renderer needs. */
    fun probeGpu(): Boolean = loaded && probeGpuNative()

    @JvmStatic private external fun setPad(buttons: Int, lt: Int, rt: Int, lx: Int, ly: Int)
    @JvmStatic private external fun probeGpuNative(): Boolean
}
