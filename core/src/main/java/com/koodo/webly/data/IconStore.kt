package com.koodo.webly.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Typeface
import androidx.core.graphics.ColorUtils
import androidx.core.graphics.createBitmap
import androidx.core.graphics.scale
import java.io.File
import java.io.FileOutputStream

/** Site icons live in internal storage as square PNGs: files/icons/<siteId>.png */
class IconStore(context: Context) {
    val dir = File(context.filesDir, "icons").apply { mkdirs() }

    fun file(id: String) = File(dir, "$id.png")

    fun save(id: String, bitmap: Bitmap) {
        val square = squareCrop(bitmap, SIZE)
        val tmp = File(dir, "$id.tmp")
        FileOutputStream(tmp).use { square.compress(Bitmap.CompressFormat.PNG, 100, it) }
        tmp.renameTo(file(id))
    }

    fun delete(id: String) { file(id).delete() }

    /** The icon bitmap for a site: stored image if any, otherwise a generated letter icon. */
    fun load(site: Site, size: Int = SIZE): Bitmap {
        if (site.iconType == IconType.IMAGE) {
            val f = file(site.id)
            if (f.exists()) BitmapFactory.decodeFile(f.absolutePath)?.let { return it.scale(size, size) }
        }
        return letterIcon(site.name, site.iconColor, size)
    }

    /**
     * Full-bleed 108dp-style bitmap for adaptive launcher icons: the visible content must stay
     * inside the central safe zone, so images are padded on a background that matches their edges.
     */
    fun adaptive(site: Site): Bitmap {
        val size = 432
        if (site.iconType != IconType.IMAGE || !file(site.id).exists()) {
            return letterIcon(site.name, site.iconColor, size, rounded = false, textScale = 0.36f)
        }
        val src = load(site)
        val out = createBitmap(size, size)
        val c = Canvas(out)
        c.drawColor(edgeColor(src))
        val inner = (size * 0.60f).toInt()
        val off = (size - inner) / 2
        c.drawBitmap(src, null, Rect(off, off, off + inner, off + inner), Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG))
        return out
    }

    companion object {
        const val SIZE = 512

        fun letterIcon(name: String, color: Int, size: Int = SIZE, rounded: Boolean = true, textScale: Float = 0.5f): Bitmap {
            val bmp = createBitmap(size, size)
            val c = Canvas(bmp)
            val bg = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color }
            if (rounded) c.drawRoundRect(RectF(0f, 0f, size.toFloat(), size.toFloat()), size * 0.22f, size * 0.22f, bg)
            else c.drawRect(0f, 0f, size.toFloat(), size.toFloat(), bg)
            val fg = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                this.color = if (ColorUtils.calculateLuminance(color) > 0.6) Color.BLACK else Color.WHITE
                textSize = size * textScale
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                textAlign = Paint.Align.CENTER
            }
            val letter = UrlUtils.firstLetter(name)
            val y = size / 2f - (fg.descent() + fg.ascent()) / 2f
            c.drawText(letter, size / 2f, y, fg)
            return bmp
        }

        fun squareCrop(src: Bitmap, size: Int): Bitmap {
            val side = minOf(src.width, src.height)
            val x = (src.width - side) / 2
            val y = (src.height - side) / 2
            val cropped = Bitmap.createBitmap(src, x, y, side, side)
            return cropped.scale(size, size)
        }

        /** Most common corner colour, or white for transparent icons. */
        fun edgeColor(b: Bitmap): Int {
            val pts = listOf(0 to 0, b.width - 1 to 0, 0 to b.height - 1, b.width - 1 to b.height - 1)
            val colors = pts.map { (x, y) -> b.getPixel(x, y) }
            val opaque = colors.filter { Color.alpha(it) > 200 }
            if (opaque.isEmpty()) return Color.WHITE
            return opaque.groupingBy { it }.eachCount().maxBy { it.value }.key or 0xFF000000.toInt()
        }
    }
}
