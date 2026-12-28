package io.github.nuke.oss.feature.common

import android.app.Activity
import android.content.Context
import com.sun.net.httpserver.HttpServer
import io.github.nuke.oss.feature.FakeScope
import java.io.File
import java.io.IOException
import java.net.InetAddress
import java.net.InetSocketAddress
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class MediaSaverTest {
    private val scope = FakeScope()
    private val asked = ArrayList<String>()
    private val server = HttpServer.create(InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0).apply {
        createContext("/") { exchange ->
            asked += exchange.requestURI.path
            val body = answers[exchange.requestURI.path]
            exchange.responseHeaders.add("Location", "/png")
            exchange.sendResponseHeaders(if (exchange.requestURI.path == "/moved") 302 else if (body == null) 404 else 200, body?.size?.toLong()?.takeIf { it > 0 } ?: -1)
            if (body != null && body.isNotEmpty()) exchange.responseBody.write(body)
            exchange.close()
        }
        start()
    }
    private val answers = mapOf("/png" to "\u0089PNG\r\n\u001a\n123", "/text" to "<html>", "/amr" to "#!AMR\n1", "/vvic" to "1234ftypvvic", "/empty" to "")
        .mapValues { it.value.toByteArray(Charsets.ISO_8859_1) }

    @After fun stop() = server.stop(0)

    private inner class Page : Activity() {
        override fun getApplicationContext(): Context = this
        override fun getCacheDir(): File = scope.folder
    }

    private val stored = ArrayList<String>()
    private var onStore: () -> Unit = {}
    private val saver = MediaSaver(scope, "comment", vvic = null) { file, type, folder ->
        stored += "$folder ${type.extension} ${file.length()}"
        onStore()
    }

    private fun save(vararg paths: String, isAudio: Boolean = false): String {
        scope.toasts.clear()
        saver.save(Page(), paths.map { "http://localhost:${server.address.port}$it" }, isAudio)
        assertEquals("no traces", emptyList<String>(), scope.folder.list()!!.toList())
        return scope.toasts.last()
    }

    @Test fun theFirstAddressThatAnswersIsTaken() {
        assertEquals("", save("/gone", "/moved", "/amr"))
        assertEquals(listOf("comment png 11"), stored)
        assertEquals(listOf("/gone", "/moved", "/png"), asked)
        assertEquals("", save("/amr", isAudio = true))
        assertEquals("comment amr 7", stored.last())
    }

    @Test fun whatCannotBeSavedIsSaid() {
        assertEquals("HTTP 404", save("/empty", "/gone"))
        assertEquals("The file is empty", save("/empty"))
        for (path in listOf("/text", "/vvic", "/amr")) assertEquals(path, "The format is unknown", save(path))
        assertEquals("The format is unknown", save("/png", isAudio = true))
        assertEquals(emptyList<String>(), stored)
        onStore = { throw IOException("No room") }
        assertEquals("No room", save("/png"))
    }

    @Test fun oneThingIsSavedOnceAtATime() {
        onStore = { onStore = {}; saver.save(Page(), listOf("http://localhost:${server.address.port}/png"), false) }
        save("/png")
        assertEquals(1, stored.size)
        save("/png")
        assertEquals(2, stored.size)
    }

    @Test fun aDownloadHasALimit() {
        val file = File.createTempFile("download", null)
        try {
            val url = "http://localhost:${server.address.port}/png"
            download(url, file, maxBytes = 11)
            assertEquals(11, file.length())
            assertThrows(IOException::class.java) { download(url, file, maxBytes = 10) }
            assertThrows("a text follows nothing", IOException::class.java) { fetchText(url.replace("png", "moved"), 100, 1000) }
        } finally {
            file.delete()
        }
    }
}
