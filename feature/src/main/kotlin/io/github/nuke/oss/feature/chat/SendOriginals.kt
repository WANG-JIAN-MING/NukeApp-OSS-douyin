package io.github.nuke.oss.feature.chat

import android.view.View
import io.github.nuke.oss.feature.api.FeatureEntry
import io.github.nuke.oss.feature.api.FeatureScope
import io.github.nuke.oss.feature.api.after
import io.github.nuke.oss.feature.common.activity
import io.github.nuke.oss.feature.common.tree
import io.github.nuke.oss.query.defs.ChatScreenQueries
import io.github.nuke.oss.runtime.annotation.Category
import io.github.nuke.oss.runtime.annotation.Feature
import io.github.nuke.oss.runtime.annotation.Requires
import io.github.nuke.oss.runtime.hook.Outcome

/** The pages to choose pictures on start with "original" checked; the user can still change that. */
@Feature(id = "chat.send_originals", category = Category.CHAT, hotToggle = true)
@Requires(
    queries = [
        ChatScreenQueries.NewMediaModel::class, ChatScreenQueries.SetOriginal::class, ChatScreenQueries.InitAlbum::class, ChatScreenQueries.AlbumModel::class,
        ChatScreenQueries.ShopPicker::class, ChatScreenQueries.ShopPickerOriginal::class, ChatScreenQueries.SetChecked::class,
    ],
)
object SendOriginals : FeatureEntry {

    override fun FeatureScope.install() {
        val setOriginal = queries.method(ChatScreenQueries.SetOriginal).apply { isAccessible = true }
        val albumModel = queries.method(ChatScreenQueries.AlbumModel).apply { isAccessible = true }
        after(queries.constructor(ChatScreenQueries.NewMediaModel)) { if (outcome is Outcome.Returned) setOriginal.invoke(receiver, true) }
        // It has turned originals off again, also in a new model.
        after(ChatScreenQueries.InitAlbum) {
            if (outcome is Outcome.Returned) albumModel.invoke(receiver)?.let { setOriginal.invoke(it, true) }
        }

        val shop = queries.clazz(ChatScreenQueries.ShopPicker)
        val setChecked = queries.method(ChatScreenQueries.SetChecked).apply { isAccessible = true }
        after(ChatScreenQueries.ShopPickerOriginal) {
            val row = (outcome as? Outcome.Returned)?.value as? View ?: return@after
            if (!shop.isInstance(row.context.activity())) return@after
            // Its listener tells the page.
            row.tree().firstOrNull(setChecked.declaringClass::isInstance)?.let { setChecked.invoke(it, true) }
        }
    }
}
