package io.github.nuke.oss.capability.impl.pet

import io.github.nuke.oss.capability.spec.pet.GetPet
import java.security.MessageDigest
import org.json.JSONException
import org.json.JSONObject

/** Douyin's answer about a pet is not what it is known to be. */
internal class PetException(message: String) : Exception(message)

/** What the pet's page shows of the user's own side. The friend's side is never used. */
internal class PetState(
    val cycle: String,
    /** In milliseconds, as is [serverTime]. */
    val fedUntil: Long?,
    val serverTime: Long,
    val foodId: String?,
    val foods: List<GetPet.Food>,
) {
    val isFed: Boolean get() = fedUntil != null && serverTime <= fedUntil

    companion object {
        /** 2000 to 2100; anything else is not in milliseconds. */
        private val TIMES = 946_684_800_000L..4_102_444_800_000L

        /** Reads a successful [answer]. [secUid] tells the user's side from the friend's. */
        fun of(answer: JSONObject, shortId: String, secUid: String): PetState {
            val data = answer.optJSONObject("data") ?: throw PetException("The answer has no pet")
            val info = data.optJSONObject("info") ?: throw PetException("The answer has no feeding state")
            val side = listOfNotNull(info.optJSONObject("left"), info.optJSONObject("right")).filter { it.opt("sec_uid") == secUid }.singleOrNull()
                ?: throw PetException("The user's side of the pet is unknown")
            val now = answer.whole("server_time")?.takeIf { it in TIMES } ?: throw PetException("The answer has no valid time")
            if (!side.isNull("action") && side.optJSONObject("action") == null) throw PetException("The last feeding is no object")
            val action = side.optJSONObject("action")
            // Without food the page gets no action, an empty one, or one of zeros.
            if (action == null || FIELDS.all { action.isNull(it) || action.whole(it) == 0L }) return PetState(cycle(shortId, secUid, null, null), null, now, null, foods(data))
            val (food, start, end) = FIELDS.map { action.whole(it)?.takeIf { value -> value in 1..Long.MAX_VALUE / 1000 } ?: throw PetException("The last feeding has no valid $it") }
            // These are in seconds.
            if (end <= start || start * 1000 > now) throw PetException("The last feeding has impossible times")
            return PetState(cycle(shortId, secUid, start * 1000, end * 1000), end * 1000, now, food.toString(), foods(data))
        }

        private val FIELDS = listOf("food_id", "start_ts", "end_ts")

        private fun foods(data: JSONObject): List<GetPet.Food> {
            val list = data.optJSONObject("food_info")?.optJSONArray("list") ?: return emptyList()
            val items = (0 until list.length()).mapNotNull(list::optJSONObject)
            // The price of a food that is there twice is not certain.
            return items.groupBy { it.whole("food_id") }.filter { (id, same) -> id != null && id > 0 && same.size == 1 }.mapNotNull { (id, same) ->
                val item = same.single()
                val free = item.opt("is_free") as? Boolean ?: return@mapNotNull null
                // Those are only for another app.
                if (!item.isNull("is_duoshan_exclusive") && item.opt("is_duoshan_exclusive") != false) return@mapNotNull null
                val price = item.whole("price") ?: return@mapNotNull null
                GetPet.Food(id.toString(), name(item) ?: id.toString(), if (free) 0 else price)
            }
        }

        private fun name(food: JSONObject): String? = try {
            (food.opt("cfg") as? String)?.let { JSONObject(it).opt("foodName") as? String }?.ifBlank { null }
        } catch (_: JSONException) {
            null
        }

        private fun cycle(shortId: String, secUid: String, start: Long?, end: Long?): String =
            MessageDigest.getInstance("SHA-256").digest("$shortId|$secUid|$start|$end".toByteArray()).take(16).joinToString("") { "%02x".format(it) }
    }
}

/** A whole number that is not negative; this service writes some of them in quotes. */
internal fun JSONObject.whole(name: String): Long? = when (val value = opt(name)) {
    is Int -> value.toLong()
    is Long -> value
    is String -> value.takeIf { it.isNotEmpty() && it.all { digit -> digit in '0'..'9' } }?.toLongOrNull()
    else -> null
}?.takeIf { it >= 0 }
