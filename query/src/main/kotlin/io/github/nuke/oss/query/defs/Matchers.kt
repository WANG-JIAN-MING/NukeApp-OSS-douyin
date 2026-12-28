package io.github.nuke.oss.query.defs

import org.luckypray.dexkit.query.matchers.AnnotationElementMatcher
import org.luckypray.dexkit.query.matchers.AnnotationMatcher
import org.luckypray.dexkit.query.matchers.AnnotationsMatcher
import org.luckypray.dexkit.query.matchers.ClassMatcher
import org.luckypray.dexkit.query.matchers.FieldMatcher

internal const val AWEME = "com.ss.android.ugc.aweme.feed.model.Aweme"

/** Classes with an annotation that has [value] in [element], or in any element. */
internal fun ClassMatcher.annotatedWith(value: String, element: String? = null): ClassMatcher = annotations(annotation(value, element))

/** The same for a field. */
internal fun FieldMatcher.annotatedWith(value: String, element: String? = null): FieldMatcher = annotations(annotation(value, element))

private fun annotation(value: String, element: String?): AnnotationsMatcher {
    val matcher = AnnotationElementMatcher.create()
    if (element != null) matcher.name(element)
    return AnnotationsMatcher.create().add(AnnotationMatcher.create().addElement(matcher.stringValue(value)))
}
