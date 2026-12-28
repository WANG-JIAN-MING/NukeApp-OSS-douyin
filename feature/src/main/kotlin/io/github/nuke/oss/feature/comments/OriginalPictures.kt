package io.github.nuke.oss.feature.comments

import io.github.nuke.oss.feature.api.FeatureEntry
import io.github.nuke.oss.feature.api.FeatureScope
import io.github.nuke.oss.feature.api.before
import io.github.nuke.oss.query.defs.CommentQueries
import io.github.nuke.oss.runtime.annotation.Category
import io.github.nuke.oss.runtime.annotation.Feature
import io.github.nuke.oss.runtime.annotation.Requires

/** Saves the pictures of comments without a watermark. */
@Feature(id = "comments.original_pictures", category = Category.COMMENTS, hotToggle = true)
@Requires(queries = [CommentQueries.PictureToSave::class, CommentQueries.OriginalPicture::class])
object OriginalPictures : FeatureEntry {

    override fun FeatureScope.install() {
        val original = queries.field(CommentQueries.OriginalPicture)
        before(CommentQueries.PictureToSave) { original.get(receiver)?.let(::returnEarly) }
    }
}
