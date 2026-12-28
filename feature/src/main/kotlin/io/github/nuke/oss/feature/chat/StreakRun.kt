package io.github.nuke.oss.feature.chat

import io.github.nuke.oss.capability.client.CapResult
import io.github.nuke.oss.capability.model.Conversations
import io.github.nuke.oss.capability.model.Element
import io.github.nuke.oss.capability.model.Peer
import io.github.nuke.oss.capability.model.PeerType
import io.github.nuke.oss.capability.spec.message.SendMessage
import io.github.nuke.oss.feature.api.FeatureScope
import io.github.nuke.oss.feature.common.DayBook
import io.github.nuke.oss.feature.common.JsonBook
import io.github.nuke.oss.feature.common.MINUTE_MS
import io.github.nuke.oss.feature.common.Today
import io.github.nuke.oss.feature.common.accountNow
import io.github.nuke.oss.feature.common.fetchText
import io.github.nuke.oss.feature.common.friendNames
import io.github.nuke.oss.feature.common.isTooEarly
import io.github.nuke.oss.feature.common.isUncertain
import io.github.nuke.oss.host.im.Address
import io.github.nuke.oss.host.im.Receipt
import io.github.nuke.oss.host.storage.RecordBook
import io.github.nuke.oss.host.storage.RecordBook.Outcome
import io.github.nuke.oss.i18n.R
import io.github.nuke.oss.i18n.Strings
import java.io.File
import java.io.IOException
import java.time.ZoneId
import java.util.concurrent.ArrayBlockingQueue
import java.util.concurrent.TimeUnit
import org.json.JSONObject

/**
 * The daily messages of [AutoStreak]. That a friend gets one is on disk before it is sent, and it is not sent again that day whatever comes of
 * it, unless certainly nothing was sent. Options that were changed after the time of the day count from the next day.
 */
internal class StreakRun(
    private val scope: FeatureScope,
    private val now: () -> Long = System::currentTimeMillis,
    private val pause: (Long) -> Unit = Thread::sleep,
    private val fetch: (String) -> String = { fetchText(it, 32 * 1024, 5_000) },
) {
    private class Sent(val outcome: Outcome, val detail: String, val isTooEarly: Boolean = false)

    /** The message for one day; [remark] says how it came about. */
    private class Daily(val day: Long, val plan: String, val remark: String, val send: (peer: String, uid: String) -> Sent)

    private val config = scope.config
    private val sent = DayBook(File(scope.folder, "sent.json")) { today().day }
    private val plans = JsonBook(File(scope.folder, "plan.json"), ::JSONObject)
    private val records = RecordBook(scope.folder, now)
    private var daily: Daily? = null

    private fun today() = Today(now(), config[AutoStreak.hour], config[AutoStreak.minute])

    private fun plan(): String = with(AutoStreak) {
        listOf(config[friends].sorted(), config[message], config[text], config[sentenceUrl], config[hour], config[minute], ZoneId.systemDefault())
    }.hashCode().toString()

    /** Sends what is due, and tells how many ms to wait. */
    fun round(): Long {
        val plan = plan()
        val today = today()
        // Asked before the time of the day too, or the options would seem to be new then.
        val since = since(plan, today.now)
        if (!today.isReached || today.at < since) return MINUTE_MS
        val account = scope.accountNow() ?: return MINUTE_MS
        val due = config[AutoStreak.friends].mapNotNull { peer -> Conversations.friendOf(peer, account)?.let { peer to it } }.filterNot { sent.isDone(it.first, today.day) }
        if (due.isEmpty()) return MINUTE_MS
        val message = try {
            daily?.takeIf { it.day == today.day && it.plan == plan } ?: prepare(today.day, plan).also { daily = it }
        } catch (e: Exception) {
            records.add(Strings.get(R.string.notice_streak_message), Outcome.FAILED, e.message ?: e.javaClass.name)
            return RETRY_MS
        }
        val names = scope.friendNames()
        for ((index, friend) in due.withIndex()) {
            if (index > 0) pause(GAP_MS)
            // Each message takes a while, and in that time anything may have changed.
            if (scope.accountNow() != account || plan() != plan || today().let { it.day != today.day || !it.isReached } || scope.isClosed) return MINUTE_MS
            val (peer, uid) = friend
            sent.mark(peer, today.day)
            val record = records.add(names[peer] ?: uid, Outcome.UNKNOWN, message.remark)
            val result = try {
                message.send(peer, uid)
            } catch (e: Exception) {
                Sent(Outcome.UNKNOWN, e.message ?: e.javaClass.name)
            }
            records.finish(record, result.outcome, listOf(message.remark, result.detail).filter { it.isNotEmpty() }.joinToString("\n"))
            if (result.isTooEarly) {
                sent.forget(peer)
                return RETRY_MS
            }
        }
        return MINUTE_MS
    }

    /** When these options were seen first. */
    private fun since(plan: String, now: Long): Long {
        val known = plans.read()
        if (known.optString("plan") == plan) return known.optLong("since")
        plans.change { it.put("plan", plan).put("since", now) }
        return now
    }

    private fun prepare(day: Long, plan: String): Daily {
        val text = config[AutoStreak.text].trim()
        return when (config[AutoStreak.message]) {
            AutoStreak.Message.EMOJI -> {
                val emoji = StreakEmoji.of(scope) ?: error(Strings.get(R.string.notice_streak_no_emoji))
                // Fails before anybody is counted as done when Douyin has not loaded it yet.
                emoji.create()
                Daily(day, plan, "") { _, uid -> sendContent(uid, emoji.create()) }
            }
            AutoStreak.Message.TEXT -> Daily(day, plan, "") { peer, _ -> sendText(peer, text) }.also { requireText(text) }
            AutoStreak.Message.SENTENCE -> try {
                val sentence = fetch(config[AutoStreak.sentenceUrl]).trim()
                if (sentence.isEmpty() || sentence.length > MAX_TEXT) throw IOException("The sentence has ${sentence.length} characters")
                Daily(day, plan, "") { peer, _ -> sendText(peer, sentence) }
            } catch (e: IOException) {
                requireText(text)
                Daily(day, plan, Strings.get(R.string.notice_streak_other_text, e.message ?: e.javaClass.name)) { peer, _ -> sendText(peer, text) }
            }
        }
    }

    private fun requireText(text: String) = check(text.isNotEmpty()) { Strings.get(R.string.notice_streak_no_text) }

    private fun sendText(peer: String, text: String): Sent =
        when (val result = scope.caps.newCall(SendMessage, SendMessage.Request(Peer(PeerType.FRIEND, peer), Element.Text(text))).execute()) {
            is CapResult.Ok -> done(result.value.codes)
            is CapResult.Err -> with(result.error) { Sent(if (isUncertain) Outcome.UNKNOWN else Outcome.FAILED, message, isTooEarly) }
        }

    private fun sendContent(uid: String, content: Any): Sent {
        val receipts = ArrayBlockingQueue<Receipt>(1)
        scope.contentSender().send(Address.User(uid), content, receipts::offer)
        return when (val receipt = receipts.poll(ANSWER_MS, TimeUnit.MILLISECONDS)) {
            null -> Sent(Outcome.UNKNOWN, Strings.get(R.string.notice_streak_no_answer))
            is Receipt.Sent -> done(receipt.codes)
            is Receipt.Failed -> Sent(Outcome.FAILED, receipt.message)
        }
    }

    /** Codes other than 0 say that the message was taken but may not reach the friend. */
    private fun done(codes: List<String>) = Sent(Outcome.DONE, codes.filter { it != "0" }.joinToString())

    private companion object {
        const val RETRY_MS = 10 * MINUTE_MS
        const val GAP_MS = 1_000L
        const val ANSWER_MS = 30_000L
        const val MAX_TEXT = 500
    }
}
