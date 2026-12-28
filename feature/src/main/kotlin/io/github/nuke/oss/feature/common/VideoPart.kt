package io.github.nuke.oss.feature.common

import io.github.nuke.oss.feature.api.FeatureScope
import io.github.nuke.oss.host.reflect.Members
import io.github.nuke.oss.query.defs.VideoQueries
import java.lang.reflect.Modifier

/** Tells the author of the video that a part of its page belongs to. Needs [VideoQueries.PartPresenter]. */
internal fun FeatureScope.authorOfPart(): (part: Any) -> Any? {
    // The one public field with a video, which may come from a parent.
    val video = generateSequence(queries.clazz(VideoQueries.PartPresenter)) { it.superclass }.flatMap { it.declaredFields.asSequence() }
        .single { it.type.simpleName == "Aweme" && Modifier.isPublic(it.modifiers) && !Modifier.isStatic(it.modifiers) }.apply { isAccessible = true }
    return { part -> video.get(part)?.let { Members.fieldOrNull(it, "author") } }
}
