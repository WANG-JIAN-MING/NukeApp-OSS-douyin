package io.github.nuke.oss.feature.playback

import io.github.nuke.oss.feature.api.FeatureEntry
import io.github.nuke.oss.feature.api.FeatureScope
import io.github.nuke.oss.feature.api.before
import io.github.nuke.oss.feature.api.intOption
import io.github.nuke.oss.query.defs.PlayerQueries
import io.github.nuke.oss.runtime.annotation.Category
import io.github.nuke.oss.runtime.annotation.Feature
import io.github.nuke.oss.runtime.annotation.Requires
import java.lang.reflect.Modifier

/** Starts each video at a speed of the user's choice. */
@Feature(id = "playback.custom_speed", category = Category.PLAYBACK, hotToggle = true)
@Requires(queries = [PlayerQueries.Prepare::class])
object CustomSpeed : FeatureEntry {

    /** 0 leaves it to Douyin. */
    val percent = intOption(default = 0, range = 0..300)

    override fun FeatureScope.install() {
        val data = queries.method(PlayerQueries.Prepare).parameterTypes.first()
        val speed = generateSequence(data) { it.superclass }.flatMap { it.declaredFields.asSequence() }
            .single { it.type == Float::class.javaPrimitiveType && Modifier.isPublic(it.modifiers) && !Modifier.isStatic(it.modifiers) }
            .apply { isAccessible = true }
        before(PlayerQueries.Prepare) {
            val chosen = config[percent]
            if (chosen > 0) args[0]?.let { speed.setFloat(it, chosen / 100f) }
        }
    }
}
