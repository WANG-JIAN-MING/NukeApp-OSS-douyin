package io.github.nuke.oss.feature.quality

import io.github.nuke.oss.feature.FakeScope
import io.github.nuke.oss.query.defs.PlayerQueries
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class ForceHighQualityTest {
    @Suppress("unused", "UNUSED_PARAMETER")
    private class Player {
        fun set(quality: Int, from: String) = Unit
        fun get(): Int = 0
    }

    @Suppress("unused", "UNUSED_PARAMETER")
    private class OtherPlayer {
        fun set(from: String) = Unit
    }

    private fun method(type: Class<*>, name: String) = type.declaredMethods.single { it.name == name }
    private val set = method(Player::class.java, "set")
    private val get = method(Player::class.java, "get")

    private fun scope(setter: java.lang.reflect.Method) = FakeScope(mapOf(PlayerQueries.SetBitrateQuality to setter, PlayerQueries.GetBitrateQuality to get))

    @Test fun theQualityIsAlwaysHigh() {
        val scope = scope(set).install(ForceHighQuality)
        var seen: List<Any?> = emptyList()
        scope.call(set, 2, "network") { seen = it.toList(); null }
        assertEquals(listOf(1, "network"), seen)
        assertEquals(1, scope.call(get) { 2 })
    }

    @Test fun whatTheHostThrowsStays() {
        val scope = scope(set).install(ForceHighQuality)
        assertThrows(IllegalStateException::class.java) { scope.call(get) { throw IllegalStateException() } }
    }

    @Test fun aSetterOfAnotherShapeIsRefused() {
        assertThrows(IllegalStateException::class.java) { scope(method(OtherPlayer::class.java, "set")).install(ForceHighQuality) }
    }
}
