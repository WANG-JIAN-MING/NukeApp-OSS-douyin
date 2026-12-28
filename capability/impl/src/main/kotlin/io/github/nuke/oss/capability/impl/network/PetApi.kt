package io.github.nuke.oss.capability.impl.network

import org.json.JSONObject

/** The service of the pets that friends share. */
internal class PetApi(private val network: PageNetwork) {
    /** [shortId] is the server's number of the conversation. An answer has a "code", 0 for success. */
    fun post(account: String, shortId: String, path: String, body: JSONObject): JSONObject {
        val device = checkNotNull(network.commonParameters()["device_id"]?.toString()?.toLongOrNull()?.takeIf { it > 0 }) { "Douyin has no device id" }
        val query = linkedMapOf(
            "conversation_short_id" to shortId, "aid" to APP.toString(), "device_id" to device.toString(), "user_id" to account, "enter_from" to "",
            "scm_version" to VERSION,
        )
        // The page sends the same as numbers in the body.
        val full = JSONObject(body.toString()).put("conversation_short_id", shortId).put("aid", APP).put("device_id", device).put("user_id", account.toLong())
            .put("enter_from", "").put("scm_version", VERSION)
        return network.service("https://stark-gate.zijieapi.com", path, query, full)
    }

    companion object {
        const val NO_PET = 994008
        private const val APP = 1128
        private const val VERSION = "0.0.0.0"

        /** Null when the answer has no code, which leaves open what the server did. */
        fun code(answer: JSONObject): Int? = answer.integer("code")?.takeIf { it in Int.MIN_VALUE..Int.MAX_VALUE }?.toInt()
    }
}

/** The whole number called [name]; null for anything else, numbers in quotes included. */
internal fun JSONObject.integer(name: String): Long? = when (val value = opt(name)) {
    is Int -> value.toLong()
    is Long -> value
    else -> null
}
