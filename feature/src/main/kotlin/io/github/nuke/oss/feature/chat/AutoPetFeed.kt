package io.github.nuke.oss.feature.chat

import io.github.nuke.oss.capability.spec.account.GetAccount
import io.github.nuke.oss.capability.spec.contact.ListFriends
import io.github.nuke.oss.capability.spec.pet.FeedPet
import io.github.nuke.oss.capability.spec.pet.GetPet
import io.github.nuke.oss.feature.api.FeatureEntry
import io.github.nuke.oss.feature.api.FeatureScope
import io.github.nuke.oss.feature.api.boolOption
import io.github.nuke.oss.feature.api.intOption
import io.github.nuke.oss.feature.api.peerListOption
import io.github.nuke.oss.feature.api.stringOption
import io.github.nuke.oss.feature.common.repeatedly
import io.github.nuke.oss.runtime.annotation.Category
import io.github.nuke.oss.runtime.annotation.Feature
import io.github.nuke.oss.runtime.annotation.Requires

/** Feeds the pets shared with the chosen friends whenever the user's own food is over; see [PetRun]. */
@Feature(id = "chat.auto_pet_feed", category = Category.CHAT_EXTRAS, hotToggle = true)
@Requires(capabilities = [GetAccount::class, ListFriends::class, GetPet::class, FeedPet::class])
object AutoPetFeed : FeatureEntry {
    val friends = peerListOption(groups = false, maxItems = 100)
    val intervalMinutes = intOption(15, 5..60)

    /** The settings page shows a list of foods for it. Any free food when empty. */
    val foodId = stringOption(maxLength = 19)
    val allowPaid = boolOption()
    val maxPrice = intOption(0, 0..1_000_000)

    override fun FeatureScope.install() {
        val run = PetRun(this)
        repeatedly(30_000) { run.round() }
    }
}
