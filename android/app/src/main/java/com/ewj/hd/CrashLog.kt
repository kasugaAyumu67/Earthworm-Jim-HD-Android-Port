package com.ewj.hd

import android.content.Context
import java.io.File
import java.io.PrintWriter
import java.io.StringWriter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Writes and reads files/last-crash.txt (one file; the newest crash replaces the previous one). */
object CrashLog {
    private const val FILE = "last-crash.txt"

    fun file(context: Context): File = File(context.filesDir, FILE)

    fun write(context: Context, thread: Thread, error: Throwable) {
        val text = StringWriter()
        PrintWriter(text).use { pw ->
            pw.println("Earthworm Jim HD: uncaught exception")
            pw.println("time: " + SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date()))
            pw.println("thread: " + thread.name)
            pw.println()
            error.printStackTrace(pw)
        }
        file(context).writeText(text.toString())
    }

    /** First lines of the last crash, or null when there was none. */
    fun lastSummary(context: Context): String? {
        val f = file(context)
        if (!f.isFile) return null
        val first = f.readLines().take(6).joinToString("\n")
        return "Error del último intento (${f.name}):\n$first"
    }
}
