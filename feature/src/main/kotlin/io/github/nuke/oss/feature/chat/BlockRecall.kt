package io.github.nuke.oss.feature.chat

import android.view.View
import android.view.ViewGroup
import io.github.nuke.oss.feature.api.FeatureEntry
import io.github.nuke.oss.feature.api.FeatureScope
import io.github.nuke.oss.feature.api.after
import io.github.nuke.oss.feature.api.before
import io.github.nuke.oss.feature.common.onCloseUi
import io.github.nuke.oss.host.reflect.Members
import io.github.nuke.oss.host.storage.AtomicFile
import io.github.nuke.oss.query.SingleMethodQuery
import io.github.nuke.oss.query.defs.ChatScreenQueries
import io.github.nuke.oss.query.defs.RecallQueries
import io.github.nuke.oss.runtime.annotation.Category
import io.github.nuke.oss.runtime.annotation.Feature
import io.github.nuke.oss.runtime.annotation.Optional
import io.github.nuke.oss.runtime.annotation.Requires
import io.github.nuke.oss.runtime.hook.Outcome
import java.io.File
import java.io.IOException
import java.lang.reflect.Method
import java.util.WeakHashMap
import org.json.JSONArray
import org.json.JSONException

/**
 * Stops the commands that take back somebody else's message before Douyin carries them out, so that the message stays as it
 * was, and answers that it did. Below such a message a line says what happened, also after a restart.
 */
@Feature(id = "chat.block_recall", category = Category.CHAT, hotToggle = true)
@Requires(
    queries = [
        RecallQueries.Recall::class, RecallQueries.ChangeExtras::class, RecallQueries.ByUuid::class, RecallQueries.ById::class,
        RecallQueries.KeepCommand::class, RecallQueries.Finish::class,
        RecallQueries.BatchRecall::class, RecallQueries.BatchChangeExtras::class, RecallQueries.BatchByUuid::class, RecallQueries.BatchById::class,
        RecallQueries.BatchKeepCommand::class, RecallQueries.BatchFinish::class,
    ],
)
@Optional(
    queries = [
        ChatScreenQueries.Message::class, ChatScreenQueries.Adapter::class, ChatScreenQueries.CreateRow::class, ChatScreenQueries.BindRow::class,
        ChatScreenQueries.MeasureDrawnRow::class,
    ],
)
object BlockRecall : FeatureEntry {

    override fun FeatureScope.install() {
        val file = AtomicFile(File(folder, "kept.json"))
        val kept = MessageIds(2000, read(file))
        val hasRows = listOf(ChatScreenQueries.Message, ChatScreenQueries.Adapter, ChatScreenQueries.CreateRow, ChatScreenQueries.BindRow).all(::isAvailable)
        val refresh = if (hasRows) showNotices(kept) else ({})
        val onKept = { message: ChatMessage ->
            if (kept.add(message)) {
                background { file.update { JSONArray(kept.toList()).toString() } }
                post(action = refresh)
            }
        }
        stopCommands(onKept)
        stopBatches(onKept)
    }

    private fun FeatureScope.stopCommands(onKept: (ChatMessage) -> Unit) {
        val (byUuid, byId, keep, finish) = listOf(RecallQueries.ByUuid, RecallQueries.ById, RecallQueries.KeepCommand, RecallQueries.Finish).map { open(it) }
        val newAnswer = finish.declaringClass.getDeclaredConstructor().apply { isAccessible = true }
        val newResult = finish.parameterTypes.single().declaredConstructors.single { it.parameterCount == 1 }.apply { isAccessible = true }
        before(RecallQueries.Recall, RecallQueries.ChangeExtras) {
            val handler = receiver ?: return@before
            val body = args[2] ?: return@before
            val command = RecallCommand.of(body) ?: return@before
            val store = Members.callOrNull(handler, "getIMMsgDaoDelegate") ?: return@before
            val found = command.uuid?.let { byUuid.invoke(store, it) } ?: command.messageId?.let { byId.invoke(store, it) } ?: return@before
            val message = ChatMessage(found)
            if (!command.mayTake(message, accountOf(handler))) return@before
            command.ownUuid(message)?.let { keep.invoke(handler, body, it) }
            // Only the SDK on this phone hears this.
            val answer = newAnswer.newInstance()
            finish.invoke(answer, newResult.newInstance(true))
            returnEarly(answer)
            onKept(message)
        }
    }

    private fun FeatureScope.stopBatches(onKept: (ChatMessage) -> Unit) {
        val (byUuid, byId, keep, finish) =
            listOf(RecallQueries.BatchByUuid, RecallQueries.BatchById, RecallQueries.BatchKeepCommand, RecallQueries.BatchFinish).map { open(it) }
        before(RecallQueries.BatchRecall, RecallQueries.BatchChangeExtras) {
            val handler = receiver ?: return@before
            val batch = args[0] ?: return@before
            val body = args[1] ?: return@before
            val command = RecallCommand.of(body) ?: return@before
            val conversation = Members.fieldOrNull(body, "conversation_id") as? String ?: return@before
            // The message may have come in the same batch, so the database does not have it yet.
            val found = command.uuid?.let { byUuid.invoke(handler, conversation, it) } ?: command.messageId?.let { byId.invoke(handler, it, conversation) }
            val message = ChatMessage(found ?: return@before)
            if (!command.mayTake(message, accountOf(handler))) return@before
            command.ownUuid(message)?.let { keep.invoke(handler, batch, it, body) }
            finish.invoke(handler, true)
            returnEarly(batch)
            onKept(message)
        }
    }

    private fun accountOf(handler: Any): Long = (Members.callOrNull(handler, "getUid") as? Number)?.toLong() ?: 0

    /** Gives what looks again at the rows on the screen. */
    private fun FeatureScope.showNotices(kept: MessageIds): () -> Unit {
        val drawn = if (isAvailable(ChatScreenQueries.MeasureDrawnRow)) queries.method(ChatScreenQueries.MeasureDrawnRow).declaringClass else null
        val rows = WeakHashMap<View, ChatMessage>()
        val notices = WeakHashMap<View, RecallNotice>()
        fun update(row: View) {
            val message = rows[row] ?: return
            val isKept = !message.isOwn && message in kept
            if (isKept == row in notices) return
            if (isKept) RecallNotice.show(row as? ViewGroup ?: return, isDrawn = drawn?.isInstance(row) == true)?.let { notices[row] = it }
            else notices.remove(row)?.remove()
        }
        watchRows { row, message ->
            rows[row] = message
            update(row)
        }
        if (drawn != null) after(ChatScreenQueries.MeasureDrawnRow) { if (outcome is Outcome.Returned) notices[receiver]?.extend() }
        onCloseUi { notices.values.forEach(RecallNotice::remove) }
        return { rows.keys.toList().forEach(::update) }
    }

    /** What cannot be read is as good as nothing; the lines are only a remark. */
    private fun read(file: AtomicFile): List<String> = try {
        JSONArray(file.read() ?: "[]").let { ids -> List(ids.length(), ids::getString) }
    } catch (_: IOException) {
        emptyList()
    } catch (_: JSONException) {
        emptyList()
    }

    private fun FeatureScope.open(query: SingleMethodQuery): Method = queries.method(query).apply { isAccessible = true }
}
