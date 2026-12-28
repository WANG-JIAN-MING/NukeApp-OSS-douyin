package io.github.nuke.oss.feature.sharing

import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.Shader
import android.text.TextPaint
import android.text.TextUtils
import android.util.TypedValue
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.ViewGroup
import android.view.accessibility.AccessibilityNodeInfo
import io.github.nuke.oss.feature.common.dp
import io.github.nuke.oss.host.dex.HostSubclass
import io.github.nuke.oss.host.reflect.HostProxy
import io.github.nuke.oss.host.reflect.Members
import io.github.nuke.oss.i18n.R
import io.github.nuke.oss.i18n.Strings
import java.lang.reflect.InvocationHandler
import kotlin.math.roundToInt

/** What painting into one of Douyin's lists takes. Its adapter and positions stay as they are. */
internal class StripTools(decoration: Class<*>, val touchListener: Class<*>, val grid: Class<*>) {
    // The older forms of both take fewer arguments.
    private val offsets = decoration.declaredMethods.single { it.name == "getItemOffsets" && it.parameterCount == 4 }
    private val draw = decoration.declaredMethods.single { it.name == "onDrawOver" && it.parameterCount == 3 }
    private val type = HostSubclass(decoration, emptyList(), listOf(offsets, draw))

    fun decoration(onOffsets: (Rect, View) -> Unit, onDraw: (Canvas) -> Unit): Any = type.newInstance(
        InvocationHandler { _, method, arguments ->
            if (method.name == offsets.name) onOffsets(arguments[0] as Rect, arguments[1] as View) else onDraw(arguments[0] as Canvas)
            null
        },
    )
}

/** Paints groups of friends in front of the first friend in [list] and hears taps on them. Main thread only. */
internal class GroupStrip(private val list: ViewGroup, private val groups: List<Group>, private val tools: StripTools, private val onFailure: (Exception) -> Unit, private val onTap: (Int) -> Unit) {
    class Group(val name: String, val size: Int) {
        var picture: Bitmap? = null
    }

    private val shape = Paint(Paint.ANTI_ALIAS_FLAG)
    private val image = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val text = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER }
    private val strong = themeColor(android.R.attr.textColorPrimary, 0xff161823.toInt())
    private val weak = themeColor(android.R.attr.textColorSecondary, 0xff8a8b91.toInt())
    private val taps = TapFilter(ViewConfiguration.get(list.context).scaledTouchSlop.toFloat())
    private val decoration = tools.decoration({ room, row -> guard { makeRoom(room, row) } }, { guard { draw(it) } })
    private val touches = HostProxy.create(tools.touchListener) { method, arguments ->
        when (method.name) {
            "onInterceptTouchEvent" -> guard { touch(arguments[1] as MotionEvent) } == true
            "onRequestDisallowInterceptTouchEvent" -> null.also { if (arguments[0] == true) taps.cancel() }
            else -> null
        }
    }
    private var isShown = false

    fun show() {
        isShown = true
        Members.call(list, "addItemDecoration", decoration)
        Members.call(list, "addOnItemTouchListener", touches)
    }

    fun remove() {
        if (!isShown) return
        isShown = false
        Members.call(list, "removeItemDecoration", decoration)
        Members.call(list, "removeOnItemTouchListener", touches)
    }

    /** For those who cannot see what is painted. */
    fun describe(info: AccessibilityNodeInfo) {
        if (isShown) groups.forEachIndexed { index, group ->
            info.addAction(AccessibilityNodeInfo.AccessibilityAction(FIRST_ACTION + index, Strings.get(R.string.notice_group_share_to, group.name, group.size)))
        }
    }

    fun perform(action: Int): Boolean {
        val index = action - FIRST_ACTION
        if (!isShown || index !in groups.indices) return false
        onTap(index)
        return true
    }

    /** These calls come while the list lays itself out or draws; what they throw would end Douyin. */
    private fun <T> guard(action: () -> T): T? = if (!isShown) null else try {
        action()
    } catch (e: Exception) {
        isShown = false
        onFailure(e)
        null
    }

    private fun cells(): GroupCells {
        val layout = checkNotNull(Members.call(list, "getLayoutManager")) { "The list has no layout" }
        val lanes = if (tools.grid.isInstance(layout)) Members.call(layout, "getSpanCount") as Int else 1
        return GroupCells(Members.call(layout, "canScrollHorizontally") == true, lanes.coerceAtLeast(1), groups.size, dp(CELL_WIDTH), dp(CELL_HEIGHT))
    }

    private fun positionOf(row: View) = Members.call(list, "getChildAdapterPosition", row) as Int

    private fun makeRoom(room: Rect, row: View) {
        val cells = cells()
        val size = cells.roomBefore(positionOf(row)).roundToInt()
        if (cells.isSideways) room.set(size, 0, 0, 0) else room.set(0, size, 0, 0)
    }

    private fun placed(): List<Cell> = cells().place((0 until list.childCount).map(list::getChildAt).map { Anchor(positionOf(it), it.x, it.y, it.width.toFloat()) })

    private fun draw(canvas: Canvas) {
        val saved = canvas.save()
        canvas.clipRect(list.paddingLeft, list.paddingTop, list.width - list.paddingRight, list.height - list.paddingBottom)
        for (cell in placed()) {
            val group = groups[cell.index]
            val x = cell.left + cell.width / 2
            val y = cell.top + dp(28f)
            group.picture?.let { drawPicture(canvas, it, x, y) } ?: drawPeople(canvas, x, y)
            label(canvas, group.name, 12f, strong, cell, 76f)
            label(canvas, Strings.get(R.string.notice_group_size, group.size), 10f, weak, cell, 92f)
        }
        canvas.restoreToCount(saved)
    }

    private fun label(canvas: Canvas, content: String, size: Float, color: Int, cell: Cell, bottom: Float) {
        text.color = color
        text.textSize = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, size, list.resources.displayMetrics)
        canvas.drawText(TextUtils.ellipsize(content, text, cell.width - dp(6f), TextUtils.TruncateAt.END).toString(), cell.left + cell.width / 2, cell.top + dp(bottom), text)
    }

    /** Round, as the pictures of friends are. */
    private fun drawPicture(canvas: Canvas, picture: Bitmap, x: Float, y: Float) {
        val scale = 2 * dp(RADIUS) / minOf(picture.width, picture.height)
        val place = Matrix().apply {
            setScale(scale, scale)
            postTranslate(x - picture.width * scale / 2, y - picture.height * scale / 2)
        }
        image.shader = BitmapShader(picture, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP).apply { setLocalMatrix(place) }
        canvas.drawCircle(x, y, dp(RADIUS), image)
    }

    private fun drawPeople(canvas: Canvas, x: Float, y: Float) {
        shape.color = ACCENT
        shape.alpha = 31
        canvas.drawCircle(x, y, dp(RADIUS), shape)
        for ((side, alpha) in listOf(8f to 165, -7f to 255)) {
            shape.alpha = alpha
            canvas.drawCircle(x + dp(side), y - dp(5f), dp(5f), shape)
            canvas.drawRoundRect(x + dp(side - 9), y + dp(2f), x + dp(side + 9), y + dp(13f), dp(6f), dp(6f), shape)
        }
    }

    /** True only for the end of a tap on a group; the list keeps everything else, and so scrolls from there too. */
    private fun touch(event: MotionEvent): Boolean {
        fun hit() = if (event.x < list.paddingLeft || event.x >= list.width - list.paddingRight || event.y < list.paddingTop || event.y >= list.height - list.paddingBottom) null
        else placed().firstOrNull { it.contains(event.x, event.y) }?.index
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> taps.down(hit(), event.x, event.y)
            MotionEvent.ACTION_MOVE -> taps.move(event.x, event.y)
            MotionEvent.ACTION_UP -> taps.up(hit(), event.x, event.y)?.let { onTap(it); return true }
            else -> taps.cancel()
        }
        return false
    }

    private fun dp(value: Float) = list.context.dp(value)

    private fun themeColor(attribute: Int, fallback: Int): Int {
        val values = list.context.obtainStyledAttributes(intArrayOf(attribute))
        return values.getColor(0, fallback).also { values.recycle() }
    }

    companion object {
        const val RADIUS = 27f
        private const val CELL_WIDTH = 76f
        private const val CELL_HEIGHT = 100f
        private const val FIRST_ACTION = 0x790f7000

        /** Douyin's red. */
        private const val ACCENT = 0xfffe2c55.toInt()
    }
}
