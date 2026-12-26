package io.github.nuke.oss.feature.playback

import io.github.nuke.oss.feature.FakeScope
import io.github.nuke.oss.feature.playback.PortraitSize.Mode
import io.github.nuke.oss.feature.playback.PortraitSize.Size
import io.github.nuke.oss.feature.quality.ChooseQuality
import io.github.nuke.oss.query.Query
import io.github.nuke.oss.query.defs.FeedQueries
import io.github.nuke.oss.query.defs.PlayerQueries
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.lang.reflect.Method

/** The fakes have the shapes of Douyin's classes, whose names the queries do not need here. */
@Suppress("unused", "UNUSED_PARAMETER", "PropertyName")
class PlaybackTest {
    private open class Data { @JvmField var speed = 1f; private var other = 2f; fun other() = other }
    private class LateData : Data()
    private class Aweme(@JvmField val aweme_id: String?, @JvmField val duration: Int = 0, @JvmField val aweme_type: Int = 0, @JvmField val images: List<Any>? = null, private val file: File? = null) {
        fun getVideo() = file
    }
    private class Other(@JvmField val aweme_id: String, @JvmField val duration: Int)
    private class Adapter(private val videos: List<Any?>) { fun getItem(at: Int): Any? = videos[at] }
    private class PagerView(private val adapter: Adapter) {
        var page = 0
        fun getAdapter() = adapter
        fun getCurrentItem() = page
        fun setCurrentItemWithDefaultVelocityOpt(to: Int) = Unit.also { page = to }
    }
    private class Player { val speeds = ArrayList<Float>(); private fun a(speed: Float) = Unit.also { speeds += speed }; fun b(place: Float) = Unit; fun prepare(data: Any?) = Unit }
    private class Engine { fun play() = Unit; fun play(at: Int) = Unit; fun pause() = Unit; fun log() = Unit }
    private open class LiveData { var value: Any? = null; fun postValue(to: Any?) = Unit.also { value = to } }
    private class Model { @JvmField val setting = LiveData(); private fun a(): LiveData = setting; fun b(): String = "" }

    private class Host {
        fun prepare(data: LateData?, more: Int) = Unit
        fun changed(video: Aweme?, from: String?) = Unit
        fun page(item: Int, smooth: Boolean, always: Boolean, speed: Int) = Unit
        fun progress(id: String?, position: Long, length: Long) = Unit
        fun otherProgress(position: Long, length: Long, id: String?) = Unit
        fun setItems(items: List<*>?) = Unit
        fun step(result: Any?): Any? = null
        fun step(): Any? = null
        fun resize(height: Int, width: Int) = Unit
    }

    private fun method(name: String, type: Class<*> = Host::class.java): Method = type.declaredMethods.first { it.name == name && (type != Host::class.java || it.parameterCount > 0) }
    private val feed: Map<Query, Any> = mapOf(FeedQueries.VideoChanged to method("changed"), FeedQueries.PageSelected to method("page"))

    private fun FakeScope.come(video: Aweme?) = call(method("changed"), video, null)

    @Test fun everyVideoStartsAtTheSpeed() {
        val prepare = method("prepare")
        val scope = FakeScope(mapOf(PlayerQueries.Prepare to prepare)).install(CustomSpeed)
        val data = LateData()
        scope.call(prepare, data, 0)
        assertEquals("0 is Douyin's own", 1f, data.speed)
        scope.values[CustomSpeed.percent] = 150
        scope.call(prepare, data, 0)
        scope.call(prepare, null, 0)
        assertEquals(listOf(1.5f, 2f), listOf(data.speed, data.other()))
    }

    @Test fun longVideosAreAnnouncedOnce() {
        val scope = FakeScope(feed).install(LongVideoNotice)
        val long = Aweme("2", duration = 600_000)
        scope.come(Aweme("1", duration = 900_000))
        assertEquals("nobody chose the first one", emptyList<String>(), scope.toasts)
        // The list tells of the same video as the player.
        scope.call(method("page"), 1, true, true, 0, receiver = PagerView(Adapter(listOf(null, long))))
        scope.come(long)
        scope.come(Aweme("3", duration = 599_999))
        scope.come(null)
        scope.call(method("page"), 0, true, true, 0, receiver = PagerView(Adapter(listOf(Other("4", 900_000)))))
        assertEquals(listOf("10:00"), scope.toasts)
    }

    private inner class Speeds(fastAtTop: Boolean) : SpeedGesture.Listener {
        val scope = FakeScope()
        val seen = ArrayList<String>()
        val gesture = SpeedGesture(scope::post, { fastAtTop }, this)
        override fun speed(value: Float) = Unit.also { seen += "$value" }
        override fun locked(value: Float) = Unit.also { seen += "locked $value" }
        override fun kept(value: Float) = Unit.also { seen += "kept $value" }
        fun hold(x: Float, y: Float) = apply { gesture.down(x, y, 1000, 1200) }.also { scope.runPosted() }
    }

    @Test fun aHeldEdgeChangesTheSpeed() {
        val speeds = Speeds(fastAtTop = false).hold(10f, 0f)
        speeds.gesture.move(10f, 50f)
        speeds.gesture.move(10f, 1199f)
        assertEquals(true, speeds.gesture.isActive)
        speeds.gesture.end()
        assertEquals(listOf("0.25", "3.0", "1.0"), speeds.seen)
        assertEquals(false, speeds.gesture.isActive)
        assertEquals("nothing is left to come", 0, speeds.scope.posted.size)
        assertEquals(listOf("3.0"), Speeds(fastAtTop = true).hold(950f, 0f).seen)
    }

    @Test fun aSpeedOnWhichTheFingerRestsStays() {
        val speeds = Speeds(fastAtTop = false).hold(10f, 750f)
        speeds.scope.runPosted()
        speeds.gesture.end()
        assertEquals(listOf("2.0", "locked 2.0", "kept 2.0"), speeds.seen)
        // Moving on takes it back.
        speeds.seen.clear()
        speeds.hold(10f, 750f).scope.runPosted()
        speeds.gesture.move(10f, 0f)
        speeds.gesture.end()
        assertEquals(listOf("2.0", "locked 2.0", "0.25", "1.0"), speeds.seen)
    }

    @Test fun otherTouchesAreDouyins() {
        for (x in listOf(91f, 500f, 909f)) assertEquals(emptyList<String>(), Speeds(false).hold(x, 0f).seen)
        val swipe = Speeds(false)
        swipe.gesture.down(10f, 100f, 1000, 1200)
        swipe.gesture.move(10f, 120f)
        assertEquals(1, swipe.scope.posted.size)
        swipe.gesture.move(10f, 130f)
        assertEquals(0, swipe.scope.posted.size)
        swipe.gesture.end()
        assertEquals(emptyList<String>(), swipe.seen)
    }

    @Test fun theSizeOfAPortraitVideo() {
        val screen = Size(2000, 1000)
        fun of(mode: Mode, height: Int, width: Int) = PortraitSize.sizeOf(Size(height, width), screen, mode).let { it.height to it.width }
        assertEquals(1500 to 1000, of(Mode.FIT, 1800, 1200))
        assertEquals(1800 to 900, of(Mode.FIT, 1800, 900))
        assertEquals(2000 to 1000, of(Mode.FILL, 1601, 900))
        assertEquals("too low", 1600 to 900, of(Mode.FILL, 1600, 900))
        assertEquals("wide", 1700 to 2101, of(Mode.FILL, 1700, 2101))
        assertEquals("no screen yet", Size(6, 5), PortraitSize.sizeOf(Size(6, 5), Size(0, 0), Mode.FILL))
    }

    @Test fun douyinsAutoplayStaysOn() {
        val scope = FakeScope(mapOf(PlayerQueries.AutoPlayModel to Model::class.java, PlayerQueries.LiveData to LiveData::class.java)).install(AutoPlay)
        val model = Model()
        scope.call(Model::class.java.declaredConstructors.single(), receiver = model)
        assertEquals(true, model.setting.value)
    }

    private fun autoPlay(progress: String = "progress") = FakeScope(
        feed + mapOf(PlayerQueries.Engine to method("log", Engine::class.java), PlayerQueries.Progress to method(progress)),
    ).apply { values[AutoPlay.scheme] = AutoPlay.Scheme.MODULE }.install(AutoPlay)

    /** Runs what is due at once and returns the delays of the rest. */
    private fun FakeScope.settle(): List<Long> {
        while (posted.any { it.first == 0L }) posted.first { it.first == 0L }.also { posted -= it }.second()
        return posted.map { it.first }
    }

    private fun FakeScope.play(name: String) = call(Engine::class.java.getDeclaredMethod(name))

    @Test fun theListGoesOnAtTheEndOfAVideo() {
        for (order in listOf("progress", "otherProgress")) {
            val scope = autoPlay(order)
            fun at(id: String?, position: Long) = if (order == "progress") scope.call(method(order), id, position, 60_000L) else scope.call(method(order), position, 60_000L, id)
            val view = PagerView(Adapter(listOf(Aweme("1"), Aweme("2"))))
            scope.call(method("page"), 0, true, true, 0, receiver = view)
            scope.play("play")
            at("1", 55_000)
            assertEquals(emptyList<Long>(), scope.settle())
            at("1", 55_001)
            at("1", 56_000)
            at("other", 56_000)
            assertEquals("planned once", listOf(4_999L), scope.settle())
            scope.runPosted()
            assertEquals(1, view.page)
            // Paused in the meantime.
            scope.call(method("page"), 1, true, true, 0, receiver = view)
            at("2", 59_000)
            scope.play("pause")
            assertEquals(listOf(1_000L), scope.settle())
            scope.runPosted()
            assertEquals(1, view.page)
        }
    }

    @Test fun picturesAndLiveStreamsHaveTheirOwnTime() {
        val scope = autoPlay()
        scope.values[AutoPlay.liveSeconds] = 3
        scope.values[AutoPlay.imagesSeconds] = 4
        val view = PagerView(Adapter(listOf(Aweme("1", aweme_type = 101), Aweme("2", images = listOf(1)), Aweme("3", images = emptyList()))))
        fun rest(at: Int) = scope.call(method("page"), at, true, true, 0, receiver = view).let { scope.settle() }
        assertEquals(listOf(3_000L), rest(0))
        assertEquals("the plan for the one before is gone", listOf(4_000L), rest(1))
        scope.runPosted()
        assertEquals("without playing", 1, view.page)
        rest(0)
        assertEquals("a video ends by itself", emptyList<Long>(), rest(2))
        scope.values[AutoPlay.liveSeconds] = 0
        assertEquals(emptyList<Long>(), rest(0))
        assertEquals("0 stays", 1, view.page)
    }

    private class Address(@JvmField var url_list: List<String>?, @JvmField var width: Int, @JvmField var height: Int, @JvmField var data_size: Long)
    private class Rate(@JvmField val play_addr: Address?, @JvmField val play_addr_265: Address? = null)
    private class Codec(@JvmField val bit_rate: List<Rate?>)
    private class File(@JvmField val bit_rate: List<Rate?>?, @JvmField val play_addr_h264: Codec? = null)
    private class Page(@JvmField val items: List<Any?>, @JvmField val other: Any? = null)
    private class Result(private val page: Any?)
    private class Shown(var items: List<Any?>)

    private val small = { Address(listOf("small"), 360, 640, 1) }
    private val middle = { Address(listOf("middle"), 720, 1280, 2L shl 20) }
    private val large = { Address(listOf("large", "large2"), 1080, 1920, 8L shl 20) }
    private val largeButLess = { Address(listOf("less"), 1080, 1920, 7L shl 20) }

    private fun qualityScope() = FakeScope(
        mapOf(
            FeedQueries.VideoPage to Page::class.java, FeedQueries.SetVideos to method("setItems"),
            FeedQueries.VideosChanged to Host::class.java.getDeclaredMethod("step"), FeedQueries.VideosLoaded to method("step"),
        ),
    ).install(ChooseQuality)

    @Test fun everyAddressLeadsToTheChosenFile() {
        val scope = qualityScope()
        fun urls(level: ChooseQuality.Level, duration: Int = 9_000, vararg more: Pair<io.github.nuke.oss.feature.api.Option<Int>, Int>): Set<List<String>?> {
            scope.values.clear()
            scope.values[ChooseQuality.level] = level
            for ((option, value) in more) scope.values[option] = value
            val all = listOf(small(), largeButLess(), large(), middle())
            val video = Aweme("1", duration, file = File(listOf(Rate(all[0], all[1]), null, Rate(null)), Codec(listOf(Rate(all[2]), Rate(all[3])))))
            scope.call(method("setItems"), listOf(null, video, Aweme("2"), Aweme("3", file = File(null))))
            assertEquals(all.map { Triple(it.width, it.height, it.data_size) }.toSet().size, all.map { it.url_list }.toSet().size)
            return all.map { it.url_list }.toSet()
        }
        assertEquals(setOf(listOf("large", "large2")), urls(ChooseQuality.Level.HIGHEST))
        assertEquals(setOf(listOf("middle")), urls(ChooseQuality.Level.MEDIUM))
        assertEquals(setOf(listOf("small")), urls(ChooseQuality.Level.LOWEST))
        assertEquals("too long", 4, urls(ChooseQuality.Level.LOWEST, 9_000, ChooseQuality.maxSeconds to 8).size)
        assertEquals(1, urls(ChooseQuality.Level.LOWEST, 8_999, ChooseQuality.maxSeconds to 8).size)
        assertEquals("too large", 4, urls(ChooseQuality.Level.HIGHEST, 9_000, ChooseQuality.maxMegabytes to 7).size)
        assertEquals(1, urls(ChooseQuality.Level.HIGHEST, 9_000, ChooseQuality.maxMegabytes to 8).size)
    }

    @Test fun videosAreFoundOnEachWay() {
        val scope = qualityScope()
        fun video() = small().let { it to Aweme("1", file = File(listOf(Rate(it), Rate(large())))) }
        val (shown, first) = video()
        val list = Shown(emptyList())
        scope.call(Host::class.java.getDeclaredMethod("step"), receiver = list) { list.items = listOf(first); null }
        val (loaded, second) = video()
        scope.call(method("step"), Result(Page(listOf(second))))
        assertEquals(listOf(1080, 1080), listOf(shown.width, loaded.width))
        assertNull(scope.call(method("step"), null))
    }
}
