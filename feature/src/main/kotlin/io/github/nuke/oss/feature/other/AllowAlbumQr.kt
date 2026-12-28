package io.github.nuke.oss.feature.other

import io.github.nuke.oss.feature.api.FeatureEntry
import io.github.nuke.oss.feature.api.FeatureScope
import io.github.nuke.oss.feature.api.forceResult
import io.github.nuke.oss.query.defs.AppQueries
import io.github.nuke.oss.runtime.annotation.Category
import io.github.nuke.oss.runtime.annotation.Feature
import io.github.nuke.oss.runtime.annotation.Requires

/** Codes that Douyin refuses to read from a picture are read. */
@Feature(id = "other.allow_album_qr", category = Category.OTHER, hotToggle = true)
@Requires(queries = [AppQueries.RefuseScan::class])
object AllowAlbumQr : FeatureEntry {
    override fun FeatureScope.install() {
        val anchor = queries.method(AppQueries.RefuseScan)
        val checks = anchor.declaringClass.declaredMethods.filter { it.name == anchor.name && it.returnType == Boolean::class.javaPrimitiveType }
        check(checks.isNotEmpty()) { "Nothing named like $anchor answers yes or no" }
        forceResult(*checks.toTypedArray(), value = false)
    }
}
