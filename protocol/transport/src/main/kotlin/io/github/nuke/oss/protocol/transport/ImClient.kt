package io.github.nuke.oss.protocol.transport

/** A request to Douyin's IM servers. [body] is the message RequestBody; Douyin adds the envelope with the account's keys. */
class ImRequest(val cmd: Int, val inboxType: Int, val body: ByteArray)

sealed interface ImResult {
    /** [body] is the message Response with the server's status in it; whether the business behind it agreed is for the caller to read. */
    class Ok(val status: Int?, val body: ByteArray) : ImResult

    class Failed(val reason: ImFailure, val message: String, val hostCode: Int? = null) : ImResult
}

enum class ImFailure {
    NOT_READY,

    /** The IM SDK has no route for the command. */
    UNSUPPORTED,

    /** The IM SDK gave up, or there was no answer; whether the server acted is not known. */
    HOST_ERROR,

    /** The answer belongs to another request or cannot be read. */
    MALFORMED,
}

/** Sends requests through Douyin's own IM SDK (docs/08 section 4). */
fun interface ImClient {
    /** [callback] is called at most once, on any thread; there is no timeout here, and nothing is ever sent again. */
    fun send(request: ImRequest, callback: (ImResult) -> Unit)
}
