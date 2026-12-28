package io.github.nuke.oss.feature.chat

import io.github.nuke.oss.capability.client.CapResult
import io.github.nuke.oss.capability.model.Conversations
import io.github.nuke.oss.capability.model.Peer
import io.github.nuke.oss.capability.model.PeerType
import io.github.nuke.oss.capability.spec.account.GetAccount
import io.github.nuke.oss.capability.spec.reward.ClaimSparks
import io.github.nuke.oss.feature.api.FeatureEntry
import io.github.nuke.oss.feature.api.FeatureScope
import io.github.nuke.oss.feature.api.intOption
import io.github.nuke.oss.feature.api.peerListOption
import io.github.nuke.oss.feature.common.DayBook
import io.github.nuke.oss.feature.common.MINUTE_MS
import io.github.nuke.oss.feature.common.Today
import io.github.nuke.oss.feature.common.accountNow
import io.github.nuke.oss.feature.common.repeatedly
import io.github.nuke.oss.host.storage.RecordBook
import io.github.nuke.oss.host.storage.RecordBook.Outcome
import io.github.nuke.oss.i18n.R
import io.github.nuke.oss.i18n.Strings
import io.github.nuke.oss.runtime.annotation.Category
import io.github.nuke.oss.runtime.annotation.Feature
import io.github.nuke.oss.runtime.annotation.Requires
import java.io.File

/** Claims once a day the sparks that streaks have earned, from the chosen friends or from all. */
@Feature(id = "chat.auto_sparks", category = Category.CHAT_EXTRAS, hotToggle = true)
@Requires(capabilities = [GetAccount::class, ClaimSparks::class])
object AutoSparks : FeatureEntry {
    val friends = peerListOption(groups = false, maxItems = 500)
    val hour = intOption(21, 0..23)
    val minute = intOption(0, 0..59)

    override fun FeatureScope.install() {
        // Douyin loads the chats after it started.
        repeatedly(30_000) { round(System::currentTimeMillis) }
    }

    /** Claims if that is due, and tells how many ms to wait. The day is done once the rewards of one chat could be read and each chosen friend was tried. */
    internal fun FeatureScope.round(now: () -> Long): Long {
        fun today() = Today(now(), config[hour], config[minute])
        val done = DayBook(File(folder, "claimed.json")) { today().day }
        val today = today()
        if (!today.isReached) return MINUTE_MS
        val account = accountNow() ?: return MINUTE_MS
        if (done.isDone(account, today.day)) return MINUTE_MS
        val chosen = config[friends]
        // Those of another account must not turn into all friends.
        val peers = if (chosen.isEmpty()) listOf(null) else chosen.filter { Conversations.friendOf(it, account) != null }.map { Peer(PeerType.FRIEND, it) }
        if (peers.isEmpty()) return MINUTE_MS
        val records = RecordBook(folder, now)
        val title = Strings.get(R.string.notice_sparks)
        when (val result = claimNow(ClaimSparks, peers)) {
            is CapResult.Err -> records.add(title, Outcome.FAILED, result.error.message)
            is CapResult.Ok -> with(result.value) {
                if (scanned > 0 && (next == null || chosen.isEmpty())) {
                    done.mark(account, today.day)
                    records.add(title, Outcome.DONE, Strings.get(R.string.notice_sparks_done, claimed, already, failed + unknown + unavailable) + details.take(1).joinToString("") { "\n$it" })
                    return MINUTE_MS
                }
                records.add(title, Outcome.FAILED, details.lastOrNull() ?: Strings.get(R.string.notice_sparks_none))
            }
        }
        return RETRY_MS
    }

    private const val RETRY_MS = 10 * MINUTE_MS
}
