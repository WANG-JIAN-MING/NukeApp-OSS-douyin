package io.github.nuke.oss.feature.comments

import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import io.github.nuke.oss.feature.api.FeatureEntry
import io.github.nuke.oss.feature.api.FeatureScope
import io.github.nuke.oss.feature.api.after
import io.github.nuke.oss.feature.api.boolOption
import io.github.nuke.oss.feature.common.Looks
import io.github.nuke.oss.feature.common.tree
import io.github.nuke.oss.host.reflect.Members
import io.github.nuke.oss.query.defs.CommentQueries
import io.github.nuke.oss.runtime.annotation.Category
import io.github.nuke.oss.runtime.annotation.Feature
import io.github.nuke.oss.runtime.annotation.Optional
import java.lang.reflect.Modifier

/** Takes the buttons for or against a comment away. */
@Feature(id = "comments.hide_buttons", category = Category.COMMENTS, hotToggle = true)
@Optional(queries = [CommentQueries.Buttons::class, CommentQueries.ListAdapter::class])
object HideButtons : FeatureEntry {

    val like = boolOption()
    val dislike = boolOption()

    private const val LIKE_FLAG = 5
    private const val DISLIKE_FLAG = 7
    private const val HOLDER = "androidx.recyclerview.widget.RecyclerView\$ViewHolder"
    private const val LIKE = "赞" // i18n-ignore: the host's own text
    private const val DISLIKE = "踩" // i18n-ignore: the host's own text

    override fun FeatureScope.install() {
        val parts = listOf(changeState(), changeRows())
        check(parts.any { it }) { "Neither screen has the buttons" }
    }

    /** The new screen draws what an object of nine values says: four flags, a number and four flags. */
    private fun FeatureScope.changeState(): Boolean {
        if (!isAvailable(CommentQueries.Buttons)) return false
        val state = queries.clazz(CommentQueries.Buttons)
        val flag = Boolean::class.javaPrimitiveType
        val shape = List(9) { if (it == 4) Int::class.javaPrimitiveType else flag }
        val made = state.declaredConstructors.singleOrNull { it.parameterTypes.toList() == shape } ?: return false
        val fields = state.declaredFields.filter { !Modifier.isStatic(it.modifiers) }.onEach { it.isAccessible = true }
        if (fields.map { it.type } != shape) return false
        after(made) {
            if (config[like]) fields[LIKE_FLAG].setBoolean(receiver, false)
            if (config[dislike]) fields[DISLIKE_FLAG].setBoolean(receiver, false)
        }
        return true
    }

    /** The old one has a view for each. */
    private fun FeatureScope.changeRows(): Boolean {
        if (!isAvailable(CommentQueries.ListAdapter)) return false
        val fill = queries.clazz(CommentQueries.ListAdapter).declaredMethods.filter { it.parameterTypes.singleOrNull()?.name == HOLDER && !it.isSynthetic }
        val looks = Looks(this)
        for (step in fill) {
            after(step) {
                val row = args[0]?.let { Members.fieldOrNull(it, "itemView") } as? View ?: return@after
                for (view in row.tree().toList()) {
                    if (!isButton(view, true, true)) continue
                    val place = view.parent as? View ?: continue
                    if (isButton(view, config[like], config[dislike])) looks.hide(place) else looks.restore(place)
                }
            }
        }
        return fill.isNotEmpty()
    }

    private fun isButton(view: View, like: Boolean, dislike: Boolean): Boolean {
        val name = view.contentDescription ?: return false
        if (view.parent?.javaClass?.simpleName == "CommentRecyclerView") return false
        return like && view is LinearLayout && LIKE in name || dislike && view is FrameLayout && DISLIKE in name
    }
}
