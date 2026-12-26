package io.github.nuke.oss.capability.impl.account

import io.github.nuke.oss.capability.CapabilityHandler
import io.github.nuke.oss.capability.HandlerThread
import io.github.nuke.oss.capability.client.ErrorCode
import io.github.nuke.oss.capability.spec.account.GetAccount
import io.github.nuke.oss.capability.spi.Handler
import io.github.nuke.oss.capability.spi.HandlerContext
import io.github.nuke.oss.capability.spi.Reply
import io.github.nuke.oss.host.service.HostServices

@CapabilityHandler(GetAccount::class, thread = HandlerThread.MAIN)
internal class GetAccountHandler(private val host: HostServices) : Handler<Unit, GetAccount.Response> {
    override fun handle(ctx: HandlerContext, request: Unit, reply: Reply<GetAccount.Response>) {
        val account = host.account() ?: return reply.err(ErrorCode.NOT_READY, "Nobody is logged in or Douyin is still starting", retryable = true)
        reply.ok(GetAccount.Response(account.uid, account.nickname, account.secUid))
    }
}
