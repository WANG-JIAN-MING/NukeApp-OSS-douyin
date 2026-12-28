package io.github.nuke.oss.feature.comments

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.drawable.Drawable
import android.view.View
import android.view.ViewTreeObserver
import android.widget.EditText
import android.widget.TextView
import io.github.nuke.oss.feature.common.tree
import java.io.File

/** Main thread. Changes how the list of comments in [page] looks, and does so again whenever more of them come. */
internal class CommentStyle(private val page: View, private val isTransparent: Boolean, private val textColor: Int?, picture: File?) {
    private val picture = picture?.let(::decode)?.let(::Cover)

    fun keepUp() {
        if (!isTransparent && textColor == null && picture == null) return
        val listener = ViewTreeObserver.OnGlobalLayoutListener(::apply)
        page.addOnAttachStateChangeListener(object : View.OnAttachStateChangeListener {
            override fun onViewAttachedToWindow(view: View) = view.viewTreeObserver.addOnGlobalLayoutListener(listener).also { apply() }
            override fun onViewDetachedFromWindow(view: View) = view.viewTreeObserver.removeOnGlobalLayoutListener(listener)
        })
        apply()
    }

    /** Touches only what is different, or else there would be no end to it. */
    private fun apply() {
        for (view in page.tree()) {
            if (view === page && picture != null) {
                if (view.background !== picture) view.background = picture
            } else if (isTransparent && view.background != null) {
                view.background = null
            }
            if (textColor != null && view is TextView) {
                if (view.currentTextColor != textColor) view.setTextColor(textColor)
                if (view is EditText && view.currentHintTextColor != textColor) view.setHintTextColor(textColor)
            }
        }
    }

    /** No larger than the screen needs. */
    private fun decode(file: File): Bitmap? {
        val size = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.path, size)
        val screen = page.resources.displayMetrics
        var part = 1
        while (size.outWidth / (part * 2) >= screen.widthPixels && size.outHeight / (part * 2) >= screen.heightPixels) part *= 2
        return BitmapFactory.decodeFile(file.path, BitmapFactory.Options().apply { inSampleSize = part })
    }

    /** Fills its place and keeps its shape; what is too much is cut off. */
    private class Cover(private val bitmap: Bitmap) : Drawable() {
        private val paint = Paint(Paint.FILTER_BITMAP_FLAG)
        private val matrix = Matrix()

        override fun draw(canvas: Canvas) {
            val scale = maxOf(bounds.width().toFloat() / bitmap.width, bounds.height().toFloat() / bitmap.height)
            matrix.setScale(scale, scale)
            matrix.postTranslate(bounds.exactCenterX() - bitmap.width * scale / 2, bounds.exactCenterY() - bitmap.height * scale / 2)
            canvas.save()
            canvas.clipRect(bounds)
            canvas.drawBitmap(bitmap, matrix, paint)
            canvas.restore()
        }

        override fun setAlpha(alpha: Int) = paint.setAlpha(alpha)
        override fun setColorFilter(filter: ColorFilter?) = Unit.also { paint.colorFilter = filter }

        @Deprecated("Deprecated in Java")
        override fun getOpacity(): Int = PixelFormat.TRANSLUCENT
    }
}
