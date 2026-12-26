package io.github.nuke.oss.feature.common

import io.github.nuke.oss.feature.api.FeatureScope
import io.github.nuke.oss.feature.api.mapResult
import io.github.nuke.oss.query.defs.HomeQueries

/** The bar at the bottom has up to five tabs, the strip at the top more. Nothing else tells one list from the other. */
internal val BOTTOM_TABS = 0..5
internal val TOP_TABS = 6..Int.MAX_VALUE

/** A list that lost tabs. Both features see it, and a strip that got short must not pass for the bar. */
private class Trimmed(tabs: List<Any?>, val before: Int) : ArrayList<Any?>(tabs)

/** Takes [hidden] out of the lists of tabs that have so many entries; one tab always stays. */
internal fun FeatureScope.hideTabs(sizes: IntRange, hidden: () -> Set<String>) {
    mapResult<Any?>(*queries.methods(HomeQueries.ListTabs).toTypedArray()) { tabs ->
        val size = (tabs as? Trimmed)?.before ?: (tabs as? List<*>)?.size
        if (size == null || size !in sizes) return@mapResult tabs
        val names = hidden()
        (tabs as List<*>).without { it in names }?.let { Trimmed(it, size) } ?: tabs
    }
}
