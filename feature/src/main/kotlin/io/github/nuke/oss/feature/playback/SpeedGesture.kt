package io.github.nuke.oss.feature.playback

import io.github.nuke.oss.feature.api.Pending
import kotlin.math.abs

/**
 * A finger that holds the left or right edge of a video and then slides up or down to one of [STEPS] speeds. A speed on
 * which it rests for a second stays after it lets go. Main thread only.
 */
internal class SpeedGesture(
    private val post: (delayMs: Long, action: () -> Unit) -> Pending,
    private val isFastAtTop: () -> Boolean,
    private val on: Listener,
) {
    interface Listener {
        fun speed(value: Float)
        fun locked(value: Float)
        fun kept(value: Float)
    }

    private enum class Phase { IDLE, WAITING, ACTIVE }

    private var phase = Phase.IDLE
    private var startX = 0f
    private var startY = 0f
    private var height = 1
    private var step = -1
    private var isLocked = false
    private var timer: Pending? = null

    /** True while the touch belongs to the gesture and not to Douyin. */
    val isActive: Boolean get() = phase == Phase.ACTIVE

    fun down(x: Float, y: Float, width: Int, height: Int) {
        reset()
        if (width <= 0 || height <= 0 || x >= width * EDGE && x <= width * (1 - EDGE)) return
        phase = Phase.WAITING
        startX = x
        startY = y
        this.height = height
        timer = post(HOLD_MS) {
            phase = Phase.ACTIVE
            select(startY)
        }
    }

    fun move(x: Float, y: Float) {
        when (phase) {
            Phase.ACTIVE -> select(y)
            // Before that it is a swipe like any other.
            Phase.WAITING -> if (abs(y - startY) > height * SLOP || abs(x - startX) > height * SLOP) reset()
            Phase.IDLE -> Unit
        }
    }

    /** The finger let go, or Android took the touch away. */
    fun end() {
        val wasActive = isActive
        val kept = if (isLocked) speedOf(step) else null
        reset()
        if (kept != null) on.kept(kept) else if (wasActive) on.speed(NORMAL)
    }

    private fun select(y: Float) {
        val next = (y / height * STEPS).toInt().coerceIn(0, STEPS - 1)
        if (next == step) return
        step = next
        isLocked = false
        on.speed(speedOf(next))
        timer?.cancel()
        timer = post(REST_MS) {
            isLocked = true
            on.locked(speedOf(next))
        }
    }

    private fun speedOf(step: Int): Float = (if (isFastAtTop()) STEPS - step else step + 1) * STEP

    private fun reset() {
        timer?.cancel()
        timer = null
        phase = Phase.IDLE
        step = -1
        isLocked = false
    }

    companion object {
        const val STEPS = 12
        const val HOLD_MS = 500L
        const val REST_MS = 1000L
        private const val STEP = 0.25f
        private const val NORMAL = 1f

        /** The part of the width that counts as an edge, and of the height that a finger may tremble. */
        private const val EDGE = 0.09f
        private const val SLOP = 0.02f
    }
}
