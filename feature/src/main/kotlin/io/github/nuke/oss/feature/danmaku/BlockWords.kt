package io.github.nuke.oss.feature.danmaku

import io.github.nuke.oss.feature.api.FeatureEntry
import io.github.nuke.oss.feature.api.FeatureScope
import io.github.nuke.oss.feature.api.before
import io.github.nuke.oss.feature.api.stringListOption
import io.github.nuke.oss.host.reflect.Members
import io.github.nuke.oss.query.defs.DanmakuQueries
import io.github.nuke.oss.runtime.annotation.Category
import io.github.nuke.oss.runtime.annotation.Feature
import io.github.nuke.oss.runtime.annotation.Requires
import org.json.JSONArray
import org.json.JSONException

/** Adds words to the user's list of blocked ones, more than Douyin allows. Douyin's servers do not get them. */
@Feature(id = "danmaku.block_words", category = Category.DANMAKU, hotToggle = true)
@Requires(queries = [DanmakuQueries.Settings::class, DanmakuQueries.ApplySettings::class])
object BlockWords : FeatureEntry {

    val words = stringListOption()

    /** Has a JSON array with the words. */
    private const val FIELD = "blocking_word_list"

    override fun FeatureScope.install() {
        val settings = queries.clazz(DanmakuQueries.Settings)
        val apply = queries.method(DanmakuQueries.ApplySettings).declaringClass.declaredMethods
            .filter { it.returnType == Void.TYPE && it.parameterTypes.contentEquals(arrayOf(settings)) && !it.isSynthetic }
        check(apply.isNotEmpty()) { "Nothing takes the settings" }
        before(*apply.toTypedArray()) {
            val value = args[0] ?: return@before
            if (Members.typeOrNull(value, FIELD) == String::class.java) {
                withWords(Members.fieldOrNull(value, FIELD) as String?, config[words])?.let { Members.set(value, FIELD, it) }
            }
        }
    }

    /** Null when there is nothing to add, or when [list] is not what it was when this was written. */
    internal fun withWords(list: String?, words: List<String>): String? {
        val known = try {
            JSONArray(if (list.isNullOrBlank()) "[]" else list).let { array -> List(array.length()) { array.get(it) } }
        } catch (_: JSONException) {
            return null
        }
        if (known.any { it !is String }) return null
        return (words - known.toSet()).ifEmpty { null }?.let { JSONArray(known + it).toString() }
    }
}
