package io.github.nuke.oss.feature.sharing

import kotlin.math.abs

/** Where one group is painted. */
internal data class Cell(val index: Int, val left: Float, val top: Float, val width: Float, val height: Float) {
    fun contains(x: Float, y: Float) = x >= left && x < left + width && y >= top && y < top + height
}

/** Where a row of the list is; the first [position]s tell where the groups go. */
internal class Anchor(val position: Int, val left: Float, val top: Float, val width: Float)

/**
 * Places [groups] cells in front of the first line of a list that has [lanes] rows next to each other, or columns when it
 * scrolls sideways. The list keeps room for them by moving that line by [extent].
 */
internal class GroupCells(val isSideways: Boolean, private val lanes: Int, private val groups: Int, private val width: Float, private val height: Float) {
    val extent: Float = (groups + lanes - 1) / lanes * if (isSideways) width else height

    fun roomBefore(position: Int): Float = if (position in 0 until lanes) extent else 0f

    /** None in a lane whose first row is not on the screen. */
    fun place(anchors: List<Anchor>): List<Cell> = (0 until groups).mapNotNull { index ->
        val first = anchors.firstOrNull { it.position == index % lanes } ?: return@mapNotNull null
        val step = index / lanes
        if (isSideways) Cell(index, first.left - extent + step * width, first.top, width, height)
        else Cell(index, first.left, first.top - extent + step * height, first.width, height)
    }
}

/** Tells a tap from a drag that starts or ends on a group. */
internal class TapFilter(private val slop: Float) {
    private var index: Int? = null
    private var x = 0f
    private var y = 0f

    fun down(index: Int?, x: Float, y: Float) {
        this.index = index
        this.x = x
        this.y = y
    }

    fun move(x: Float, y: Float) {
        if (abs(x - this.x) > slop || abs(y - this.y) > slop) index = null
    }

    /** The group that was tapped. */
    fun up(index: Int?, x: Float, y: Float): Int? {
        move(x, y)
        return this.index.also { this.index = null }?.takeIf { it == index }
    }

    fun cancel() {
        index = null
    }
}
