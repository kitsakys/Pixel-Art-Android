package com.example.pixelart.model

import android.graphics.Bitmap
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

object PixelQuantizer {
    private class ColorBox(val indices: IntArray, val r: IntArray, val g: IntArray, val b: IntArray) {
        var minR = 255; var maxR = 0
        var minG = 255; var maxG = 0
        var minB = 255; var maxB = 0

        init {
            for (idx in indices) {
                val rv = r[idx]; val gv = g[idx]; val bv = b[idx]
                if (rv < minR) minR = rv; if (rv > maxR) maxR = rv
                if (gv < minG) minG = gv; if (gv > maxG) maxG = gv
                if (bv < minB) minB = bv; if (bv > maxB) maxB = bv
            }
        }

        fun span(): Int = maxOf(maxR - minR, maxG - minG, maxB - minB)

        fun avgRgb(): Triple<Int, Int, Int> {
            var sr = 0L; var sg = 0L; var sb = 0L
            for (idx in indices) {
                sr += r[idx]; sg += g[idx]; sb += b[idx]
            }
            val n = indices.size.coerceAtLeast(1)
            return Triple((sr / n).toInt(), (sg / n).toInt(), (sb / n).toInt())
        }

        fun split(): Pair<ColorBox, ColorBox>? {
            if (indices.size < 2) return null
            val dr = maxR - minR
            val dg = maxG - minG
            val db = maxB - minB
            val sorted = indices.sortedBy { idx ->
                when {
                    dr >= dg && dr >= db -> r[idx]
                    dg >= dr && dg >= db -> g[idx]
                    else -> b[idx]
                }
            }
            val mid = sorted.size / 2
            val left = sorted.subList(0, mid).toIntArray()
            val right = sorted.subList(mid, sorted.size).toIntArray()
            return ColorBox(left, r, g, b) to ColorBox(right, r, g, b)
        }
    }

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
        if (scaled != source) scaled.recycle()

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
            val dirs = arrayOf(-1 to 0, 1 to 0, 0 to -1, 0 to 1)
            while (queue.isNotEmpty()) {
                val cur = queue.removeFirst()
                val cr = cur / cols
                val cc = cur % cols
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

        val fgList = ArrayList<Int>(raw.size)
        for (i in raw.indices) if (!outerBg[i]) fgList.add(i)
        if (fgList.isEmpty()) {
            outerBg.fill(false)
            for (i in raw.indices) fgList.add(i)
        }

        // Median-Cut initialization for accurate, vibrant color clusters
        val k = min(colorCount.coerceIn(4, 32), fgList.size)
        val boxes = ArrayList<ColorBox>(k)
        boxes.add(ColorBox(fgList.toIntArray(), adjR, adjG, adjB))
        while (boxes.size < k) {
            var bestIdx = -1
            var bestScore = -1
            for (i in boxes.indices) {
                val b = boxes[i]
                if (b.indices.size >= 2) {
                    val score = b.span() * b.indices.size
                    if (score > bestScore) {
                        bestScore = score
                        bestIdx = i
                    }
                }
            }
            if (bestIdx == -1) break
            val split = boxes[bestIdx].split() ?: break
            boxes[bestIdx] = split.first
            boxes.add(split.second)
        }

        val actualK = boxes.size
        val cenR = IntArray(actualK)
        val cenG = IntArray(actualK)
        val cenB = IntArray(actualK)
        for (c in 0 until actualK) {
            val (ar, ag, ab) = boxes[c].avgRgb()
            cenR[c] = ar
            cenG[c] = ag
            cenB[c] = ab
        }

        // K-Means refinement
        val assign = IntArray(raw.size) { -1 }
        repeat(5) {
            val sumR = LongArray(actualK)
            val sumG = LongArray(actualK)
            val sumB = LongArray(actualK)
            val cnt = IntArray(actualK)
            for (pIdx in fgList) {
                val pr = adjR[pIdx]
                val pg = adjG[pIdx]
                val pb = adjB[pIdx]
                var best = 0
                var bestDist = Int.MAX_VALUE
                for (c in 0 until actualK) {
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
            for (c in 0 until actualK) {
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
                    val idx = paletteHex.size
                    paletteHex.add(String.format("#%02X%02X%02X", cenR[v], cenG[v], cenB[v]))
                    idx
                }
                assign[i] = mapped
            }
        }

        // Encode to RLE so saved custom arts reload cleanly
        val rle = buildString {
            for (r in 0 until rows) {
                if (r > 0) append(';')
                var c = 0
                while (c < cols) {
                    val v = assign[r * cols + c]
                    var run = 1
                    while (c + run < cols && assign[r * cols + c + run] == v) run++
                    if (c > 0) append(',')
                    if (run > 1) append("$v:$run") else append("$v")
                    c += run
                }
            }
        }

        val entry = ArtEntry(
            id = "custom_tmp_${System.nanoTime()}",
            title = title.ifBlank { "Моё фото" },
            category = "Моё",
            cols = cols,
            rows = rows,
            size = max(cols, rows),
            palette = paletteHex,
            thumbCols = cols,
            thumbRows = rows,
            thumbRle = rle
        )
        return RleDecoder.buildDecoded(entry)
    }
}
