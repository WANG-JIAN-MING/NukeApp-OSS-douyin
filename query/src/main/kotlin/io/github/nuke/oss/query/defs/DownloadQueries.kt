package io.github.nuke.oss.query.defs

import io.github.nuke.oss.query.ClassQuery
import io.github.nuke.oss.query.FieldQuery
import io.github.nuke.oss.query.HostMethod
import io.github.nuke.oss.query.MethodQuery
import io.github.nuke.oss.runtime.annotation.DependsOn
import io.github.nuke.oss.runtime.annotation.QueryGroup
import java.lang.reflect.Modifier
import org.luckypray.dexkit.query.matchers.ClassMatcher
import org.luckypray.dexkit.result.MethodData

/** Saving videos and pictures. */
@QueryGroup("download")
object DownloadQueries {
    private const val VIDEO = "com.ss.android.ugc.aweme.feed.model.Video"
    private const val ADDRESS = "com.ss.android.ugc.aweme.feed.model.VideoUrlModel"
    private const val STORY = "com.ss.android.ugc.aweme.services.external.ui.IStoryService"
    private const val SWITCHES = "com.ss.android.ugc.aweme.services.external.IABTestService"
    private const val PRIVACY = "com.ss.android.ugc.aweme.feed.share.video.SharePrivacyVideoApi\$PrivacyVideoResponse"

    /** Whether an action may be done with a video; the actions share the method, each with a class of its own. */
    object Permission : MethodQuery(version = 1, {
        matcher {
            modifiers = Modifier.PUBLIC or Modifier.FINAL
            declaredClass { modifiers = Modifier.ABSTRACT }
            paramCount = 1
            usingFields {
                for (state in PERMISSION_STATES) add { field { name = state; type { hasStates() } } }
            }
        }
    })

    @DependsOn(Permission::class)
    object PermissionState : FieldQuery(version = 1, { context -> matcher { declaredClass = context.returnTypeOf(Permission); type { hasStates() } } })

    /** Which action that is, such as DOWNLOAD. */
    @DependsOn(Permission::class)
    object PermissionAction : MethodQuery(version = 1, { context ->
        matcher {
            declaredClass = context.ownerOf(Permission)
            paramCount = 0
            returnType {
                superClass = "java.lang.Enum"
                usingEqStrings("DOWNLOAD", "DUET")
            }
        }
    })

    object SaveToAlbum : MethodQuery(version = 1, {
        matcher {
            returnType = "void"
            paramTypes(AWEME, "java.lang.String")
            for (getter in listOf("getVideo", "isAwemeFromXiGua", "getDownloadStatus", "getAid")) addInvoke { declaredClass = AWEME; name = getter }
        }
    })

    /** What Aweme.getDownloadStatus reads; 0 is allowed. */
    object DownloadState : FieldQuery(version = 1, {
        matcher {
            declaredClass = "com.ss.android.ugc.aweme.feed.model.AwemeStatus"
            type = "int"
            addReadMethod { declaredClass = AWEME; name = "getDownloadStatus"; returnType = "int"; paramCount = 0 }
        }
    })

    /** Asks the server whether a video may be saved. */
    object AskServer : MethodQuery(version = 1, {
        matcher {
            modifiers = Modifier.PUBLIC or Modifier.STATIC or Modifier.FINAL
            returnType = "io.reactivex.Observable"
            paramTypes("java.lang.String")
            declaredClass { usingEqStrings("https://www.snssdk.com") }
        }
    })
    object NewAnswer : HostMethod(PRIVACY, "<init>()")
    object AnswerStatus : FieldQuery(version = 1, { matcher { declaredClass = PRIVACY; annotatedWith("status") } })
    object AnswerMessage : FieldQuery(version = 1, { matcher { declaredClass = PRIVACY; annotatedWith("msg") } })
    object JustOne : HostMethod("io.reactivex.Observable", "static io.reactivex.Observable just(Object)")

    /** Gives the address that a video is saved from. */
    object SaveAddress : MethodQuery(version = 1, {
        matcher {
            returnType = ADDRESS
            paramTypes(AWEME)
            addInvoke("Lcom/google/gson/Gson;-><init>()V")
            addInvoke("Lcom/ss/android/ugc/aweme/feed/model/Aweme;->getVideo()Lcom/ss/android/ugc/aweme/feed/model/Video;")
        }
    })

    /** Gives the address that a video is played from: one for each of two codecs. */
    object PlayAddress : MethodQuery(version = 1, {
        matcher {
            declaredClass = VIDEO
            returnType = ADDRESS
            paramCount = 0
            usingFields { for (key in listOf("play_addr", "play_addr_265")) add { field { annotatedWith(key) } } }
        }
    }) {
        /** Another getter chooses by the picture's size as well. */
        override fun accepts(method: MethodData) =
            method.usingFields.none { use -> use.field.annotations.any { annotation -> annotation.elements.any { it.value.value == "ratio" } } }
    }

    object DownloadAddress : FieldQuery(version = 1, { matcher { declaredClass = VIDEO; annotatedWith("download_addr") } })
    object HasWatermark : FieldQuery(version = 1, { matcher { declaredClass = VIDEO; annotatedWith("has_watermark") } })
    object HasEndLogo : FieldQuery(version = 1, { matcher { declaredClass = VIDEO; annotatedWith("has_download_suffix_logo_addr") } })

    /** Saves the pictures of a post; its object knows the post. */
    object SavePictures : MethodQuery(version = 1, {
        matcher {
            returnType = "void"
            paramTypes("com.ss.android.ugc.aweme.sharer.ui.SharePackage")
            usingEqStrings("downloadImage")
        }
    })

    @DependsOn(SavePictures::class)
    object SavedPost : FieldQuery(version = 1, { context -> matcher { declaredClass = context.ownerOf(SavePictures); type = AWEME } })

    /** Work on the files that were downloaded: of pictures, and of pictures that move. */
    object FinishPictures : MethodQuery(version = 1, {
        matcher { returnType = "boolean"; paramCount = 1; usingEqStrings("/douyin", "share_", ".png", "DownLoadExecutor") }
    })
    object FinishLivePhotos : MethodQuery(version = 1, {
        matcher { returnType = "boolean"; paramCount = 1; usingEqStrings("DownloadLiveExecutor", "encode live photo isFinish: ") }
    })
    object TaskFiles : HostMethod("com.ss.android.ugc.aweme.share.business.camera.publish.infer.AbsTask", "java.util.List *()")

    /** Make a video of pictures; the third argument has the files. */
    object MakeStory : MethodQuery(version = 1, {
        matcher {
            returnType = "void"
            usingEqStrings("asve")
            declaredClass { addInterface(STORY) }
        }
    })
    object MakeLongStory : MethodQuery(version = 1, {
        matcher {
            returnType = "void"
            paramTypes(
                "android.app.Activity", "androidx.lifecycle.LifecycleOwner", "java.util.List", "com.ss.android.ugc.aweme.music.model.Music", "boolean", "boolean",
                "java.lang.String", "boolean", "kotlin.jvm.functions.Function1",
            )
            declaredClass {
                addInterface(STORY)
                usingEqStrings("asve")
            }
            addInvoke {
                name = "<init>"
                declaredClass { usingEqStrings("feed_save_local_images_use_slides") }
            }
        }
    })

    /** Whether the app itself draws a watermark on pictures. */
    object MarksPictures : MethodQuery(version = 1, {
        matcher { returnType = "boolean"; paramCount = 0; usingEqStrings("save_image_to_video_local_water_mask_enable") }
    })

    /** The switch that the code for pictures that move asks, and what answers it. */
    object LivePhotoSwitch : MethodQuery(version = 1, {
        matcher {
            declaredClass = SWITCHES
            returnType = "boolean"
            paramCount = 0
            addCaller { usingEqStrings("_with_watermark.mp4") }
        }
    })
    object Switches : ClassQuery(version = 1, {
        matcher {
            addInterface(SWITCHES)
            usingEqStrings("save_image_to_video_local_water_mask_enable")
        }
    })

    @DependsOn(LivePhotoSwitch::class, Switches::class)
    object MarksLivePhotos : MethodQuery(version = 1, { context ->
        matcher {
            declaredClass = context.className(Switches)
            name = context.descriptor(LivePhotoSwitch).substringAfter("->").substringBefore('(')
            returnType = "boolean"
            paramCount = 0
        }
    })

    /** Decodes ByteDance's own picture format. Between the bytes and the size there are only switches. */
    object DecodeVvic : HostMethod("com.bytedance.fresco.nativeheif.Heif", "static * toRgba(byte[], *, *, *, *, *, *, *, *, *, *, *, *, *, *)")

    private val PERMISSION_STATES = arrayOf("NORMAL", "GRAYED", "HIDDEN")

    private fun ClassMatcher.hasStates() {
        superClass = "java.lang.Enum"
        usingEqStrings(*PERMISSION_STATES)
    }
}
