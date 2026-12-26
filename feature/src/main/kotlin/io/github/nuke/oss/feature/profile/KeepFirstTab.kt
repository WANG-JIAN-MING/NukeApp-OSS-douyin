package io.github.nuke.oss.feature.profile

import io.github.nuke.oss.feature.api.FeatureEntry
import io.github.nuke.oss.feature.api.FeatureScope
import io.github.nuke.oss.feature.api.before
import io.github.nuke.oss.host.reflect.Members
import io.github.nuke.oss.query.defs.ProfileQueries
import io.github.nuke.oss.runtime.annotation.Category
import io.github.nuke.oss.runtime.annotation.Feature
import io.github.nuke.oss.runtime.annotation.Requires

/** Opens a user's page on its own first tab, instead of the one that a reminder asks for. */
@Feature(id = "profile.keep_first_tab", category = Category.PROFILE, hotToggle = true)
@Requires(queries = [ProfileQueries.OpenPage::class])
object KeepFirstTab : FeatureEntry {

    override fun FeatureScope.install() {
        before(ProfileQueries.OpenPage) { args[0]?.let(::forget) }
    }

    /** The reminder is a part of the user, or in later versions of what is known about the tabs. Its type 0 is none. */
    private fun forget(user: Any) {
        val reminder = Members.fieldOrNull(user, "profile_tab_info")?.let(::reminderIn) ?: Members.fieldOrNull(user, "punish_remind_info") ?: return
        if (Members.fieldOrNull(reminder, "ban_type") is Int) Members.set(reminder, "ban_type", 0)
    }

    private fun reminderIn(tabs: Any): Any? =
        tabs.javaClass.declaredFields.firstOrNull { it.type.simpleName == "PublishRemindInfo" }?.apply { isAccessible = true }?.get(tabs)
}
