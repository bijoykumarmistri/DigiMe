package com.bijoy.digime.logging

import android.content.Context
import android.util.Log
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.io.File
import java.io.FileWriter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicLong

enum class LogLevel {
    DEBUG,
    INFO,
    WARN,
    ERROR
}

data class LogEntry(
    val id: Long,
    val timestampMillis: Long,
    val level: LogLevel,
    val tag: String,
    val message: String
)

/**
 * Thread-safe singleton logger writing structured diagnostic events to both
 * Android Logcat and a rotating file in cacheDir/logs/digime_app.log (max 2 MB)
 * asynchronously off the main thread.
 */
class AppLogger private constructor(
    context: Context,
    private val maxEntriesInMemory: Int = 250
) {
    val logsDir: File = File(context.applicationContext.cacheDir, LOGS_DIR_NAME).apply {
        if (!exists()) mkdirs()
    }

    val appLogFile: File = File(logsDir, APP_LOG_FILE_NAME)
    val rotatedLogFile: File = File(logsDir, APP_LOG_PREV_NAME)
    val crashLogFile: File = File(logsDir, CRASH_LOG_FILE_NAME)

    private val fileLock = Any()
    private val fileWriterExecutor = Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "DigiMe-Logger").apply { isDaemon = true }
    }
    private val idCounter = AtomicLong(1L)
    private val timeFormat = SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS", Locale.US)

    private val _entries = MutableStateFlow<List<LogEntry>>(emptyList())
    val entries: StateFlow<List<LogEntry>> = _entries.asStateFlow()

    fun debug(tag: String, message: String) = append(LogLevel.DEBUG, tag, message)
    fun info(tag: String, message: String) = append(LogLevel.INFO, tag, message)
    fun warn(tag: String, message: String) = append(LogLevel.WARN, tag, message)

    fun error(tag: String, message: String, throwable: Throwable? = null) {
        val fullMessage = if (throwable != null) {
            "$message (${throwable.javaClass.simpleName}: ${throwable.message})"
        } else {
            message
        }
        append(LogLevel.ERROR, tag, fullMessage)
    }

    fun writeCrashReport(threadName: String, throwable: Throwable) {
        synchronized(fileLock) {
            runCatching {
                if (!logsDir.exists()) logsDir.mkdirs()
                val timestamp = formatTimestamp(System.currentTimeMillis())
                val stackTrace = Log.getStackTraceString(throwable)
                crashLogFile.writeText(
                    buildString {
                        appendLine("=== DIGIME UNCAUGHT CRASH ===")
                        appendLine("Timestamp: $timestamp")
                        appendLine("Thread: $threadName")
                        appendLine("Exception: ${throwable.javaClass.name}: ${throwable.message}")
                        appendLine()
                        appendLine(stackTrace)
                    }
                )
            }
        }
    }

    fun readAppLogText(maxChars: Int = 512 * 1024): String = synchronized(fileLock) {
        if (!appLogFile.exists()) return@synchronized ""
        runCatching {
            val content = appLogFile.readText()
            if (content.length > maxChars) content.takeLast(maxChars) else content
        }.getOrDefault("")
    }

    fun readLastCrashText(): String = synchronized(fileLock) {
        if (!crashLogFile.exists()) return@synchronized ""
        runCatching { crashLogFile.readText() }.getOrDefault("")
    }

    fun clear() {
        _entries.value = emptyList()
        fileWriterExecutor.execute {
            synchronized(fileLock) {
                runCatching {
                    if (appLogFile.exists()) appLogFile.writeText("")
                    if (rotatedLogFile.exists()) rotatedLogFile.delete()
                }
            }
        }
    }

    private fun append(level: LogLevel, tag: String, message: String) {
        val cleanMessage = message.trimEnd()
        when (level) {
            LogLevel.DEBUG -> Log.d(tag, cleanMessage)
            LogLevel.INFO -> Log.i(tag, cleanMessage)
            LogLevel.WARN -> Log.w(tag, cleanMessage)
            LogLevel.ERROR -> Log.e(tag, cleanMessage)
        }

        val now = System.currentTimeMillis()
        val entry = LogEntry(
            id = idCounter.getAndIncrement(),
            timestampMillis = now,
            level = level,
            tag = tag,
            message = cleanMessage
        )

        _entries.update { current ->
            buildList(minOf(current.size + 1, maxEntriesInMemory)) {
                add(entry)
                val takeCount = (maxEntriesInMemory - 1).coerceAtMost(current.size)
                for (i in 0 until takeCount) {
                    add(current[i])
                }
            }
        }

        fileWriterExecutor.execute {
            writeLineToFile(now, level, tag, cleanMessage)
        }
    }

    private fun writeLineToFile(timestampMillis: Long, level: LogLevel, tag: String, message: String) {
        synchronized(fileLock) {
            runCatching {
                if (!logsDir.exists()) logsDir.mkdirs()
                if (appLogFile.exists() && appLogFile.length() >= MAX_LOG_FILE_BYTES) {
                    if (rotatedLogFile.exists()) rotatedLogFile.delete()
                    appLogFile.renameTo(rotatedLogFile)
                }
                val line = "${formatTimestamp(timestampMillis)} [${level.name}] $tag: $message\n"
                FileWriter(appLogFile, true).use { writer ->
                    writer.append(line)
                }
            }
        }
    }

    private fun formatTimestamp(millis: Long): String {
        return synchronized(timeFormat) {
            timeFormat.format(Date(millis))
        }
    }

    companion object {
        private const val LOGS_DIR_NAME = "logs"
        private const val APP_LOG_FILE_NAME = "digime_app.log"
        private const val APP_LOG_PREV_NAME = "digime_app.log.prev"
        private const val CRASH_LOG_FILE_NAME = "last_crash.log"
        private const val MAX_LOG_FILE_BYTES = 2L * 1024L * 1024L // 2 MB

        @Volatile
        private var instance: AppLogger? = null

        fun getInstance(context: Context): AppLogger {
            return instance ?: synchronized(this) {
                instance ?: AppLogger(context).also { instance = it }
            }
        }
    }
}

typealias DigiMeLogger = AppLogger
