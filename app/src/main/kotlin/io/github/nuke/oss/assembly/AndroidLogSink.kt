package io.github.nuke.oss.assembly

import io.github.nuke.oss.runtime.log.LogLevel
import io.github.nuke.oss.runtime.log.LogSink

/** The module's log goes to logcat. */
internal object AndroidLogSink : LogSink {
    private const val TAG = "NukeApp-OSS"

    override fun write(level: LogLevel, message: String, error: Throwable?) {
        when (level) {
            LogLevel.VERBOSE -> android.util.Log.v(TAG, message, error)
            LogLevel.DEBUG -> android.util.Log.d(TAG, message, error)
            LogLevel.INFO -> android.util.Log.i(TAG, message, error)
            LogLevel.WARN -> android.util.Log.w(TAG, message, error)
            LogLevel.ERROR -> android.util.Log.e(TAG, message, error)
        }
    }
}
