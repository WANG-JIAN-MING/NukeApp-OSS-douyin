package io.github.nuke.oss.capability.impl.message

import com.bytedance.im.core.model.Conversation
import com.bytedance.im.core.model.IMError
import com.bytedance.im.core.model.Message
import io.github.nuke.oss.capability.impl.FakeChats
import io.github.nuke.oss.capability.impl.FakeContext
import io.github.nuke.oss.capability.impl.FakeHost
import io.github.nuke.oss.capability.impl.FakeQueries
import io.github.nuke.oss.capability.impl.RecordingReply
import io.github.nuke.oss.capability.impl.methodOf
import io.github.nuke.oss.capability.model.Element
import io.github.nuke.oss.capability.model.Peer
import io.github.nuke.oss.capability.model.PeerType
import io.github.nuke.oss.capability.spec.message.SendMessage
import io.github.nuke.oss.host.service.ImSession
import io.github.nuke.oss.query.Query
import io.github.nuke.oss.query.defs.MessageQueries
import io.github.nuke.oss.query.defs.UploadQueries
import java.io.File
import java.nio.file.Files
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

@Suppress("unused", "UNUSED_PARAMETER") // Read by name.
class SendMessageHandlerTest {
    interface SendListener {
        fun stored(conversation: Conversation?, message: Message?, isNew: Boolean)
        fun sent(conversation: Conversation?, message: Message?)
        fun failed(conversation: Conversation?, message: Message?, error: IMError?)
        fun batch(conversation: Conversation?, messages: List<Message>, errors: Map<String, IMError>?)
    }

    class Task {
        @JvmField var conversation: String? = null
    }

    class Sender(@JvmField val task: Task = Task()) {
        var content: Any? = null
        var user: String? = null
        lateinit var listener: SendListener
        fun content(value: Any) = apply { content = value }
        fun user(value: String) = apply { user = value }
        fun send(listener: SendListener) {
            this.listener = listener
            sent += this
        }

        companion object {
            @JvmStatic fun create(options: Map<*, *>?) = Sender()
        }
    }

    data class Text(val text: String) {
        companion object {
            @JvmStatic fun of(text: String) = Text(text)
        }
    }

    open class Url
    class SecretUrl : Url()
    class Photo {
        @JvmField var path: String? = null
        @JvmField var relativePath: String? = null
        @JvmField var width = 0
        @JvmField var height = 0
    }

    class Picture(val photo: Photo) {
        @JvmField var url: Url? = null
        @JvmField var sendRaw = false

        companion object {
            @JvmStatic fun of(photo: Photo) = Picture(photo)
        }
    }

    class PlainPicture {
        @JvmField var url: Url? = null
        @JvmField var picturePath: String? = null
        @JvmField var width = 0
        @JvmField var height = 0
        @JvmField var sendRaw = false
    }

    class UploadError(@JvmField val code: Long?) {
        override fun toString() = "errorStage=1, errorCode=$code"
    }

    interface UploadListener {
        fun progress(percent: Int)
        fun uploaded(path: String, fresh: Boolean, url: Url?)
        fun failed(error: UploadError)
    }

    class Uploader {
        fun upload(path: String, action: Int, storage: Int, listener: UploadListener, same: String, original: Boolean, flag: Boolean) {
            assertEquals(listOf(1, 3, path, false), listOf(action, storage, same, flag))
            uploads += Triple(path, original, listener)
        }

        companion object {
            @JvmStatic fun get() = Uploader()
        }
    }

    @get:Rule val folder = TemporaryFolder()
    private val host = FakeHost()
    private val chats = FakeChats("7" to 1).apply { loaded += FakeChats.Conversation("7000", 9, single = false) }
    private val basic: Map<out Query, Any> = chats.queries + mapOf(
        MessageQueries.NewSender to methodOf(Sender::class.java, "create"), MessageQueries.SetContent to methodOf(Sender::class.java, "content"),
        MessageQueries.SetUser to methodOf(Sender::class.java, "user"), MessageQueries.Send to methodOf(Sender::class.java, "send"),
        MessageQueries.SenderTask to Sender::class.java.getDeclaredField("task"), MessageQueries.TaskConversation to Task::class.java.getDeclaredField("conversation"),
        MessageQueries.NewText to methodOf(Text::class.java, "of"),
    )
    private val all = basic + mapOf(
        UploadQueries.UrlModel to Url::class.java, UploadQueries.EncryptedUrlModel to SecretUrl::class.java, UploadQueries.PhotoParam to Photo::class.java,
        UploadQueries.NewPicture to methodOf(Picture::class.java, "of"), UploadQueries.PlainPicture to PlainPicture::class.java,
        UploadQueries.GetUploader to methodOf(Uploader::class.java, "get"), UploadQueries.UploadImage to methodOf(Uploader::class.java, "upload"),
        UploadQueries.UploadErrorCode to UploadError::class.java.getDeclaredField("code"),
    )
    private val context = FakeContext()
    private val friend = Peer(PeerType.FRIEND, "0:1:5:7")
    private val group = Peer(PeerType.GROUP, "7000")
    private lateinit var shared: File
    private lateinit var own: File

    @Before fun reset() {
        sent.clear()
        uploads.clear()
        shared = folder.newFolder("storage").canonicalFile
        own = folder.newFolder("own").canonicalFile
    }

    private fun send(peer: Peer, content: Element, queries: Map<out Query, Any> = all) = RecordingReply<SendMessage.Response>().also {
        SendMessageHandler(host, FakeQueries(queries)) { OutgoingPictures(own, shared.path) }.handle(context, SendMessage.Request(peer, content), it)
    }

    private fun png(name: String = "a.png", width: Int = 3, height: Int = 2) = File(shared, name).apply {
        parentFile!!.mkdirs()
        writeBytes(pngBytes(width, height))
    }

    @Test fun aTextToAFriend() {
        val reply = send(friend, Element.Text("hi"), basic)
        assertEquals(Text("hi") to "7", sent.single().let { it.content to it.user })
        sent.single().listener.stored(Conversation(), Message(1), true)
        assertEquals("being stored is not being sent", emptyList<String>(), reply.log)
        sent.single().listener.sent(Conversation(), Message(99, mapOf("s:send_response_check_code" to "8")))
        sent.single().listener.failed(null, null, null)
        assertEquals(listOf("ok"), reply.log)
        assertEquals(SendMessage.Response("99", listOf("8")), reply.value)
    }

    @Test fun aTextToAGroup() {
        val reply = send(group, Element.Text("hi"))
        assertEquals(null to "7000", sent.single().let { it.user to it.task.conversation })
        sent.single().listener.batch(null, listOf(Message(0)), null)
        assertEquals("no id is known", SendMessage.Response(null, emptyList()), reply.value)
    }

    @Test fun refusalsOfTheServer() {
        val reply = send(group, Element.Text("hi"))
        sent.single().listener.failed(null, null, IMError(12, "blocked"))
        assertEquals(listOf("rejected 12 blocked"), reply.log)
        val batch = send(group, Element.Text("hi"))
        sent.last().listener.batch(null, emptyList(), mapOf("a" to IMError(13, " ")))
        assertEquals(listOf("rejected 13 Douyin did not say why"), batch.log)
    }

    @Test fun peersThatAreNoConversations() {
        for (peer in listOf(Peer(PeerType.FRIEND, "7"), Peer(PeerType.FRIEND, "0:1:8:9"), Peer(PeerType.GROUP, "0:1:5:7"), Peer(PeerType.GROUP, "x"))) {
            assertEquals(listOf("INVALID_ARGUMENT false"), send(peer, Element.Text("hi")).log)
        }
        assertEquals(listOf("INVALID_ARGUMENT false"), send(friend, Element.Other(3)).log)
        // Ids of the right shape that lead to no conversation of the user: a stranger, a friend's uid, a group that was left.
        chats.loaded += FakeChats.Conversation("7001", 9, single = false, member = false)
        for (peer in listOf(Peer(PeerType.FRIEND, "0:1:5:6"), Peer(PeerType.GROUP, "7"), Peer(PeerType.GROUP, "7001"))) {
            assertEquals("$peer", listOf("NOT_FOUND false"), send(peer, Element.Image(path = png().path)).log)
        }
        assertEquals(0, uploads.size)
        host.im = null
        assertEquals(listOf("NOT_READY true"), send(friend, Element.Text("hi")).log)
        assertEquals(0, sent.size)
    }

    @Test fun aPictureFromSharedStorage() {
        val file = png()
        val reply = send(friend, Element.Image(path = file.path, original = true))
        val (path, original, listener) = uploads.single()
        assertEquals(file.path to true, path to original)
        listener.progress(50)
        assertEquals(0, sent.size)
        val url = SecretUrl()
        listener.uploaded(path, false, url)
        listener.uploaded(path, false, url)
        val picture = sent.single().content as Picture
        assertEquals(listOf(url, true, path, path, 3, 2), listOf(picture.url, picture.sendRaw, picture.photo.path, picture.photo.relativePath, picture.photo.width, picture.photo.height))
        sent.single().listener.sent(null, Message(1))
        assertEquals("1", reply.value!!.msgId)
    }

    @Test fun aPictureAsData() {
        val old = File(own, "old").apply { writeText("x"); setLastModified(1) }
        val recent = File(own, "recent").apply { writeText("x") }
        send(friend, Element.Image(data = pngBytes(3, 2)))
        val (path, _, listener) = uploads.single()
        assertArrayEquals(pngBytes(3, 2), File(path).readBytes())
        assertEquals(own, File(path).parentFile)
        listener.uploaded(path, true, Url())
        val picture = sent.single().content as PlainPicture
        assertEquals(listOf(path, 3, 2, false), listOf(picture.picturePath, picture.width, picture.height, picture.sendRaw))
        assertTrue("the chat still shows it", File(path).exists())
        assertFalse(old.exists())
        assertTrue(recent.exists())
    }

    @Test fun anUploadThatFails() {
        val reply = send(friend, Element.Image(path = png().path))
        uploads.single().third.failed(UploadError(404))
        assertEquals(listOf("rejected 404 The picture was not uploaded: errorStage=1, errorCode=404"), reply.log)
        val nothing = send(friend, Element.Image(path = png().path))
        uploads.last().third.uploaded("", true, null)
        assertEquals(1, nothing.log.size)
        assertEquals(0, sent.size)
    }

    @Test fun nothingIsSentWhenTheCallEndedOrTheAccountChanged() {
        val late = send(friend, Element.Image(path = png().path))
        context.isCanceled = true
        uploads.last().third.uploaded("", true, Url())
        assertEquals(listOf("CANCELLED false"), late.log)
        context.isCanceled = false
        val switched = send(friend, Element.Image(path = png().path))
        host.im = ImSession("6", Any())
        uploads.last().third.uploaded("", true, Url())
        assertEquals(listOf("NOT_READY true"), switched.log)
        assertEquals(0, sent.size)
    }

    @Test fun filesThatMustNotBeSent() {
        val secret = File(own, "key.png").apply { writeBytes(pngBytes(1, 1)) }
        val link = Files.createSymbolicLink(File(shared, "link.png").toPath(), secret.toPath()).toFile()
        val text = File(shared, "a.txt").apply { writeText("no picture") }
        val app = png("emulated/0/Android/Data/some.app/a.png")
        val images = listOf(secret.path, link.path, "${shared.path}/../own/key.png", text.path, app.path, "${shared.path}/none.png", shared.path).map { Element.Image(path = it) } +
            Element.Image() + Element.Image(path = png().path, data = pngBytes(1, 1)) + Element.Image(data = "no picture".toByteArray()) + Element.Image(data = ByteArray(5 * 1024 * 1024 + 1))
        for (image in images) assertEquals(image.path, listOf("INVALID_ARGUMENT false"), send(friend, image).log)
        assertEquals("nothing is left behind", listOf("key.png"), own.list()!!.toList())
        assertEquals(0, uploads.size)
    }

    @Test fun textsGoOnWhenPicturesCannot() {
        assertEquals(listOf("UNAVAILABLE false"), send(friend, Element.Image(path = png().path), basic).log)
        send(friend, Element.Text("hi"), basic)
        assertEquals(1, sent.size)
    }

    @Test fun sizesOfJpegFiles() {
        fun size(vararg bytes: Int) = ImageHeader.read(ByteArray(bytes.size) { bytes[it].toByte() }.inputStream())?.let { it.width to it.height }
        assertEquals(258 to 5, size(0xFF, 0xD8, 0xFF, 0xE0, 0, 4, 1, 2, 0xFF, 0xFF, 0xC2, 0, 11, 8, 0, 5, 1, 2, 3))
        assertEquals("a table is no picture", null, size(0xFF, 0xD8, 0xFF, 0xC4, 0, 4, 1, 2, 0xFF, 0xD9))
        assertEquals("cut off", null, size(0xFF, 0xD8, 0xFF, 0xC0, 0, 11, 8, 0))
        assertEquals("no size", null, size(0xFF, 0xD8, 0xFF, 0xC0, 0, 11, 8, 0, 0, 0, 0, 3))
        assertEquals(null, size())
    }

    private companion object {
        val sent = mutableListOf<Sender>()
        val uploads = mutableListOf<Triple<String, Boolean, UploadListener>>()

        fun pngBytes(width: Int, height: Int) =
            byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A, 0, 0, 0, 13, 0x49, 0x48, 0x44, 0x52, 0, 0, 0, width.toByte(), 0, 0, 0, height.toByte(), 8, 6)
    }
}
