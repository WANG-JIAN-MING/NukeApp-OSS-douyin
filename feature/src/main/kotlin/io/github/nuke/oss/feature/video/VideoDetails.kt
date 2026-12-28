package io.github.nuke.oss.feature.video

import io.github.nuke.oss.feature.common.DetailRow
import io.github.nuke.oss.feature.common.DetailSection
import io.github.nuke.oss.feature.common.dateText
import io.github.nuke.oss.feature.common.mediaUrls
import io.github.nuke.oss.host.reflect.Members
import io.github.nuke.oss.i18n.R
import io.github.nuke.oss.i18n.Strings
import java.math.BigDecimal
import java.util.Locale

/** What there is to know about a post, for the user to read. Fields are found by the server's JSON names, and in newer versions by those of the class. */
internal class VideoDetails(private val video: Any) {
    private val sections = ArrayList<DetailSection>()
    private val links = Rows()

    val id: String = id(video, "aweme_id", "aid").orEmpty()

    /** How many pictures there are beyond those that [read] tells about. */
    val morePictures: Int get() = (pictures.size - MAX_PICTURES).coerceAtLeast(0)
    private val pictures = (field(video, "images") as? List<*>).orEmpty().filterNotNull()

    fun read(): List<DetailSection> {
        val file = field(video, "video")
        post(file)
        field(video, "author")?.let(::author)
        field(video, "statistics")?.let(::counts)
        if (file != null && pictures.isEmpty()) file(file)
        field(video, "music")?.let(::music)
        links.add(R.string.video_details_share_url, mediaUrls(listOf(field(video, "share_url", "shareUrl"))).firstOrNull())
        pictures.take(MAX_PICTURES).forEachIndexed { index, picture ->
            section(Strings.get(R.string.video_details_picture, index + 1)) {
                add(R.string.video_details_resolution, resolution(picture))
                add(R.string.video_details_picture_url, listOf("watermarkFreeDownloadUrlList", "downloadUrlList", "urlList").firstNotNullOfOrNull { url(field(picture, it)) })
                if (field(picture, "video") != null) add(R.string.video_details_moves, Strings.get(R.string.video_details_yes))
            }
        }
        if (links.all.isNotEmpty()) sections += DetailSection(Strings.get(R.string.video_details_links), links.all)
        return sections
    }

    private fun post(file: Any?) = section(Strings.get(R.string.video_details_post)) {
        add(R.string.video_details_id, id)
        val kind = if (pictures.isNotEmpty()) R.string.video_details_kind_pictures else if (file != null) R.string.video_details_kind_video else R.string.video_details_kind_other
        add(R.string.video_details_kind, Strings.get(kind))
        add(R.string.video_details_text, text(video, "desc"))
        val created = number(video, "create_time", "createTime")
        if (created != null) add(R.string.video_details_created, dateText(created * 1000, "yyyy-MM-dd HH:mm:ss"))
        add(R.string.video_details_place, text(video, "ip_attribution", "ipAttribution"))
        if (pictures.isNotEmpty()) add(R.string.video_details_pictures, pictures.size)
        if (field(video, "is_ads", "isAd") == true) add(R.string.video_details_ad, Strings.get(R.string.video_details_yes))
    }

    private fun author(author: Any) {
        section(Strings.get(R.string.video_details_author)) {
            add(R.string.video_details_nickname, text(author, "nickname"))
            add(R.string.video_details_uid, id(author, "uid"))
            add(R.string.video_details_account, id(author, "unique_id", "uniqueId", "short_id", "shortId"))
            add(R.string.video_details_sec_uid, id(author, "sec_uid", "secUid"))
        }
        links.add(R.string.video_details_avatar_url, url(field(author, "avatar_thumb", "avatarThumb")))
    }

    private fun counts(counts: Any) = section(Strings.get(R.string.video_details_counts)) {
        // A video that nobody watched looks like one whose number the server keeps to itself.
        add(R.string.video_details_plays, number(counts, "play_count"))
        add(R.string.video_details_likes, count(counts, "digg_count"))
        add(R.string.video_details_comments, count(counts, "comment_count"))
        add(R.string.video_details_collects, count(counts, "collect_count", "collectCount"))
        add(R.string.video_details_shares, count(counts, "share_count"))
    }

    private fun file(file: Any) {
        val play = listOf("play_addr", "play_addr_265").mapNotNull { field(file, it) }.let { all -> all.firstOrNull { url(it) != null } ?: all.firstOrNull() }
        section(Strings.get(R.string.video_details_file)) {
            add(R.string.video_details_duration, (number(file, "duration") ?: number(video, "duration"))?.let(::seconds))
            add(R.string.video_details_resolution, resolution(file))
            add(R.string.video_details_quality, text(file, "ratio"))
            add(R.string.video_details_size, play?.let { number(it, "data_size") }?.let(::size))
            (field(file, "has_watermark") as? Boolean)?.let { add(R.string.video_details_watermark, Strings.get(if (it) R.string.video_details_yes else R.string.video_details_no)) }
        }
        links.add(R.string.video_details_play_url, url(play))
        links.add(R.string.video_details_download_url, url(field(file, "download_addr")))
        links.add(R.string.video_details_cover_url, url(field(file, "cover")))
    }

    private fun music(music: Any) {
        section(Strings.get(R.string.video_details_music)) {
            add(R.string.video_details_music_title, text(music, "title", "musicName"))
            add(R.string.video_details_music_author, text(music, "author", "authorName"))
            add(R.string.video_details_id, id(music, "id_str", "mid", "id"))
            add(R.string.video_details_duration, number(music, "duration")?.let { seconds(it * 1000) })
        }
        links.add(R.string.video_details_music_url, url(field(music, "play_url", "playUrl")))
    }

    private class Rows {
        val all = ArrayList<DetailRow>()
        fun add(label: Int, value: Any?) {
            val text = value?.toString()?.trim()
            if (!text.isNullOrEmpty()) all += DetailRow(Strings.get(label), text)
        }
    }

    private fun section(title: String, fill: Rows.() -> Unit) {
        val rows = Rows().apply(fill).all
        if (rows.isNotEmpty()) sections += DetailSection(title, rows)
    }

    private fun resolution(owner: Any): String? = number(owner, "width")?.let { width -> number(owner, "height")?.let { "$width × $it" } }
    private fun seconds(ms: Long) = Strings.get(R.string.video_details_seconds, BigDecimal.valueOf(ms, 3).stripTrailingZeros().toPlainString())
    private fun size(bytes: Long) = if (bytes < 1 shl 20) "%.2f KiB".format(Locale.ROOT, bytes / 1024.0) else "%.2f MiB".format(Locale.ROOT, bytes / 1048576.0)

    /** The first web address of a model with many, or of a list. */
    private fun url(model: Any?): String? = model?.let { mediaUrls((it as? List<*> ?: field(it, "url_list", "urlList") as? List<*>).orEmpty()) }?.firstOrNull()

    private fun text(owner: Any, vararg names: String): String? = names.firstNotNullOfOrNull { (field(owner, it) as? CharSequence)?.toString()?.ifBlank { null } }

    /** A number above zero: zero stands for unknown in most places. */
    private fun number(owner: Any, vararg names: String): Long? = count(owner, *names)?.takeIf { it > 0 }
    private fun count(owner: Any, vararg names: String): Long? = names.firstNotNullOfOrNull { (field(owner, it) as? Number)?.toLong() }?.takeIf { it >= 0 }

    /** Ids are texts or numbers; "0" is none. */
    private fun id(owner: Any, vararg names: String): String? =
        names.firstNotNullOfOrNull { name -> field(owner, name)?.takeIf { it is CharSequence || it is Number }?.toString()?.trim()?.takeIf { it.isNotEmpty() && it != "0" } }

    private fun field(owner: Any, vararg names: String): Any? = names.firstNotNullOfOrNull { Members.serializedOrNull(owner, it) }

    private companion object {
        const val MAX_PICTURES = 100
    }
}
