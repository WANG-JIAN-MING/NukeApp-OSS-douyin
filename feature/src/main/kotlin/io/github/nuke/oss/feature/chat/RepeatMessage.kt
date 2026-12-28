package io.github.nuke.oss.feature.chat

import android.view.ViewGroup
import io.github.nuke.oss.feature.api.FeatureEntry
import io.github.nuke.oss.feature.api.FeatureScope
import io.github.nuke.oss.feature.common.AddedViews
import io.github.nuke.oss.host.reflect.HostProxy
import io.github.nuke.oss.host.reflect.Members
import io.github.nuke.oss.i18n.R
import io.github.nuke.oss.query.defs.ChatScreenQueries
import io.github.nuke.oss.runtime.annotation.Category
import io.github.nuke.oss.runtime.annotation.Feature
import io.github.nuke.oss.runtime.annotation.Requires
import java.lang.reflect.Modifier
import java.util.UUID

/** Puts a "+1" beside every message that sends the same into the chat again. */
@Feature(id = "chat.repeat_message", category = Category.CHAT, hotToggle = true)
@Requires(
    queries = [
        ChatScreenQueries.Message::class, ChatScreenQueries.Adapter::class, ChatScreenQueries.CreateRow::class, ChatScreenQueries.BindRow::class,
        ChatScreenQueries.NewMessage::class, ChatScreenQueries.SendStep::class,
    ],
)
object RepeatMessage : FeatureEntry {

    private val COPIED = listOf("Content", "ConversationId", "ConversationType", "MsgType")

    override fun FeatureScope.install() {
        val send = sender()
        val added = AddedViews(this)
        watchRows { row, message ->
            val bubble = Bubble.of(row) ?: return@watchRows
            val place = bubble.row ?: return@watchRows
            val mark = place.findViewWithTag(RepeatMark.TAG) ?: RepeatMark(bubble).also {
                it.layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT)
                added.add(it, place)
            }
            mark.isOwn = message.isOwn
            mark.onTap = { post { send(message) } }
        }
    }

    /** Sends a copy of a message as Douyin sends any other. */
    internal fun FeatureScope.sender(): (ChatMessage) -> Unit {
        val step = queries.method(ChatScreenQueries.SendStep).apply { isAccessible = true }
        check(step.parameterTypes[0] == queries.clazz(ChatScreenQueries.Message) && step.parameterTypes[2].isInterface) { "Messages are sent in another way" }
        val create = queries.constructor(ChatScreenQueries.NewMessage).apply { isAccessible = true }
        val single = step.declaringClass.declaredFields.first { Modifier.isStatic(it.modifiers) && it.type == step.declaringClass }.apply { isAccessible = true }
        val listener = HostProxy.create(step.parameterTypes[2]) { method, _ -> if (method.name == "onFailure") ui.toast(R.string.notice_repeat_failed) }
        return send@{ message ->
            if (message.content == null) return@send ui.toast(R.string.notice_repeat_failed)
            val copy = create.newInstance()
            Members.call(copy, "setUuid", UUID.randomUUID().toString())
            for (name in COPIED) Members.call(copy, "set$name", message.read("get$name"))
            step.invoke(checkNotNull(single.get(null)) { "Nothing sends messages yet" }, copy, LinkedHashMap<Any?, Any?>(), listener, 0, null)
        }
    }
}
