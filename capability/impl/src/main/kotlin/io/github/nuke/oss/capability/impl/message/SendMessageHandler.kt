package io.github.nuke.oss.capability.impl.message

import io.github.nuke.oss.capability.CapabilityHandler
import io.github.nuke.oss.capability.client.ErrorCode
import io.github.nuke.oss.capability.impl.contact.ContactReader
import io.github.nuke.oss.capability.impl.notReady
import io.github.nuke.oss.capability.model.Conversations
import io.github.nuke.oss.capability.model.Element
import io.github.nuke.oss.capability.model.Peer
import io.github.nuke.oss.capability.model.PeerType
import io.github.nuke.oss.capability.spec.message.SendMessage
import io.github.nuke.oss.capability.spi.Handler
import io.github.nuke.oss.capability.spi.HandlerContext
import io.github.nuke.oss.capability.spi.Reply
import io.github.nuke.oss.host.im.Address
import io.github.nuke.oss.host.im.ContentSender
import io.github.nuke.oss.host.im.Receipt
import io.github.nuke.oss.host.service.HostServices
import io.github.nuke.oss.query.QueryResults
import io.github.nuke.oss.query.defs.ContactQueries
import io.github.nuke.oss.query.defs.MessageQueries
import io.github.nuke.oss.query.defs.UploadQueries
import io.github.nuke.oss.runtime.annotation.Optional
import io.github.nuke.oss.runtime.annotation.Requires

@CapabilityHandler(SendMessage::class)
@Requires(
    queries = [
        MessageQueries.NewSender::class, MessageQueries.SetContent::class, MessageQueries.SetUser::class, MessageQueries.Send::class,
        MessageQueries.SenderTask::class, MessageQueries.TaskConversation::class, MessageQueries.NewText::class,
        ContactQueries.ImService::class, ContactQueries.Friends::class, ContactQueries.SingleConversationId::class, ContactQueries.ConversationModel::class,
    ],
)
@Optional(
    queries = [
        UploadQueries.UrlModel::class, UploadQueries.EncryptedUrlModel::class, UploadQueries.PhotoParam::class, UploadQueries.NewPicture::class,
        UploadQueries.PlainPicture::class, UploadQueries.GetUploader::class, UploadQueries.UploadImage::class, UploadQueries.UploadErrorCode::class,
    ],
)
internal class SendMessageHandler(private val host: HostServices, private val queries: QueryResults) : Handler<SendMessage.Request, SendMessage.Response> {
    private val sender = ContentSender(
        queries.method(MessageQueries.NewSender), queries.method(MessageQueries.SetContent), queries.method(MessageQueries.SetUser),
        queries.method(MessageQueries.Send), queries.field(MessageQueries.SenderTask), queries.field(MessageQueries.TaskConversation),
    )
    private val uploader = PictureUploader(queries)
    private val contacts = ContactReader(queries)
    private var pictures: () -> OutgoingPictures = { OutgoingPictures(host.folder("outgoing")) }

    /** For tests, which have other folders. */
    internal constructor(host: HostServices, queries: QueryResults, pictures: () -> OutgoingPictures) : this(host, queries) {
        this.pictures = pictures
    }

    override fun handle(ctx: HandlerContext, request: SendMessage.Request, reply: Reply<SendMessage.Response>) {
        val account = host.im()?.uid ?: return reply.notReady()
        val address = address(request.peer, account) ?: return reply.err(ErrorCode.INVALID_ARGUMENT, "The peer is no conversation of this account; take it from the list of friends or groups")
        // An id may be made up, or come from a message that wants to mislead whoever read it.
        if (!(isKnown(address, account) ?: return reply.notReady())) return reply.err(ErrorCode.NOT_FOUND, "The user has no such friend or group")
        when (val content = request.content) {
            is Element.Text -> send(ctx, account, address, text(content.text), reply)
            is Element.Image -> {
                if (!uploader.isAvailable) return reply.err(ErrorCode.UNAVAILABLE, "This version of Douyin has no known way to send a picture")
                val picture = try {
                    pictures().take(content)
                } catch (e: UnsendableException) {
                    return reply.err(ErrorCode.INVALID_ARGUMENT, e.message!!)
                }
                uploader.upload(picture) { result ->
                    guarded(reply) {
                        when (result) {
                            is Upload.Done -> send(ctx, account, address, result.content, reply)
                            is Upload.Failed -> reply.hostRejected(result.code?.toInt() ?: 0, "The picture was not uploaded: ${result.message}", retryable = true)
                        }
                    }
                }
            }
            is Element.Other -> reply.err(ErrorCode.INVALID_ARGUMENT, "Such content can only be received")
        }
    }

    private fun text(text: String): Any =
        checkNotNull(queries.method(MessageQueries.NewText).apply { isAccessible = true }.invoke(null, text)) { "Douyin made no text" }

    private fun address(peer: Peer, account: String): Address? = when (peer.type) {
        PeerType.FRIEND -> Conversations.friendOf(peer.id, account)?.let(Address::User)
        PeerType.GROUP -> peer.id.takeIf(Conversations::isGroup)?.let(Address::Conversation)
    }

    /** Null while the contacts are not loaded. */
    private fun isKnown(address: Address, account: String): Boolean? = when (address) {
        is Address.User -> contacts.friends()?.any { it.uid == address.uid }
        is Address.Conversation -> contacts.groups(account)?.any { it.conversationId == address.id }
    }

    private fun send(ctx: HandlerContext, account: String, address: Address, content: Any, reply: Reply<SendMessage.Response>) {
        // The caller has given up and may try again.
        if (ctx.isCanceled) return reply.err(ErrorCode.CANCELLED, "The call ended before the message was sent")
        if (host.im()?.uid != account) return reply.notReady()
        sender.send(address, content) { receipt ->
            guarded(reply) {
                when (receipt) {
                    is Receipt.Sent -> reply.ok(SendMessage.Response(receipt.msgId, receipt.codes))
                    is Receipt.Failed -> reply.hostRejected(receipt.code ?: 0, receipt.message)
                }
            }
        }
    }

    /** Nothing may be thrown into Douyin's callbacks. */
    private inline fun guarded(reply: Reply<*>, action: () -> Unit) = try {
        action()
    } catch (t: Throwable) {
        reply.fail(t)
    }
}
