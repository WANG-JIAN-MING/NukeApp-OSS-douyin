package io.github.nuke.oss.capability.impl

import io.github.nuke.oss.capability.client.ErrorCode
import io.github.nuke.oss.capability.spi.Reply

internal fun Reply<*>.notReady() = err(ErrorCode.NOT_READY, "Nobody is logged in or Douyin is still starting", retryable = true)

/** The part of a list that the caller asked for. */
internal fun <T> List<T>.page(offset: Int, limit: Int): List<T> = drop(offset).take(limit)
