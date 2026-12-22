package com.example.pixelart.model

import android.graphics.Bitmap
import android.util.LruCache
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import kotlinx.serialization.Serializable

@Serializable
data class ArtEntry(
    val id: String = "",
    val dateKey: String = "",
    val title: String = "Пиксель-арт",
    val category: String = "Арт",
    val isNew: Boolean = false,
    val cols: Int = 32,
    val rows: Int = 32,
    val size: Int = 32,
    val palette: List<String> = emptyList(),
    val thumbCols: Int = 0,
    val thumbRows: Int = 0,
    val thumbRle: String = "",
    val dataFile: String = ""
)

@Serializable
data class ThemeCollection(
    val id: String = "",
    val title: String = "",
    val subtitle: String = "",
    val gradientStart: String = "#7C3AED",
    val gradientEnd: String = "#A855F7",
    val items: List<ArtEntry> = emptyList()
)

data class DecodedArt(
    val entry: ArtEntry,
    val cols: Int,
    val rows: Int,
    val grid: IntArray,       // -1 = empty background, >= 0 = palette index
    val colors: IntArray,     // ARGB colors
    val grayColors: IntArray  // Soft grayscale preview ARGB
)

object RleDecoder {
    fun decode(rle: String, expectedCols: Int, expectedRows: Int): IntArray {
        val total = (expectedCols * expectedRows).coerceAtLeast(1)
        val out = IntArray(total) { -1 }
        if (rle.isBlank()) return out

        val rowStrings = rle.split(';')
        val rLimit = minOf(expectedRows, rowStrings.size)
        for (r in 0 until rLimit) {
            val rowStr = rowStrings[r]
            if (rowStr.isEmpty()) continue
            var c = 0
            var start = 0
            val len = rowStr.length
            while (start < len && c < expectedCols) {
                var comma = rowStr.indexOf(',', start)
                if (comma == -1) comma = len
                val colon = rowStr.indexOf(':', start)
                if (colon != -1 && colon < comma) {
                    val v = rowStr.substring(start, colon).toIntOrNull() ?: -1
                    val cnt = (rowStr.substring(colon + 1, comma).toIntOrNull() ?: 1).coerceIn(1, 2000)
                    val endC = minOf(expectedCols, c + cnt)
                    val base = r * expectedCols
                    for (k in c until endC) out[base + k] = v
                    c = endC
                } else {
                    val v = rowStr.substring(start, comma).toIntOrNull() ?: -1
                    out[r * expectedCols + c] = v
                    c++
                }
                start = comma + 1
            }
        }
        return out
    }

    fun buildDecoded(entry: ArtEntry): DecodedArt {
        val cols = if (entry.cols > 0) entry.cols else entry.size.coerceAtLeast(1)
        val rows = if (entry.rows > 0) entry.rows else entry.size.coerceAtLeast(1)
        val grid = decode(entry.thumbRle, cols, rows)
        val colors = IntArray(entry.palette.size)
        val grays = IntArray(entry.palette.size)
        for (i in entry.palette.indices) {
            val argb = parseHexArgb(entry.palette[i])
            colors[i] = argb
            val r = (argb ushr 16) and 0xFF
            val g = (argb ushr 8) and 0xFF
            val b = argb and 0xFF
            val lum = (r * 299 + g * 587 + b * 114) / 1000
            val soft = (196 + (lum * 46) / 255).coerceIn(196, 242)
            grays[i] = (0xFF shl 24) or (soft shl 16) or (soft shl 8) or soft
        }
        return DecodedArt(entry, cols, rows, grid, colors, grays)
    }

    fun parseHexArgb(hex: String): Int {
        val clean = hex.removePrefix("#")
        return try {
            val rgb = clean.toLong(16).toInt()
            (0xFF shl 24) or (rgb and 0xFFFFFF)
        } catch (_: Exception) {
            0xFFCCCCCC.toInt()
        }
    }

    fun isLightColor(argb: Int): Boolean {
        val r = (argb ushr 16) and 0xFF
        val g = (argb ushr 8) and 0xFF
        val b = argb and 0xFF
        return (r * 0.299 + g * 0.587 + b * 0.114) > 155
    }

    fun colorFromArgb(argb: Int): Color = Color(argb)
}

object PixelPreviewCache {
    private val thumbCache = LruCache<String, ImageBitmap>(200)
    private val decodedCache = LruCache<String, DecodedArt>(48)

    fun getOrDecode(entry: ArtEntry): DecodedArt {
        val key = entry.id.ifBlank { entry.title }
        decodedCache.get(key)?.let { return it }
        val dec = RleDecoder.buildDecoded(entry)
        decodedCache.put(key, dec)
        return dec
    }

    fun getCachedPreview(id: String, colored: Boolean): ImageBitmap? =
        thumbCache.get("$id:$colored")

    fun invalidatePreview(id: String) {
        val keys = thumbCache.snapshot().keys.filter { it.startsWith("$id:") }
        for (k in keys) thumbCache.remove(k)
    }

    fun clearAll() {
        thumbCache.evictAll()
    }

    fun getOrBuildPreview(entry: ArtEntry, colored: Boolean): ImageBitmap {
        val key = "${entry.id}:$colored"
        thumbCache.get(key)?.let { return it }

        val decoded = getOrDecode(entry)
        val bmp = Bitmap.createBitmap(decoded.cols, decoded.rows, Bitmap.Config.ARGB_8888)
        val pixels = IntArray(decoded.cols * decoded.rows)
        for (i in decoded.grid.indices) {
            val idx = decoded.grid[i]
            pixels[i] = if (idx < 0 || idx >= decoded.colors.size) {
                android.graphics.Color.WHITE
            } else if (colored) {
                decoded.colors[idx]
            } else {
                decoded.grayColors[idx]
            }
        }
        bmp.setPixels(pixels, 0, decoded.cols, 0, 0, decoded.cols, decoded.rows)
        val imgBmp = bmp.asImageBitmap()
        thumbCache.put(key, imgBmp)
        return imgBmp
    }

    fun getOrBuildPartialPreview(
        entry: ArtEntry,
        filled: BooleanArray?,
        completed: Boolean,
        pct: Int
    ): ImageBitmap {
        if (completed || filled == null) return getOrBuildPreview(entry, completed)
        val key = "${entry.id}:p:$pct"
        thumbCache.get(key)?.let { return it }

        val decoded = getOrDecode(entry)
        if (filled.size != decoded.grid.size) return getOrBuildPreview(entry, false)
        val bmp = Bitmap.createBitmap(decoded.cols, decoded.rows, Bitmap.Config.ARGB_8888)
        val pixels = IntArray(decoded.cols * decoded.rows)
        for (i in decoded.grid.indices) {
            val idx = decoded.grid[i]
            pixels[i] = if (idx < 0 || idx >= decoded.colors.size) {
                android.graphics.Color.WHITE
            } else if (filled[i]) {
                decoded.colors[idx]
            } else {
                decoded.grayColors[idx]
            }
        }
        bmp.setPixels(pixels, 0, decoded.cols, 0, 0, decoded.cols, decoded.rows)
        val imgBmp = bmp.asImageBitmap()
        thumbCache.put(key, imgBmp)
        return imgBmp
    }
}
