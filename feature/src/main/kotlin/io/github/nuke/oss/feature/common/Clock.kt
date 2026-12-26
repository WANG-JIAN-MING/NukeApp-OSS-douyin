package io.github.nuke.oss.feature.common

/** A length of time as h:mm:ss, or m:ss under an hour. */
internal fun clockText(ms: Long): String {
    val seconds = ms / 1000
    val (h, m, s) = Triple(seconds / 3600, seconds % 3600 / 60, seconds % 60)
    return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%d:%02d".format(m, s)
}
