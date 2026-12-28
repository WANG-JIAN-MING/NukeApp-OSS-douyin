package io.github.nuke.oss.feature.comments

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.drawable.Drawable
import android.util.DisplayMetrics
import android.view.View
import android.view.ViewTreeObserver
import android.widget.EditText
import android.widget.TextView
import io.github.nuke.oss.feature.common.tree
import java.io.File

/** Main thread. Changes how the list of comments in [page] looks, and does so again whenever more of them come. */
internal class CommentStyle(private val page: View, private val isTransparent: Boolean, private val textColor: Int?, picture: Bitmap?) {
    private val picture = picture?.let(::Cover)
    private val onLayout = ViewTreeObserver.OnGlobalLayoutListener(::apply)
    private val onAttach = object : View.OnAttachStateChangeListener {
        override fun onViewAttachedToWindow(view: View) = view.viewTreeObserver.addOnGlobalLayoutListener(onLayout).also { apply() }
        override fun onViewDetachedFromWindow(view: View) = view.viewTreeObserver.removeOnGlobalLayoutListener(onLayout)
    }

    fun keepUp() {
        if (!isTransparent && textColor == null && picture == null) return
        page.addOnAttachStateChangeListener(onAttach)
        apply()
    }

    /** What has changed stays until the page is opened again. */
    fun stop() {
        page.removeOnAttachStateChangeListener(onAttach)
        page.viewTreeObserver.removeOnGlobalLayoutListener(onLayout)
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

/** Main thread. The picture in [file], which is read again only after it has changed. */
internal class PictureFile(private val file: File) {
    private var changedAt = 0L
    private var picture: Bitmap? = null

    /** No larger than [screen] needs; null when there is none. */
    fun get(screen: DisplayMetrics): Bitmap? {
        val now = file.lastModified()
        if (now != changedAt) {
            changedAt = now
            picture = if (now == 0L) null else decode(screen)
        }
        return picture
    }

    private fun decode(screen: DisplayMetrics): Bitmap? {
        val size = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.path, size)
        var part = 1
        while (size.outWidth / (part * 2) >= screen.widthPixels && size.outHeight / (part * 2) >= screen.heightPixels) part *= 2
        return BitmapFactory.decodeFile(file.path, BitmapFactory.Options().apply { inSampleSize = part })
    }
}
