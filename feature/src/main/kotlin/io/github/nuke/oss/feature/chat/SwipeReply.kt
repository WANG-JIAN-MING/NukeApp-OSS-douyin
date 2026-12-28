package io.github.nuke.oss.feature.chat

import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import io.github.nuke.oss.feature.api.FeatureEntry
import io.github.nuke.oss.feature.api.FeatureScope
import io.github.nuke.oss.feature.api.after
import io.github.nuke.oss.feature.common.onCloseUi
import io.github.nuke.oss.host.reflect.HostProxy
import io.github.nuke.oss.host.reflect.Members
import io.github.nuke.oss.i18n.R
import io.github.nuke.oss.query.defs.ChatScreenQueries
import io.github.nuke.oss.runtime.annotation.Category
import io.github.nuke.oss.runtime.annotation.Feature
import io.github.nuke.oss.runtime.annotation.Requires
import io.github.nuke.oss.runtime.hook.Outcome
import java.lang.ref.WeakReference
import java.util.WeakHashMap
import kotlin.math.abs

/** A swipe to the left over a message answers it, as "reply" in its menu does. */
@Feature(id = "chat.swipe_reply", category = Category.CHAT, hotToggle = true)
@Requires(
    queries = [
        ChatScreenQueries.Message::class, ChatScreenQueries.Adapter::class, ChatScreenQueries.CreateRow::class, ChatScreenQueries.BindRow::class,
        ChatScreenQueries.ChatLogic::class, ChatScreenQueries.Reply::class,
    ],
)
object SwipeReply : FeatureEntry {

    /** Shows messages that were forwarded together; there is nothing to write into. */
    private const val MERGED = "ShareMergeShowActivity"
    private const val LISTENER = "androidx.recyclerview.widget.RecyclerView\$OnItemTouchListener"

    override fun FeatureScope.install() {
        val reply = queries.method(ChatScreenQueries.Reply).apply { isAccessible = true }
        val logic = queries.method(ChatScreenQueries.ChatLogic).declaringClass
        val menu = reply.declaringClass.declaredConstructors.firstOrNull { it.parameterCount == 1 && it.parameterTypes[0].isAssignableFrom(logic) }
        checkNotNull(menu) { "The menu of a message is not made from the chat" }.isAccessible = true
        val made = logic.declaredConstructors.filter { !it.isSynthetic }

        // Of the chat that was opened last.
        var chat = WeakReference<Any>(null)
        after(*made.toTypedArray()) { if (outcome is Outcome.Returned) chat = WeakReference(receiver) }

        val messages = WeakHashMap<View, ChatMessage>()
        fun answer(row: View) {
            val message = messages[row]?.host ?: return
            if (ui.activity?.javaClass?.simpleName == MERGED) return
            // The feature was turned on while the chat was open.
            val open = chat.get() ?: return ui.toast(R.string.notice_swipe_reply_reopen)
            val target = menu.newInstance(open)
            if (reply.parameterCount == 3) reply.invoke(target, message, "click_menu_reply", false) else reply.invoke(target, message, false)
        }

        val lists = WeakHashMap<Any, Any>()
        onCloseUi { for ((list, listener) in lists) Members.callOrNull(list, "removeOnItemTouchListener", listener) }
        watchRows({ list, _ ->
            if (list is ViewGroup && list !in lists) {
                val listener = watchTouches(list) { row -> post { answer(row) } }
                lists[list] = listener
                Members.call(list, "addOnItemTouchListener", listener)
            }
        }) { row, message -> messages[row] = message }
    }

    /** Such a listener sees every touch and takes none. */
    private fun watchTouches(list: ViewGroup, onSwipe: (View) -> Unit): Any {
        val swipe = Swipe()
        var row: WeakReference<View>? = null
        val held = WeakReference(list)
        return HostProxy.create(Class.forName(LISTENER, false, list.javaClass.classLoader)) { method, arguments ->
            val event = arguments.getOrNull(1) as? MotionEvent
            val touched = held.get()
            if (method.name == "onInterceptTouchEvent" && event != null && touched != null) when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    row = touched.rowAt(event.x, event.y)?.let(::WeakReference)
                    swipe.down(event.x, event.y)
                }
                MotionEvent.ACTION_UP -> if (swipe.up(event.x, event.y, touched.width)) row?.get()?.let(onSwipe)
                MotionEvent.ACTION_CANCEL -> swipe.cancel()
            }
            null
        }
    }

    private fun ViewGroup.rowAt(x: Float, y: Float): View? =
        (0 until childCount).map(::getChildAt).firstOrNull { x >= it.left && x <= it.right && y >= it.top && y <= it.bottom }
}

/** A swipe to the left goes over a fifth of the list at least, and more sideways than up or down. */
internal class Swipe {
    private var start: Pair<Float, Float>? = null

    fun down(x: Float, y: Float) {
        start = x to y
    }

    fun cancel() {
        start = null
    }

    fun up(x: Float, y: Float, width: Int): Boolean {
        val (fromX, fromY) = start ?: return false
        start = null
        return width > 0 && fromX - x > width / 5f && abs(y - fromY) < (fromX - x) / 2
    }
}
