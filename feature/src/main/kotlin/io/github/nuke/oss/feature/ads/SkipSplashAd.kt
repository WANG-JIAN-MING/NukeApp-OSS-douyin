package io.github.nuke.oss.feature.ads

import android.app.Activity
import android.content.Intent
import io.github.nuke.oss.feature.api.FeatureEntry
import io.github.nuke.oss.feature.api.FeatureScope
import io.github.nuke.oss.feature.api.after
import io.github.nuke.oss.query.defs.AdQueries
import io.github.nuke.oss.runtime.annotation.Category
import io.github.nuke.oss.runtime.annotation.Feature
import io.github.nuke.oss.runtime.annotation.Requires

/** Opens the main page in place of the ad at startup. */
@Feature(id = "ads.skip_splash", category = Category.ADS, hotToggle = true)
@Requires(queries = [AdQueries.SplashPage::class, AdQueries.SplashCreated::class])
object SkipSplashAd : FeatureEntry {
    override fun FeatureScope.install() {
        val page = queries.clazz(AdQueries.SplashPage)
        after(AdQueries.SplashCreated) {
            val splash = receiver?.takeIf(page::isInstance) as? Activity ?: return@after
            splash.startActivity(Intent().setClassName(splash.packageName, "com.ss.android.ugc.aweme.main.MainActivity"))
            splash.finish()
        }
    }
}
