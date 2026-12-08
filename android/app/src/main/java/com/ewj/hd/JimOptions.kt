package com.ewj.hd

import java.io.File

/**
 * The Earthworm Jim options of the PC launcher (launcher/src/project.cpp: ExtraSection, ExtraToggle and
 * ExtraChoice), with the same setting names. They are written to earthworm_jim_hd.toml in the app folder,
 * the file the game reads (ewj/android_v010/main_android_v010.cpp).
 *
 * [Toggle.applied] is false where the game code for the option is not in the Android build yet: the
 * PC hooks in ewj/src (cheats.cpp, hotkeys.cpp, ...) are compiled for ReXGlue v0.12 only.
 */
object JimOptions {
    const val FILE_NAME = "earthworm_jim_hd.toml"
    private const val HEADER = "# Earthworm Jim HD settings (written by the launcher)"

    class Toggle(val key: String, val title: String, val help: String, val applied: Boolean)

    val frameCounter = Toggle(
        "ewj_show_fps", "Contador de FPS",
        "Muestra la tasa de imagen en una esquina. F2 la muestra y la oculta mientras juegas.", applied = false,
    )

    val multisampling = Toggle(
        "native_2x_msaa", "Multimuestreo 2x",
        "2x MSAA real donde el juego lo pide a la GPU.", applied = false,
    )

    /** The six cheats of the PC launcher, all off by default. Pits and other instant deaths still count. */
    val cheats = listOf(
        Toggle("ewj_cheat_health", "Vida infinita",
            "Los golpes no quitan vida a Jim. Los abismos y otras muertes instantáneas siguen contando.", false),
        Toggle("ewj_cheat_lives", "Vidas infinitas",
            "Jim conserva sus vidas al morir, así que nunca hay Game Over.", false),
        Toggle("ewj_cheat_ammo", "Munición infinita", "La pistola de plasma nunca se queda sin munición.", false),
        Toggle("ewj_cheat_rapid_fire", "Disparo rápido", "La pistola de plasma dispara tres veces más rápido.", false),
        Toggle("ewj_cheat_high_jump", "Salto alto", "Jim salta más alto.", false),
        Toggle("ewj_cheat_fast_run", "Carrera rápida", "Jim corre un 50 % más rápido.", false),
    )

    const val LANGUAGE_KEY = "user_language"
    const val DEFAULT_LANGUAGE = "1"

    /** The `user_language` values of the PC launcher, in its order. */
    val languages = listOf(
        "1" to "English",
        "3" to "Deutsch",
        "5" to "Español",
        "4" to "Français",
        "6" to "Italiano",
        "2" to "Japanese",
    )

    fun settingsFile(appRoot: File): File = File(appRoot, FILE_NAME)

    /** Reads `key = value` lines. Comments and other lines are ignored. */
    fun read(file: File): Map<String, String> {
        if (!file.isFile) return emptyMap()
        val out = LinkedHashMap<String, String>()
        for (line in file.readLines()) {
            val t = line.trim()
            val eq = t.indexOf('=')
            if (t.isEmpty() || t.startsWith("#") || eq <= 0) continue
            out[t.substring(0, eq).trim()] = t.substring(eq + 1).trim()
        }
        return out
    }

    /**
     * Sets [values] in the file. Every other line stays as it is, because the game writes its own
     * settings to the same file. A key that is not in the file yet is added at the end.
     */
    fun update(file: File, values: Map<String, String>) {
        val lines = if (file.isFile) file.readLines().toMutableList() else mutableListOf(HEADER)
        val written = HashSet<String>()
        for (i in lines.indices) {
            val t = lines[i].trim()
            val eq = t.indexOf('=')
            if (t.isEmpty() || t.startsWith("#") || eq <= 0) continue
            val key = t.substring(0, eq).trim()
            val value = values[key] ?: continue
            lines[i] = "$key = $value"
            written.add(key)
        }
        for ((key, value) in values) if (key !in written) lines.add("$key = $value")
        file.parentFile?.mkdirs()
        val tmp = File(file.parentFile, file.name + ".tmp")
        tmp.writeText(lines.joinToString("\n", postfix = "\n"))
        if (!tmp.renameTo(file)) throw java.io.IOException("No se pudo guardar ${file.name}")
    }
}
