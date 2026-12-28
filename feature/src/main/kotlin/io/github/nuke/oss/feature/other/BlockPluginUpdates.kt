package io.github.nuke.oss.feature.other

import io.github.nuke.oss.feature.api.FeatureEntry
import io.github.nuke.oss.feature.api.FeatureScope
import io.github.nuke.oss.feature.api.before
import io.github.nuke.oss.feature.api.stringListOption
import io.github.nuke.oss.query.defs.AppQueries
import io.github.nuke.oss.runtime.annotation.Category
import io.github.nuke.oss.runtime.annotation.Feature
import io.github.nuke.oss.runtime.annotation.Requires
import io.github.nuke.oss.runtime.log.Log
import java.util.concurrent.ConcurrentHashMap

/** Douyin does not load the plugins that the user names. The log tells their names, which nobody knows before. */
@Feature(id = "other.block_plugin_updates", category = Category.OTHER, hotToggle = true)
@Requires(queries = [AppQueries.LoadPlugin::class])
object BlockPluginUpdates : FeatureEntry {
    val blocked = stringListOption()

    private const val MAX_LOGGED = 256
    private val seen: MutableSet<String> = ConcurrentHashMap.newKeySet()

    override fun FeatureScope.install() {
        val load = queries.method(AppQueries.LoadPlugin)
        val name = load.parameterTypes.indexOf(String::class.java)
        check(name >= 0) { "$load takes no package name" }
        before(load) {
            val plugin = args[name] as? String ?: return@before
            val block = plugin in config[blocked]
            if (seen.size < MAX_LOGGED && seen.add(plugin)) Log.i("plugin_seen package=$plugin blocked=$block")
            if (block) returnEarly(false)
        }
    }
}
