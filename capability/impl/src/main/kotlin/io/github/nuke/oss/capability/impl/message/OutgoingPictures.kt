package io.github.nuke.oss.capability.impl.message

import io.github.nuke.oss.capability.model.Element
import java.io.File
import java.io.IOException
import java.util.UUID

/** The request cannot be carried out; [message] is for the caller. */
internal class UnsendableException(message: String) : Exception(message)

internal class Picture(val file: File, val width: Int, val height: Int, val original: Boolean)

/** Turns what a caller gives into a file that Douyin may read. Files made here stay in [folder] for a day, as the chat shows them. */
internal class OutgoingPictures(private val folder: File, private val sharedStorage: String = "/storage", private val now: () -> Long = System::currentTimeMillis) {
    fun take(element: Element.Image): Picture {
        val path = element.path
        val data = element.data
        if ((path == null) == (data == null)) throw UnsendableException("Give either path or data")
        val file = if (path != null) shared(path) else store(data!!)
        val size = try {
            file.inputStream().buffered().use(ImageHeader::read)
        } catch (_: IOException) {
            null
        }
        if (size == null) {
            if (data != null) file.delete()
            throw UnsendableException("The picture is neither a JPEG nor a PNG file")
        }
        return Picture(file, size.width, size.height, element.original)
    }

    /**
     * The file at [path]. Only shared storage is open to callers: Douyin could read its own databases and keys too, and a
     * caller could then send them to somebody. Links are followed before the check.
     */
    private fun shared(path: String): File {
        val file = try {
            File(path).canonicalFile
        } catch (_: IOException) {
            throw UnsendableException("The path cannot be read")
        }
        if (!file.path.startsWith("$sharedStorage/")) throw UnsendableException("Only files in shared storage can be sent")
        // What apps keep for themselves. Shared storage ignores case, and invisible characters, so only the ASCII ones count.
        if (APP_FOLDERS.containsMatchIn(file.path.filter { it.code < 128 })) throw UnsendableException("Files in Android/data and Android/obb cannot be sent")
        if (!file.isFile || !file.canRead()) throw UnsendableException("There is no file at the path, or Douyin may not read it")
        if (file.length() > MAX_FILE) throw UnsendableException("The picture is larger than 20 MB")
        return file
    }

    private fun store(data: ByteArray): File {
        if (data.size > MAX_DATA) throw UnsendableException("The picture is larger than 5 MB; send it by its path")
        val expired = now() - KEPT_MS
        folder.listFiles()?.filter { it.lastModified() < expired }?.forEach { it.delete() }
        return File(folder, UUID.randomUUID().toString()).apply { writeBytes(data) }
    }

    private companion object {
        val APP_FOLDERS = Regex("/android/(data|obb)(/|$)", RegexOption.IGNORE_CASE)
        const val MAX_FILE = 20L * 1024 * 1024
        const val MAX_DATA = 5 * 1024 * 1024
        const val KEPT_MS = 24 * 60 * 60 * 1000L
    }
}
