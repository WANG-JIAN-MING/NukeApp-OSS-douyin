package io.github.nuke.oss.capability.impl.account

import io.github.nuke.oss.capability.impl.FakeContext
import io.github.nuke.oss.capability.impl.RecordingReply
import io.github.nuke.oss.capability.spec.account.GetAccount
import io.github.nuke.oss.host.service.Account
import io.github.nuke.oss.host.service.HostServices
import org.junit.Assert.assertEquals
import org.junit.Test

class GetAccountHandlerTest {
    private fun ask(account: Account?): RecordingReply<GetAccount.Response> {
        val host = object : HostServices {
            override fun account() = account
        }
        return RecordingReply<GetAccount.Response>().also { GetAccountHandler(host).handle(FakeContext(), Unit, it) }
    }

    @Test fun tellsTheAccount() = assertEquals(GetAccount.Response("42", "Nick"), ask(Account("42", "Nick", listOf("https://cdn/a"))).value)

    @Test fun withoutALoginTheCallerMayAskAgain() = assertEquals(listOf("NOT_READY true"), ask(null).log)
}
