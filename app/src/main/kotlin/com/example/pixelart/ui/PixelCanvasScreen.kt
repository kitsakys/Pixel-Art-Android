package com.example.pixelart.ui

import android.graphics.Bitmap
import android.os.SystemClock
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkHorizontally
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
import androidx.compose.foundation.lazy.items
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
import androidx.compose.ui.draw.clipToBounds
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
import androidx.compose.ui.layout.ContentScale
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
import com.example.pixelart.ui.theme.CraftPalette
import com.example.pixelart.ui.theme.craftCardChrome
import com.example.pixelart.data.AppSettings
import com.example.pixelart.data.PixelRepository
import com.example.pixelart.model.DecodedArt
import com.example.pixelart.model.PixelPreviewCache
import android.content.Intent
import androidx.core.content.FileProvider
import java.io.File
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
    darkMode: Boolean = false,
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
    var showConfetti by remember { mutableStateOf(false) }
    var showSettings by remember { mutableStateOf(false) }
    var showTutorial by remember { mutableStateOf(!repo.isTutorialSeen()) }
    var showBoosterInfo by remember { mutableStateOf(false) }
    var gotDailyReward by remember { mutableStateOf(false) }
    val paintOrder = remember(art) { ArrayList<Int>(totalCells.coerceAtLeast(16)) }

    // Smooth hold-and-drag cell pop/glow bursts (runs ticker ONLY while bursts exist)
    data class CellBurst(val r: Int, val c: Int, val colorArgb: Int, val startMs: Long)
    val recentBursts = remember(art) { mutableStateListOf<CellBurst>() }
    var burstNowMs by remember(art) { mutableLongStateOf(0L) }
    LaunchedEffect(recentBursts.size) {
        if (recentBursts.isEmpty()) return@LaunchedEffect
        while (recentBursts.isNotEmpty()) {
            val now = SystemClock.uptimeMillis()
            burstNowMs = now
            recentBursts.removeAll { now - it.startMs > 260L }
            if (recentBursts.isEmpty()) break
            delay(16L)
        }
    }

    // High-contrast dark slate highlight for active color cells (clearly stands out from light gray cells!)
    val activeHighlightArgb = 0xFF475569.toInt()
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

    fun minFitScale(size: IntSize): Float {
        if (size.width <= 1 || size.height <= 1) return 0.5f
        val gridW = art.cols * baseCell
        val gridH = art.rows * baseCell
        return min((size.width * 0.88f) / gridW, (size.height * 0.88f) / gridH).coerceIn(0.05f, 3.0f)
    }

    fun clampOffsets(nx: Float, ny: Float, s: Float): Pair<Float, Float> {
        if (canvasSize.width <= 1 || canvasSize.height <= 1) return nx to ny
        val bw = art.cols * baseCell * s
        val bh = art.rows * baseCell * s
        val minOx = minOf((canvasSize.width - bw) / 2f, canvasSize.width * 0.25f - bw)
        val maxOx = maxOf((canvasSize.width - bw) / 2f, canvasSize.width * 0.75f)
        val minOy = minOf((canvasSize.height - bh) / 2f, canvasSize.height * 0.25f - bh)
        val maxOy = maxOf((canvasSize.height - bh) / 2f, canvasSize.height * 0.75f)
        return nx.coerceIn(minOx, maxOx) to ny.coerceIn(minOy, maxOy)
    }

    fun resetCamera(size: IntSize) {
        if (size.width <= 1 || size.height <= 1) return
        val gridW = art.cols * baseCell
        val gridH = art.rows * baseCell
        scale = minFitScale(size)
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
            if (paintOrder.isNotEmpty()) {
                repo.addPixelsPainted(paintOrder.size)
            }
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
        if (completed && !showCompletion && !showConfetti) {
            if (currentSettings.haptics) haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            PixelSoundEngine.playComplete(currentSettings.sound)
            gotDailyReward = repo.grantDailyReward(art.entry.id)
            currentOnCompleted()
            showConfetti = true
            scope.launch {
                val targetScale = minFitScale(canvasSize)
                val targetOx = (canvasSize.width - art.cols * baseCell * targetScale) / 2f
                val targetOy = (canvasSize.height - art.rows * baseCell * targetScale) / 2f
                val sAnim = Animatable(scale)
                val xAnim = Animatable(offsetX)
                val yAnim = Animatable(offsetY)
                val startS = scale
                val startX = offsetX
                val startY = offsetY
                val prog = Animatable(0f)
                prog.animateTo(1f, tween(450)) {
                    val t = value
                    scale = startS + (targetScale - startS) * t
                    offsetX = startX + (targetOx - startX) * t
                    offsetY = startY + (targetOy - startY) * t
                }
                showCompletion = true
            }
        }
        refreshBitmap()
    }

    fun fillBrushAt(r: Int, c: Int, deferRefresh: Boolean = false): Boolean {
        var changed = 0
        val nowMs = SystemClock.uptimeMillis()
        for (dr in 0..1) {
            for (dc in 0..1) {
                val nr = r + dr
                val nc = c + dc
                if (nr in 0 until art.rows && nc in 0 until art.cols) {
                    val idx = nr * art.cols + nc
                    if (!filled[idx] && art.grid[idx] == selectedColor) {
                        filled[idx] = true
                        paintOrder.add(idx)
                        colorDone[selectedColor]++
                        doneCells++
                        val colArgb = art.colors[selectedColor]
                        canvasBitmap.setPixel(nc, nr, colArgb)
                        if (recentBursts.size > 48) recentBursts.removeAt(0)
                        recentBursts.add(CellBurst(nr, nc, colArgb, nowMs))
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
            paintOrder.add(cur)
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
            paintOrder.add(idx)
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
            color = 0xFFFFFFFF.toInt()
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

    val panelBg = CraftPalette.card(darkMode)
    val panelBtnBg = CraftPalette.well(darkMode)
    val panelTextCol = if (darkMode) Color(0xFFFFF3E6) else CraftPalette.LightInk
    val canvasOuterBg = Color.White
    val overallPct = if (totalCells > 0) ((doneCells * 100) / totalCells).coerceIn(0, 100) else 0

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(canvasOuterBg)
            .navigationBarsPadding()
    ) {
        // Top Bar: Tactile Craft Back + Title & % + Settings + 3dp Berry Progress Strip (canvas stays pure white!)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(panelBg)
                .statusBarsPadding()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .craftCardChrome(darkMode, corner = 12.dp, bg = panelBtnBg, borderWidth = 1.8.dp, shadowOffset = 2.dp)
                        .clickable { exitScreen() },
                    contentAlignment = Alignment.Center
                ) {
                    Text("◀", fontSize = 14.sp, fontWeight = FontWeight.Black, color = panelTextCol)
                }
                Column(
                    modifier = Modifier.weight(1f).padding(horizontal = 12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = art.entry.title,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Black,
                        color = panelTextCol,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "$overallPct% готово",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = CraftPalette.Berry
                    )
                }
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .craftCardChrome(darkMode, corner = 12.dp, bg = panelBtnBg, borderWidth = 1.8.dp, shadowOffset = 2.dp)
                            .clickable { showTutorial = true },
                        contentAlignment = Alignment.Center
                    ) {
                        Text("?", fontSize = 17.sp, fontWeight = FontWeight.Black, color = CraftPalette.Berry)
                    }
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .craftCardChrome(darkMode, corner = 12.dp, bg = panelBtnBg, borderWidth = 1.8.dp, shadowOffset = 2.dp)
                            .clickable { showSettings = true },
                        contentAlignment = Alignment.Center
                    ) {
                        Image(
                            bitmap = ImageBitmap.imageResource(R.drawable.icon_settings),
                            contentDescription = "Настройки",
                            filterQuality = FilterQuality.None,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
            // Seamless 3dp progress bar integrated into top header (no light/white artifact strip!)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(3.dp)
                    .background(if (darkMode) Color.Black.copy(alpha = 0.28f) else CraftPalette.ink(false).copy(alpha = 0.12f))
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(overallPct / 100f)
                        .height(3.dp)
                        .background(CraftPalette.Berry)
                )
            }
        }

        // Main Interactive Canvas (single-Bitmap GPU-fast rendering, clipped so it never bleeds over TopBar)
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .clipToBounds()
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
                                            val minS = minFitScale(canvasSize)
                                            val maxS = maxOf(minS * 5.5f, 3.2f)
                                            val newScale = (scale * zoom).coerceIn(minS, maxS)
                                            val ratio = newScale / scale
                                            val nx = centroid.x - (centroid.x - offsetX) * ratio + pan.x
                                            val ny = centroid.y - (centroid.y - offsetY) * ratio + pan.y
                                            val (cx, cy) = clampOffsets(nx, ny, newScale)
                                            offsetX = cx
                                            offsetY = cy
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
                                        val (cx, cy) = clampOffsets(offsetX + pan.x, offsetY + pan.y, scale)
                                        offsetX = cx
                                        offsetY = cy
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

                // Smooth pop/glow animation on cells painted via tap or hold-and-drag
                if (recentBursts.isNotEmpty()) {
                    val now = burstNowMs
                    for (b in recentBursts) {
                        val age = (now - b.startMs).coerceIn(0L, 260L)
                        val t = age / 260f
                        val ease = 1f - (1f - t) * (1f - t)
                        val expand = effCellX * 0.22f * ease
                        val bx = ox + b.c * effCellX - expand * 0.5f
                        val by = oy + b.r * effCellY - expand * 0.5f
                        val bw = effCellX + expand
                        val bh = effCellY + expand
                        val alpha = (1f - t).coerceIn(0f, 1f)
                        // Soft inner highlight flash
                        drawRect(
                            color = Color.White.copy(alpha = alpha * 0.42f),
                            topLeft = Offset(ox + b.c * effCellX, oy + b.r * effCellY),
                            size = Size(effCellX, effCellY)
                        )
                        // Expanding colored glow outline
                        drawRect(
                            color = Color(b.colorArgb).copy(alpha = alpha * 0.85f),
                            topLeft = Offset(bx, by),
                            size = Size(bw, bh),
                            style = Stroke(width = (2.5f * (1f - t * 0.5f)).coerceAtLeast(1f))
                        )
                    }
                }

                pulseCell?.let { (pr, pc) ->
                    val px = ox + pc * effCellX
                    val py = oy + pr * effCellY
                    drawRect(
                        color = CraftPalette.Berry,
                        topLeft = Offset(px - 2f, py - 2f),
                        size = Size(effCellX + 4f, effCellY + 4f),
                        style = pulseStroke
                    )
                }
            }

            // Bottom floating circular spell buttons + "?" booster info button
            Row(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 14.dp),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                CircularSpellButton(
                    iconRes = R.drawable.icon_booster_bomb,
                    count = boosters.bomb,
                    active = activeTool == "bomb"
                ) {
                    if (boosters.bomb <= 0) {
                        showBoosterInfo = true
                    } else {
                        activeTool = if (activeTool == "bomb") null else "bomb"
                    }
                }

                CircularSpellButton(
                    iconRes = R.drawable.icon_booster_wand,
                    count = boosters.wand,
                    active = activeTool == "wand"
                ) {
                    if (boosters.wand <= 0) {
                        showBoosterInfo = true
                    } else {
                        activeTool = if (activeTool == "wand") null else "wand"
                    }
                }

                CircularSpellButton(
                    iconRes = R.drawable.icon_booster_hint,
                    count = boosters.hint,
                    active = false
                ) {
                    if (boosters.hint <= 0) {
                        showBoosterInfo = true
                    } else {
                        useHint()
                    }
                }

                // Compact info button explaining boosters & how to earn them
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .craftCardChrome(
                            dark = darkMode,
                            corner = 17.dp,
                            bg = panelBtnBg,
                            borderWidth = 1.6.dp,
                            shadowOffset = 2.dp
                        )
                        .clickable { showBoosterInfo = true },
                    contentAlignment = Alignment.Center
                ) {
                    Text("i", fontSize = 14.sp, fontWeight = FontWeight.Black, color = CraftPalette.Berry)
                }
            }
        }

        // Bottom Circular Numbered Color Palette (fixed 54dp slot eliminates jump/clip bugs during animations!)
        val remainingColors = remember(art, paintTick) {
            art.colors.indices.filter { !isColorDone(it) }
        }
        Column(modifier = Modifier.fillMaxWidth().background(panelBg)) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(1.8.dp)
                    .background(CraftPalette.ink(darkMode).copy(alpha = if (darkMode) 0.35f else 0.85f))
            )
            LazyRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 8.dp),
                contentPadding = PaddingValues(horizontal = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                items(remainingColors, key = { it }) { idx ->
                    val argb = art.colors[idx]
                    val active = idx == selectedColor
                    val light = RleDecoder.isLightColor(argb)
                    val textCol = if (light) Color(0xFF18181B) else Color.White
                    val cTotal = colorTotal.getOrNull(idx) ?: 1
                    val cDone = colorDone.getOrNull(idx) ?: 0
                    val ringSweep = ((cDone.toFloat() / cTotal.coerceAtLeast(1)) * 360f).coerceIn(0f, 360f)
                    val swatchScale by animateFloatAsState(
                        targetValue = if (active) 1.0f else 0.84f,
                        animationSpec = spring(
                            dampingRatio = Spring.DampingRatioNoBouncy,
                            stiffness = Spring.StiffnessMedium
                        ),
                        label = "swatchScale"
                    )

                    Box(
                        modifier = Modifier
                            .animateItem(
                                fadeInSpec = tween(160),
                                fadeOutSpec = tween(160),
                                placementSpec = spring(
                                    dampingRatio = Spring.DampingRatioNoBouncy,
                                    stiffness = Spring.StiffnessMediumLow
                                )
                            )
                            .size(54.dp)
                            .clickable { selectedColor = idx },
                        contentAlignment = Alignment.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .size(50.dp)
                                .scale(swatchScale),
                            contentAlignment = Alignment.Center
                        ) {
                            Canvas(modifier = Modifier.fillMaxSize()) {
                                val strokeW = if (active) 3.4.dp.toPx() else 2.2.dp.toPx()
                                val pad = strokeW / 2f
                                val arcSize = androidx.compose.ui.geometry.Size(size.width - strokeW, size.height - strokeW)
                                drawArc(
                                    color = CraftPalette.ink(darkMode).copy(alpha = if (active) 0.28f else 0.14f),
                                    startAngle = 0f,
                                    sweepAngle = 360f,
                                    useCenter = false,
                                    topLeft = Offset(pad, pad),
                                    size = arcSize,
                                    style = androidx.compose.ui.graphics.drawscope.Stroke(width = strokeW)
                                )
                                if (ringSweep > 1f) {
                                    drawArc(
                                        color = CraftPalette.Berry,
                                        startAngle = -90f,
                                        sweepAngle = ringSweep,
                                        useCenter = false,
                                        topLeft = Offset(pad, pad),
                                        size = arcSize,
                                        style = androidx.compose.ui.graphics.drawscope.Stroke(width = strokeW)
                                    )
                                } else if (active) {
                                    drawArc(
                                        color = CraftPalette.Berry,
                                        startAngle = 0f,
                                        sweepAngle = 360f,
                                        useCenter = false,
                                        topLeft = Offset(pad, pad),
                                        size = arcSize,
                                        style = androidx.compose.ui.graphics.drawscope.Stroke(width = strokeW)
                                    )
                                }
                            }
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(4.5.dp)
                                    .clip(CircleShape)
                                    .background(Color(argb))
                                    .border(1.2.dp, CraftPalette.ink(darkMode).copy(alpha = 0.30f), CircleShape),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "${idx + 1}",
                                    color = textCol,
                                    fontWeight = FontWeight.Black,
                                    fontSize = 15.sp
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showConfetti) {
        val confettiProgress = remember { Animatable(0f) }
        val particles = remember {
            val cols = listOf(
                Color(0xFF7C3AED), Color(0xFFEC4899), Color(0xFFFACC15),
                Color(0xFF10B981), Color(0xFF38BDF8), Color(0xFFFB923C)
            )
            List(55) { i ->
                listOf(
                    ((i * 73) % 100) / 100f,
                    ((i * 37) % 40) / 100f,
                    0.55f + ((i * 19) % 50) / 100f,
                    (((i * 29) % 20) - 10) / 100f,
                    cols[i % cols.size]
                )
            }
        }
        LaunchedEffect(showConfetti) {
            confettiProgress.snapTo(0f)
            confettiProgress.animateTo(1f, tween(2800))
            showConfetti = false
        }
        Canvas(modifier = Modifier.fillMaxSize()) {
            val t = confettiProgress.value
            for (p in particles) {
                val x0 = p[0] as Float
                val y0 = p[1] as Float
                val speed = p[2] as Float
                val drift = p[3] as Float
                val col = p[4] as Color
                val px = (x0 + drift * t) * size.width
                val py = (y0 - 0.1f + speed * 1.3f * t) * size.height
                if (py in 0f..size.height) {
                    drawRect(
                        color = col.copy(alpha = (1f - t * 0.7f).coerceIn(0f, 1f)),
                        topLeft = Offset(px, py),
                        size = Size(14f, 14f)
                    )
                }
            }
        }
    }

    if (showCompletion) {
        val popScale = remember { Animatable(0.75f) }
        var playingTimelapse by remember { mutableStateOf(false) }
        var previewBmp by remember { mutableStateOf(imageBitmap) }

        LaunchedEffect(Unit) {
            popScale.animateTo(
                1f,
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioMediumBouncy,
                    stiffness = Spring.StiffnessLow
                )
            )
        }

        LaunchedEffect(playingTimelapse) {
            if (!playingTimelapse) {
                previewBmp = imageBitmap
                return@LaunchedEffect
            }
            val fullOrder = if (paintOrder.size >= totalCells) {
                paintOrder.toList()
            } else {
                val seen = paintOrder.toHashSet()
                val rest = art.grid.indices.filter { art.grid[it] >= 0 && !seen.contains(it) }
                paintOrder + rest
            }
            val tlBmp = Bitmap.createBitmap(art.cols, art.rows, Bitmap.Config.ARGB_8888)
            val px = IntArray(art.cols * art.rows) { i ->
                val v = art.grid[i]
                if (v < 0 || v >= art.colors.size) android.graphics.Color.TRANSPARENT else art.grayColors[v]
            }
            tlBmp.setPixels(px, 0, art.cols, 0, 0, art.cols, art.rows)
            previewBmp = tlBmp.asImageBitmap()

            val batch = maxOf(1, fullOrder.size / 60)
            var count = 0
            for (idx in fullOrder) {
                val v = art.grid[idx]
                if (v in art.colors.indices) {
                    px[idx] = art.colors[v]
                    count++
                    if (count % batch == 0) {
                        tlBmp.setPixels(px, 0, art.cols, 0, 0, art.cols, art.rows)
                        previewBmp = tlBmp.asImageBitmap()
                        delay(35)
                    }
                }
            }
            tlBmp.setPixels(px, 0, art.cols, 0, 0, art.cols, art.rows)
            previewBmp = tlBmp.asImageBitmap()
            playingTimelapse = false
        }

        Dialog(onDismissRequest = { showCompletion = false }) {
            val dlgBg = CraftPalette.card(darkMode)
            val dlgTitleCol = if (darkMode) Color(0xFFFFF3E6) else CraftPalette.LightInk
            val dlgPreviewBg = CraftPalette.well(darkMode)
            val dlgAccent = CraftPalette.Berry
            val dlgAccentInk = if (darkMode) Color(0xFF1D1514) else Color.White
            val dlgSecondaryBg = if (darkMode) CraftPalette.DarkWell else CraftPalette.Honey
            val dlgSecondaryInk = if (darkMode) Color(0xFFFFF3E6) else CraftPalette.LightInk
            val dlgBorder = if (darkMode) CraftPalette.Berry.copy(alpha = 0.72f) else CraftPalette.LightInk
            Surface(
                shape = RoundedCornerShape(26.dp),
                color = dlgBg,
                border = BorderStroke(2.dp, dlgBorder),
                shadowElevation = 16.dp,
                modifier = Modifier.scale(popScale.value)
            ) {
                Column(
                    modifier = Modifier.padding(22.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Surface(
                        color = dlgAccent,
                        shape = RoundedCornerShape(999.dp),
                        border = BorderStroke(1.2.dp, CraftPalette.ink(darkMode).copy(alpha = 0.35f))
                    ) {
                        Text(
                            "✨ ГОТОВО! ✨",
                            color = dlgAccentInk,
                            fontWeight = FontWeight.Black,
                            fontSize = 11.sp,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 4.dp)
                        )
                    }
                    Spacer(Modifier.height(10.dp))
                    Text(
                        "Картина раскрашена!",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Black,
                        color = dlgTitleCol
                    )
                    if (gotDailyReward) {
                        Spacer(Modifier.height(8.dp))
                        Surface(
                            color = CraftPalette.Mint.copy(alpha = if (darkMode) 0.22f else 0.16f),
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, CraftPalette.Mint.copy(alpha = 0.55f))
                        ) {
                            Text(
                                "🎁 Награда дня: +1 💣  +1 ✨  +1 🔍",
                                color = if (darkMode) Color(0xFF7CE0B6) else Color(0xFF0F766E),
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 12.sp,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                            )
                        }
                    }
                    Spacer(Modifier.height(14.dp))
                    Box(
                        modifier = Modifier
                            .size(172.dp)
                            .clip(RoundedCornerShape(20.dp))
                            .background(dlgPreviewBg)
                            .border(1.8.dp, CraftPalette.ink(darkMode).copy(alpha = 0.35f), RoundedCornerShape(20.dp))
                            .padding(12.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Image(
                            bitmap = previewBmp,
                            contentDescription = art.entry.title,
                            contentScale = ContentScale.Fit,
                            filterQuality = FilterQuality.None,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                    Spacer(Modifier.height(16.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                        OutlinedButton(
                            onClick = { playingTimelapse = !playingTimelapse },
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.5.dp, CraftPalette.ink(darkMode).copy(alpha = 0.45f)),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(
                                if (playingTimelapse) "Стоп" else "▶ Таймлапс",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = dlgTitleCol,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                        Button(
                            onClick = {
                                scope.launch {
                                    val ok = repo.savePngToGallery(art)
                                    Toast.makeText(
                                        context,
                                        if (ok) "Сохранено в Галерею" else "Не удалось сохранить",
                                        Toast.LENGTH_SHORT
                                    ).show()
                                }
                            },
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = dlgAccent, contentColor = dlgAccentInk),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Сохранить", fontSize = 12.sp, fontWeight = FontWeight.Black, maxLines = 1, softWrap = false)
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                        OutlinedButton(
                            onClick = {
                                showCompletion = false
                                playingTimelapse = false
                                paintOrder.clear()
                                for (i in filled.indices) {
                                    filled[i] = art.grid[i] < 0
                                }
                                for (i in colorDone.indices) colorDone[i] = 0
                                doneCells = 0
                                persistNow(false, immediate = true)
                                rebuildCanvasBitmap()
                            },
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.5.dp, CraftPalette.ink(darkMode).copy(alpha = 0.45f)),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Заново", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = dlgTitleCol, maxLines = 1, softWrap = false)
                        }
                        Button(
                            onClick = {
                                showCompletion = false
                                exitScreen()
                            },
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = dlgSecondaryBg, contentColor = dlgSecondaryInk),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("В библиотеку", fontSize = 12.sp, fontWeight = FontWeight.Black, maxLines = 1, softWrap = false)
                        }
                    }
                }
            }
        }
    }

    // Simple, large-font visual tutorial for beginners (auto-shown once + via "?" button)
    if (showTutorial) {
        Dialog(onDismissRequest = {
            repo.setTutorialSeen(true)
            showTutorial = false
        }) {
            Surface(
                shape = RoundedCornerShape(26.dp),
                color = panelBg,
                border = BorderStroke(2.dp, CraftPalette.Berry.copy(alpha = 0.75f)),
                shadowElevation = 14.dp
            ) {
                Column(
                    modifier = Modifier
                        .verticalScroll(rememberScrollState())
                        .padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = "Как играть — 3 простых шага",
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Black,
                        color = panelTextCol
                    )
                    val steps = listOf(
                        Triple("🔍", "1. Приблизь картинку", "Раздвинь экран двумя пальцами — клетки станут крупными и с чёткими цифрами."),
                        Triple("🎨", "2. Выбери цифру внизу", "Нажми на цветной кружочек с номером. Нужные клетки на холсте сразу станут тёмными с белыми цифрами."),
                        Triple("👆", "3. Зажми и веди пальцем", "Коснись тёмной клетки или зажми палец и плавно веди по таким же цифрам — они закрасятся сами!")
                    )
                    for ((emoji, heading, desc) in steps) {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = panelBtnBg,
                            border = BorderStroke(1.2.dp, CraftPalette.ink(darkMode).copy(alpha = 0.22f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(emoji, fontSize = 26.sp)
                                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(heading, fontSize = 14.sp, fontWeight = FontWeight.Black, color = panelTextCol)
                                    Text(desc, fontSize = 12.sp, color = panelTextCol.copy(alpha = 0.82f), lineHeight = 16.sp)
                                }
                            }
                        }
                    }
                    Button(
                        onClick = {
                            repo.setTutorialSeen(true)
                            showTutorial = false
                        },
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = CraftPalette.Berry,
                            contentColor = if (darkMode) Color(0xFF1D1514) else Color.White
                        ),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Понятно, поехали!", fontSize = 14.sp, fontWeight = FontWeight.Black)
                    }
                }
            }
        }
    }

    // Booster / Spell explanation dialog (tapping "i" or any empty spell)
    if (showBoosterInfo) {
        Dialog(onDismissRequest = { showBoosterInfo = false }) {
            Surface(
                shape = RoundedCornerShape(26.dp),
                color = panelBg,
                border = BorderStroke(2.dp, CraftPalette.Berry.copy(alpha = 0.75f)),
                shadowElevation = 14.dp
            ) {
                Column(
                    modifier = Modifier
                        .verticalScroll(rememberScrollState())
                        .padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "✨ Помощники (спеллы)",
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Black,
                        color = panelTextCol
                    )
                    val spells = listOf(
                        Triple("💣", "Бомба (${boosters.bomb} шт.)", "Закрашивает сразу квадрат 5×5 вокруг места нажатия."),
                        Triple("✨", "Волшебная палочка (${boosters.wand} шт.)", "Мгновенно заливает всю соседнюю область одного цвета."),
                        Triple("🔍", "Лупа-подсказка (${boosters.hint} шт.)", "Находит и приближает оставшуюся незакрашенную клетку.")
                    )
                    for ((emoji, title, desc) in spells) {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = panelBtnBg,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(10.dp),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(emoji, fontSize = 22.sp)
                                Column {
                                    Text(title, fontSize = 13.sp, fontWeight = FontWeight.ExtraBold, color = panelTextCol)
                                    Text(desc, fontSize = 11.5.sp, color = panelTextCol.copy(alpha = 0.8f), lineHeight = 15.sp)
                                }
                            }
                        }
                    }
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = CraftPalette.Berry.copy(alpha = if (darkMode) 0.18f else 0.12f),
                        border = BorderStroke(1.2.dp, CraftPalette.Berry.copy(alpha = 0.5f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text("🎁 Где брать спеллы бесплатно?", fontSize = 13.sp, fontWeight = FontWeight.Black, color = CraftPalette.Berry)
                            Text(
                                "• Раскрась «Картинку дня» в текущую дату во вкладке «Ежедневно» → сразу +1 💣, +1 ✨ и +1 🔍!\n• Также спеллы и опыт даются за ежедневную серию и достижения.",
                                fontSize = 12.sp,
                                color = panelTextCol,
                                lineHeight = 16.sp
                            )
                        }
                    }
                    Button(
                        onClick = { showBoosterInfo = false },
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = CraftPalette.Berry,
                            contentColor = if (darkMode) Color(0xFF1D1514) else Color.White
                        ),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Отлично!", fontSize = 14.sp, fontWeight = FontWeight.Black)
                    }
                }
            }
        }
    }
    if (showSettings) {
        Dialog(onDismissRequest = { showSettings = false }) {
            Surface(shape = RoundedCornerShape(24.dp), color = panelBg, shadowElevation = 10.dp) {
                Column(modifier = Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("Настройки игры", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = panelTextCol)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Звуковые эффекты", fontWeight = FontWeight.SemiBold, color = panelTextCol, modifier = Modifier.weight(1f).padding(end = 12.dp))
                        Switch(checked = settings.sound, onCheckedChange = { v -> onSettingsChange(settings.copy(sound = v)) })
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Фоновая музыка", fontWeight = FontWeight.SemiBold, color = panelTextCol, modifier = Modifier.weight(1f).padding(end = 12.dp))
                        Switch(checked = settings.musicEnabled, onCheckedChange = { v ->
                            onSettingsChange(settings.copy(musicEnabled = v))
                            PixelSoundEngine.configureMusic(v, settings.musicTrack)
                        })
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        val tracks = listOf(1 to "Lo-Fi", 2 to "Пианино", 3 to "Релакс")
                        for ((tid, tLabel) in tracks) {
                            val sel = settings.musicEnabled && settings.musicTrack == tid
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = if (sel) Color(0xFF7C3AED) else panelBtnBg,
                                modifier = Modifier
                                    .weight(1f)
                                    .clickable {
                                        onSettingsChange(settings.copy(musicEnabled = true, musicTrack = tid))
                                        PixelSoundEngine.configureMusic(true, tid)
                                    }
                            ) {
                                Text(
                                    text = tLabel,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (sel) Color.White else panelTextCol,
                                    maxLines = 1,
                                    softWrap = false,
                                    modifier = Modifier.padding(vertical = 8.dp, horizontal = 4.dp),
                                    textAlign = androidx.compose.ui.text.style.TextAlign.Center
                                )
                            }
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Виброотклик", fontWeight = FontWeight.SemiBold, color = panelTextCol, modifier = Modifier.weight(1f).padding(end = 12.dp))
                        Switch(checked = settings.haptics, onCheckedChange = { v -> onSettingsChange(settings.copy(haptics = v)) })
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Авто-переключение цвета", fontWeight = FontWeight.SemiBold, color = panelTextCol, modifier = Modifier.weight(1f).padding(end = 12.dp))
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
    Box(modifier = Modifier.size(58.dp)) {
        Box(
            modifier = Modifier
                .size(52.dp)
                .align(Alignment.BottomEnd)
                .craftCardChrome(
                    dark = false,
                    corner = 26.dp,
                    bg = if (active) CraftPalette.Honey else Color.White,
                    borderWidth = if (active) 2.4.dp else 2.dp,
                    shadowOffset = 2.5.dp
                )
                .clickable(onClick = onClick),
            contentAlignment = Alignment.Center
        ) {
            Image(
                bitmap = ImageBitmap.imageResource(iconRes),
                contentDescription = null,
                filterQuality = FilterQuality.None,
                alpha = if (count > 0) 1f else 0.45f,
                modifier = Modifier.size(28.dp)
            )
        }
        Surface(
            shape = CircleShape,
            color = CraftPalette.Berry,
            border = androidx.compose.foundation.BorderStroke(1.5.dp, CraftPalette.LightInk),
            modifier = Modifier
                .size(23.dp)
                .align(Alignment.TopStart)
                .offset(x = 0.dp, y = 0.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Text(
                    text = "$count",
                    color = Color.White,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Black
                )
            }
        }
    }
}
