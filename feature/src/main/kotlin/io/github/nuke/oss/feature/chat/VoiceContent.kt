package io.github.nuke.oss.feature.chat

import io.github.nuke.oss.feature.api.FeatureScope
import io.github.nuke.oss.host.reflect.Members
import io.github.nuke.oss.query.defs.VoiceQueries
import java.lang.reflect.Method
import java.lang.reflect.Modifier

/**
 * The content of a voice message, to be sent elsewhere. It is kept as Douyin itself writes it down, and every copy has only
 * the recording: nothing that the message answered, no names and nothing of its chat. Needs ToJson and FromJson of [VoiceQueries].
 */
internal class VoiceContent private constructor(private val type: Class<*>, private val json: String, private val read: (String, Class<*>) -> Any) {
    fun copy(): Any {
        val whole = read(json, type)
        val clean = type.getDeclaredConstructor().apply { isAccessible = true }.newInstance()
        for (name in KEPT) if (Members.typeOrNull(whole, name) != null) Members.set(clean, name, Members.fieldOrNull(whole, name))
        return clean
    }

    companion object {
        /** The last four are of recordings that are encrypted. */
        private val KEPT = listOf("type", "duration", "md5", "url", "waveList", "audioContentType", "aiAudioText", "skey", "tkey", "urlExpiredTs", "array")
        private val TYPES = setOf(
            "com.ss.android.ugc.aweme.im.sdk.chat.model.AudioContent",
            "com.ss.android.ugc.aweme.im.business.mediaselectpage.sender.audio.model.EncryptAudioContent",
            "com.ss.android.ugc.aweme.im.business.mediaselectpage.sender.audio.model.EncryptAudioNewContent",
        )

        fun isVoice(content: Any?): Boolean = content != null && content.javaClass.name in TYPES

        /** Null when there is no recording in it. */
        fun of(scope: FeatureScope, content: Any): VoiceContent? {
            val isWhole = ((Members.fieldOrNull(content, "duration") as? Number)?.toLong() ?: 0) > 0 && Members.fieldOrNull(content, "url") != null
            if (!isWhole) return null
            val write = scope.queries.method(VoiceQueries.ToJson)
            val read = scope.queries.method(VoiceQueries.FromJson)
            return VoiceContent(content.javaClass, call(write, content) as String) { json, type -> checkNotNull(call(read, json, type)) { "The recording was lost" } }
        }

        /** The helper is a Kotlin object or has static methods. */
        private fun call(method: Method, vararg arguments: Any?): Any? {
            val owner = if (Modifier.isStatic(method.modifiers)) null else method.declaringClass.getDeclaredField("INSTANCE").apply { isAccessible = true }.get(null)
            return method.apply { isAccessible = true }.invoke(owner, *arguments)
        }
    }
}
