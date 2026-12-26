package io.github.nuke.oss.host.service

import io.github.nuke.oss.host.reflect.Members
import io.github.nuke.oss.runtime.log.Log
import java.util.concurrent.atomic.AtomicReference

/** The logged-in account. [nickname] is null and [avatarUrls] is empty while Douyin has not loaded the profile. */
data class Account(val uid: String, val nickname: String?, val avatarUrls: List<String>)

/**
 * Douyin's running objects, for capability handlers and event sources (docs/12 section 5). Each call asks Douyin again, since
 * everything here belongs to one account; callers must not keep what they get.
 */
interface HostServices {
    /** Null while nobody is logged in. Main thread, where Douyin itself uses its account. */
    fun account(): Account?
}

/** [userService] is Douyin's account service, whose class is obfuscated while its members are not. */
class DouyinHostServices(private val userService: () -> Any?) : HostServices {
    constructor(hostClassLoader: ClassLoader) :
        this({ Class.forName("com.ss.android.ugc.aweme.account.AccountProxyService", true, hostClassLoader).getMethod("userService").invoke(null) })

    private val lastReason = AtomicReference<String?>()

    override fun account(): Account? {
        var error: Exception? = null
        var reason: String? = null
        val account = try {
            val service = userService()
            when {
                service == null -> null.also { reason = "no_service" }
                Members.call(service, "isLogin") != true -> null.also { reason = "no_login" }
                else -> read(service).also { if (it == null) reason = "changing" }
            }
        } catch (e: ReflectiveOperationException) {
            error = e
            reason = e.javaClass.name
            null
        } catch (e: RuntimeException) {
            // Douyin throws while it sets up or tears down an account.
            error = e
            reason = e.javaClass.name
            null
        }
        // Callers ask again and again; only a change is worth a line.
        if (lastReason.getAndSet(reason) != reason && reason != null) Log.w("host_not_ready reason=$reason", error)
        return account
    }

    /** Null when the account changes while it is read. */
    private fun read(service: Any): Account? {
        val uid = (Members.call(service, "getCurUserId") as? String)?.ifBlank { null } ?: return null
        // The profile may still be that of the account before.
        val user = Members.call(service, "getCurUser")?.takeIf { Members.call(it, "getUid") == uid }
        val account = Account(uid, user?.let { Members.call(it, "getNickname") as? String }?.ifBlank { null }, user?.let(::avatarUrls).orEmpty())
        return account.takeIf { Members.call(service, "isLogin") == true && Members.call(service, "getCurUserId") == uid }
    }

    private fun avatarUrls(user: Any): List<String> {
        val models = AVATARS.mapNotNull { Members.fieldOrNull(user, it) }
        val urls = models.flatMap { Members.call(it, "getUrlList") as? List<*> ?: emptyList<Any>() } + Members.fieldOrNull(user, "avatarUrl")
        return urls.mapNotNull { downloadable(it as? String) }.distinct()
    }

    /** The lists also hold names of images inside Douyin. */
    private fun downloadable(url: String?): String? {
        val trimmed = url?.trim().orEmpty()
        return when {
            trimmed.startsWith("//") -> "https:$trimmed"
            trimmed.startsWith("https://", ignoreCase = true) || trimmed.startsWith("http://", ignoreCase = true) -> trimmed
            else -> null
        }
    }

    private companion object {
        /** From the size that suits the settings page best to the one that suits it least. */
        val AVATARS = listOf("avatar300x300", "avatarMedium", "avatarThumb", "avatarLarger")
    }
}
