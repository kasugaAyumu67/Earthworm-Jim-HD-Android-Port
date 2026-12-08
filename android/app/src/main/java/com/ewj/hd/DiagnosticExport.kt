package com.ewj.hd

import android.content.ContentValues
import android.content.Context
import android.os.Environment
import android.provider.MediaStore
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Copies the game's diagnostic files (last-fault.txt, bogus-calls.txt, written in the app folder by the game's
 * memory handler and its hooks) to Downloads/EWJ-diagnostics, so they can be read without adb. The app is a
 * release build (not debuggable), so run-as does not work. MediaStore.Downloads needs no permission on API 29+.
 */
object DiagnosticExport {
    private val NAMES = listOf("last-fault.txt", "bogus-calls.txt")
    private const val FOLDER = "EWJ-diagnostics"

    fun available(context: Context): List<File> =
        NAMES.map { File(EwjPaths.appRoot(context), it) }.filter { it.isFile }

    /** Returns a message for the player describing what was saved. */
    fun export(context: Context): String {
        val files = available(context)
        if (files.isEmpty()) return "No hay diagnóstico que exportar."
        val resolver = context.contentResolver
        val stamp = SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(Date())
        var saved = 0
        return try {
            for (file in files) {
                val values = ContentValues().apply {
                    put(MediaStore.Downloads.DISPLAY_NAME, "ewj-$stamp-${file.name}")
                    put(MediaStore.Downloads.MIME_TYPE, "text/plain")
                    put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/" + FOLDER)
                }
                val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values) ?: continue
                val out = resolver.openOutputStream(uri) ?: continue
                out.use { sink -> file.inputStream().use { source -> source.copyTo(sink) } }
                saved++
            }
            if (saved == files.size) "Diagnóstico guardado en Descargas/$FOLDER"
            else "Solo se guardaron $saved de ${files.size} archivos."
        } catch (e: Exception) {
            "No se pudo guardar el diagnóstico: ${e.message}"
        }
    }
}
