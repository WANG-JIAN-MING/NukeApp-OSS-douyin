package io.github.nuke.oss.feature.chat

import io.github.nuke.oss.feature.api.FeatureScope
import io.github.nuke.oss.host.im.ContentSender
import io.github.nuke.oss.query.defs.MessageQueries

/** Sends contents that the capability does not know; needs these queries. */
internal fun FeatureScope.contentSender() = ContentSender(
    queries.method(MessageQueries.NewSender), queries.method(MessageQueries.SetContent), queries.method(MessageQueries.SetUser),
    queries.method(MessageQueries.Send), queries.field(MessageQueries.SenderTask), queries.field(MessageQueries.TaskConversation),
)
