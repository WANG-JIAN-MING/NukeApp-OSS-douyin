package io.github.nuke.oss.feature.chat

import io.github.nuke.oss.feature.api.FeatureEntry
import io.github.nuke.oss.feature.api.FeatureScope
import io.github.nuke.oss.feature.api.skip
import io.github.nuke.oss.query.defs.ChatQueries
import io.github.nuke.oss.runtime.annotation.Category
import io.github.nuke.oss.runtime.annotation.Feature
import io.github.nuke.oss.runtime.annotation.Requires

/** Plays no effect over the whole screen when a message has a certain word. */
@Feature(id = "chat.disable_effects", category = Category.CHAT)
@Requires(queries = [ChatQueries.Effects::class])
object DisableEffects : FeatureEntry {

    override fun FeatureScope.install() {
        val methods = queries.method(ChatQueries.Effects).declaringClass.declaredMethods.filter { !it.isSynthetic && it.returnType == Void.TYPE }
        // Without its setup it does nothing.
        val setup = methods.singleOrNull { it.name == "onViewCreated" && it.parameterCount == 1 } ?: methods.single { it.name == "initHandlers" && it.parameterCount == 0 }
        skip(setup)
    }
}
