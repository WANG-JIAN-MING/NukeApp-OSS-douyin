package io.github.nuke.oss.feature.api.runtime

import io.github.nuke.oss.feature.api.BoolOption
import io.github.nuke.oss.feature.api.EnumOption
import io.github.nuke.oss.feature.api.EnumSetOption
import io.github.nuke.oss.feature.api.IntOption
import io.github.nuke.oss.feature.api.Option
import io.github.nuke.oss.feature.api.OptionSpec
import io.github.nuke.oss.feature.api.PeerGroup
import io.github.nuke.oss.feature.api.PeerGroupsOption
import io.github.nuke.oss.feature.api.PeerListOption
import io.github.nuke.oss.feature.api.PeerNumbersOption
import io.github.nuke.oss.feature.api.StringListOption
import io.github.nuke.oss.feature.api.StringOption

/** Converts option values between their Kotlin types and the JSON values kept in config.json. */
object OptionValues {
    /** The typed value of [json]; throws IllegalArgumentException when [option] does not allow it. */
    fun parse(option: Option<*>, json: Any?): Any = when (option) {
        is BoolOption -> requireNotNull(json as? Boolean) { "Expected a boolean" }
        is IntOption -> {
            require(json is Int || json is Long) { "Expected an integer" }
            val value = (json as Number).toLong()
            require(value in option.range.first.toLong()..option.range.last.toLong()) { "Expected a value in ${option.range}" }
            value.toInt()
        }
        is StringOption -> requireNotNull(json as? String) { "Expected a string" }
            .also { require(it.length <= option.maxLength) { "Longer than ${option.maxLength} characters" } }
        is EnumOption<*> -> requireNotNull(option.values.firstOrNull { it.name == json }) {
            "Expected one of ${option.values.joinToString { it.name }}"
        }
        is EnumSetOption<*> -> {
            val names = requireNotNull(json as? List<*>) { "Expected a list" }
            val unknown = names - option.values.map { it.name }.toSet()
            require(unknown.isEmpty()) { "Expected any of ${option.values.joinToString { it.name }}" }
            option.values.filterTo(LinkedHashSet()) { it.name in names }
        }
        is StringListOption -> strings(json, option.maxItems)
        is PeerListOption -> strings(json, option.maxItems).distinct().onEach { requirePeer(it, option.groups) }
        is PeerNumbersOption -> strings(json, option.maxItems).associate { entry ->
            val id = entry.substringBefore('=')
            if (id != PeerNumbersOption.EVERY) requirePeer(id, option.groups)
            id to requireNotNull(entry.substringAfter('=', "").toIntOrNull()?.takeIf { it in option.range }) { "Expected id=number with a number in ${option.range}" }
        }
        is PeerGroupsOption -> items(json, option.maxItems).map { group(it, option.maxPeers) }
            .also { groups -> require(groups.distinctBy { it.name }.size == groups.size) { "Expected a name of its own for each group" } }
    }

    private fun group(json: Any?, maxPeers: Int): PeerGroup {
        val fields = requireNotNull(json as? Map<*, *>) { "Expected groups with a name and peers" }
        val name = (fields["name"] as? String)?.trim().orEmpty()
        require(name.length in 1..PeerGroupsOption.MAX_NAME) { "Expected names of 1 to ${PeerGroupsOption.MAX_NAME} characters" }
        val peers = strings(fields["peers"], maxPeers).distinct().onEach { requirePeer(it, groups = false) }
        require(peers.isNotEmpty()) { "Expected friends in every group" }
        val picture = fields["picture"] as? String ?: ""
        require(picture.isEmpty() || picture.startsWith("data:image/") && picture.length <= PeerGroupsOption.MAX_PICTURE) { "Expected a small picture as a data URL" }
        return PeerGroup(name, peers, picture)
    }

    private fun requirePeer(id: String, groups: Boolean) {
        require(id.length in 1..MAX_PEER_ID && id.isNotBlank()) { "Expected conversation ids" }
        require(groups || ':' in id) { "Expected conversations with friends only" }
    }

    private fun strings(json: Any?, limit: Int): List<String> = items(json, limit).map { requireNotNull(it as? String) { "Expected a list of strings" } }

    private fun items(json: Any?, limit: Int): List<Any?> {
        val items = requireNotNull(json as? List<*>) { "Expected a list" }
        require(items.size <= limit) { "More than $limit items" }
        return items
    }

    /** The stored value of [option], or its default when none is stored or the stored one is no longer valid. */
    fun <T> read(option: Option<T>, stored: Map<String, Any?>, key: String): T {
        val json = stored[key].let { value ->
            // A choice that a later version dropped must not undo the others.
            if (option is EnumSetOption<*> && value is List<*>) value.filter { name -> option.values.any { it.name == name } } else value
        } ?: return option.default
        return try {
            @Suppress("UNCHECKED_CAST") // parse returns the option's own value type.
            parse(option, json) as T
        } catch (_: IllegalArgumentException) {
            option.default
        }
    }

    fun toJson(option: Option<*>, value: Any?): Any = when (option) {
        is EnumOption<*> -> (value as Enum<*>).name
        is EnumSetOption<*> -> option.values.filter { it in value as Set<*> }.map { it.name }
        is PeerNumbersOption -> (value as Map<*, *>).map { (id, number) -> "$id=$number" }
        is PeerGroupsOption -> (value as List<*>).map { it as PeerGroup; mapOf("name" to it.name, "peers" to it.peers, "picture" to it.picture) }
        else -> checkNotNull(value)
    }

    /** What the settings page needs to render [option]. */
    fun schema(spec: OptionSpec, option: Option<*>): Map<String, Any?> = buildMap {
        put("key", spec.key)
        put("kind", spec.kind.name.lowercase())
        put("default", toJson(option, option.default))
        when (option) {
            is BoolOption -> Unit
            is IntOption -> {
                put("min", option.range.first)
                put("max", option.range.last)
            }
            is StringOption -> put("maxLength", option.maxLength)
            is EnumOption<*>, is EnumSetOption<*> -> put("values", spec.values)
            is StringListOption -> put("maxItems", option.maxItems)
            is PeerListOption -> {
                put("groups", option.groups)
                put("maxItems", option.maxItems)
            }
            is PeerNumbersOption -> {
                put("groups", option.groups)
                put("maxItems", option.maxItems)
                put("min", option.range.first)
                put("max", option.range.last)
            }
            is PeerGroupsOption -> {
                put("maxItems", option.maxItems)
                put("maxPeers", option.maxPeers)
            }
        }
    }

    private const val MAX_PEER_ID = 128
}
