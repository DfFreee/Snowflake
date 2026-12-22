package com.rcmiku.music.diagnostics

import android.content.Context
import android.os.Build
import java.io.File
import java.io.PrintWriter
import java.io.StringWriter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Minimal local crash recorder (zero cookies, zero user credentials, zero telemetry).
 */
object CrashLogStore {

    private const val CRASH_DIR = "crash"
    private const val CRASH_FILE = "last_crash.txt"

    @Volatile
    private var installed = false

    fun crashFile(context: Context): File =
        File(File(context.filesDir, CRASH_DIR), CRASH_FILE)

    fun install(context: Context) {
        if (installed) return
        installed = true
        val appContext = context.applicationContext
        val previousHandler = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            runCatching {
                val content = buildCrashReport(appContext, thread.name, throwable)
                crashFile(appContext).apply {
                    parentFile?.mkdirs()
                    writeText(content)
                }
            }
            previousHandler?.uncaughtException(thread, throwable)
        }
    }

    fun readLastCrash(context: Context): String? {
        val file = crashFile(context)
        if (!file.isFile) return null
        return runCatching { file.readText().takeIf { it.isNotBlank() } }.getOrNull()
    }

    fun clearLastCrash(context: Context) {
        runCatching {
            val file = crashFile(context)
            if (file.exists()) file.delete()
        }
    }

    private fun buildCrashReport(context: Context, threadName: String, throwable: Throwable): String {
        val versionName = runCatching {
            val info = context.packageManager.getPackageInfo(context.packageName, 0)
            "${info.versionName} (${if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) info.longVersionCode else 0L})"
        }.getOrDefault("unknown")
        val time = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date())
        val sw = StringWriter()
        throwable.printStackTrace(PrintWriter(sw))
        return buildString {
            appendLine("=== Snowflake Crash Report ===")
            appendLine("Time: $time")
            appendLine("App: Snowflake v$versionName")
            appendLine("Device: ${Build.MANUFACTURER} ${Build.MODEL}")
            appendLine("Android: ${Build.VERSION.RELEASE} (SDK ${Build.VERSION.SDK_INT})")
            appendLine("Thread: $threadName")
            appendLine()
            appendLine(sw.toString())
        }
    }
}
