package io.github.nuke.oss.feature.chat

import io.github.nuke.oss.capability.spec.account.GetAccount
import io.github.nuke.oss.capability.spec.contact.ListFriends
import io.github.nuke.oss.capability.spec.message.SendMessage
import io.github.nuke.oss.feature.api.FeatureEntry
import io.github.nuke.oss.feature.api.FeatureScope
import io.github.nuke.oss.feature.api.enumOption
import io.github.nuke.oss.feature.api.intOption
import io.github.nuke.oss.feature.api.peerListOption
import io.github.nuke.oss.feature.api.stringOption
import io.github.nuke.oss.feature.common.repeatedly
import io.github.nuke.oss.query.defs.MessageQueries
import io.github.nuke.oss.query.defs.StreakQueries
import io.github.nuke.oss.runtime.annotation.Category
import io.github.nuke.oss.runtime.annotation.Feature
import io.github.nuke.oss.runtime.annotation.Optional
import io.github.nuke.oss.runtime.annotation.Requires

/** Sends one message a day to each chosen friend, so that the streaks go on; see [StreakRun]. */
@Feature(id = "chat.auto_streak", category = Category.CHAT_EXTRAS, hotToggle = true)
@Requires(capabilities = [GetAccount::class, ListFriends::class, SendMessage::class])
@Optional(
    queries = [
        MessageQueries.NewSender::class, MessageQueries.SetContent::class, MessageQueries.SetUser::class, MessageQueries.Send::class,
        MessageQueries.SenderTask::class, MessageQueries.TaskConversation::class, StreakQueries.Interaction::class, StreakQueries.Settings::class,
        StreakQueries.ToEmoji::class, StreakQueries.Resources::class, StreakQueries.LoaderOwner::class, StreakQueries.NewContent::class,
    ],
)
object AutoStreak : FeatureEntry {
    enum class Message { TEXT, SENTENCE, EMOJI }

    val friends = peerListOption(groups = false, maxItems = 100)
    val message = enumOption(Message.TEXT)
    val text = stringOption("[玫瑰]", 500) // i18n-ignore: Douyin shows an emoji for it.
    val sentenceUrl = stringOption("https://v1.hitokoto.cn/?encode=text", 300)
    val hour = intOption(19, 0..23)
    val minute = intOption(0, 0..59)

    override fun FeatureScope.install() {
        val run = StreakRun(this)
        repeatedly(30_000) { run.round() }
    }
}
