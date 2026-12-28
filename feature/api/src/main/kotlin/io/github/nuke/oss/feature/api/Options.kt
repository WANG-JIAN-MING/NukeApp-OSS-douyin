package io.github.nuke.oss.feature.api

/**
 * A feature option (docs/07 section 6): a property of the feature whose name gives the option key. Defaults and limits
 * are used at run time only; the KSP processor reads the property's name and type.
 */
sealed class Option<T>(val default: T)

class BoolOption(default: Boolean) : Option<Boolean>(default)

class IntOption(default: Int, val range: IntRange) : Option<Int>(default) {
    init {
        require(default in range) { "Default $default is outside $range" }
    }
}

class StringOption(default: String, val maxLength: Int) : Option<String>(default) {
    init {
        require(maxLength > 0) { "maxLength must be positive" }
        require(default.length <= maxLength) { "Default is longer than $maxLength" }
    }
}

class EnumOption<E : Enum<E>>(default: E, val values: List<E>) : Option<E>(default)

/** Any number of [values], none included. */
class EnumSetOption<E : Enum<E>>(default: Set<E>, val values: List<E>) : Option<Set<E>>(default)

class StringListOption(val maxItems: Int) : Option<List<String>>(emptyList()) {
    init {
        require(maxItems > 0) { "maxItems must be positive" }
    }
}

/** Conversations by their ids ([io.github.nuke.oss.capability.model.Peer.id]); without [groups] only those with friends. */
class PeerListOption(val groups: Boolean, val maxItems: Int) : Option<List<String>>(emptyList()) {
    init {
        require(maxItems > 0) { "maxItems must be positive" }
    }
}

/** A number for some conversations, by their ids; [EVERY] stands for all those without one of their own. */
class PeerNumbersOption(val range: IntRange, val groups: Boolean, val maxItems: Int) : Option<Map<String, Int>>(emptyMap()) {
    init {
        require(maxItems > 0) { "maxItems must be positive" }
        require(range.first >= 0 && !range.isEmpty()) { "The range must not be empty or negative" }
    }

    companion object {
        const val EVERY = "*"
    }
}

/** Some friends under a name, by the ids of the conversations with them. [picture] is a data URL, or empty. */
data class PeerGroup(val name: String, val peers: List<String>, val picture: String = "") {
    override fun toString() = "PeerGroup(${peers.size})"
}

/** Groups of friends, each with a name of its own. */
class PeerGroupsOption(val maxItems: Int, val maxPeers: Int) : Option<List<PeerGroup>>(emptyList()) {
    init {
        require(maxItems > 0 && maxPeers > 0) { "The limits must be positive" }
    }

    companion object {
        const val MAX_NAME = 30

        /** The page makes them small; as text, this is about 24 KB. */
        const val MAX_PICTURE = 32 * 1024
    }
}

fun boolOption(default: Boolean = false): BoolOption = BoolOption(default)

fun intOption(default: Int, range: IntRange): IntOption = IntOption(default, range)

fun stringOption(default: String = "", maxLength: Int = 200): StringOption = StringOption(default, maxLength)

inline fun <reified E : Enum<E>> enumOption(default: E): EnumOption<E> = EnumOption(default, enumValues<E>().toList())

inline fun <reified E : Enum<E>> enumSetOption(vararg default: E): EnumSetOption<E> = EnumSetOption(default.toSet(), enumValues<E>().toList())

fun stringListOption(maxItems: Int = 100): StringListOption = StringListOption(maxItems)

fun peerListOption(groups: Boolean = true, maxItems: Int = 200): PeerListOption = PeerListOption(groups, maxItems)

fun peerGroupsOption(maxItems: Int = 20, maxPeers: Int = 100): PeerGroupsOption = PeerGroupsOption(maxItems, maxPeers)

fun peerNumbersOption(range: IntRange, groups: Boolean = true, maxItems: Int = 1000): PeerNumbersOption = PeerNumbersOption(range, groups, maxItems)
