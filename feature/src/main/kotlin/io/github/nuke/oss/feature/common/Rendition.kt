package io.github.nuke.oss.feature.common

import io.github.nuke.oss.host.reflect.Members

/** One file of a video, as Douyin's model of an address has it. [size] is in bytes. */
internal class Rendition private constructor(private val address: Any, val urls: List<Any?>, val width: Int, val height: Int, val size: Long) {
    private val area get() = width.toLong() * height

    /** Makes this address lead to the file of [other]. */
    fun become(other: Rendition) {
        if (other.urls == urls && other.size == size) return
        Members.set(address, "url_list", ArrayList(other.urls))
        Members.set(address, "width", other.width)
        Members.set(address, "height", other.height)
        Members.set(address, "data_size", other.size)
    }

    companion object {
        private val ADDRESSES = listOf("play_addr_265", "play_addr_h264", "play_addr")
        private val ADDRESSES_OF_BIT_RATE = listOf("play_addr", "play_addr_265", "play_addr_264")

        /** All that the model of a video has, for each of its bit rates and codecs. */
        fun allOf(file: Any): List<Rendition> = (listOf(file) + ADDRESSES.mapNotNull { Members.fieldOrNull(file, it) })
            .flatMap { Members.fieldOrNull(it, "bit_rate") as? List<*> ?: emptyList<Any?>() }.filterNotNull()
            .flatMap { rate -> ADDRESSES_OF_BIT_RATE.mapNotNull { Members.fieldOrNull(rate, it) } }.mapNotNull(::of)

        private fun of(address: Any): Rendition? {
            return Rendition(
                address,
                (Members.fieldOrNull(address, "url_list") as? List<*>)?.takeIf { it.isNotEmpty() } ?: return null,
                Members.fieldOrNull(address, "width") as? Int ?: return null,
                Members.fieldOrNull(address, "height") as? Int ?: return null,
                Members.fieldOrNull(address, "data_size") as? Long ?: return null,
            )
        }

        /** The picture sizes from small to large, each with its largest file. */
        fun bySize(all: List<Rendition>): List<Rendition> =
            all.groupBy { it.width to it.height }.values.map { same -> same.maxBy { it.size } }.sortedWith(compareBy({ it.area }, { it.width }))
    }
}
