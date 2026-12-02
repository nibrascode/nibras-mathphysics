package com.nibrascode.mathphysics.privacy

import android.app.Application
import android.content.Intent
import android.os.Looper
import android.os.Process
import android.util.Log
import kotlin.system.exitProcess

/**
 * Last-resort safety net, not a substitute for fixing bugs: if the UI thread throws an uncaught exception,
 * the stack trace is kept on the device (never uploaded) and the app restarts on its home screen with a short
 * notice instead of showing the system "app has stopped" dialog. A second crash within [LOOP_WINDOW_MS] goes to
 * the default handler so a crash loop is never hidden.
 */
object CrashGuard {
    const val EXTRA_RECOVERED = "com.nibrascode.mathphysics.RECOVERED"
    private const val PREFS = "crash_guard"
    private const val LOOP_WINDOW_MS = 15_000L

    fun install(app: Application) {
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            var handled = false
            try {
                Log.e("NibrasCrashGuard", "Uncaught exception on ${thread.name}", error)
                val prefs = app.getSharedPreferences(PREFS, Application.MODE_PRIVATE)
                val now = System.currentTimeMillis()
                val last = prefs.getLong("last", 0L)
                prefs.edit().putLong("last", now).putString("trace", Log.getStackTraceString(error).take(16_000)).commit()
                if (thread === Looper.getMainLooper().thread && now - last > LOOP_WINDOW_MS) {
                    val launch = app.packageManager.getLaunchIntentForPackage(app.packageName)
                    if (launch != null) {
                        launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK).putExtra(EXTRA_RECOVERED, true)
                        app.startActivity(launch)
                        handled = true
                    }
                }
            } catch (_: Throwable) {
                handled = false
            }
            if (handled) {
                Process.killProcess(Process.myPid())
                exitProcess(10)
            } else {
                previous?.uncaughtException(thread, error) ?: run { Process.killProcess(Process.myPid()); exitProcess(10) }
            }
        }
    }

}
