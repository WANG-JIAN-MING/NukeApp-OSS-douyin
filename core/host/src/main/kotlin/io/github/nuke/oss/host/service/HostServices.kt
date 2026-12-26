package io.github.nuke.oss.host.service

import io.github.nuke.oss.host.reflect.Members
import io.github.nuke.oss.runtime.log.Log
import java.util.concurrent.atomic.AtomicReference

/** The logged-in account. [nickname] is null and [avatarUrls] is empty while Douyin has not loaded the profile. */
data class Account(val uid: String, val nickname: String?, val avatarUrls: List<String>)

/** Douyin's IM SDK while it is logged in. It has its own idea of the account, which lags behind while accounts are switched. */
class ImSession(val uid: String, val client: Any)

/**
 * Douyin's running objects, for capability handlers and event sources (docs/12 section 5). Each call asks Douyin again, since
 * everything here belongs to one account; callers must not keep what they get.
 */
interface HostServices {
    /** Null while nobody is logged in. Main thread, where Douyin itself uses its account. */
    fun account(): Account?

    /** Null while the IM SDK is not logged in. Any thread. */
    fun im(): ImSession?
}

/** [userService] is Douyin's account service, whose class is obfuscated while its members are not; [imManager] is the IM SDK's SDKManager. */
class DouyinHostServices(userService: () -> Any?, imManager: () -> Any?) : HostServices {
    constructor(hostClassLoader: ClassLoader) : this(
        { Class.forName("com.ss.android.ugc.aweme.account.AccountProxyService", true, hostClassLoader).getMethod("userService").invoke(null) },
        { Class.forName("com.bytedance.ies.im.core.sdk.SDKManager", true, hostClassLoader).getDeclaredField("INSTANCE").apply { isAccessible = true }.get(null) },
    )

    /** One of Douyin's services, whose answers are worth a line in the log only when they change. */
    private class Source<T : Any>(private val name: String, private val service: () -> Any?, private val read: (Any) -> T?) {
        private val lastReason = AtomicReference<String?>()

        fun get(): T? {
            var error: Exception? = null
            var reason: String? = null
            val value = try {
                val service = service()
                (if (service == null) null else read(service)).also { if (it == null) reason = "not_logged_in" }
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
            if (lastReason.getAndSet(reason) != reason && reason != null) Log.w("host_not_ready service=$name reason=$reason", error)
            return value
        }
    }

    private val account = Source("account", userService) { service -> if (Members.call(service, "isLogin") == true) read(service) else null }
    private val im = Source("im", imManager) { manager ->
        val client = Members.call(manager, "getImSdkClient") ?: return@Source null
        val environment = Members.call(client, "getIIMSdkEnvService") ?: return@Source null
        if (Members.call(environment, "isLogin") != true) return@Source null
        (Members.call(environment, "getUid") as? Number)?.toLong()?.takeIf { it > 0 }?.let { ImSession(it.toString(), client) }
    }

    override fun account(): Account? = account.get()
    override fun im(): ImSession? = im.get()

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
