package io.github.nuke.oss.query.defs

import io.github.nuke.oss.query.ClassQuery
import io.github.nuke.oss.query.FieldQuery
import io.github.nuke.oss.query.HostClass
import io.github.nuke.oss.query.HostMethod
import io.github.nuke.oss.query.MethodQuery
import io.github.nuke.oss.runtime.annotation.DependsOn
import io.github.nuke.oss.runtime.annotation.QueryGroup
import java.lang.reflect.Modifier

/** Uploading a picture for a chat message. */
@QueryGroup("uploads")
object UploadQueries {
    private const val URL = "com.ss.android.ugc.aweme.base.model.UrlModel"
    private const val PHOTO = "com.ss.android.ugc.aweme.im.service.model.PhotoParam"
    private const val PICTURE = "com.ss.android.ugc.aweme.im.sdk.chat.model.StoryPictureContent"
    private const val LOG = "[ImageUpLoad] before upload, path = "

    object UrlModel : HostClass(URL)
    object EncryptedUrlModel : HostClass("com.ss.android.ugc.aweme.im.sdk.chat.media.EncryptUrlModel")

    /** Describes a picture to [NewPicture]. */
    object PhotoParam : HostClass(PHOTO)

    /** The content of a message with a picture that was uploaded encrypted, and of one that was not. */
    object NewPicture : HostMethod(PICTURE, "static $PICTURE *($PHOTO)")
    object PlainPicture : HostClass("com.ss.android.ugc.aweme.im.sdk.chat.model.OnlyPictureContent")

    object Uploader : ClassQuery(version = 1, { matcher { usingEqStrings(LOG) } })

    @DependsOn(Uploader::class)
    object GetUploader : MethodQuery(version = 1, { context ->
        val uploader = context.className(Uploader)
        matcher { declaredClass = uploader; modifiers(Modifier.STATIC); returnType = uploader; paramCount = 0 }
    })

    /** The inner step; its fourth parameter is the listener of [UploadImage]. */
    object UploadStep : MethodQuery(version = 1, {
        matcher {
            usingEqStrings(LOG)
            returnType = "void"
            paramTypes("java.lang.String", "int", "int", null, "java.lang.String", "boolean", "boolean", null, null)
        }
    })

    /** Path, action, kind of storage, listener, the path again, whether to keep the original, and a flag that stays off. */
    @DependsOn(Uploader::class, UploadStep::class)
    object UploadImage : MethodQuery(version = 1, { context ->
        matcher {
            declaredClass = context.className(Uploader)
            returnType = "void"
            paramTypes("java.lang.String", "int", "int", context.parametersOf(UploadStep)[3], "java.lang.String", "boolean", "boolean")
        }
    })

    /** What a failed upload is described with; its toString names the stage and the code. */
    object UploadError : ClassQuery(version = 1, { matcher { usingEqStrings("errorStage=", ", errorCode=") } })

    @DependsOn(UploadError::class)
    object UploadErrorCode : FieldQuery(version = 1, { context -> matcher { declaredClass = context.className(UploadError); type = "java.lang.Long" } })
}
