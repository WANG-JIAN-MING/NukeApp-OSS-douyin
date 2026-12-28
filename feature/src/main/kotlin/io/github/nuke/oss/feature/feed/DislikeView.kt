package io.github.nuke.oss.feature.feed

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import io.github.nuke.oss.feature.common.dp
import io.github.nuke.oss.i18n.R
import io.github.nuke.oss.i18n.Strings

/** A thumb down with a word below it, [width] and [height] as large as Douyin's own signs. */
@SuppressLint("ViewConstructor") // Only made by code.
internal class DislikeView(context: Context, width: Int, height: Int) : LinearLayout(context) {
    init {
        orientation = VERTICAL
        gravity = Gravity.CENTER
        contentDescription = Strings.get(R.string.notice_dislike)
        val gap = context.dp(4f).toInt()
        layoutParams = LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { setMargins(0, gap, 0, gap) }
        addView(Thumb(context), LayoutParams(width, height))
        addView(
            TextView(context).apply {
                text = this@DislikeView.contentDescription
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.7f)
                setTextColor(-1)
                setPadding(0, gap / 2, 0, 0)
            },
        )
    }

    private class Thumb(context: Context) : View(context) {
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = -1
            style = Paint.Style.FILL_AND_STROKE
            strokeWidth = 2f
            strokeJoin = Paint.Join.ROUND
        }

        /** On a field of 24 by 24. */
        private val shape = Path().apply {
            for (corners in listOf(HAND, CUFF)) {
                corners.forEachIndexed { i, (x, y) -> if (i == 0) moveTo(x, y) else lineTo(x, y) }
                close()
            }
        }

        override fun onDraw(canvas: Canvas) {
            val scale = minOf(width, height) / 48f
            canvas.translate(width / 2f, height / 2f)
            canvas.scale(scale, scale)
            canvas.translate(-12f, -12f)
            canvas.drawPath(shape, paint)
        }

        private companion object {
            val HAND = listOf(15f to 4f, 6f to 4f, 5f to 5f, 2f to 12f, 2f to 14f, 3f to 15f, 10.5f to 15f, 9.5f to 20.5f, 10f to 21.5f, 16f to 15.5f, 16f to 5f)
            val CUFF = listOf(20f to 4f, 22f to 4f, 22f to 14f, 20f to 14f)
        }
    }
}
