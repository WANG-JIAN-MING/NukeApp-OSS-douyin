package io.github.nuke.oss.query.defs

import org.luckypray.dexkit.query.matchers.AnnotationElementMatcher
import org.luckypray.dexkit.query.matchers.AnnotationMatcher
import org.luckypray.dexkit.query.matchers.AnnotationsMatcher
import org.luckypray.dexkit.query.matchers.ClassMatcher

internal const val AWEME = "com.ss.android.ugc.aweme.feed.model.Aweme"

/** Classes with an annotation that has [value] in [element], or in any element. */
internal fun ClassMatcher.annotatedWith(value: String, element: String? = null): ClassMatcher {
    val matcher = AnnotationElementMatcher.create()
    if (element != null) matcher.name(element)
    return annotations(AnnotationsMatcher.create().add(AnnotationMatcher.create().addElement(matcher.stringValue(value))))
}
