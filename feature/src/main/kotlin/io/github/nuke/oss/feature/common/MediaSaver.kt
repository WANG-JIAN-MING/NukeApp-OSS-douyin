package io.github.nuke.oss.feature.common

import android.app.Activity
import android.content.Context
import android.graphics.Bitmap
import android.media.MediaExtractor
import android.media.MediaMetadataRetriever
import android.os.Build
import io.github.nuke.oss.feature.api.FeatureScope
import io.github.nuke.oss.i18n.R
import java.io.File
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap

/** Saves media of others to the phone, in the folder douyin/[folder]. [vvic] is null when Douyin's decoder was not found. */
internal class MediaSaver(
    private val scope: FeatureScope,
    private val folder: String,
    private val vvic: VvicPictures?,
    private val store: Context.(File, MediaType, String) -> Unit = Context::saveMedia,
) {
    private val saving = ConcurrentHashMap.newKeySet<String>()

    /** Main thread. [urls] lead to the same thing; the first that answers is taken. Tells the user how it went. */
    fun save(activity: Activity, urls: List<String>, isAudio: Boolean) {
        if (!activity.maySaveMedia()) return scope.ui.toast(R.string.notice_allow_storage)
        val key = urls.first()
        if (!saving.add(key)) return
        scope.ui.toast(R.string.notice_saving)
        val context = activity.applicationContext
        scope.background {
            try {
                load(context, urls, isAudio)
                scope.ui.toast(R.string.notice_saved)
            } catch (e: Exception) {
                // Whatever went wrong in decoders and stores is about this one file.
                scope.ui.toast(R.string.notice_not_saved, e.message ?: e.javaClass.simpleName)
            } finally {
                saving -= key
            }
        }
    }

    private fun load(context: Context, urls: List<String>, isAudio: Boolean) {
        val loaded = File.createTempFile("nuke", ".media", context.cacheDir)
        val converted = File(loaded.path + ".gif")
        try {
            downloadFirst(urls, loaded)
            if (vvic != null) vvic.toPng(loaded)
            val type = mediaTypeOf(loaded, isAudio)
            if (type == null || type.isAudio != isAudio || type.mime == VvicPictures.VVIC) throw IOException("The format is unknown")
            if (type.isVideo) {
                // Stickers may be videos, which no gallery repeats.
                toGif(loaded, converted)
                context.store(converted, MediaType("image/gif", "gif"), folder)
            } else {
                context.store(loaded, type, folder)
            }
        } finally {
            loaded.delete()
            converted.delete()
        }
    }

    private fun downloadFirst(urls: List<String>, target: File) {
        var failure: IOException? = null
        for (url in urls) {
            try {
                return download(url, target, MAX_BYTES)
            } catch (e: IOException) {
                failure = e
            }
        }
        throw failure ?: IOException("There is no address")
    }

    /** Frame by frame, since all of them may not fit into the memory. */
    private fun toGif(video: File, target: File) {
        val times = frameTimes(video)
        val frames = MediaMetadataRetriever()
        try {
            frames.setDataSource(video.path)
            GifWriter(target.outputStream().buffered()).use { gif ->
                times.forEachIndexed { index, time ->
                    val frame = frames.frame(index) ?: frames.getFrameAtTime(time, MediaMetadataRetriever.OPTION_CLOSEST)
                        ?: throw IOException("Frame $index cannot be read")
                    if (frame.width.toLong() * frame.height > MAX_PIXELS) throw IOException("The video is too large")
                    val pixels = IntArray(frame.width * frame.height)
                    frame.getPixels(pixels, 0, frame.width, 0, 0, frame.width, frame.height)
                    gif.add(pixels, frame.width, frame.height, ((times.getOrElse(index + 1) { time + LAST_FRAME_US } - time) / 1000).toInt())
                    frame.recycle()
                }
            }
        } finally {
            frames.release()
        }
    }

    /** Exact, but not every decoder can do it. */
    private fun MediaMetadataRetriever.frame(index: Int): Bitmap? = try {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) getFrameAtIndex(index) else null
    } catch (_: RuntimeException) {
        null
    }

    private fun frameTimes(video: File): List<Long> {
        val extractor = MediaExtractor()
        try {
            extractor.setDataSource(video.path)
            val track = (0 until extractor.trackCount).firstOrNull { extractor.getTrackFormat(it).getString("mime").orEmpty().startsWith("video/") }
            extractor.selectTrack(track ?: throw IOException("There is no picture in the video"))
            val times = ArrayList<Long>()
            while (extractor.sampleTime >= 0) {
                if (times.size == MAX_FRAMES) throw IOException("The video is too long")
                times += extractor.sampleTime
                extractor.advance()
            }
            if (times.isEmpty()) throw IOException("There is no picture in the video")
            // In the order of decoding, which need not be that of showing.
            return times.sorted()
        } finally {
            extractor.release()
        }
    }

    private companion object {
        const val MAX_BYTES = 128L shl 20
        const val MAX_FRAMES = 3000
        const val MAX_PIXELS = 16_000_000L
        const val LAST_FRAME_US = 100_000L
    }
}
