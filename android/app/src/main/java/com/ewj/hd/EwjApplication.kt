package com.ewj.hd

import android.app.Application

/**
 * Keeps the stack trace of an uncaught Java/Kotlin exception in files/last-crash.txt, so the next start
 * of the launcher can show it. It does not catch native crashes (SIGSEGV in libmain.so): those only
 * appear in logcat (tags AndroidRuntime, EWJ, SDL, rex).
 */
class EwjApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            runCatching { CrashLog.write(this, thread, error) }
            previous?.uncaughtException(thread, error)
        }
    }
}
