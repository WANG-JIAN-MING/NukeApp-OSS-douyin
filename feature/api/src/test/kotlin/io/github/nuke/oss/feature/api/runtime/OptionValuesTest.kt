package io.github.nuke.oss.feature.api.runtime

import io.github.nuke.oss.feature.api.PeerNumbersOption
import io.github.nuke.oss.feature.api.Option
import io.github.nuke.oss.feature.api.OptionKind
import io.github.nuke.oss.feature.api.OptionSpec
import io.github.nuke.oss.feature.api.PeerGroup
import io.github.nuke.oss.feature.api.boolOption
import io.github.nuke.oss.feature.api.enumOption
import io.github.nuke.oss.feature.api.enumSetOption
import io.github.nuke.oss.feature.api.intOption
import io.github.nuke.oss.feature.api.peerGroupsOption
import io.github.nuke.oss.feature.api.peerListOption
import io.github.nuke.oss.feature.api.stringListOption
import io.github.nuke.oss.feature.api.stringOption
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class OptionValuesTest {
    private enum class Mode { ALL, SOME }

    private val bool = boolOption()
    private val int = intOption(3, 1..10)
    private val text = stringOption("x", maxLength = 3)
    private val mode = enumOption(Mode.SOME)
    private val list = stringListOption(maxItems = 2)
    private val modes = enumSetOption(Mode.SOME)
    private val peers = peerListOption(maxItems = 2)
    private val friends = peerListOption(groups = false)

    @Test fun parsesEachKind() {
        assertEquals(true, OptionValues.parse(bool, true))
        assertEquals(5, OptionValues.parse(int, 5L))
        assertEquals("abc", OptionValues.parse(text, "abc"))
        assertEquals(Mode.ALL, OptionValues.parse(mode, "ALL"))
        assertEquals(listOf("a"), OptionValues.parse(list, listOf("a")))
        assertEquals(setOf(Mode.ALL, Mode.SOME), OptionValues.parse(modes, listOf("SOME", "ALL")))
        assertEquals(emptySet<Mode>(), OptionValues.parse(modes, emptyList<String>()))
        assertEquals(listOf("7", "0:1:1:2"), OptionValues.parse(peers, listOf("7", "0:1:1:2")))
        assertEquals("each only once", listOf("0:1:1:2"), OptionValues.parse(friends, listOf("0:1:1:2", "0:1:1:2")))
    }

    @Test fun rejectsBadValues() {
        val bad: List<Pair<Option<*>, Any?>> = listOf(
            bool to "true", bool to null, int to 11, int to 1.5, int to Long.MAX_VALUE, int to (1L shl 32) + 5,
            text to "abcd", mode to "NONE", list to listOf("a", "b", "c"), list to listOf("a", 1), list to "a",
            modes to listOf("NONE"), modes to listOf(1), modes to "ALL",
            peers to listOf("1", "2", "3"), peers to listOf(""), peers to listOf("1".repeat(129)), peers to listOf(7), friends to listOf("7"),
        )
        for ((option, value) in bad) {
            assertThrows("$option $value", IllegalArgumentException::class.java) { OptionValues.parse(option, value) }
        }
    }

    @Test fun readFallsBackToTheDefault() {
        assertEquals(3, OptionValues.read(int, emptyMap(), "n"))
        assertEquals(3, OptionValues.read(int, mapOf("n" to null), "n"))
        assertEquals(3, OptionValues.read(int, mapOf("n" to 99L), "n"))
        assertEquals(7, OptionValues.read(int, mapOf("n" to 7L), "n"))
    }

    @Test fun aChoiceThatIsGoneLeavesTheOthers() {
        assertEquals(setOf(Mode.SOME), OptionValues.read(modes, emptyMap(), "m"))
        assertEquals(emptySet<Mode>(), OptionValues.read(modes, mapOf("m" to emptyList<String>()), "m"))
        assertEquals(setOf(Mode.ALL), OptionValues.read(modes, mapOf("m" to listOf("GONE", "ALL")), "m"))
    }

    @Test fun jsonRoundTrips() {
        assertEquals("in the order of the enum", listOf("ALL", "SOME"), OptionValues.toJson(modes, setOf(Mode.SOME, Mode.ALL)))
        assertEquals("ALL", OptionValues.toJson(mode, Mode.ALL))
        assertEquals(listOf("a"), OptionValues.toJson(list, listOf("a")))
        assertEquals(7, OptionValues.toJson(int, 7))
    }

    @Test fun schemaCarriesLimits() {
        assertEquals(
            mapOf("key" to "n", "kind" to "int", "default" to 3, "min" to 1, "max" to 10),
            OptionValues.schema(OptionSpec("n", OptionKind.INT, emptyList()), int),
        )
        assertEquals(3, OptionValues.schema(OptionSpec("t", OptionKind.STRING, emptyList()), text)["maxLength"])
        val e = OptionValues.schema(OptionSpec("m", OptionKind.ENUM, listOf("ALL", "SOME")), mode)
        assertEquals("SOME", e["default"])
        assertEquals(listOf("ALL", "SOME"), e["values"])
        val l = OptionValues.schema(OptionSpec("l", OptionKind.STRING_LIST, emptyList()), list)
        assertEquals("string_list", l["kind"])
        assertEquals(2, l["maxItems"])
        val p = OptionValues.schema(OptionSpec("p", OptionKind.PEER_LIST, emptyList()), friends)
        assertEquals("peer_list", p["kind"])
        assertEquals(false, p["groups"])
        assertEquals(200, p["maxItems"])
        val s = OptionValues.schema(OptionSpec("s", OptionKind.ENUM_SET, listOf("ALL", "SOME")), modes)
        assertEquals("enum_set", s["kind"])
        assertEquals(listOf("SOME"), s["default"])
        assertEquals(listOf("ALL", "SOME"), s["values"])
    }

    @Test fun groupsOfFriends() {
        val groups = peerGroupsOption(maxItems = 2, maxPeers = 2)
        fun json(name: Any? = "Climbing", peers: Any? = listOf("0:1:1:3", "0:1:1:2"), picture: Any? = null) = mapOf("name" to name, "peers" to peers, "picture" to picture)
        val picture = "data:image/jpeg;base64,AA=="
        val expected = listOf(PeerGroup("Climbing", listOf("0:1:1:3", "0:1:1:2"), picture), PeerGroup("B", listOf("0:1:1:2")))
        val parsed = OptionValues.parse(groups, listOf(json(" Climbing ", picture = picture), json("B", listOf("0:1:1:2", "0:1:1:2"))))
        assertEquals(expected, parsed)
        assertEquals("what is stored can be read again", expected, OptionValues.parse(groups, OptionValues.toJson(groups, parsed)))
        assertEquals("names of friends stay out of logs", "[PeerGroup(2), PeerGroup(1)]", parsed.toString())
        val bad = listOf(
            json(name = null), json(name = " "), json(name = "x".repeat(31)), json(name = 5), json(peers = null), json(peers = emptyList<String>()), json(peers = listOf("7")),
            json(peers = List(3) { "0:1:1:$it" }), json(picture = "https://a/b"), json(picture = "data:image/png," + "x".repeat(32 * 1024)), "Climbing", null,
        )
        for (group in bad) assertThrows("$group", IllegalArgumentException::class.java) { OptionValues.parse(groups, listOf(group)) }
        for (all in listOf(List(3) { json("$it") }, listOf(json("A"), json(" A")), json())) {
            assertThrows("$all", IllegalArgumentException::class.java) { OptionValues.parse(groups, all) }
        }
        val schema = OptionValues.schema(OptionSpec("g", OptionKind.PEER_GROUPS, emptyList()), groups)
        assertEquals(listOf("peer_groups", emptyList<String>(), 2, 2), listOf("kind", "default", "maxItems", "maxPeers").map(schema::get))
    }

    @Test fun numbersOfConversations() {
        val days = PeerNumbersOption(0..99, groups = false, maxItems = 3)
        assertEquals(mapOf("*" to 5, "0:1:2:3" to 0), OptionValues.parse(days, listOf("*=5", "0:1:2:3=0")))
        assertEquals(listOf("*=5", "0:1:2:3=0"), OptionValues.toJson(days, mapOf("*" to 5, "0:1:2:3" to 0)))
        for (wrong in listOf(listOf("*"), listOf("*=100"), listOf("*=-1"), listOf("=5"), listOf("7=5"), listOf("*=x"), List(4) { "0:1:2:$it=1" }, mapOf("*" to 5))) {
            assertThrows("$wrong", IllegalArgumentException::class.java) { OptionValues.parse(days, wrong) }
        }
        val schema = OptionValues.schema(OptionSpec("d", OptionKind.PEER_NUMBERS, emptyList()), days)
        assertEquals(listOf("peer_numbers", emptyList<String>(), 0, 99, 3, false), listOf("kind", "default", "min", "max", "maxItems", "groups").map(schema::get))
    }
}
