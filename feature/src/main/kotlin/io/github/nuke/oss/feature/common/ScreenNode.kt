package io.github.nuke.oss.feature.common

import android.content.res.Resources
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.RelativeLayout
import android.widget.SeekBar
import android.widget.TextView

/** What the rules in ScreenRules look at in a view, so that they need no Android. */
internal class ScreenNode(
    val type: String,
    val kind: Kind = Kind.OTHER,
    val text: String? = null,
    val hint: String? = null,
    /** The name of its resource id. */
    val id: String? = null,
    val children: List<ScreenNode> = emptyList(),
    val view: View? = null,
) {
    enum class Kind { LINEAR, FRAME, RELATIVE, SEEK_BAR, TEXT, EDIT_TEXT, OTHER }

    val name: String = type.substringAfterLast('.').substringAfterLast('$')
    var parent: ScreenNode? = null
        private set

    init {
        for (child in children) child.parent = this
    }

    /** All below this one, each before its children. */
    val below: Sequence<ScreenNode> get() = children.asSequence().flatMap { sequenceOf(it) + it.below }

    companion object {
        fun of(view: View): ScreenNode = ScreenNode(
            view.javaClass.name,
            when (view) {
                is SeekBar -> Kind.SEEK_BAR
                is EditText -> Kind.EDIT_TEXT
                is TextView -> Kind.TEXT
                is LinearLayout -> Kind.LINEAR
                is FrameLayout -> Kind.FRAME
                is RelativeLayout -> Kind.RELATIVE
                else -> Kind.OTHER
            },
            (view as? TextView)?.text?.toString(), (view as? EditText)?.hint?.toString(), idOf(view),
            if (view is ViewGroup) List(view.childCount) { of(view.getChildAt(it)) } else emptyList(), view,
        )

        private fun idOf(view: View): String? = if (view.id == View.NO_ID) null else try {
            view.resources.getResourceEntryName(view.id)
        } catch (_: Resources.NotFoundException) {
            null
        }
    }
}
