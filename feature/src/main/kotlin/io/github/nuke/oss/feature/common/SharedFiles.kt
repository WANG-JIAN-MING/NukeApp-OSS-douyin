package io.github.nuke.oss.feature.common

import android.Manifest
import android.app.Activity
import android.content.ContentValues
import android.content.Context
import android.content.pm.PackageManager
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import java.io.File
import java.io.IOException
import java.io.OutputStream
import java.util.UUID

// Files that other apps see. Writing them waits for the disk.

/** Puts [text] into Downloads/Nuke, or before Android 10 into the app's own documents, and tells where it went. */
@Throws(IOException::class)
internal fun Context.saveText(name: String, text: String): String {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
        val folder = File(getExternalFilesDir(Environment.DIRECTORY_DOCUMENTS) ?: throw IOException("No shared storage"), "Nuke")
        if (!folder.isDirectory && !folder.mkdirs()) throw IOException("Cannot create $folder")
        return File(folder, name).apply { writeText(text) }.path
    }
    val place = "${Environment.DIRECTORY_DOWNLOADS}/Nuke"
    val mime = if (name.endsWith(".json")) "application/json" else "text/plain"
    insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, place, name, mime) { it.write(text.toByteArray()) }
    return "$place/$name"
}

/** Puts a copy of [file] into the folder douyin/[folder] of the pictures, or of the music. */
@Throws(IOException::class)
internal fun Context.saveMedia(file: File, type: MediaType, folder: String) {
    val parent = if (type.isAudio) Environment.DIRECTORY_MUSIC else Environment.DIRECTORY_PICTURES
    val name = "${folder}_${UUID.randomUUID()}.${type.extension}"
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        val collection = if (type.isAudio) MediaStore.Audio.Media.EXTERNAL_CONTENT_URI else MediaStore.Images.Media.EXTERNAL_CONTENT_URI
        return insert(collection, "$parent/douyin/$folder", name, type.mime) { out -> file.inputStream().use { it.copyTo(out) } }
    }
    @Suppress("DEPRECATION") // Android 10 brought what replaces it.
    val shared: File? = Environment.getExternalStoragePublicDirectory(parent)
    val place = File(shared ?: throw IOException("There is no shared storage"), "douyin/$folder")
    if (!place.isDirectory && !place.mkdirs()) throw IOException("Cannot create $place")
    val copy = File(place, name)
    try {
        file.copyTo(copy)
    } catch (e: IOException) {
        copy.delete()
        throw e
    }
    MediaScannerConnection.scanFile(this, arrayOf(copy.path), arrayOf(type.mime), null)
}

/** Whether [saveMedia] may write. Before Android 10 the user has to allow it: then asks for that, for the next time. */
internal fun Activity.maySaveMedia(): Boolean {
    val permission = Manifest.permission.WRITE_EXTERNAL_STORAGE
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q || checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED) return true
    requestPermissions(arrayOf(permission), 0)
    return false
}

private fun Context.insert(collection: Uri, place: String, name: String, mime: String, write: (OutputStream) -> Unit) {
    val values = ContentValues().apply {
        put(MediaStore.MediaColumns.DISPLAY_NAME, name)
        put(MediaStore.MediaColumns.MIME_TYPE, mime)
        put(MediaStore.MediaColumns.RELATIVE_PATH, place)
        put(MediaStore.MediaColumns.IS_PENDING, 1)
    }
    val uri = contentResolver.insert(collection, values) ?: throw IOException("No room in $place")
    try {
        (contentResolver.openOutputStream(uri) ?: throw IOException("Cannot write to $place")).use(write)
        contentResolver.update(uri, ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }, null, null)
    } catch (e: Exception) {
        contentResolver.delete(uri, null, null)
        throw e
    }
}
