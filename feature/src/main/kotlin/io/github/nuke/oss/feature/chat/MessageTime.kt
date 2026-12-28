package io.github.nuke.oss.feature.chat

import android.graphics.Color
import android.view.Gravity
import android.widget.TextView
import io.github.nuke.oss.feature.api.FeatureEntry
import io.github.nuke.oss.feature.api.FeatureScope
import io.github.nuke.oss.feature.api.stringOption
import io.github.nuke.oss.feature.common.AddedViews
import io.github.nuke.oss.feature.common.colorOf
import io.github.nuke.oss.feature.common.dateText
import io.github.nuke.oss.query.defs.ChatScreenQueries
import io.github.nuke.oss.runtime.annotation.Category
import io.github.nuke.oss.runtime.annotation.Feature
import io.github.nuke.oss.runtime.annotation.Requires

/** Writes below every message when it was sent. */
@Feature(id = "chat.message_time", category = Category.CHAT, hotToggle = true)
@Requires(queries = [ChatScreenQueries.Message::class, ChatScreenQueries.Adapter::class, ChatScreenQueries.CreateRow::class, ChatScreenQueries.BindRow::class])
object MessageTime : FeatureEntry {

    val format = stringOption(maxLength = 64)
    val color = stringOption(maxLength = 9)

    private const val TAG = "nuke:message_time"

    override fun FeatureScope.install() {
        val added = AddedViews(this)
        watchRows { row, message ->
            val time = message.createdAt ?: return@watchRows
            val column = Bubble.of(row)?.column ?: return@watchRows
            val label = column.findViewWithTag(TAG) ?: TextView(column.context).also {
                it.tag = TAG
                it.textSize = 11f
                added.add(it, column)
            }
            label.text = dateText(time, config[format].ifBlank { "yyyy-MM-dd HH:mm:ss" })
            label.setTextColor(colorOf(config[color]) ?: Color.GRAY)
            label.gravity = if (message.isOwn) Gravity.END else Gravity.START
        }
    }
}
