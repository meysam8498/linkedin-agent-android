package app.linkedinagent.core

import android.content.Context
import android.os.Build
import java.io.File
import java.io.PrintWriter
import java.io.StringWriter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Stores the last few uncaught exception stack traces on disk so the user can share them. */
object CrashReporter {

    private const val FILE_NAME = "crash.log"
    private const val MAX_BYTES = 64 * 1024

    fun install(context: Context) {
        val appContext = context.applicationContext
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            try {
                write(appContext, thread, throwable)
            } catch (_: Throwable) {
                // The crash log must never block the system handler.
            }
            previous?.uncaughtException(thread, throwable)
        }
    }

    fun read(context: Context): String {
        val file = File(context.filesDir, FILE_NAME)
        return if (file.exists()) file.readText() else ""
    }

    fun clear(context: Context) {
        File(context.filesDir, FILE_NAME).delete()
    }

    private fun write(context: Context, thread: Thread, throwable: Throwable) {
        val sw = StringWriter()
        throwable.printStackTrace(PrintWriter(sw))
        val stamp = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date())
        val device = "device=${Build.MANUFACTURER} ${Build.MODEL} sdk=${Build.VERSION.SDK_INT}"
        val entry = "[$stamp] thread=${thread.name} $device\n$sw\n\n"
        val file = File(context.filesDir, FILE_NAME)
        val current = if (file.exists()) file.readText() else ""
        val combined = (entry + current).take(MAX_BYTES)
        file.writeText(combined)
        try {
            CrashUploader.uploadBlocking(context, entry)
        } catch (_: Throwable) {
            // Upload is optional; keep the local log.
        }
    }
}