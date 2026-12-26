package io.github.nuke.oss.capability.impl.message

import io.github.nuke.oss.host.reflect.HostProxy
import io.github.nuke.oss.host.reflect.Members
import io.github.nuke.oss.query.HostClass
import io.github.nuke.oss.query.Query
import io.github.nuke.oss.query.QueryResults
import io.github.nuke.oss.query.defs.UploadQueries
import java.lang.reflect.InvocationTargetException
import java.lang.reflect.Method
import java.util.concurrent.atomic.AtomicBoolean

internal sealed interface Upload {
    /** What the sender takes. */
    class Done(val content: Any) : Upload
    class Failed(val code: Long?, val message: String) : Upload
}

/** Uploads a picture with Douyin's own uploader and makes the content of a message from it. */
internal class PictureUploader(private val queries: QueryResults) {
    val isAvailable: Boolean get() = QUERIES.all(queries::isAvailable)

    /** [callback] is called at most once, on any thread. The file must stay until the message is sent. */
    fun upload(picture: Picture, callback: (Upload) -> Unit) {
        val upload = queries.method(UploadQueries.UploadImage)
        val answered = AtomicBoolean()
        val listener = HostProxy.create(upload.parameterTypes[LISTENER]) { method, arguments ->
            answer(picture, method, arguments)?.let { if (answered.compareAndSet(false, true)) callback(it) }
        }
        val uploader = checkNotNull(call(queries.method(UploadQueries.GetUploader), null)) { "Douyin has no uploader" }
        val path = picture.file.path
        call(upload, uploader, path, ACTION, STORAGE, listener, path, picture.original, false)
    }

    /** Null for the progress and for another try of Douyin. */
    private fun answer(picture: Picture, event: Method, arguments: Array<Any?>): Upload? {
        val url = queries.clazz(UploadQueries.UrlModel)
        if (event.parameterTypes.map { it.name } == listOf("java.lang.String", "boolean", url.name)) {
            // The flag tells a new upload from one that the server knew already, not whether it worked.
            val resource = arguments[2] ?: return Upload.Failed(null, "Douyin's uploader gave no address")
            return Upload.Done(content(picture, resource))
        }
        val code = queries.field(UploadQueries.UploadErrorCode)
        val error = arguments.singleOrNull()?.takeIf(code.declaringClass::isInstance) ?: return null
        return Upload.Failed(code.apply { isAccessible = true }.get(error) as? Long, error.toString().take(200))
    }

    private fun content(picture: Picture, resource: Any): Any {
        val path = picture.file.path
        if (!queries.clazz(UploadQueries.EncryptedUrlModel).isInstance(resource)) {
            return create(UploadQueries.PlainPicture, "url" to resource, "width" to picture.width, "height" to picture.height, "picturePath" to path, "sendRaw" to picture.original)
        }
        val photo = create(UploadQueries.PhotoParam, "path" to path, "relativePath" to path, "width" to picture.width, "height" to picture.height)
        return checkNotNull(call(queries.method(UploadQueries.NewPicture), null, photo)) { "Douyin made no picture" }.also {
            Members.set(it, "url", resource)
            Members.set(it, "sendRaw", picture.original)
        }
    }

    private fun create(type: HostClass, vararg fields: Pair<String, Any>): Any =
        queries.clazz(type).getDeclaredConstructor().apply { isAccessible = true }.newInstance().also { made -> for ((name, value) in fields) Members.set(made, name, value) }

    private fun call(method: Method, owner: Any?, vararg arguments: Any?): Any? = try {
        method.apply { isAccessible = true }.invoke(owner, *arguments)
    } catch (e: InvocationTargetException) {
        throw e.targetException
    }

    private companion object {
        const val LISTENER = 3

        /** Those of Douyin's own upload of an encrypted picture. */
        const val ACTION = 1
        const val STORAGE = 3
        val QUERIES: List<Query> = listOf(
            UploadQueries.UrlModel, UploadQueries.EncryptedUrlModel, UploadQueries.PhotoParam, UploadQueries.NewPicture, UploadQueries.PlainPicture,
            UploadQueries.GetUploader, UploadQueries.UploadImage, UploadQueries.UploadErrorCode,
        )
    }
}
