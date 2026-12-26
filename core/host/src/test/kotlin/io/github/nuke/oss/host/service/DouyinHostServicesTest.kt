package io.github.nuke.oss.host.service

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

@Suppress("unused") // Read by name.
class DouyinHostServicesTest {
    class UrlModel(private val urls: List<Any?>) {
        fun getUrlList() = urls
    }

    class User(private val uid: String, private val name: String?) {
        @JvmField var avatar300x300: UrlModel? = null
        @JvmField var avatarMedium: UrlModel? = null
        @JvmField var avatarThumb: UrlModel? = null
        @JvmField var avatarLarger: UrlModel? = null
        @JvmField var avatarUrl: String? = null
        fun getUid() = uid
        fun getNickname() = name
    }

    /** The id does not fit into a double. */
    class Service(var id: String = ID, var user: User? = User(ID, "Nick")) {
        var loggedIn = true
        var onUser: () -> Unit = {}
        fun isLogin() = loggedIn
        fun getCurUserId() = id
        fun getCurUser() = user.also { onUser() }
    }

    private fun read(service: Any?) = DouyinHostServices { service }.account()

    @Test fun theAccountWithItsProfile() {
        val service = Service().apply { user!!.avatarMedium = UrlModel(listOf("https://cdn/a")) }
        assertEquals(Account(ID, "Nick", listOf("https://cdn/a")), read(service))
    }

    @Test fun onlyDownloadableAvatarsInOrder() {
        val service = Service().apply {
            user!!.avatar300x300 = UrlModel(listOf("", "resource-key", null, 123))
            user!!.avatarMedium = UrlModel(listOf("  //cdn/medium  ", "https://cdn/medium"))
            user!!.avatarThumb = UrlModel(listOf("http://cdn/thumb"))
            user!!.avatarLarger = UrlModel(listOf("https://cdn/large"))
            user!!.avatarUrl = "https://cdn/direct"
        }
        assertEquals(listOf("https://cdn/medium", "http://cdn/thumb", "https://cdn/large", "https://cdn/direct"), read(service)!!.avatarUrls)
    }

    @Test fun aProfileThatIsMissingOrOfAnotherAccountIsNotUsed() {
        val bare = Account(ID, null, emptyList())
        assertEquals(bare, read(Service(user = null)))
        assertEquals(bare, read(Service(user = User("other", "Someone"))))
        assertEquals(bare, read(Service(user = User(ID, " "))))
    }

    @Test fun nobodyIsLoggedIn() {
        assertNull("Douyin keeps the old profile", read(Service().apply { loggedIn = false }))
        assertNull(read(Service(id = "")))
        assertNull(read(null))
    }

    @Test fun anAccountThatChangesMeanwhileIsNoAnswer() {
        val service = Service()
        service.onUser = { service.id = "new" }
        assertNull(read(service))
    }

    @Test fun anotherDouyinIsNoAnswer() {
        assertNull(read(Any()))
        assertNull(DouyinHostServices { throw ClassNotFoundException("AccountProxyService") }.account())
        assertNull(DouyinHostServices { error("Not started") }.account())
    }

    private companion object {
        const val ID = "9007199254740993"
    }
}
