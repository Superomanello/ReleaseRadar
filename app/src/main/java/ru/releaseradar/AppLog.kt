package ru.releaseradar

import android.content.Context
import android.util.Log
import java.io.File
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

/**
 * Журнал событий приложения.
 *
 * Пишет одновременно в logcat и в файл `app.log` во внутренней папке.
 * Файл ограничен по размеру: старые строки отбрасываются.
 */
object AppLog {

    private const val FILE_NAME = "app-log.txt"
    private const val MAX_BYTES = 256 * 1024L
    private const val KEEP_LINES = 1000

    @Volatile
    private var appContext: Context? = null

    private val lock = Any()
    private val timeFormat = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")

    fun init(context: Context) {
        appContext = context.applicationContext
    }

    fun d(tag: String, message: String) = write("D", tag, message)
    fun i(tag: String, message: String) = write("I", tag, message)
    fun w(tag: String, message: String) = write("W", tag, message)

    fun e(tag: String, message: String, error: Throwable? = null) {
        val text = if (error == null) {
            message
        } else {
            "$message: ${error.javaClass.simpleName}: ${error.message}"
        }
        write("E", tag, text)
    }

    private fun write(level: String, tag: String, message: String) {
        when (level) {
            "E" -> Log.e(tag, message)
            "W" -> Log.w(tag, message)
            "D" -> Log.d(tag, message)
            else -> Log.i(tag, message)
        }

        val context = appContext ?: return
        val line = "${LocalDateTime.now().format(timeFormat)} $level/$tag: $message"

        synchronized(lock) {
            runCatching {
                val file = File(context.filesDir, FILE_NAME)
                file.appendText(line + "\n", Charsets.UTF_8)
                trimIfNeeded(file)
            }
        }
    }

    private fun trimIfNeeded(file: File) {
        if (file.length() < MAX_BYTES) return
        val lines = file.readLines(Charsets.UTF_8)
        if (lines.size <= KEEP_LINES) return
        val kept = lines.takeLast(KEEP_LINES)
        file.writeText(kept.joinToString("\n", postfix = "\n"), Charsets.UTF_8)
    }

    fun read(): List<String> = synchronized(lock) {
        val context = appContext ?: return emptyList()
        runCatching {
            val file = File(context.filesDir, FILE_NAME)
            if (file.exists()) file.readLines(Charsets.UTF_8) else emptyList()
        }.getOrDefault(emptyList())
    }

    fun clear() {
        synchronized(lock) {
            val context = appContext ?: return
            runCatching {
                File(context.filesDir, FILE_NAME).writeText("", Charsets.UTF_8)
            }
        }
    }
}
