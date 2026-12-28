package io.github.nuke.oss.feature.miniapp

/** The ads for a reward that one mini app has made, as its script sees them. */
internal class RewardSession(private val capacity: Int = 128) {
    enum class Answer { LOADED, CLOSED, DESTROYED, NOT_LOADED, NOT_IN_FRONT }

    /** Whether each is loaded; one that was shown is not. */
    private val ads = LinkedHashMap<String, Boolean>()

    /** What the script hears; null leaves the call to Douyin, as for ads that were made before the feature was on. */
    @Synchronized
    fun answer(id: String, action: String, isInFront: () -> Boolean): Answer? {
        if (id.isBlank()) return null
        if (action == "create") {
            if (id !in ads && ads.size >= capacity) ads -= ads.entries.firstOrNull { !it.value }?.key ?: return null
            ads[id] = true
            return Answer.LOADED
        }
        val isLoaded = ads[id] ?: return null
        return when (action) {
            "load" -> Answer.LOADED.also { ads[id] = true }
            // Noted before the script hears it: it may show the ad again at once.
            "show" -> if (!isInFront()) Answer.NOT_IN_FRONT else if (isLoaded) Answer.CLOSED.also { ads[id] = false } else Answer.NOT_LOADED
            "destroy" -> Answer.DESTROYED.also { ads -= id }
            else -> null
        }
    }
}
