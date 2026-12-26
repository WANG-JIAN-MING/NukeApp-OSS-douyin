package io.github.nuke.oss.feature.ads

import android.content.Intent
import com.bytedance.ies.ugc.aweme.commercialize.splash.show.SplashAdActivity
import com.ss.android.ugc.aweme.main.MainActivity
import io.github.nuke.oss.feature.api.FeatureEntry
import io.github.nuke.oss.feature.api.FeatureScope
import io.github.nuke.oss.feature.api.after
import io.github.nuke.oss.query.defs.AdQueries
import io.github.nuke.oss.runtime.annotation.Category
import io.github.nuke.oss.runtime.annotation.Feature
import io.github.nuke.oss.runtime.annotation.Requires

/** Opens the main page in place of the ad at startup. */
@Feature(id = "ads.skip_splash", category = Category.ADS, hotToggle = true)
@Requires(queries = [AdQueries.SplashCreated::class])
object SkipSplashAd : FeatureEntry {
    override fun FeatureScope.install() {
        after(AdQueries.SplashCreated) {
            val splash = receiver as? SplashAdActivity ?: return@after
            splash.startActivity(Intent(splash, MainActivity::class.java).setPackage(splash.packageName))
            splash.finish()
        }
    }
}
