package io.github.nuke.oss.host.service

import io.github.nuke.oss.host.reflect.Members

/** Addresses in Douyin's lists of images. */
object ImageUrls {
    /** Those of a UrlModel, the best first. */
    fun of(model: Any?): List<String> = (model?.let { Members.callOrNull(it, "getUrlList") } as? List<*>).orEmpty().mapNotNull(::downloadable)

    /** The lists also hold names of images inside Douyin. */
    fun downloadable(url: Any?): String? {
        val trimmed = (url as? String)?.trim().orEmpty()
        return when {
            trimmed.startsWith("//") -> "https:$trimmed"
            trimmed.startsWith("https://", ignoreCase = true) || trimmed.startsWith("http://", ignoreCase = true) -> trimmed
            else -> null
        }
    }
}
