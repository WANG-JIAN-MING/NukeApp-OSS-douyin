package io.github.nuke.oss.feature.chat

import android.view.ContextThemeWrapper
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.PopupMenu
import io.github.nuke.oss.capability.Capability
import io.github.nuke.oss.capability.client.CapResult
import io.github.nuke.oss.capability.model.ClaimReport
import io.github.nuke.oss.capability.model.ClaimRequest
import io.github.nuke.oss.capability.spec.conversation.MarkAllRead
import io.github.nuke.oss.capability.spec.reward.ClaimCloseness
import io.github.nuke.oss.capability.spec.reward.ClaimSparks
import io.github.nuke.oss.feature.api.FeatureEntry
import io.github.nuke.oss.feature.api.FeatureScope
import io.github.nuke.oss.feature.api.after
import io.github.nuke.oss.feature.api.before
import io.github.nuke.oss.feature.common.isNight
import io.github.nuke.oss.feature.common.onCloseUi
import io.github.nuke.oss.i18n.R
import io.github.nuke.oss.i18n.Strings
import io.github.nuke.oss.query.defs.ChatScreenQueries
import io.github.nuke.oss.runtime.annotation.Category
import io.github.nuke.oss.runtime.annotation.Feature
import io.github.nuke.oss.runtime.annotation.Requires
import io.github.nuke.oss.runtime.hook.Outcome
import io.github.nuke.oss.runtime.log.Log
import java.lang.ref.WeakReference
import java.util.WeakHashMap

/** A long press on the tab with the messages offers to mark all as read and to claim what streaks have earned. */
@Feature(id = "chat.message_tab_menu", category = Category.CHAT_EXTRAS, hotToggle = true)
@Requires(
    queries = [ChatScreenQueries.NewTab::class, ChatScreenQueries.TabId::class, ChatScreenQueries.TabView::class],
    capabilities = [MarkAllRead::class, ClaimSparks::class, ClaimCloseness::class],
)
object MessageTabMenu : FeatureEntry {

    private const val MESSAGES = "homepage_notification"

    private class Mark(val tab: WeakReference<View>, val couldBePressed: Boolean)

    override fun FeatureScope.install() {
        val idOf = queries.method(ChatScreenQueries.TabId).apply { isAccessible = true }
        val viewOf = queries.method(ChatScreenQueries.TabView).apply { isAccessible = true }
        val marks = WeakHashMap<View, Mark>()
        var open: PopupMenu? = null

        // A view that takes no long press is never asked for one. The tab and what is in it both may be the one that is touched.
        fun mark(tab: Any?, content: Any?) {
            if (tab !is View || idOf.invoke(tab) != MESSAGES) return
            for (view in listOfNotNull(tab, content as? View)) {
                if (view !in marks) marks[view] = Mark(WeakReference(tab), view.isLongClickable)
                view.isLongClickable = true
            }
        }
        after(ChatScreenQueries.TabView) { (outcome as? Outcome.Returned)?.value?.let { mark(receiver, it) } }
        after(queries.constructor(ChatScreenQueries.NewTab)) { if (outcome is Outcome.Returned) mark(receiver, viewOf.invoke(receiver)) }
        val float = Float::class.javaPrimitiveType
        before(View::class.java.getMethod("performLongClick"), View::class.java.getMethod("performLongClick", float, float)) {
            val tab = marks[receiver]?.tab?.get()?.takeIf { it.isShown } ?: return@before
            open = try {
                menu(tab).apply { show() }
            } catch (e: WindowManager.BadTokenException) {
                // The window is about to go; the press is Douyin's then.
                return@before Log.w("tab_menu_failed", e)
            }
            returnEarly(true)
        }
        onCloseUi {
            open?.dismiss()
            for ((view, mark) in marks) view.isLongClickable = mark.couldBePressed
        }
    }

    private fun FeatureScope.menu(tab: View): PopupMenu {
        val theme = if (tab.context.isNight) android.R.style.Theme_DeviceDefault else android.R.style.Theme_DeviceDefault_Light
        return PopupMenu(ContextThemeWrapper(tab.context, theme), tab, Gravity.CENTER_HORIZONTAL).apply {
            fun add(text: Int, action: () -> Unit) = menu.add(Strings.get(text)).setOnMenuItemClickListener { true.also { post(action = action) } }
            add(R.string.notice_tab_read_all) { markAllRead() }
            add(R.string.notice_tab_sparks) { claim(R.string.notice_tab_sparks, ClaimSparks) }
            add(R.string.notice_tab_closeness) { claim(R.string.notice_tab_closeness, ClaimCloseness) }
        }
    }

    internal fun FeatureScope.markAllRead() = caps.newCall(MarkAllRead, Unit).enqueue {
        if (it is CapResult.Err) ui.toast(R.string.notice_tab_read_failed, it.error.message) else ui.toast(R.string.notice_tab_read_done)
    }

    private fun FeatureScope.claim(title: Int, capability: Capability<ClaimRequest, ClaimReport>) {
        ui.toast(R.string.notice_claim_started)
        claimAll(capability) { tellClaimed(Strings.get(title), it) }
    }
}
