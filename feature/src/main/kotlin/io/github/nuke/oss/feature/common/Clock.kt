package io.github.nuke.oss.feature.common

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** A length of time as h:mm:ss, or m:ss under an hour. */
internal fun clockText(ms: Long): String {
    val seconds = ms / 1000
    val (h, m, s) = Triple(seconds / 3600, seconds % 3600 / 60, seconds % 60)
    return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%d:%02d".format(m, s)
}

/** The time [ms] since the epoch in the user's time zone, written as [format], or as [fallback] when that is no format. */
internal fun dateText(ms: Long, format: String, fallback: String = "yyyy-MM-dd HH:mm:ss"): String = try {
    SimpleDateFormat(format, Locale.getDefault())
} catch (_: IllegalArgumentException) {
    SimpleDateFormat(fallback, Locale.getDefault())
}.format(Date(ms))
