package io.github.nuke.oss.feature.common

private val COLOR = Regex("#(?:[0-9a-fA-F]{2})?[0-9a-fA-F]{6}")

/** Of a text such as #RRGGBB or #AARRGGBB; null for any other. */
internal fun colorOf(text: String): Int? = text.trim().takeIf(COLOR::matches)?.drop(1)?.let { (if (it.length == 6) "ff$it" else it).toLong(16).toInt() }
