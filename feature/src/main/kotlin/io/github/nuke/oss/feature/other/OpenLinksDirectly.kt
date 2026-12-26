package io.github.nuke.oss.feature.other

import io.github.nuke.oss.feature.api.FeatureEntry
import io.github.nuke.oss.feature.api.FeatureScope
import io.github.nuke.oss.feature.api.before
import io.github.nuke.oss.query.defs.AppQueries
import io.github.nuke.oss.runtime.annotation.Category
import io.github.nuke.oss.runtime.annotation.Feature
import io.github.nuke.oss.runtime.annotation.Requires
import java.net.URLDecoder

/** Opens links to other sites without the page that warns of them. */
@Feature(id = "other.open_links_directly", category = Category.OTHER, hotToggle = true)
@Requires(queries = [AppQueries.LoadUrl::class])
object OpenLinksDirectly : FeatureEntry {
    private const val WARNING = "https://seclink.bytedance.com?app_version="
    private val TARGET = Regex("target=([^&]+)")

    override fun FeatureScope.install() {
        before(AppQueries.LoadUrl) {
            (args[0] as? String)?.let(::targetOf)?.let { args[0] = it }
        }
    }

    /** The address behind the warning, without its parameters; null when [url] is no warning. */
    internal fun targetOf(url: String): String? {
        val decoded = try {
            URLDecoder.decode(url, "UTF-8")
        } catch (_: IllegalArgumentException) {
            return null
        }
        if (!decoded.startsWith(WARNING)) return null
        return TARGET.find(decoded)?.groupValues?.get(1)?.substringBefore("?")?.ifEmpty { null }
    }
}
