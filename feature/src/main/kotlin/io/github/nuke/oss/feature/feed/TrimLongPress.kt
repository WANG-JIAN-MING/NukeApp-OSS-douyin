package io.github.nuke.oss.feature.feed

import io.github.nuke.oss.feature.api.FeatureEntry
import io.github.nuke.oss.feature.api.FeatureScope
import io.github.nuke.oss.feature.api.after
import io.github.nuke.oss.feature.api.enumSetOption
import io.github.nuke.oss.feature.common.without
import io.github.nuke.oss.host.reflect.Members
import io.github.nuke.oss.query.defs.FeedQueries
import io.github.nuke.oss.runtime.annotation.Category
import io.github.nuke.oss.runtime.annotation.Feature
import io.github.nuke.oss.runtime.annotation.Requires
import java.lang.reflect.Modifier

/** Takes the chosen groups and actions out of the panel after a long press on a video. */
@Feature(id = "feed.trim_long_press", category = Category.FEED)
@Requires(queries = [FeedQueries.PanelContent::class])
object TrimLongPress : FeatureEntry {

    /** Douyin's own names, in upper case. */
    enum class Group { SHARE, FEEDBACK_CONTROL, PLAY_CONTROL, PLAY_FUNCTION, AUTH, STORY, LISTEN }

    /** [id] is there where Douyin's own name is none for Kotlin. */
    enum class Action(private val id: String? = null) {
        FAMILIAR_RECOMMEND, STORY("2_story"), DUET, DISLIKE, REPORT, SPEED, CLEAN_MODE, VIDEO_PICTURE_SEARCH, WATCH_LATER, LISTEN_LATER,
        SUBTITLE_AND_TRANSLATION, SAVE, DOWNLOAD, CACHE_VIDEO, CAST, VIDEO_SYNCPLAY, LONG_PRESS_PANEL_AI_NOTE, HOMEPAGEHOT_SHORTCUT,
        DANMAKU_SWITCH, DANMAKU_SETTING, TIMING_CLOSE, AUTO_FEED, SPEECH_CONTROL, AUTO_FEED_PAD, BG_PLAY_AUDIO, PHONEPIP, PADPIP,
        FEED_SHARE_BG_PLAY_SETTINGS, AUTH, BUBBLE, BLOCK_POST, BG_PLAY;

        val hostName: String get() = id ?: name.lowercase()
    }

    val groups = enumSetOption<Group>()
    val actions = enumSetOption<Action>()

    override fun FeatureScope.install() {
        val constructors = queries.methods(FeedQueries.PanelContent).map { it.declaringClass }.distinct()
            .flatMap { type -> type.declaredConstructors.filter { !it.isSynthetic && it.parameterTypes.getOrNull(1) == List::class.java } }
        check(constructors.isNotEmpty()) { "The content of the panel is not made from a list" }
        after(*constructors.toTypedArray()) {
            val all = args[1] as? List<*> ?: return@after
            val hiddenGroups = config[groups].mapTo(HashSet()) { it.name.lowercase() }
            val hiddenActions = config[actions].mapTo(HashSet()) { it.hostName }
            val kept = all.without { group -> group != null && Members.fieldOrNull(group, "moduleId") in hiddenGroups }
            if (kept != null) receiver?.let { swap(it, all, kept) }
            for (group in kept ?: all) {
                val items = group?.let { Members.fieldOrNull(it, "moduleItems") } as? List<*> ?: continue
                items.without { item -> item != null && Members.fieldOrNull(item, "itemId") in hiddenActions }?.let { swap(group, items, it) }
            }
        }
    }

    /** Puts [new] into the fields of [owner] that have [old]. */
    private fun swap(owner: Any, old: List<*>, new: ArrayList<*>) {
        for (field in owner.javaClass.declaredFields) {
            if (Modifier.isStatic(field.modifiers) || !field.type.isInstance(new)) continue
            field.isAccessible = true
            if (field.get(owner) === old) field.set(owner, new)
        }
    }
}
