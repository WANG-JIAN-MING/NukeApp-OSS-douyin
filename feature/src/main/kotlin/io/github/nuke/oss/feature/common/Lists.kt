package io.github.nuke.oss.feature.common

/**
 * A copy without what [unwanted] matches, or null when nothing does. If nothing would be left, the last item stays, since the
 * host does not expect an empty list. The host's own list may not be changed: others use it, or it does not allow it.
 */
internal fun <T> List<T>.without(unwanted: (T) -> Boolean): ArrayList<T>? {
    val kept = filterNotTo(ArrayList(), unwanted)
    if (kept.size == size) return null
    if (kept.isEmpty()) kept += last()
    return kept
}
