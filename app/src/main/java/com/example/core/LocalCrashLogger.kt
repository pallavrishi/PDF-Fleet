package com.example.core

import android.content.Context
import android.os.Build
import android.os.Process
import com.example.BuildConfig
import java.io.File
import java.io.FileOutputStream
import java.io.PrintWriter
import java.io.StringWriter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.system.exitProcess

data class CrashLogEntry(
    val fileName: String,
    val timestampMs: Long,
    val formattedDateTime: String,
    val screenRoute: String,
    val exceptionSummary: String,
    val fullText: String,
)

/**
 * Privacy-first local crash logger.
 * Saves full crash diagnostics strictly inside app-private storage (filesDir/crash_logs),
 * retains only the latest 5 reports, and never uploads or sends anything automatically.
 */
object LocalCrashLogger {

    const val MAX_CRASH_LOGS = 5
    private const val CRASH_DIR_NAME = "crash_logs"
    private const val CRASH_FILE_PREFIX = "crash_"
    private const val CRASH_FILE_SUFFIX = ".log"
    private const val UNSEEN_MARKER_FILE = "unseen_crash.marker"

    private val installed = AtomicBoolean(false)
    private val handlingCrash = AtomicBoolean(false)

    @Volatile
    private var currentRoute: String? = null

    @Volatile
    private var previousHandler: Thread.UncaughtExceptionHandler? = null

    fun setCurrentRoute(route: String?) {
        currentRoute = route?.takeIf { it.isNotBlank() }
    }

    fun getCurrentRoute(): String? = currentRoute

    fun install(context: Context) {
        val appContext = context.applicationContext ?: context
        if (!installed.compareAndSet(false, true)) return

        val defaultHandler = Thread.getDefaultUncaughtExceptionHandler()
        previousHandler = defaultHandler

        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            if (handlingCrash.compareAndSet(false, true)) {
                runCatching {
                    recordCrash(
                        context = appContext,
                        thread = thread,
                        throwable = throwable,
                    )
                }
            }
            val next = previousHandler
            if (next != null) {
                next.uncaughtException(thread, throwable)
            } else {
                Process.killProcess(Process.myPid())
                exitProcess(10)
            }
        }
    }

    internal fun recordCrash(
        context: Context,
        thread: Thread,
        throwable: Throwable,
        timestampMs: Long = System.currentTimeMillis(),
        routeOverride: String? = currentRoute,
    ): File {
        val dir = getCrashLogsDir(context)
        val reportText = buildCrashReportText(
            threadName = thread.name,
            throwable = throwable,
            timestampMs = timestampMs,
            route = routeOverride,
        )

        val fileStamp = SimpleDateFormat("yyyyMMdd_HHmmss_SSS", Locale.US).format(Date(timestampMs))
        var target = File(dir, "$CRASH_FILE_PREFIX${fileStamp}$CRASH_FILE_SUFFIX")
        var suffix = 1
        while (target.exists() && suffix < 100) {
            target = File(dir, "$CRASH_FILE_PREFIX${fileStamp}_$suffix$CRASH_FILE_SUFFIX")
            suffix++
        }

        FileOutputStream(target).use { fos ->
            fos.write(reportText.toByteArray(Charsets.UTF_8))
            fos.flush()
            runCatching { fos.fd.sync() }
        }

        val marker = File(dir, UNSEEN_MARKER_FILE)
        FileOutputStream(marker).use { fos ->
            fos.write(target.name.toByteArray(Charsets.UTF_8))
            fos.flush()
            runCatching { fos.fd.sync() }
        }

        pruneOldCrashLogs(dir, MAX_CRASH_LOGS)
        return target
    }

    internal fun buildCrashReportText(
        threadName: String,
        throwable: Throwable,
        timestampMs: Long = System.currentTimeMillis(),
        route: String? = currentRoute,
        appVersion: String = "${BuildConfig.VERSION_NAME} (code ${BuildConfig.VERSION_CODE})",
        deviceModel: String = formatDeviceModel(),
        androidVersion: String = "Android ${Build.VERSION.RELEASE ?: "Unknown"} (API ${Build.VERSION.SDK_INT})",
    ): String {
        val dateTimeText = SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS Z", Locale.US).format(Date(timestampMs))
        val screenName = route?.takeIf { it.isNotBlank() } ?: "Unknown"
        val sw = StringWriter()
        PrintWriter(sw).use { pw ->
            throwable.printStackTrace(pw)
        }
        val stackTrace = sw.toString().trimEnd()

        return buildString {
            appendLine("=== PDF Fleet Crash Report ===")
            appendLine("Date & Time: $dateTimeText")
            appendLine("App Version: $appVersion")
            appendLine("Device Model: $deviceModel")
            appendLine("Android Version: $androidVersion")
            appendLine("Screen / Route: $screenName")
            appendLine("Thread: $threadName")
            appendLine()
            appendLine("Stack Trace:")
            appendLine(stackTrace)
        }
    }

    fun getPendingCrashLog(context: Context): CrashLogEntry? {
        val dir = getCrashLogsDir(context)
        val marker = File(dir, UNSEEN_MARKER_FILE)
        if (!marker.exists() || !marker.isFile) return null

        val targetName = runCatching { marker.readText(Charsets.UTF_8).trim() }.getOrNull()
        val targetFile = if (!targetName.isNullOrBlank()) {
            File(dir, targetName).takeIf { it.exists() && it.isFile }
        } else {
            null
        } ?: listCrashLogFilesSorted(dir).firstOrNull()

        if (targetFile == null) {
            runCatching { marker.delete() }
            return null
        }
        return parseCrashLogFile(targetFile)
    }

    fun markPendingCrashDismissed(context: Context) {
        val marker = File(getCrashLogsDir(context), UNSEEN_MARKER_FILE)
        runCatching {
            if (marker.exists()) marker.delete()
        }
    }

    fun loadCrashLogs(context: Context): List<CrashLogEntry> {
        val dir = getCrashLogsDir(context)
        return listCrashLogFilesSorted(dir)
            .take(MAX_CRASH_LOGS)
            .mapNotNull { parseCrashLogFile(it) }
    }

    fun getCrashLogCount(context: Context): Int {
        return listCrashLogFilesSorted(getCrashLogsDir(context)).size.coerceAtMost(MAX_CRASH_LOGS)
    }

    fun clearAllCrashLogs(context: Context): Int {
        val dir = getCrashLogsDir(context)
        var removed = 0
        listCrashLogFilesSorted(dir).forEach { file ->
            if (runCatching { file.delete() }.getOrDefault(false)) {
                removed++
            }
        }
        val marker = File(dir, UNSEEN_MARKER_FILE)
        runCatching {
            if (marker.exists()) marker.delete()
        }
        return removed
    }

    internal fun getCrashLogsDir(context: Context): File {
        return File(context.filesDir, CRASH_DIR_NAME).apply { mkdirs() }
    }

    private fun listCrashLogFilesSorted(dir: File): List<File> {
        return dir.listFiles { file ->
            file.isFile &&
                file.name.startsWith(CRASH_FILE_PREFIX) &&
                file.name.endsWith(CRASH_FILE_SUFFIX)
        }?.sortedWith(
            compareByDescending<File> { it.name }.thenByDescending { it.lastModified() },
        ).orEmpty()
    }

    private fun pruneOldCrashLogs(dir: File, maxToKeep: Int) {
        val files = listCrashLogFilesSorted(dir)
        if (files.size <= maxToKeep) return
        files.drop(maxToKeep).forEach { stale ->
            runCatching { stale.delete() }
        }
    }

    private fun parseCrashLogFile(file: File): CrashLogEntry? {
        val text = runCatching { file.readText(Charsets.UTF_8) }.getOrNull() ?: return null
        if (text.isBlank()) return null

        var dateTime = ""
        var route = "Unknown"
        var summary = ""
        var inStack = false

        text.lineSequence().forEach { line ->
            val trimmed = line.trim()
            when {
                trimmed.startsWith("Date & Time:") -> {
                    dateTime = trimmed.removePrefix("Date & Time:").trim()
                }
                trimmed.startsWith("Screen / Route:") -> {
                    route = trimmed.removePrefix("Screen / Route:").trim().ifBlank { "Unknown" }
                }
                trimmed == "Stack Trace:" -> {
                    inStack = true
                }
                inStack && summary.isBlank() && trimmed.isNotBlank() -> {
                    summary = trimmed
                }
            }
        }

        if (dateTime.isBlank()) {
            dateTime = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date(file.lastModified()))
        }
        if (summary.isBlank()) {
            summary = file.name
        }

        return CrashLogEntry(
            fileName = file.name,
            timestampMs = file.lastModified(),
            formattedDateTime = dateTime,
            screenRoute = route,
            exceptionSummary = summary,
            fullText = text,
        )
    }

    private fun formatDeviceModel(): String {
        val manufacturer = Build.MANUFACTURER?.trim().orEmpty()
        val model = Build.MODEL?.trim().orEmpty()
        return when {
            manufacturer.isBlank() && model.isBlank() -> "Unknown"
            manufacturer.isBlank() -> model
            model.startsWith(manufacturer, ignoreCase = true) -> model
            else -> "$manufacturer $model"
        }
    }
}
