package io.github.nuke.oss.capability.impl.reward

import io.github.nuke.oss.capability.impl.contact.PrivateChat
import io.github.nuke.oss.capability.impl.network.NetworkException
import io.github.nuke.oss.capability.impl.network.PageNetwork
import io.github.nuke.oss.capability.impl.network.integer
import org.json.JSONArray
import org.json.JSONObject

/** Sparks for tasks that are done. Tasks are never completed here, and other kinds of rewards are left alone. */
internal class SparkRewards(private val network: PageNetwork) : RewardSource {
    override val alreadyClaimed = 996004
    override val endsWhenUnknown = false

    private class Task(val id: Any, val token: String)

    override fun read(chat: PrivateChat): List<Reward> {
        val answer = network.request("$HOST/aweme/v1/im_communication/flame_achieve/get/?conversation_short_id=${chat.shortId}&need_pet_elf=true&$VERSION", null)
        val status = answer.integer("status_code")
        if (status != 0L) throw RewardException("Douyin refused to list tasks with code $status")
        val tasks = answer.optJSONArray("new_task_list") ?: throw RewardException("The answer has no list of tasks")
        return ArrayList<Reward>().also { Collector(it).collect(tasks, 1) }
    }

    override fun claim(chat: PrivateChat, reward: Reward): Int {
        val task = reward.data as Task
        val conversation = JSONObject().put("conversation_type", chat.type).put("conversation_id", chat.id).put("conversation_short_id", chat.shortId)
        val body = JSONObject().put("token", task.token).put("task_id", task.id).put("enter_from", "pet").put("conversation_info", conversation)
        val answer = network.request("$HOST/aweme/im/growth/pet/task/reward?$VERSION", body)
        return answer.integer("status_code")?.toInt() ?: throw NetworkException("The answer to a claim has no code", sent = true)
    }

    private class Collector(private val found: MutableList<Reward>) {
        private var visited = 0

        fun collect(tasks: JSONArray, depth: Int) {
            if (depth > 32) throw RewardException("The tasks are nested too deeply")
            for (i in 0 until tasks.length()) {
                if (++visited > 10_000) throw RewardException("There are too many tasks")
                val task = tasks.optJSONObject(i) ?: throw RewardException("A task is no object")
                val reward = reward(task)
                // Claiming a task claims those inside it as well.
                if (reward != null) found += reward else task.optJSONArray("sub_tasks")?.let { collect(it, depth + 1) }
            }
        }

        private fun reward(task: JSONObject): Reward? {
            if (task.integer("task_status") != DONE || task.optJSONObject("reward")?.opt("reward_type") != "spark") return null
            if (task.optJSONObject("button_config")?.optJSONObject("interaction")?.integer("type") != CLAIM) return null
            val id = identifier(task.opt("task_id")) ?: return null
            val token = (task.opt("token") as? String)?.ifBlank { null } ?: return null
            val unique = task.opt("unique_task_id")
            val key = if (unique == null || unique == JSONObject.NULL || unique == "" || unique == 0) id else identifier(unique) ?: return null
            return Reward(key.toString(), Task(id, token))
        }

        /** As the server wrote it, a number or text. */
        private fun identifier(value: Any?): Any? = when (value) {
            is Int, is Long -> value
            is String -> value.ifBlank { null }
            else -> null
        }
    }

    private companion object {
        const val HOST = "https://api.amemv.com"
        const val VERSION = "scm_version=1.0.0.666&scm_version_v2=1.0.0.666"
        const val DONE = 2L

        /** What a tap on the task's button does. */
        const val CLAIM = 4L
    }
}
