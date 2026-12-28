package io.github.nuke.oss.feature.sharing

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.Bundle
import android.util.Base64
import android.view.View
import android.view.ViewGroup
import android.view.accessibility.AccessibilityNodeInfo
import io.github.nuke.oss.capability.client.CapResult
import io.github.nuke.oss.capability.model.Conversations
import io.github.nuke.oss.capability.spec.account.GetAccount
import io.github.nuke.oss.capability.spec.contact.ListFriends
import io.github.nuke.oss.feature.api.FeatureEntry
import io.github.nuke.oss.feature.api.FeatureScope
import io.github.nuke.oss.feature.api.PeerGroup
import io.github.nuke.oss.feature.api.after
import io.github.nuke.oss.feature.api.before
import io.github.nuke.oss.feature.api.peerGroupsOption
import io.github.nuke.oss.feature.common.accountNow
import io.github.nuke.oss.feature.common.download
import io.github.nuke.oss.feature.common.dp
import io.github.nuke.oss.feature.common.friendsNow
import io.github.nuke.oss.feature.common.onCloseUi
import io.github.nuke.oss.feature.common.only
import io.github.nuke.oss.host.im.FriendUsers
import io.github.nuke.oss.host.reflect.Members
import io.github.nuke.oss.i18n.R
import io.github.nuke.oss.query.defs.ContactQueries
import io.github.nuke.oss.query.defs.ShareQueries
import io.github.nuke.oss.runtime.annotation.Category
import io.github.nuke.oss.runtime.annotation.Feature
import io.github.nuke.oss.runtime.annotation.Requires
import io.github.nuke.oss.runtime.hook.Outcome
import io.github.nuke.oss.runtime.hook.arg
import io.github.nuke.oss.runtime.log.Log
import java.io.File
import java.io.IOException
import java.lang.ref.WeakReference
import java.util.WeakHashMap
import java.util.concurrent.atomic.AtomicBoolean

/** Shows the user's groups of friends in front of the friends in the share panel. A tap shares with everybody in the group, or with nobody. */
@Feature(id = "sharing.friend_groups", category = Category.SHARING, hotToggle = true)
@Requires(
    queries = [
        ShareQueries.NewFriendList::class, ShareQueries.ShareWith::class, ShareQueries.SharedThing::class, ShareQueries.ListView::class, ShareQueries.ListGrid::class,
        ShareQueries.ListDecoration::class, ShareQueries.ListTouch::class, ContactQueries.ImService::class, ContactQueries.Friends::class,
    ],
    capabilities = [GetAccount::class, ListFriends::class],
)
object FriendGroups : FeatureEntry {

    val groups = peerGroupsOption()

    /** The list of friends that was tapped. It must still show the same post when the share starts. */
    private class Panel(arguments: Any, thing: Any, list: View, private val thingOf: (Any) -> Any?) {
        private val arguments = WeakReference(arguments)
        private val thing = WeakReference(thing)
        private val list = WeakReference(list)
        fun thing(): Any? = thing.get()?.takeIf { list.get()?.isAttachedToWindow == true && arguments.get()?.let(thingOf) === it }
    }

    override fun FeatureScope.install() {
        val create = queries.constructor(ShareQueries.NewFriendList)
        val thingOf = create.parameterTypes.single().only(queries.clazz(ShareQueries.SharedThing))
        val listOf = create.declaringClass.only(queries.clazz(ShareQueries.ListView))
        val tools = StripTools(queries.clazz(ShareQueries.ListDecoration), queries.clazz(ShareQueries.ListTouch), queries.clazz(ShareQueries.ListGrid))
        val share = GroupShare(queries.method(ShareQueries.ShareWith).apply { isAccessible = true }) { post(action = it) }
        val isSharing = AtomicBoolean()
        // Main thread.
        val strips = WeakHashMap<View, GroupStrip>()
        after(create) {
            val arguments = args[0] ?: return@after
            val thing = thingOf.get(arguments) ?: return@after
            val list = listOf.get(receiver) as? ViewGroup ?: return@after
            val chosen = config[groups].ifEmpty { return@after }
            val panel = Panel(arguments, thing, list, thingOf::get)
            post {
                val shown = chosen.map { GroupStrip.Group(it.name, it.peers.size) }
                strips.remove(list)?.remove()
                strips[list] = GroupStrip(list, shown, tools, { Log.w("friend_groups_failed", it) }) { at ->
                    // Comes out of the list's handling of a touch.
                    if (isSharing.compareAndSet(false, true)) background { shareWith(chosen[at], panel, share, isSharing) } else ui.toast(R.string.notice_group_busy)
                }.also { it.show() }
                loadPictures(chosen, shown, list)
            }
        }
        // Painted groups are no views; these are the list's own words to a screen reader.
        after(View::class.java.getMethod("onInitializeAccessibilityNodeInfo", AccessibilityNodeInfo::class.java)) { strips[receiver as View]?.describe(arg(0)) }
        before(View::class.java.getMethod("performAccessibilityAction", Int::class.javaPrimitiveType, Bundle::class.java)) {
            if (strips[receiver as View]?.perform(arg(0)) == true) returnEarly(true)
        }
        onCloseUi { strips.values.forEach(GroupStrip::remove) }
    }

    private fun FeatureScope.shareWith(group: PeerGroup, panel: Panel, share: GroupShare, isSharing: AtomicBoolean) = try {
        val friends = FriendUsers(queries.method(ContactQueries.ImService), queries.method(ContactQueries.Friends))
        val account = accountNow()
        val users = if (account == null) null else friends.all()?.let { all -> usersOf(group, account, all) }
        val thing = panel.thing()
        when {
            users == null -> ui.toast(R.string.notice_group_not_friends, group.name)
            thing == null -> ui.toast(R.string.notice_group_panel_gone)
            else -> {
                ui.toast(R.string.notice_group_sharing, group.name, users.size)
                val result = share.run({ friends.service()?.let { Members.callOrNull(it, "getShareService") } }, thing, users)
                if (result.wasSent) ui.toast(R.string.notice_group_shared, result.done, result.failed, result.unknown)
                else ui.toast(R.string.notice_group_not_shared, result.error.orEmpty())
            }
        }
    } finally {
        isSharing.set(false)
    }

    /** Null unless every one is a friend of [account] now: a group never gets a share in part. */
    internal fun usersOf(group: PeerGroup, account: String, friends: List<Any>): List<Any>? {
        val byUid = friends.associateBy(FriendUsers::uidOf)
        return group.peers.map { peer -> Conversations.friendOf(peer, account)?.let(byUid::get) ?: return null }
    }

    /** The user's own picture for the group, or that of the first friend in it. */
    private fun FeatureScope.loadPictures(groups: List<PeerGroup>, shown: List<GroupStrip.Group>, list: View) {
        val size = list.context.dp(2 * GroupStrip.RADIUS).toInt()
        background {
            val friends = if (groups.all { it.picture.isNotEmpty() }) emptyMap() else (friendsNow() as? CapResult.Ok)?.value.orEmpty().associateBy { it.peer.id }
            groups.forEachIndexed { index, group ->
                val picture = try {
                    val bytes = if (group.picture.isNotEmpty()) Base64.decode(group.picture.substringAfter(','), Base64.DEFAULT) else friends[group.peers.first()]?.avatarUrl?.let { load(it) }
                    bytes?.let { decode(it, size) }
                } catch (_: IOException) {
                    null
                } catch (_: IllegalArgumentException) {
                    null
                } ?: return@forEachIndexed
                post {
                    shown[index].picture = picture
                    list.invalidate()
                }
            }
        }
    }

    private fun FeatureScope.load(url: String): ByteArray {
        val file = File.createTempFile("picture", null, folder.apply { mkdirs() })
        return try {
            download(url, file, MAX_PICTURE)
            file.readBytes()
        } finally {
            file.delete()
        }
    }

    /** Not much larger than [size]. */
    private fun decode(bytes: ByteArray, size: Int): Bitmap? {
        val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)
        val smaller = minOf(options.outWidth, options.outHeight) / size.coerceAtLeast(1)
        return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = smaller.coerceAtLeast(1) })
    }

    private const val MAX_PICTURE = 2L shl 20
}
