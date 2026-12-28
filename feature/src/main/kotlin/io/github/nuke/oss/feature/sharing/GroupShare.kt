package io.github.nuke.oss.feature.sharing

import io.github.nuke.oss.host.im.FriendUsers
import io.github.nuke.oss.host.reflect.HostProxy
import java.lang.reflect.InvocationTargetException
import java.lang.reflect.Method
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/** How sharing with some friends went, by what Douyin says: that it handled the share, not that a friend has it. */
internal class ShareResult(val wasSent: Boolean, val done: Int, val failed: Int, val unknown: Int, val error: String?)

/** Shares with several friends in one call, as the share panel does. [send] is ShareQueries.ShareWith; [onMain] runs its argument on the main thread, later. */
internal class GroupShare(private val send: Method, private val timeoutMs: Long = 30_000, private val onMain: (() -> Unit) -> Unit) {

    /** Not on the main thread: waits for the end. [service] gives Douyin's object for [send] or null, on the main thread. */
    fun run(service: () -> Any?, thing: Any, users: List<Any>): ShareResult {
        val end = CountDownLatch(1)
        // All below is guarded by this lock.
        val lock = Any()
        val open = users.mapNotNullTo(HashSet(), FriendUsers::uidOf)
        val asked = open.toSet()
        val done = HashSet<String>()
        var isOver = false
        var wasSent = false
        var error: String? = null

        fun note(user: Any?, success: Boolean) {
            val uid = user?.let(FriendUsers::uidOf)?.takeIf { it in asked } ?: return
            open -= uid
            if (success) done += uid
        }
        val listener = HostProxy.create(send.parameterTypes[2]) { method, arguments ->
            synchronized(lock) {
                when (method.name) {
                    "onShareSuccessWithSingleUser" -> note(arguments[1], success = true)
                    "onShareSuccessWithUser" -> (arguments[1] as? List<*>)?.forEach { note(it, success = true) }
                    "onShareFailedWithUser" -> (arguments[1] as? List<*>)?.forEach { note(it, success = false) }
                    "onShareFailed" -> open.clear()
                }
                if (open.isEmpty() || method.name == "onShareCancel" || method.name == "onShareSessionEnd") end.countDown()
            }
            // No to the question before the share whether we do it ourselves.
            null
        }
        onMain {
            try {
                val owner = service()
                check(send.declaringClass.isInstance(owner)) { "Douyin's share service is not there" }
                // Who gave up waiting has told the user that nothing was sent.
                val isTooLate = synchronized(lock) { isOver.also { if (!it) wasSent = true } }
                if (!isTooLate) send.invoke(owner, thing, users, listener, null)
            } catch (e: Exception) {
                val cause = if (e is InvocationTargetException) e.targetException else e
                synchronized(lock) { error = cause.message ?: cause.javaClass.simpleName }
                end.countDown()
            }
        }
        val answered = end.await(timeoutMs, TimeUnit.MILLISECONDS)
        return synchronized(lock) {
            isOver = true
            ShareResult(wasSent, done.size, asked.size - done.size - open.size, open.size, error ?: "Douyin did not answer".takeIf { !answered })
        }
    }
}
