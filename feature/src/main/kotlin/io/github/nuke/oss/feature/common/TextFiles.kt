package io.github.nuke.oss.feature.common

import android.content.ContentValues
import android.content.Context
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import java.io.File
import java.io.IOException

/** Waits for the disk. Puts [text] into Downloads/Nuke, or before Android 10 into the app's own documents, and tells where it went. */
@Throws(IOException::class)
internal fun Context.saveText(name: String, text: String): String {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
        val folder = File(getExternalFilesDir(Environment.DIRECTORY_DOCUMENTS) ?: throw IOException("No shared storage"), "Nuke")
        if (!folder.isDirectory && !folder.mkdirs()) throw IOException("Cannot create $folder")
        return File(folder, name).apply { writeText(text) }.path
    }
    val place = "${Environment.DIRECTORY_DOWNLOADS}/Nuke"
    val values = ContentValues().apply {
        put(MediaStore.Downloads.DISPLAY_NAME, name)
        put(MediaStore.Downloads.MIME_TYPE, if (name.endsWith(".json")) "application/json" else "text/plain")
        put(MediaStore.Downloads.RELATIVE_PATH, place)
        put(MediaStore.Downloads.IS_PENDING, 1)
    }
    val uri = contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values) ?: throw IOException("No room in $place")
    try {
        (contentResolver.openOutputStream(uri) ?: throw IOException("Cannot write to $place")).use { it.write(text.toByteArray()) }
        contentResolver.update(uri, ContentValues().apply { put(MediaStore.Downloads.IS_PENDING, 0) }, null, null)
    } catch (e: Exception) {
        contentResolver.delete(uri, null, null)
        throw e
    }
    return "$place/$name"
}
