package io.github.nuke.oss.assembly

import io.github.nuke.oss.capability.Audience
import io.github.nuke.oss.host.storage.ConfigStore
import io.github.nuke.oss.runtime.config.FeatureSettings
import io.github.nuke.oss.runtime.config.ModuleConfig

/**
 * Sets of features that new users are offered. What is in them works without any option being set, shows nothing to other
 * people and sends nothing in the user's name.
 */
internal object Templates {
    private val essentials = listOf(
        "ads.skip_splash", "ads.skip_drama", "ads.skip_chapters", "ads.skip_mini_app_popups",
        "other.hide_teen_dialog", "other.block_notification_prompts", "other.disable_update_checks",
    )
    private val recommended = essentials + listOf(
        "quality.force_high", "playback.always_show_progress", "playback.progress_time",
        "feed.precise_counts", "feed.hide_related",
        "comments.hide_searches", "comments.clean_copy", "comments.original_pictures",
        "sharing.clean_link", "other.open_links_directly", "other.allow_album_qr",
        "video.allow_downloads", "video.allow_caption_copy", "video.download_original", "video.original_pictures",
    )

    /** Smallest first. The page has a text for each id. */
    val all: Map<String, List<String>> = linkedMapOf("essentials" to essentials, "recommended" to recommended)

    /** Only switches on; what else the user has set stays. */
    fun apply(config: ModuleConfig, id: String): ModuleConfig {
        val chosen = requireNotNull(all[id]) { "id must be one of ${all.keys}" }
        return config.copy(features = config.features + chosen.associateWith { (config.features[it] ?: FeatureSettings()).copy(enabled = true) })
    }

    /** [settle] waits until listeners of the config ran. */
    fun endpoints(config: ConfigStore, settle: () -> Unit): Map<String, Endpoint> = mapOf(
        "module.templates.get" to Endpoint(false, Audience.UI_ONLY, "", "{}") {
            mapOf("templates" to all.map { (id, features) -> mapOf("id" to id, "features" to features) })
        },
        "module.templates.apply" to Endpoint(true, Audience.UI_ONLY, "", "{}") { input ->
            val id = input.required<String>("id")
            config.update { apply(it, id) }
            settle()
            emptyMap()
        },
    )
}
