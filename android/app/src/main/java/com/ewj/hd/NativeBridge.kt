package com.ewj.hd

import android.view.Surface

/** JNI bridge to the native port (libearthworm_jim_hd.so, built from ewj/ for Android). */
object NativeBridge {
    private var loaded = false

    fun load(): Boolean {
        if (!loaded) loaded = runCatching { System.loadLibrary("earthworm_jim_hd") }.isSuccess
        return loaded
    }

    /**
     * Sends the touch-controller state. [buttons] is an XINPUT_GAMEPAD bitmask.
     * Sticks are -32767..32767 with +Y up.
     */
    fun pad(buttons: Int, lx: Int, ly: Int) {
        if (loaded) setPad(buttons, 0, 0, lx, ly)
    }

    @JvmStatic private external fun setPad(buttons: Int, lt: Int, rt: Int, lx: Int, ly: Int)

    /** Starts the game on [surface], reading game files from [gameDir]. Not implemented yet. */
    @JvmStatic external fun start(surface: Surface, gameDir: String): Boolean
}
