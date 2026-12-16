package com.example.pixelart.ui

import android.graphics.Bitmap
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.example.pixelart.R
import com.example.pixelart.audio.PixelSoundEngine
import com.example.pixelart.data.AppSettings
import com.example.pixelart.data.PixelRepository
import com.example.pixelart.model.DecodedArt
import com.example.pixelart.model.PixelPreviewCache
import com.example.pixelart.model.RleDecoder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.floor
import kotlin.math.min
import kotlin.math.roundToInt

@Composable
fun PixelCanvasScreen(
    art: DecodedArt,
    repo: PixelRepository,
    settings: AppSettings = AppSettings(),
    onSettingsChange: (AppSettings) -> Unit = {},
    onBack: () -> Unit,
    onCompleted: () -> Unit
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    var persistJob by remember(art) { mutableStateOf<Job?>(null) }
    val totalCells = remember(art) { art.grid.count { it >= 0 && it < art.colors.size } }

    val filled = remember(art) {
        repo.loadProgress(art.entry.id, art.cols * art.rows)
            ?: BooleanArray(art.cols * art.rows) { art.grid[it] < 0 }
    }

    // Hardware-accelerated single Bitmap backed by pixel state (60-120 FPS)
    val canvasBitmap = remember(art) {
        val bmp = Bitmap.createBitmap(art.cols, art.rows, Bitmap.Config.ARGB_8888)
        val px = IntArray(art.cols * art.rows)
        for (i in art.grid.indices) {
            val v = art.grid[i]
            px[i] = when {
                v < 0 || v >= art.colors.size -> android.graphics.Color.TRANSPARENT
                filled[i] -> art.colors[v]
                else -> art.grayColors[v]
            }
        }
        bmp.setPixels(px, 0, art.cols, 0, 0, art.cols, art.rows)
        bmp
    }
    var imageBitmap by remember(art) { mutableStateOf(canvasBitmap.asImageBitmap()) }

    var paintTick by remember(art) { mutableIntStateOf(0) }
    var boosters by remember(art) { mutableStateOf(repo.loadBoosters()) }
    var activeTool by remember(art) { mutableStateOf<String?>(null) }

    val colorTotal = remember(art) {
        IntArray(art.colors.size).also { arr ->
            for (v in art.grid) if (v in arr.indices) arr[v]++
        }
    }
    val colorDone = remember(art) {
        IntArray(art.colors.size).also { arr ->
            for (i in art.grid.indices) {
                val v = art.grid[i]
                if (v in arr.indices && filled[i]) arr[v]++
            }
        }
    }

    var doneCells by remember(art) {
        mutableIntStateOf(art.grid.indices.count { i -> art.grid[i] >= 0 && filled[i] })
    }

    fun isColorDone(idx: Int): Boolean =
        idx in colorTotal.indices && colorDone[idx] >= colorTotal[idx]

    fun firstUncompletedColor(): Int {
        for (i in colorTotal.indices) if (!isColorDone(i)) return i
        return 0
    }

    var selectedColor by remember(art) { mutableIntStateOf(firstUncompletedColor()) }
    var showCompletion by remember { mutableStateOf(false) }
    var showSettings by remember { mutableStateOf(false) }
    var gotDailyReward by remember { mutableStateOf(false) }

    val activeHighlightArgb = 0xFF9AA3B2.toInt()
    val pixelBuffer = remember(art) { IntArray(art.cols * art.rows) }

    fun rebuildCanvasBitmap() {
        for (i in art.grid.indices) {
            val v = art.grid[i]
            pixelBuffer[i] = when {
                v < 0 || v >= art.colors.size -> android.graphics.Color.TRANSPARENT
                filled[i] -> art.colors[v]
                v == selectedColor -> activeHighlightArgb
                else -> art.grayColors[v]
            }
        }
        canvasBitmap.setPixels(pixelBuffer, 0, art.cols, 0, 0, art.cols, art.rows)
        imageBitmap = canvasBitmap.asImageBitmap()
        paintTick++
    }

    LaunchedEffect(art, selectedColor) {
        rebuildCanvasBitmap()
    }

    var canvasSize by remember(art) { mutableStateOf(IntSize(1, 1)) }
    val baseCell = 24f
    var scale by remember(art) { mutableFloatStateOf(1f) }
    var offsetX by remember(art) { mutableFloatStateOf(0f) }
    var offsetY by remember(art) { mutableFloatStateOf(0f) }
    var cameraInitialized by remember(art) { mutableStateOf(false) }
    var pulseCell by remember(art) { mutableStateOf<Pair<Int, Int>?>(null) }
    val currentSelectedColor by rememberUpdatedState(selectedColor)
    val currentActiveTool by rememberUpdatedState(activeTool)
    val currentSettings by rememberUpdatedState(settings)
    val currentOnCompleted by rememberUpdatedState(onCompleted)
    val pulseStroke = remember { Stroke(width = 4f) }

    fun resetCamera(size: IntSize) {
        if (size.width <= 1 || size.height <= 1) return
        val gridW = art.cols * baseCell
        val gridH = art.rows * baseCell
        val fit = min((size.width * 0.88f) / gridW, (size.height * 0.88f) / gridH)
        scale = fit.coerceIn(0.05f, 3.0f)
        offsetX = (size.width - gridW * scale) / 2f
        offsetY = (size.height - gridH * scale) / 2f
    }

    fun refreshBitmap() {
        imageBitmap = canvasBitmap.asImageBitmap()
        paintTick++
    }

    fun currentPct(): Int {
        if (totalCells <= 0 || doneCells <= 0) return 0
        if (doneCells >= totalCells) return 100
        return ((doneCells * 100) / totalCells).coerceIn(1, 99)
    }

    fun persistNow(completed: Boolean, immediate: Boolean = false) {
        if (!immediate && !completed && persistJob?.isActive == true) return
        persistJob?.cancel()
        if (immediate || completed) {
            val snap = filled.copyOf()
            val hasPainted = doneCells > 0
            val pctVal = currentPct()
            persistJob = scope.launch(Dispatchers.IO) {
                repo.saveProgress(art.entry.id, snap, completed, hasPainted, pctVal)
            }
        } else {
            persistJob = scope.launch {
                delay(250)
                val snap = filled.copyOf()
                val isDone = totalCells > 0 && doneCells >= totalCells
                val hasPainted = doneCells > 0
                val pctVal = currentPct()
                withContext(Dispatchers.IO) {
                    repo.saveProgress(art.entry.id, snap, isDone, hasPainted, pctVal)
                }
            }
        }
    }

    fun exitScreen() {
        persistJob?.cancel()
        val snap = filled.copyOf()
        val hasPainted = doneCells > 0
        val completed = totalCells > 0 && doneCells >= totalCells
        val pctVal = currentPct()
        PixelPreviewCache.invalidatePreview(art.entry.id)
        scope.launch(Dispatchers.IO) {
            repo.saveProgress(art.entry.id, snap, completed, hasPainted, pctVal)
            withContext(Dispatchers.Main) {
                onBack()
            }
        }
    }

    BackHandler {
        exitScreen()
    }

    fun checkAfterFill(fromBooster: Boolean = false) {
        if (isColorDone(selectedColor)) {
            if (!fromBooster) PixelSoundEngine.playColorDone(currentSettings.sound)
            if (currentSettings.autoNext) {
                val next = (colorTotal.indices).firstOrNull { !isColorDone(it) }
                if (next != null) selectedColor = next
            }
        }
        val completed = totalCells > 0 && doneCells >= totalCells
        persistNow(completed)
        if (completed && !showCompletion) {
            if (currentSettings.haptics) haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            PixelSoundEngine.playComplete(currentSettings.sound)
            gotDailyReward = repo.grantDailyReward(art.entry.id)
            currentOnCompleted()
            showCompletion = true
        }
        refreshBitmap()
    }

    fun fillBrushAt(r: Int, c: Int, deferRefresh: Boolean = false): Boolean {
        var changed = 0
        for (dr in 0..1) {
            for (dc in 0..1) {
                val nr = r + dr
                val nc = c + dc
                if (nr in 0 until art.rows && nc in 0 until art.cols) {
                    val idx = nr * art.cols + nc
                    if (!filled[idx] && art.grid[idx] == selectedColor) {
                        filled[idx] = true
                        colorDone[selectedColor]++
                        doneCells++
                        canvasBitmap.setPixel(nc, nr, art.colors[selectedColor])
                        changed++
                    }
                }
            }
        }
        if (changed > 0) {
            pulseCell = null
            if (!deferRefresh) {
                if (currentSettings.haptics) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                PixelSoundEngine.playPop(currentSettings.sound, doneCells)
                checkAfterFill(false)
            }
            return true
        }
        return false
    }

    fun applyWand(sr: Int, sc: Int) {
        val startIdx = sr * art.cols + sc
        val target = art.grid[startIdx]
        if (target < 0 || target >= art.colors.size || filled[startIdx]) {
            activeTool = null
            return
        }
        if (!repo.consumeBooster("wand")) {
            activeTool = null
            Toast.makeText(context, "Бустеры закончились", Toast.LENGTH_SHORT).show()
            return
        }
        boosters = repo.loadBoosters()
        val queue = ArrayDeque<Int>()
        val seen = HashSet<Int>()
        queue.add(startIdx)
        seen.add(startIdx)
        while (queue.isNotEmpty()) {
            val cur = queue.removeFirst()
            if (filled[cur] || art.grid[cur] != target) continue
            filled[cur] = true
            colorDone[target]++
            doneCells++
            val cr = cur / art.cols
            val cc = cur % art.cols
            canvasBitmap.setPixel(cc, cr, art.colors[target])
            for (dr in -1..1) {
                for (dc in -1..1) {
                    if (dr == 0 && dc == 0) continue
                    val nr = cr + dr
                    val nc = cc + dc
                    if (nr in 0 until art.rows && nc in 0 until art.cols) {
                        val nIdx = nr * art.cols + nc
                        if (!filled[nIdx] && art.grid[nIdx] == target && seen.add(nIdx)) {
                            queue.add(nIdx)
                        }
                    }
                }
            }
        }
        activeTool = null
        PixelSoundEngine.playColorDone(settings.sound)
        checkAfterFill(true)
    }

    fun applyBomb(cr: Int, cc: Int) {
        val targets = ArrayList<Int>()
        for (r in maxOf(0, cr - 4)..minOf(art.rows - 1, cr + 4)) {
            for (c in maxOf(0, cc - 4)..minOf(art.cols - 1, cc + 4)) {
                val d2 = (r - cr) * (r - cr) + (c - cc) * (c - cc)
                if (d2 <= 20) {
                    val idx = r * art.cols + c
                    val v = art.grid[idx]
                    if (v in art.colors.indices && !filled[idx]) {
                        targets.add(idx)
                    }
                }
            }
        }
        if (targets.isEmpty()) {
            activeTool = null
            return
        }
        if (!repo.consumeBooster("bomb")) {
            activeTool = null
            Toast.makeText(context, "Бустеры закончились", Toast.LENGTH_SHORT).show()
            return
        }
        boosters = repo.loadBoosters()
        for (idx in targets) {
            val v = art.grid[idx]
            filled[idx] = true
            colorDone[v]++
            doneCells++
            canvasBitmap.setPixel(idx % art.cols, idx / art.cols, art.colors[v])
        }
        activeTool = null
        PixelSoundEngine.playColorDone(settings.sound)
        checkAfterFill(true)
    }

    fun useHint() {
        val target = if (!isColorDone(selectedColor)) selectedColor else firstUncompletedColor()
        selectedColor = target
        for (r in 0 until art.rows) {
            for (c in 0 until art.cols) {
                val idx = r * art.cols + c
                if (!filled[idx] && art.grid[idx] == target) {
                    if (!repo.consumeBooster("hint")) {
                        Toast.makeText(context, "Подсказки закончились", Toast.LENGTH_SHORT).show()
                        return
                    }
                    boosters = repo.loadBoosters()
                    scale = maxOf(scale, 1.8f)
                    val cellPx = baseCell * scale
                    offsetX = canvasSize.width / 2f - (c + 0.5f) * cellPx
                    offsetY = canvasSize.height / 2f - (r + 0.5f) * cellPx
                    pulseCell = r to c
                    paintTick++
                    return
                }
            }
        }
    }

    val numberStrings = remember(art) { Array(art.colors.size) { (it + 1).toString() } }
    val activeNumberPaint = remember {
        android.graphics.Paint().apply {
            textAlign = android.graphics.Paint.Align.CENTER
            isAntiAlias = true
            typeface = android.graphics.Typeface.DEFAULT_BOLD
            color = 0xFF111827.toInt()
        }
    }
    val inactiveNumberPaint = remember {
        android.graphics.Paint().apply {
            textAlign = android.graphics.Paint.Align.CENTER
            isAntiAlias = true
            typeface = android.graphics.Typeface.DEFAULT_BOLD
            color = 0xFF64748B.toInt()
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFFF8F9FE))
            .navigationBarsPadding()
    ) {
        // Clean light Top Bar: Back + Title + Settings gear (no progress bar)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(Color.White)
                .statusBarsPadding()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Surface(
                shape = CircleShape,
                color = Color(0xFFF3F4F6),
                modifier = Modifier
                    .size(38.dp)
                    .clickable { exitScreen() }
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text("‹", fontSize = 22.sp, fontWeight = FontWeight.Bold, color = Color(0xFF1F2937))
                }
            }
            Text(
                text = art.entry.title,
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
                color = Color(0xFF18181B),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f).padding(horizontal = 12.dp)
            )
            Surface(
                shape = CircleShape,
                color = Color(0xFFF3F4F6),
                modifier = Modifier
                    .size(38.dp)
                    .clickable { showSettings = true }
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Image(
                        bitmap = ImageBitmap.imageResource(R.drawable.icon_settings),
                        contentDescription = "Настройки",
                        filterQuality = FilterQuality.None,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }

        // Main Interactive Canvas (single-Bitmap GPU-fast rendering)
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .onSizeChanged {
                    canvasSize = it
                    if (!cameraInitialized && it.width > 1 && it.height > 1) {
                        resetCamera(it)
                        cameraInitialized = true
                    }
                }
        ) {
            Canvas(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(art) {
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false)
                            val cellPx = baseCell * scale
                            val c0 = floor((down.position.x - offsetX) / cellPx).toInt()
                            val r0 = floor((down.position.y - offsetY) / cellPx).toInt()
                            val inBounds = r0 in 0 until art.rows && c0 in 0 until art.cols

                            if (currentActiveTool == "wand" && inBounds) {
                                applyWand(r0, c0)
                                return@awaitEachGesture
                            }
                            if (currentActiveTool == "bomb" && inBounds) {
                                applyBomb(r0, c0)
                                return@awaitEachGesture
                            }

                            val isUnfilledTarget = (0..1).any { dr ->
                                (0..1).any { dc ->
                                    val nr = r0 + dr
                                    val nc = c0 + dc
                                    nr in 0 until art.rows && nc in 0 until art.cols &&
                                        !filled[nr * art.cols + nc] &&
                                        art.grid[nr * art.cols + nc] == currentSelectedColor
                                }
                            }

                            var painting = isUnfilledTarget
                            if (painting) {
                                fillBrushAt(r0, c0)
                            }

                            var lastR = r0
                            var lastC = c0
                            while (true) {
                                val event = awaitPointerEvent()
                                val activePointers = event.changes.count { it.pressed }
                                if (activePointers == 0) break

                                if (activePointers >= 2) {
                                    painting = false
                                    val zoom = event.calculateZoom()
                                    val pan = event.calculatePan()
                                    if (zoom != 1f || pan != Offset.Zero) {
                                        val centroid = event.calculateCentroid(useCurrent = true)
                                        if (centroid != Offset.Unspecified) {
                                            val newScale = (scale * zoom).coerceIn(0.05f, 8f)
                                            val ratio = newScale / scale
                                            offsetX = centroid.x - (centroid.x - offsetX) * ratio + pan.x
                                            offsetY = centroid.y - (centroid.y - offsetY) * ratio + pan.y
                                            scale = newScale
                                        }
                                    }
                                    event.changes.forEach { it.consume() }
                                } else {
                                    val ch = event.changes.firstOrNull { it.pressed } ?: event.changes.first()
                                    if (painting) {
                                        val curCellPx = baseCell * scale
                                        val cc = floor((ch.position.x - offsetX) / curCellPx).toInt()
                                        val cr = floor((ch.position.y - offsetY) / curCellPx).toInt()
                                        if (cr in -1 until art.rows && cc in -1 until art.cols && (cr != lastR || cc != lastC)) {
                                            val steps = maxOf(
                                                kotlin.math.abs(cr - lastR),
                                                kotlin.math.abs(cc - lastC),
                                                1
                                            )
                                            var anyPainted = false
                                            for (s in 1..steps) {
                                                val ir = lastR + ((cr - lastR) * s) / steps
                                                val ic = lastC + ((cc - lastC) * s) / steps
                                                if (fillBrushAt(ir, ic, deferRefresh = true)) {
                                                    anyPainted = true
                                                }
                                            }
                                            if (anyPainted) {
                                                if (currentSettings.haptics) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                PixelSoundEngine.playPop(currentSettings.sound, doneCells)
                                                checkAfterFill(false)
                                            }
                                            lastR = cr
                                            lastC = cc
                                        }
                                    } else {
                                        val pan = event.calculatePan()
                                        offsetX += pan.x
                                        offsetY += pan.y
                                    }
                                    ch.consume()
                                }
                            }
                        }
                    }
            ) {
                @Suppress("UNUSED_EXPRESSION")
                paintTick

                val cellPx = baseCell * scale
                val dstW = (art.cols * cellPx).roundToInt().coerceAtLeast(1)
                val dstH = (art.rows * cellPx).roundToInt().coerceAtLeast(1)
                val ox = offsetX.roundToInt()
                val oy = offsetY.roundToInt()

                // 1 GPU draw call for the entire pixel grid (including pale gray + #9AA3B2 active highlight)
                drawImage(
                    image = imageBitmap,
                    dstOffset = IntOffset(ox, oy),
                    dstSize = IntSize(dstW, dstH),
                    filterQuality = FilterQuality.None
                )

                // Draw numbers ONLY when zoomed in enough and visible cell count is bounded
                val effCellX = dstW.toFloat() / art.cols
                val effCellY = dstH.toFloat() / art.rows
                val minC = maxOf(0, floor(-ox / effCellX).toInt())
                val maxC = minOf(art.cols - 1, floor((size.width - ox) / effCellX).toInt())
                val minR = maxOf(0, floor(-oy / effCellY).toInt())
                val maxR = minOf(art.rows - 1, floor((size.height - oy) / effCellY).toInt())
                val visibleCells = (maxR - minR + 1).coerceAtLeast(0) * (maxC - minC + 1).coerceAtLeast(0)
                if (effCellX >= 14f && visibleCells <= 2400) {
                    val ts = (effCellX * 0.50f).roundToInt().coerceIn(10, 44).toFloat()
                    activeNumberPaint.textSize = ts
                    inactiveNumberPaint.textSize = ts
                    val curActive = selectedColor
                    val native = drawContext.canvas.nativeCanvas
                    val xHalf = effCellX * 0.5f
                    val yBase = effCellY * 0.66f

                    for (r in minR..maxR) {
                        val y = oy + r * effCellY + yBase
                        val rowBase = r * art.cols
                        for (c in minC..maxC) {
                            val idx = rowBase + c
                            if (filled[idx]) continue
                            val colorIdx = art.grid[idx]
                            if (colorIdx < 0 || colorIdx >= numberStrings.size) continue
                            val x = ox + c * effCellX + xHalf
                            native.drawText(
                                numberStrings[colorIdx],
                                x,
                                y,
                                if (colorIdx == curActive) activeNumberPaint else inactiveNumberPaint
                            )
                        }
                    }
                }

                pulseCell?.let { (pr, pc) ->
                    val px = ox + pc * effCellX
                    val py = oy + pr * effCellY
                    drawRect(
                        color = Color(0xFF7C3AED),
                        topLeft = Offset(px - 2f, py - 2f),
                        size = Size(effCellX + 4f, effCellY + 4f),
                        style = pulseStroke
                    )
                }
            }

            // Bottom floating circular spell buttons (exactly like reference screenshot #5!)
            Row(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 14.dp),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                CircularSpellButton(
                    iconRes = R.drawable.icon_booster_bomb,
                    count = boosters.bomb,
                    active = activeTool == "bomb"
                ) { activeTool = if (activeTool == "bomb") null else "bomb" }

                CircularSpellButton(
                    iconRes = R.drawable.icon_booster_wand,
                    count = boosters.wand,
                    active = activeTool == "wand"
                ) { activeTool = if (activeTool == "wand") null else "wand" }

                CircularSpellButton(
                    iconRes = R.drawable.icon_booster_hint,
                    count = boosters.hint,
                    active = false
                ) { useHint() }
            }
        }

        // Bottom Circular Numbered Color Palette (matching reference screenshot #5!)
        Surface(color = Color.White, shadowElevation = 8.dp) {
            LazyRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 12.dp),
                contentPadding = PaddingValues(horizontal = 14.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                items(art.colors.size) { idx ->
                    val argb = art.colors[idx]
                    val done = isColorDone(idx)
                    val active = idx == selectedColor
                    val light = RleDecoder.isLightColor(argb)
                    val textCol = if (light) Color(0xFF18181B) else Color.White

                    Box(
                        modifier = Modifier
                            .size(if (active) 48.dp else 42.dp)
                            .clip(CircleShape)
                            .background(Color(argb).copy(alpha = if (done) 0.35f else 1f))
                            .border(
                                width = if (active) 3.dp else 1.dp,
                                color = if (active) Color(0xFF7C3AED) else Color.Black.copy(alpha = 0.14f),
                                shape = CircleShape
                            )
                            .clickable { selectedColor = idx },
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = if (done) "✓" else "${idx + 1}",
                            color = textCol,
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = if (active) 16.sp else 14.sp
                        )
                    }
                }
            }
        }
    }

    if (showCompletion) {
        val popScale = remember { Animatable(0.75f) }
        LaunchedEffect(Unit) {
            popScale.animateTo(
                1f,
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioMediumBouncy,
                    stiffness = Spring.StiffnessLow
                )
            )
        }
        Dialog(onDismissRequest = { showCompletion = false }) {
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = Color.White,
                shadowElevation = 10.dp,
                modifier = Modifier.scale(popScale.value)
            ) {
                Column(
                    modifier = Modifier.padding(22.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text("ГОТОВО!", color = Color(0xFF10B981), fontWeight = FontWeight.ExtraBold, fontSize = 13.sp)
                    Spacer(Modifier.height(6.dp))
                    Text("Картина раскрашена!", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    if (gotDailyReward) {
                        Spacer(Modifier.height(8.dp))
                        Surface(color = Color(0x2210B981), shape = RoundedCornerShape(12.dp)) {
                            Text(
                                "Награда дня: +1 Поиск +1 Заливка +1 Бомба",
                                color = Color(0xFF059669),
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.sp,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                            )
                        }
                    }
                    Spacer(Modifier.height(14.dp))
                    Button(
                        onClick = {
                            scope.launch {
                                val ok = repo.savePngToGallery(art)
                                Toast.makeText(
                                    context,
                                    if (ok) "Сохранено в Галерею (Pictures/PixelArt)" else "Не удалось сохранить",
                                    Toast.LENGTH_SHORT
                                ).show()
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Сохранить в Галерею")
                    }
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        OutlinedButton(
                            onClick = {
                                showCompletion = false
                                for (i in filled.indices) {
                                    filled[i] = art.grid[i] < 0
                                }
                                for (i in colorDone.indices) colorDone[i] = 0
                                doneCells = 0
                                persistNow(false, immediate = true)
                                rebuildCanvasBitmap()
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Заново")
                        }
                        Button(
                            onClick = {
                                showCompletion = false
                                onBack()
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.secondary),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Ещё арты")
                        }
                    }
                }
            }
        }
    }
    if (showSettings) {
        Dialog(onDismissRequest = { showSettings = false }) {
            Surface(shape = RoundedCornerShape(24.dp), color = Color.White, shadowElevation = 10.dp) {
                Column(modifier = Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("Настройки игры", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = Color(0xFF18181B))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Звуковые эффекты", fontWeight = FontWeight.SemiBold, color = Color(0xFF18181B), modifier = Modifier.weight(1f).padding(end = 12.dp))
                        Switch(checked = settings.sound, onCheckedChange = { v -> onSettingsChange(settings.copy(sound = v)) })
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Виброотклик", fontWeight = FontWeight.SemiBold, color = Color(0xFF18181B), modifier = Modifier.weight(1f).padding(end = 12.dp))
                        Switch(checked = settings.haptics, onCheckedChange = { v -> onSettingsChange(settings.copy(haptics = v)) })
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Авто-переключение цвета", fontWeight = FontWeight.SemiBold, color = Color(0xFF18181B), modifier = Modifier.weight(1f).padding(end = 12.dp))
                        Switch(checked = settings.autoNext, onCheckedChange = { v -> onSettingsChange(settings.copy(autoNext = v)) })
                    }
                    Button(onClick = { showSettings = false }, modifier = Modifier.fillMaxWidth()) {
                        Text("Закрыть")
                    }
                }
            }
        }
    }
}

@Composable
private fun CircularSpellButton(
    iconRes: Int,
    count: Int,
    active: Boolean,
    onClick: () -> Unit
) {
    Box(modifier = Modifier.size(56.dp)) {
        Surface(
            shape = CircleShape,
            color = if (active) Color(0xFFEDE9FE) else Color.White,
            shadowElevation = 4.dp,
            modifier = Modifier
                .size(52.dp)
                .align(Alignment.BottomEnd)
                .border(
                    width = if (active) 2.5.dp else 1.5.dp,
                    color = if (active) Color(0xFF7C3AED) else Color(0xFFD8B4FE),
                    shape = CircleShape
                )
                .clickable(onClick = onClick)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Image(
                    bitmap = ImageBitmap.imageResource(iconRes),
                    contentDescription = null,
                    filterQuality = FilterQuality.None,
                    modifier = Modifier.size(28.dp)
                )
            }
        }
        Surface(
            shape = CircleShape,
            color = Color(0xFF7C3AED),
            modifier = Modifier
                .size(22.dp)
                .align(Alignment.TopStart)
                .offset(x = 0.dp, y = 0.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Text(
                    text = "$count",
                    color = Color.White,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.ExtraBold
                )
            }
        }
    }
}
