package io.github.nuke.oss.feature.chat

import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.view.View
import io.github.nuke.oss.feature.api.FeatureEntry
import io.github.nuke.oss.feature.api.FeatureScope
import io.github.nuke.oss.feature.api.boolOption
import io.github.nuke.oss.feature.api.enumOption
import io.github.nuke.oss.feature.api.mapResult
import io.github.nuke.oss.feature.common.dp
import io.github.nuke.oss.feature.common.onCloseUi
import io.github.nuke.oss.feature.common.tree
import io.github.nuke.oss.query.defs.ChatScreenQueries
import io.github.nuke.oss.query.defs.RecallQueries
import io.github.nuke.oss.runtime.annotation.Category
import io.github.nuke.oss.runtime.annotation.Feature
import io.github.nuke.oss.runtime.annotation.Optional
import io.github.nuke.oss.runtime.annotation.Requires
import java.util.WeakHashMap

/** Messages that were taken back can still be read: they always say that they were not. */
@Feature(id = "chat.keep_recalled", category = Category.CHAT, hotToggle = true)
@Requires(queries = [RecallQueries.IsRecalled::class])
@Optional(queries = [ChatScreenQueries.Message::class, ChatScreenQueries.Adapter::class, ChatScreenQueries.CreateRow::class, ChatScreenQueries.BindRow::class])
object KeepRecalled : FeatureEntry {
    enum class Mark { NONE, OUTLINE, TINT }

    /** Also what the user took back. */
    val own = boolOption(true)

    /** On the messages that were kept since Douyin started. */
    val mark = enumOption(Mark.NONE)

    override fun FeatureScope.install() {
        val kept = MessageIds(1000)
        mapResult<Boolean>(RecallQueries.IsRecalled) { isRecalled ->
            val message = receiver?.takeIf { isRecalled }?.let(::ChatMessage) ?: return@mapResult isRecalled
            if (!config[own] && message.isOwn) return@mapResult true
            kept.add(message)
            false
        }
        if (listOf(ChatScreenQueries.Message, ChatScreenQueries.Adapter, ChatScreenQueries.CreateRow, ChatScreenQueries.BindRow).all(::isAvailable)) markRows(kept)
    }

    private fun FeatureScope.markRows(kept: MessageIds) {
        // What the rows had behind their messages; null is nothing.
        val before = WeakHashMap<View, Drawable?>()
        fun restore(area: View) {
            if (area in before) area.background = before.remove(area)
        }
        watchRows { row, message ->
            val area = row.tree().firstOrNull { it.javaClass.simpleName == "DrawChildOptConstraintLayout" } ?: return@watchRows
            val style = config[mark]
            restore(area)
            if (style == Mark.NONE || message !in kept) return@watchRows
            before[area] = area.background
            area.background = GradientDrawable().apply {
                cornerRadius = area.context.dp(10f)
                if (style == Mark.TINT) setColor(0x33FF4545) else setStroke(area.context.dp(1.5f).toInt(), 0xCCFF4545.toInt())
            }
        }
        onCloseUi { before.keys.toList().forEach(::restore) }
    }
}
