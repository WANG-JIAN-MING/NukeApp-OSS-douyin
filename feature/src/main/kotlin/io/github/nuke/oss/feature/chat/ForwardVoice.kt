package io.github.nuke.oss.feature.chat

import io.github.nuke.oss.capability.client.CallOptions
import io.github.nuke.oss.capability.client.CapResult
import io.github.nuke.oss.capability.spec.account.GetAccount
import io.github.nuke.oss.capability.spec.contact.ListFriends
import io.github.nuke.oss.capability.spec.group.ListGroups
import io.github.nuke.oss.feature.api.FeatureEntry
import io.github.nuke.oss.feature.api.FeatureScope
import io.github.nuke.oss.feature.api.before
import io.github.nuke.oss.feature.common.ObjectSearch
import io.github.nuke.oss.feature.common.allFriends
import io.github.nuke.oss.feature.common.allGroups
import io.github.nuke.oss.feature.common.chooseMany
import io.github.nuke.oss.host.im.Address
import io.github.nuke.oss.host.im.Receipt
import io.github.nuke.oss.host.reflect.HostProxy
import io.github.nuke.oss.i18n.R
import io.github.nuke.oss.query.defs.ChatScreenQueries
import io.github.nuke.oss.query.defs.MessageQueries
import io.github.nuke.oss.query.defs.VoiceQueries
import io.github.nuke.oss.runtime.annotation.Category
import io.github.nuke.oss.runtime.annotation.Feature
import io.github.nuke.oss.runtime.annotation.Requires
import java.lang.reflect.InvocationTargetException

/** Offers "forward" for voice messages too, and sends a copy to each friend and group that the user chooses. */
@Feature(id = "chat.forward_voice", category = Category.CHAT, hotToggle = true)
@Requires(
    queries = [
        ChatScreenQueries.Message::class, VoiceQueries.Content::class, VoiceQueries.NewMenu::class, VoiceQueries.MayForward::class,
        VoiceQueries.Forward::class, VoiceQueries.ForwardInThread::class, VoiceQueries.ToJson::class, VoiceQueries.FromJson::class,
        MessageQueries.NewSender::class, MessageQueries.SetContent::class, MessageQueries.SetUser::class, MessageQueries.Send::class,
        MessageQueries.SenderTask::class, MessageQueries.TaskConversation::class,
    ],
    capabilities = [GetAccount::class, ListFriends::class, ListGroups::class],
)
object ForwardVoice : FeatureEntry {

    private const val LIMIT = 20
    private const val ANSWER_MS = 30_000L

    /** Sent and received whole, as the IM SDK counts. */
    private val WHOLE = setOf<Any?>(2, 5)

    internal class Receiver(val name: String, val address: Address)

    override fun FeatureScope.install() {
        val gate = queries.method(VoiceQueries.MayForward)
        before(VoiceQueries.NewMenu) {
            val message = args[2]?.let(::ChatMessage) ?: return@before
            val allowed = args[4] ?: return@before
            if (VoiceContent.isVoice(args[3]) && canForward(message)) args[4] = withForward(gate.declaringClass, gate.name, allowed)
        }

        val contents = ObjectSearch(queries.clazz(VoiceQueries.Content), depth = 1)
        val messages = ObjectSearch(queries.clazz(ChatScreenQueries.Message), depth = 1)
        var isSending = false
        before(VoiceQueries.Forward, VoiceQueries.ForwardInThread) {
            val content = contents.find(receiver)?.takeIf(VoiceContent::isVoice) ?: return@before
            // Douyin's own way needs something to share, which a recording does not have.
            returnEarly(null)
            val message = messages.find(receiver)?.let(::ChatMessage)
            val voice = VoiceContent.of(this@install, content).takeIf { message != null && canForward(message) }
            when {
                voice == null -> ui.toast(R.string.notice_forward_impossible)
                isSending -> ui.toast(R.string.notice_forward_busy)
                else -> account { result ->
                    // The user chooses among the friends of this one.
                    val owner = (result as? CapResult.Ok)?.value?.uid ?: return@account ui.toast(R.string.notice_forward_failed, (result as? CapResult.Err)?.error?.message.orEmpty())
                    chooseReceivers { receivers ->
                        if (isSending) return@chooseReceivers ui.toast(R.string.notice_forward_busy)
                        isSending = true
                        ui.toast(R.string.notice_forward_started)
                        sendAll(voice, receivers, owner) { isSending = false }
                    }
                }
            }
        }
    }

    private fun canForward(message: ChatMessage): Boolean = message.read("getMsgStatus") in WHOLE && message.read("isRecalled") != true

    /** Answers one question with yes and passes all others on. */
    private fun withForward(type: Class<*>, question: String, allowed: Any): Any = HostProxy.create(type) { method, arguments ->
        if (method.name == question && method.parameterCount == 0) return@create true
        try {
            method.apply { isAccessible = true }.invoke(allowed, *arguments)
        } catch (e: InvocationTargetException) {
            throw e.targetException
        }
    }

    /** Main thread. */
    private fun FeatureScope.account(onResult: (CapResult<GetAccount.Response>) -> Unit) = caps.newCall(GetAccount, Unit, CallOptions(callbackOnMain = true)).enqueue(onResult)

    private fun FeatureScope.chooseReceivers(onChoice: (List<Receiver>) -> Unit) = allFriends { friends ->
        if (friends !is CapResult.Ok) return@allFriends ui.toast(R.string.notice_forward_failed, (friends as CapResult.Err).error.message)
        allGroups { groups ->
            // Friends are worth having without the groups.
            val all = friends.value.map { Receiver(it.name, Address.User(it.uid)) } +
                (groups as? CapResult.Ok)?.value.orEmpty().map { Receiver("👥 ${it.name}", Address.Conversation(it.peer.id)) }
            if (all.isEmpty()) return@allGroups ui.toast(R.string.notice_forward_nobody)
            chooseMany(R.string.notice_forward_title, all.map { it.name }, R.string.notice_forward_send, LIMIT) { onChoice(it.map(all::get)) }
        }
    }

    /** One after the other, as long as [owner] is logged in. Whatever goes wrong or stays unknown ends it, and nothing is sent twice. */
    internal fun FeatureScope.sendAll(voice: VoiceContent, receivers: List<Receiver>, owner: String, onEnd: () -> Unit) {
        val sender = contentSender()
        fun end(text: Int, vararg args: Any) {
            onEnd()
            ui.toast(text, *args)
        }
        fun send(at: Int) {
            if (at == receivers.size) return end(R.string.notice_forward_done, at)
            account { user ->
                if ((user as? CapResult.Ok)?.value?.uid != owner) return@account end(R.string.notice_forward_other_account, at, receivers.size)
                var isOver = false
                val timeout = post(ANSWER_MS) {
                    isOver = true
                    end(R.string.notice_forward_no_answer, at, receivers.size)
                }
                sender.send(receivers[at].address, voice.copy()) { receipt ->
                    post {
                        if (isOver) return@post
                        timeout.cancel()
                        when (receipt) {
                            is Receipt.Sent -> send(at + 1)
                            is Receipt.Failed -> end(R.string.notice_forward_stopped, at, receivers.size, receipt.message)
                        }
                    }
                }
            }
        }
        send(0)
    }
}
