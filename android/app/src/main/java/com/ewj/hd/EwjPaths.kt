package com.ewj.hd

import android.content.Context
import java.io.File

/**
 * Where the app keeps its files. One rule for both the importer and the game:
 * the game is in `<app.root>/game`, which is the layout the PC launcher uses
 * (the game looks for default.xex in `<app.root>/game`, see ewj/src/main.cpp).
 */
object EwjPaths {
    /** The SDK's app.root: settings, saves, logs, shader cache and the game folder. */
    fun appRoot(context: Context): File = File(context.filesDir, "ewj")

    /** The folder the importer fills: default.xex and data*.dat. */
    fun gameDir(context: Context): File = File(appRoot(context), "game")

    /**
     * Installs made before this layout were in `files/game`, outside app.root, where the game
     * never looked. Moves them to gameDir() once, when the new place is still empty.
     */
    fun migrateOldInstall(context: Context) {
        val old = File(context.filesDir, "game")
        val now = gameDir(context)
        if (old.isDirectory && !now.exists()) {
            now.parentFile?.mkdirs()
            old.renameTo(now)
        }
    }
}
