package io.github.nuke.oss.feature.playback

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.ViewTreeObserver
import android.widget.FrameLayout
import io.github.nuke.oss.feature.common.dp
import io.github.nuke.oss.i18n.R
import io.github.nuke.oss.i18n.Strings
import java.util.Collections
import java.util.WeakHashMap

/** A round button over the videos that the user can drag. It shows while one of [bars] does, which Douyin has next to a video. */
@SuppressLint("ViewConstructor") // Only made by code.
internal class AutoPlaySwitch(context: Context, private val place: Place) : View(context) {
    /** Where the button is, as parts of the free room, so that the next window has it there too. */
    class Place(var left: Float = 1f, var top: Float = 0.45f)

    val bars: MutableSet<View> = Collections.newSetFromMap(WeakHashMap())
    private val size = context.dp(44f).toInt()
    private val margin = context.dp(8f)
    private val slop = ViewConfiguration.get(context).scaledTouchSlop
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val triangle = Path().apply {
        moveTo(size * 0.40f, size * 0.31f)
        lineTo(size * 0.40f, size * 0.69f)
        lineTo(size * 0.70f, size * 0.50f)
        close()
    }
    private var isPlaced = false
    private var isDragged = false
    private var touchX = 0f
    private var touchY = 0f
    private var startX = 0f
    private var startY = 0f
    private val onLayout = ViewTreeObserver.OnGlobalLayoutListener {
        putInPlace()
        val wanted = if (bars.any { it.isShown && it.width > 0 }) VISIBLE else GONE
        if (visibility != wanted) visibility = wanted
    }

    init {
        elevation = context.dp(3f)
        visibility = GONE
        layoutParams = FrameLayout.LayoutParams(size, size, Gravity.TOP or Gravity.START)
    }

    fun show(isOn: Boolean) {
        alpha = if (isOn) 0.9f else 0.45f
        contentDescription = Strings.get(if (isOn) R.string.notice_autoplay_on else R.string.notice_autoplay_off)
    }

    override fun onDraw(canvas: Canvas) {
        paint.color = 0x66000000
        canvas.drawCircle(size / 2f, size / 2f, size / 2f, paint)
        paint.color = -1
        canvas.drawPath(triangle, paint)
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        viewTreeObserver.addOnGlobalLayoutListener(onLayout)
    }

    override fun onDetachedFromWindow() {
        viewTreeObserver.removeOnGlobalLayoutListener(onLayout)
        super.onDetachedFromWindow()
    }

    /** Only the first layout tells how much room there is. */
    private fun putInPlace() {
        val box = parent as? View ?: return
        if (isPlaced || box.width <= 0) return
        isPlaced = true
        moveTo(place.left * (box.width - size), place.top * (box.height - size))
    }

    private fun moveTo(left: Float, top: Float) {
        val box = parent as? View ?: return
        x = left.coerceIn(margin, (box.width - size - margin).coerceAtLeast(margin))
        y = top.coerceIn(margin, (box.height - size - margin).coerceAtLeast(margin))
        place.left = x / (box.width - size).coerceAtLeast(1)
        place.top = y / (box.height - size).coerceAtLeast(1)
    }

    @SuppressLint("ClickableViewAccessibility") // A touch that does not drag is a click.
    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                isDragged = false
                touchX = event.rawX
                touchY = event.rawY
                startX = x
                startY = y
                parent?.requestDisallowInterceptTouchEvent(true)
            }
            MotionEvent.ACTION_MOVE -> {
                val dx = event.rawX - touchX
                val dy = event.rawY - touchY
                if (dx * dx + dy * dy > slop * slop) isDragged = true
                if (isDragged) moveTo(startX + dx, startY + dy)
            }
            MotionEvent.ACTION_UP -> if (!isDragged) performClick()
        }
        return true
    }
}
