package com.example.pixelart.model

import android.graphics.Bitmap
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

object PixelQuantizer {
    fun bitmapToArt(
        source: Bitmap,
        title: String,
        targetSize: Int = 48,
        colorCount: Int = 16,
        removeWhiteBg: Boolean = true,
        brightness: Int = 0,
        contrast: Int = 0
    ): DecodedArt {
        val sz = targetSize.coerceIn(16, 160)
        val w0 = source.width.coerceAtLeast(1)
        val h0 = source.height.coerceAtLeast(1)
        val cols: Int
        val rows: Int
        if (w0 >= h0) {
            cols = sz
            rows = max(16, (h0.toFloat() / w0 * sz).roundToInt())
        } else {
            rows = sz
            cols = max(16, (w0.toFloat() / h0 * sz).roundToInt())
        }

        val scaled = Bitmap.createScaledBitmap(source, cols, rows, true)
        val raw = IntArray(cols * rows)
        scaled.getPixels(raw, 0, cols, 0, 0, cols, rows)

        val cFactor = (259f * (contrast + 255f)) / (255f * (259f - contrast))
        val adjR = IntArray(raw.size)
        val adjG = IntArray(raw.size)
        val adjB = IntArray(raw.size)
        val isBg = BooleanArray(raw.size)

        for (i in raw.indices) {
            val px = raw[i]
            val a = (px ushr 24) and 0xFF
            var r = ((px ushr 16) and 0xFF) + brightness
            var g = ((px ushr 8) and 0xFF) + brightness
            var b = (px and 0xFF) + brightness
            r = (cFactor * (r - 128) + 128).roundToInt().coerceIn(0, 255)
            g = (cFactor * (g - 128) + 128).roundToInt().coerceIn(0, 255)
            b = (cFactor * (b - 128) + 128).roundToInt().coerceIn(0, 255)
            adjR[i] = r
            adjG[i] = g
            adjB[i] = b
            isBg[i] = a < 128 || (removeWhiteBg && r > 238 && g > 238 && b > 238)
        }

        // Border flood-fill so only outer background becomes -1
        val outerBg = BooleanArray(raw.size)
        if (removeWhiteBg) {
            val queue = ArrayDeque<Int>()
            for (r in 0 until rows) {
                for (c in intArrayOf(0, cols - 1)) {
                    val idx = r * cols + c
                    if (isBg[idx] && !outerBg[idx]) {
                        outerBg[idx] = true
                        queue.add(idx)
                    }
                }
            }
            for (c in 0 until cols) {
                for (r in intArrayOf(0, rows - 1)) {
                    val idx = r * cols + c
                    if (isBg[idx] && !outerBg[idx]) {
                        outerBg[idx] = true
                        queue.add(idx)
                    }
                }
            }
            while (queue.isNotEmpty()) {
                val cur = queue.removeFirst()
                val cr = cur / cols
                val cc = cur % cols
                val dirs = arrayOf(-1 to 0, 1 to 0, 0 to -1, 0 to 1)
                for ((dr, dc) in dirs) {
                    val nr = cr + dr
                    val nc = cc + dc
                    if (nr in 0 until rows && nc in 0 until cols) {
                        val nIdx = nr * cols + nc
                        if (isBg[nIdx] && !outerBg[nIdx]) {
                            outerBg[nIdx] = true
                            queue.add(nIdx)
                        }
                    }
                }
            }
        }

        // Collect foreground pixels for simple deterministic K-means quantization
        val fgIndices = ArrayList<Int>()
        for (i in raw.indices) if (!outerBg[i]) fgIndices.add(i)
        if (fgIndices.isEmpty()) {
            outerBg.fill(false)
            for (i in raw.indices) fgIndices.add(i)
        }

        val k = min(colorCount.coerceIn(4, 32), fgIndices.size)
        val cenR = IntArray(k)
        val cenG = IntArray(k)
        val cenB = IntArray(k)
        val step = max(1, fgIndices.size / k)
        for (c in 0 until k) {
            val pIdx = fgIndices[min(c * step, fgIndices.lastIndex)]
            cenR[c] = adjR[pIdx]
            cenG[c] = adjG[pIdx]
            cenB[c] = adjB[pIdx]
        }

        val assign = IntArray(raw.size) { -1 }
        repeat(6) {
            val sumR = LongArray(k)
            val sumG = LongArray(k)
            val sumB = LongArray(k)
            val cnt = IntArray(k)
            for (pIdx in fgIndices) {
                val pr = adjR[pIdx]
                val pg = adjG[pIdx]
                val pb = adjB[pIdx]
                var best = 0
                var bestDist = Int.MAX_VALUE
                for (c in 0 until k) {
                    val dr = pr - cenR[c]
                    val dg = pg - cenG[c]
                    val db = pb - cenB[c]
                    val d = dr * dr + dg * dg + db * db
                    if (d < bestDist) {
                        bestDist = d
                        best = c
                    }
                }
                assign[pIdx] = best
                sumR[best] += pr
                sumG[best] += pg
                sumB[best] += pb
                cnt[best]++
            }
            for (c in 0 until k) {
                if (cnt[c] > 0) {
                    cenR[c] = (sumR[c] / cnt[c]).toInt()
                    cenG[c] = (sumG[c] / cnt[c]).toInt()
                    cenB[c] = (sumB[c] / cnt[c]).toInt()
                }
            }
        }

        // Compact used colors
        val usedMap = LinkedHashMap<Int, Int>()
        val paletteHex = ArrayList<String>()
        for (i in assign.indices) {
            val v = assign[i]
            if (v >= 0) {
                val mapped = usedMap.getOrPut(v) {
                    val hex = String.format("#%02x%02x%02x", cenR[v], cenG[v], cenB[v])
                    paletteHex.add(hex)
                    paletteHex.size - 1
                }
                assign[i] = mapped
            }
        }

        val rleSb = StringBuilder()
        for (r in 0 until rows) {
            if (r > 0) rleSb.append(';')
            var cur = assign[r * cols]
            var cnt = 1
            var first = true
            for (c in 1 until cols) {
                val v = assign[r * cols + c]
                if (v == cur) {
                    cnt++
                } else {
                    if (!first) rleSb.append(',')
                    first = false
                    rleSb.append(cur)
                    if (cnt > 1) rleSb.append(':').append(cnt)
                    cur = v
                    cnt = 1
                }
            }
            if (!first) rleSb.append(',')
            rleSb.append(cur)
            if (cnt > 1) rleSb.append(':').append(cnt)
        }

        val entry = ArtEntry(
            id = "custom_${System.currentTimeMillis()}",
            title = title.ifBlank { "Моё фото" },
            category = "Своё фото",
            isNew = false,
            cols = cols,
            rows = rows,
            size = max(cols, rows),
            palette = paletteHex,
            thumbCols = cols,
            thumbRows = rows,
            thumbRle = rleSb.toString()
        )
        return RleDecoder.buildDecoded(entry)
    }
}
