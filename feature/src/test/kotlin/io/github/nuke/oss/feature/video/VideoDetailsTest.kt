package io.github.nuke.oss.feature.video

import io.github.nuke.oss.feature.FakeScope
import io.github.nuke.oss.feature.common.dateText
import io.github.nuke.oss.i18n.R
import io.github.nuke.oss.i18n.Strings
import org.junit.Assert.assertEquals
import org.junit.Test

@Suppress("unused", "PropertyName")
class VideoDetailsTest {
    class Urls(@JvmField val url_list: List<String?>?, @JvmField val data_size: Long = 0)
    class Author {
        @JvmField val nickname = "Ann"
        @JvmField val uid = "17"
        @JvmField val unique_id = ""
        @JvmField val short_id = 99L
        @JvmField val avatar_thumb = Urls(listOf("https://a/avatar"))
    }

    class Counts {
        @JvmField val digg_count = 0
        @JvmField val comment_count = 5L
        @JvmField val play_count = 0L
    }

    class File {
        @JvmField val duration = 12_500
        @JvmField val width = 1080
        @JvmField val height = 1920
        @JvmField val ratio = "1080p"
        @JvmField val has_watermark = false
        @JvmField val play_addr = Urls(emptyList())
        @JvmField val play_addr_265 = Urls(listOf(null, "//v/play"), 3L shl 19)
        @JvmField val download_addr = Urls(listOf("ftp://v/download"))
    }

    class Music {
        @JvmField val title = "Song"
        @JvmField val mid = "0"
        @JvmField val id = 8L
        @JvmField val duration = 30
    }

    class Picture(@JvmField val downloadUrlList: List<String>?, @JvmField val urlList: List<String>?, @JvmField val video: Any? = null) {
        @JvmField val width = 10
        @JvmField val height = 0
    }

    class Post(@JvmField val aid: String = "42") {
        @JvmField var desc: String? = "Hello"
        @JvmField var createTime = 1_900_000_000L
        @JvmField var author: Any? = null
        @JvmField var statistics: Any? = null
        @JvmField var video: Any? = null
        @JvmField var music: Any? = null
        @JvmField var images: List<Any?>? = null
        @JvmField var shareUrl: String? = null
        @JvmField var isAd = false
    }

    init {
        FakeScope()
    }

    private fun name(id: Int, vararg arguments: Any) = Strings.get(id, *arguments)
    private fun read(post: Post) = VideoDetails(post).read().associate { section -> section.title to section.rows.associate { it.label to it.value } }

    @Test fun aVideo() {
        val post = Post().apply {
            author = Author()
            statistics = Counts()
            video = File()
            music = Music()
            shareUrl = "https://s/1"
        }
        val read = read(post)
        val created = dateText(1_900_000_000_000, "yyyy-MM-dd HH:mm:ss")
        assertEquals(
            mapOf(
                name(R.string.video_details_post) to mapOf(
                    name(R.string.video_details_id) to "42", name(R.string.video_details_kind) to name(R.string.video_details_kind_video),
                    name(R.string.video_details_text) to "Hello", name(R.string.video_details_created) to created,
                ),
                name(R.string.video_details_author) to mapOf(name(R.string.video_details_nickname) to "Ann", name(R.string.video_details_uid) to "17", name(R.string.video_details_account) to "99"),
                // Nobody likes it is a fact; nobody watched it is not.
                name(R.string.video_details_counts) to mapOf(name(R.string.video_details_likes) to "0", name(R.string.video_details_comments) to "5"),
                name(R.string.video_details_file) to mapOf(
                    name(R.string.video_details_duration) to name(R.string.video_details_seconds, "12.5"), name(R.string.video_details_resolution) to "1080 × 1920",
                    name(R.string.video_details_quality) to "1080p", name(R.string.video_details_size) to "1.50 MiB",
                    name(R.string.video_details_watermark) to name(R.string.video_details_no),
                ),
                name(R.string.video_details_music) to mapOf(
                    name(R.string.video_details_music_title) to "Song", name(R.string.video_details_id) to "8",
                    name(R.string.video_details_duration) to name(R.string.video_details_seconds, "30"),
                ),
                name(R.string.video_details_links) to mapOf(
                    name(R.string.video_details_avatar_url) to "https://a/avatar", name(R.string.video_details_play_url) to "https://v/play",
                    name(R.string.video_details_share_url) to "https://s/1",
                ),
            ),
            read,
        )
    }

    @Test fun pictures() {
        val post = Post().apply {
            // The clip that a post with pictures has besides is not what the user sees.
            video = File()
            images = listOf(Picture(emptyList(), listOf("https://p/1"), File())) + List(102) { Picture(listOf("https://p/x"), null) }
        }
        val read = read(post)
        assertEquals(name(R.string.video_details_kind_pictures), read[name(R.string.video_details_post)]!![name(R.string.video_details_kind)])
        assertEquals("103", read[name(R.string.video_details_post)]!![name(R.string.video_details_pictures)])
        assertEquals(null, read[name(R.string.video_details_file)])
        assertEquals(
            mapOf(name(R.string.video_details_picture_url) to "https://p/1", name(R.string.video_details_moves) to name(R.string.video_details_yes)),
            read[name(R.string.video_details_picture, 1)],
        )
        assertEquals(true, name(R.string.video_details_picture, 100) in read)
        assertEquals(false, name(R.string.video_details_picture, 101) in read)
        assertEquals(3, VideoDetails(post).morePictures)
    }

    @Test fun almostNothing() {
        val read = read(Post(aid = "0").apply { desc = " "; createTime = 0; isAd = true })
        assertEquals(
            mapOf(name(R.string.video_details_post) to mapOf(name(R.string.video_details_kind) to name(R.string.video_details_kind_other), name(R.string.video_details_ad) to name(R.string.video_details_yes))),
            read,
        )
    }
}
