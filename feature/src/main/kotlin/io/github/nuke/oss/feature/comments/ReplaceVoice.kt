package io.github.nuke.oss.feature.comments

import io.github.nuke.oss.feature.api.FeatureEntry
import io.github.nuke.oss.feature.api.FeatureScope
import io.github.nuke.oss.feature.api.before
import io.github.nuke.oss.feature.common.ObjectSearch
import io.github.nuke.oss.feature.common.VoiceFile
import io.github.nuke.oss.feature.common.choose
import io.github.nuke.oss.host.ui.FilePicker
import io.github.nuke.oss.i18n.R
import io.github.nuke.oss.i18n.Strings
import io.github.nuke.oss.query.defs.CommentQueries
import io.github.nuke.oss.runtime.annotation.Category
import io.github.nuke.oss.runtime.annotation.Feature
import io.github.nuke.oss.runtime.annotation.Requires
import java.io.File
import java.io.IOException
import java.lang.reflect.Modifier

/** Asks before a spoken comment is sent whether a sound file takes the place of the recording. */
@Feature(id = "comments.replace_voice", category = Category.COMMENTS, hotToggle = true)
@Requires(queries = [CommentQueries.Send::class, CommentQueries.Voice::class])
object ReplaceVoice : FeatureEntry {

    private const val MAX_SOUND = 20L shl 20

    /** Douyin uploads the file after the comment was sent. */
    private const val KEEP_MS = 24 * 60 * 60 * 1000L

    override fun FeatureScope.install() {
        val send = queries.method(CommentQueries.Send).apply { isAccessible = true }
        val voice = queries.clazz(CommentQueries.Voice)
        val fields = voice.declaredFields.filter { !Modifier.isStatic(it.modifiers) }
        val file = fields.single { it.type == File::class.java }.apply { isAccessible = true }
        val length = fields.single { it.type == Long::class.javaObjectType }.apply { isAccessible = true }
        val recordings = ObjectSearch(voice)
        val picker = FilePicker(hooks, File(folder, "picked"), ::background)

        // Main thread.
        var passing: Any? = null
        before(CommentQueries.Send) {
            val request = args[0]?.takeIf { it !== passing } ?: return@before
            val recording = recordings.find(request) ?: return@before
            val owner = receiver
            val arguments = Array(args.size) { args[it] }
            returnEarly(null)
            fun resend() {
                passing = request
                try {
                    send.invoke(owner, *arguments)
                } finally {
                    passing = null
                }
            }
            post {
                val items = listOf(Strings.get(R.string.notice_voice_choose), Strings.get(R.string.notice_voice_keep))
                val isShown = choose(R.string.notice_voice, items) { at ->
                    val activity = ui.activity
                    if (at == 1 || activity == null) return@choose resend()
                    picker.pick(activity, "audio/*", MAX_SOUND) { result ->
                        val sound = try {
                            convert(result) ?: return@pick
                        } catch (e: IOException) {
                            return@pick ui.toast(R.string.notice_voice_failed, e.message ?: e.javaClass.simpleName)
                        }
                        post {
                            file.set(recording, sound.first)
                            length.set(recording, sound.second)
                            resend()
                        }
                    }
                }
                if (!isShown) resend()
            }
        }
    }

    /** Null when the user chose nothing; then nothing is sent, and the recording is still there. */
    private fun FeatureScope.convert(result: FilePicker.Result): Pair<File, Long>? = when (result) {
        is FilePicker.Result.Cancelled -> null
        is FilePicker.Result.Failed -> throw IOException(result.reason)
        is FilePicker.Result.Picked -> {
            val sent = File(folder, "sent").apply { mkdirs() }
            val now = System.currentTimeMillis()
            sent.listFiles()?.filter { it.lastModified() < now - KEEP_MS }?.forEach(File::delete)
            val sound = File(sent, "$now.m4a")
            try {
                sound to VoiceFile.toM4a(result.file, sound)
            } finally {
                result.file.delete()
            }
        }
    }
}
