package io.github.nuke.oss.runtime.config

/**
 * One feature's switch and option values. [enabled] is null until the user touches the switch, so that the feature's own
 * default counts. Options hold JSON values (String, Boolean, Long, Double, null, List, Map).
 */
data class FeatureSettings(val enabled: Boolean? = null, val options: Map<String, Any?> = emptyMap())

/** The whole of config.json (docs/07 section 7): global settings plus per-feature settings, with a generation. */
data class ModuleConfig(val generation: Long, val global: Map<String, Any?>, val features: Map<String, FeatureSettings>) {
    val language: UiLanguage get() = UiLanguage.fromKey(global[LANGUAGE_KEY] as? String)

    companion object {
        const val LANGUAGE_KEY = "ui.language"
        val EMPTY = ModuleConfig(0, emptyMap(), emptyMap())
    }
}

/** Values of ui.language (docs/03 section 6). */
enum class UiLanguage(val key: String) {
    SYSTEM("system"),
    ZH_HANS("zh-Hans"),
    ZH_HANT("zh-Hant"),
    EN("en"),
    ;

    companion object {
        fun fromKey(key: String?): UiLanguage = entries.firstOrNull { it.key == key } ?: SYSTEM
    }
}
