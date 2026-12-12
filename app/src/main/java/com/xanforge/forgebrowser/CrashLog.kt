package com.xanforge.forgebrowser

import android.content.Context
import android.os.Build
import com.xanforge.forgebrowser.core.CrashLogFormat
import java.io.PrintWriter
import java.io.StringWriter

/**
 * Lightweight on-device crash log (Settings > Diagnostics). Records
 * the last uncaught exception / recovered failure so the next crash
 * on the user's phone is diagnosable instead of "it force stopped".
 * Stored only in private prefs; never uploaded anywhere.
 */
object CrashLog {
    private const val PREFS = "forge_diagnostics"
    private const val KEY_LAST = "last_crash"
    private const val KEY_COUNT = "crash_count"

    @Volatile
    private var installed = false

    fun install(context: Context) {
        if (installed) return
        installed = true
        val appContext = context.applicationContext
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            runCatching { record(appContext, "uncaught", thread, error) }
            // Chain to the platform handler so behaviour is unchanged
            // apart from having logged first.
            if (previous != null) {
                previous.uncaughtException(thread, error)
            } else {
                android.os.Process.killProcess(android.os.Process.myPid())
            }
        }
    }

    fun record(context: Context, where: String, error: Throwable) {
        record(context, where, Thread.currentThread(), error)
    }

    fun record(context: Context, where: String, thread: Thread, error: Throwable) {
        val stack = StringWriter().also { error.printStackTrace(PrintWriter(it)) }.toString()
        val text = CrashLogFormat.format(
            whenMs = System.currentTimeMillis(),
            where = where,
            threadName = thread.name,
            errorClass = error.javaClass.name,
            message = error.message,
            stack = stack,
            versionName = BuildConfig.VERSION_NAME,
            device = "${Build.MANUFACTURER} ${Build.MODEL} (Android ${Build.VERSION.RELEASE}, API ${Build.VERSION.SDK_INT})",
        )
        val prefs = context.applicationContext
            .getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        prefs.edit()
            .putString(KEY_LAST, text)
            .putInt(KEY_COUNT, prefs.getInt(KEY_COUNT, 0) + 1)
            .commit() // commit: process may die right after this
    }

    fun last(context: Context): String? =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(KEY_LAST, null)

    fun count(context: Context): Int =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getInt(KEY_COUNT, 0)

    fun clear(context: Context) {
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().remove(KEY_LAST).putInt(KEY_COUNT, 0).apply()
    }
}

/** Installs the crash logger as early as possible. */
class ForgeApplication : android.app.Application() {
    override fun onCreate() {
        super.onCreate()
        CrashLog.install(this)
    }
}
