package io.github.nuke.oss.assembly

import io.github.nuke.oss.feature.api.runtime.FeatureManager
import io.github.nuke.oss.feature.api.runtime.OptionValues
import io.github.nuke.oss.host.storage.ConfigCodec
import io.github.nuke.oss.host.storage.ConfigFormatException
import io.github.nuke.oss.runtime.config.ModuleConfig
import io.github.nuke.oss.runtime.config.UiLanguage

/** Export and import of config.json (docs/07 section 7). MCP settings, tokens included, never leave the device. */
internal class ConfigImport(private val features: FeatureManager) {
    fun export(config: ModuleConfig): String = ConfigCodec.encode(config.copy(global = config.global.filterKeys { !isLocal(it) }))

    /** Decodes and checks all of [text]; throws IllegalArgumentException when any part of it is unusable. */
    fun parse(text: String): ModuleConfig {
        val config = try {
            ConfigCodec.decode(text)
        } catch (e: ConfigFormatException) {
            throw IllegalArgumentException(e.message, e)
        } catch (_: StackOverflowError) {
            throw IllegalArgumentException("Nested too deeply")
        }
        config.global[ModuleConfig.LANGUAGE_KEY]?.let { language(it) }
        for (key in listOf(DEVELOPER_MODE_KEY, HAPTICS_KEY)) config.global[key]?.let { require(it is Boolean) { "$key is not a boolean" } }
        val known = features.descriptors.map { it.id }.toSet()
        for ((id, settings) in config.features) {
            // Features and options of another build are kept as they are.
            if (id !in known) continue
            for ((spec, option) in features.options(id)) {
                if (spec.key !in settings.options) continue
                try {
                    OptionValues.parse(option, settings.options[spec.key])
                } catch (e: IllegalArgumentException) {
                    throw IllegalArgumentException("$id.${spec.key}: ${e.message}", e)
                }
            }
        }
        return config
    }

    /** [imported] with the device-local settings of [current]. */
    fun merge(current: ModuleConfig, imported: ModuleConfig): ModuleConfig =
        imported.copy(global = imported.global.filterKeys { !isLocal(it) } + current.global.filterKeys(::isLocal))

    private fun isLocal(key: String) = key.startsWith("mcp.")

    companion object {
        const val DEVELOPER_MODE_KEY = "ui.developer_mode"
        const val HAPTICS_KEY = "ui.haptics"

        fun language(value: Any?): UiLanguage =
            requireNotNull(UiLanguage.entries.firstOrNull { it.key == value }) { "Unknown language: $value" }
    }
}
