package com.example.pixelart.ui.main

import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.example.pixelart.R
import com.example.pixelart.audio.PixelSoundEngine
import com.example.pixelart.data.AppUpdateInfo
import com.example.pixelart.data.AppUpdater
import com.example.pixelart.data.GoogleAuthHelper
import com.example.pixelart.data.PixelRepository
import com.example.pixelart.data.StreakReminderScheduler
import com.example.pixelart.data.UpdateCheckResult
import com.example.pixelart.model.ArtEntry
import com.example.pixelart.model.DecodedArt
import com.example.pixelart.model.PixelPreviewCache
import com.example.pixelart.model.PixelQuantizer
import com.example.pixelart.model.RleDecoder
import com.example.pixelart.model.ThemeCollection
import com.example.pixelart.ui.PixelCanvasScreen
import com.example.pixelart.ui.theme.CraftPalette
import com.example.pixelart.ui.theme.PixelArtTheme
import com.example.pixelart.ui.theme.craftCardChrome
import com.example.pixelart.ui.theme.craftPaperBg
import java.util.Calendar
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.math.roundToInt

@Composable
fun MainScreen() {
    val context = LocalContext.current
    val repo = remember { PixelRepository(context) }
    val scope = rememberCoroutineScope()

    var library by remember { mutableStateOf<List<ArtEntry>>(emptyList()) }
    var daily by remember { mutableStateOf<List<ArtEntry>>(emptyList()) }
    var themes by remember { mutableStateOf<List<ThemeCollection>>(emptyList()) }
    var selectedThemeId by remember { mutableStateOf<String?>(null) }
    var customArts by remember { mutableStateOf<List<ArtEntry>>(emptyList()) }
    var selectedTab by remember { mutableIntStateOf(0) } // 0=Library, 1=Themes, 2=Create, 3=Daily, 4=My
    var selectedCategory by remember { mutableStateOf("Все") }
    var activeArt by remember { mutableStateOf<DecodedArt?>(null) }
    var streak by remember { mutableIntStateOf(repo.getDailyStreak()) }
    var streakLitToday by remember { mutableStateOf(repo.isTodayActive()) }
    val sunGrayFilter = remember { ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(0f) }) }
    var startedMap by remember { mutableStateOf(repo.getStartedMap()) }
    var progressPctMap by remember { mutableStateOf(repo.getProgressPctMap()) }
    var seenIds by remember { mutableStateOf(repo.loadSeenIds()) }
    var favoriteIds by remember { mutableStateOf(repo.loadFavorites()) }
    var searchQuery by remember { mutableStateOf("") }
    var sizeFilter by remember { mutableStateOf("all") }
    var selectedFrame by remember { mutableIntStateOf(repo.getSelectedFrame()) }
    var playerTitle by remember { mutableStateOf(repo.getPlayerTitle()) }
    var reminderEnabled by remember { mutableStateOf(repo.isReminderEnabled()) }
    var darkMode by remember { mutableStateOf(repo.isDarkMode()) }
    val notifPermLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) {
            reminderEnabled = true
            repo.setReminderEnabled(true)
            StreakReminderScheduler.ensureChannel(context)
            StreakReminderScheduler.scheduleDaily(context, true)
            Toast.makeText(context, "Напоминание в 20:00 включено ✓", Toast.LENGTH_SHORT).show()
        } else {
            Toast.makeText(context, "Разрешите уведомления в настройках телефона", Toast.LENGTH_SHORT).show()
        }
    }
    var playerName by remember { mutableStateOf(repo.getPlayerName()) }
    var playerNumber by remember { mutableIntStateOf(repo.getOrAssignPlayerNumber()) }
    var googleEmail by remember { mutableStateOf(repo.getGoogleEmail()) }
    var authBusy by remember { mutableStateOf(false) }
    var showProfileDialog by remember { mutableStateOf(false) }
    var updateInfo by remember { mutableStateOf<AppUpdateInfo?>(null) }
    var updateProgress by remember { mutableFloatStateOf(-1f) }
    var checkingUpdate by remember { mutableStateOf(false) }
    val currentVersion = remember { AppUpdater.currentVersionName(context) }
    var settings by remember { mutableStateOf(repo.loadSettings()) }
    var showSettings by remember { mutableStateOf(false) }
    var showColorPicker by remember { mutableStateOf(false) }
    var achCollapsed by remember { mutableStateOf(repo.isAchCollapsed()) }

    LaunchedEffect(settings.accentHue) {
        CraftPalette.accentHue = settings.accentHue
    }
    if (CraftPalette.accentHue != settings.accentHue) CraftPalette.accentHue = settings.accentHue
    var miniMenuEntry by remember { mutableStateOf<ArtEntry?>(null) }
    var isPreloading by remember { mutableStateOf(true) }
    var preloadProgress by remember { mutableFloatStateOf(0.15f) }

    LaunchedEffect(settings.musicEnabled, settings.musicTrack) {
        PixelSoundEngine.configureMusic(settings.musicEnabled, settings.musicTrack)
    }

    LaunchedEffect(Unit) {
        val (baseLib, dailyList, loadedCustom, loadedThemes) = withContext(Dispatchers.IO) {
            val lib = repo.loadLibrary()
            val cachedExtras = repo.loadCachedVpsExtras()
            val mergedLib = (cachedExtras + lib).distinctBy { it.id }
            val cachedThemes = repo.loadCachedVpsThemes().ifEmpty { repo.loadThemes() }
            val cachedDaily = repo.loadCachedVpsDaily().ifEmpty { repo.loadDaily() }
            listOf(mergedLib, cachedDaily, repo.loadCustomArts(), cachedThemes)
        }.let {
            @Suppress("UNCHECKED_CAST")
            Tuple4(
                it[0] as List<ArtEntry>,
                it[1] as List<ArtEntry>,
                it[2] as List<ArtEntry>,
                it[3] as List<ThemeCollection>
            )
        }
        library = baseLib
        daily = dailyList
        customArts = loadedCustom
        themes = loadedThemes
        preloadProgress = 0.45f

        // Pre-warm visible cards so Library opens completely rendered
        withContext(Dispatchers.Default) {
            val topItems = (dailyList.take(2) + baseLib.take(16)).distinctBy { it.id }
            topItems.forEachIndexed { idx, entry ->
                val done = startedMap[entry.id] == true
                val pct = progressPctMap[entry.id] ?: 0
                val filled = if (!done && startedMap.containsKey(entry.id)) {
                    repo.loadProgress(entry.id, entry.cols * entry.rows)
                } else null
                PixelPreviewCache.getOrBuildPartialPreview(entry, filled, done, pct)
                preloadProgress = 0.45f + 0.40f * ((idx + 1).toFloat() / topItems.size.coerceAtLeast(1))
            }
        }

        // Briefly await VPS extras/themes (max 1.2s so offline startup never stalls)
        withTimeoutOrNull(1200L) {
            val extrasJob = launch {
                val extras = withContext(Dispatchers.IO) { repo.fetchVpsExtras() }
                if (extras.isNotEmpty()) {
                    val seen = baseLib.map { it.id }.toHashSet()
                    library = extras.filter { seen.add(it.id) } + baseLib
                }
            }
            val themesJob = launch {
                val vpsThemes = withContext(Dispatchers.IO) { repo.fetchVpsThemes() }
                if (vpsThemes.isNotEmpty()) {
                    themes = vpsThemes
                }
            }
            val dailyJob = launch {
                val vpsDaily = withContext(Dispatchers.IO) { repo.fetchVpsDaily() }
                if (vpsDaily.isNotEmpty()) {
                    daily = vpsDaily
                }
            }
            extrasJob.join()
            themesJob.join()
            dailyJob.join()
        }
        preloadProgress = 1f
        delay(160)
        isPreloading = false

        scope.launch {
            val serverNum = repo.registerServerPlayerNumberIfNeeded()
            if (serverNum > 0) playerNumber = serverNum
        }

        scope.launch {
            val res = AppUpdater.checkForUpdate(context)
            if (res is UpdateCheckResult.Available) updateInfo = res.info
        }
    }

    val categories = remember(library) {
        listOf("Все", "Темы") + library.map { it.category }.filter { it.isNotBlank() && it != "Темы" }.distinct()
    }

    fun openEntry(entry: ArtEntry) {
        repo.markArtSeen(entry.id)
        seenIds = seenIds + entry.id
        if (startedMap[entry.id] == true) {
            miniMenuEntry = entry
        } else {
            scope.launch {
                val decoded = withContext(Dispatchers.Default) {
                    PixelPreviewCache.getOrDecode(entry)
                }
                activeArt = decoded
            }
        }
    }

    PixelArtTheme(
        darkTheme = darkMode,
        accentHue = settings.accentHue
    ) {
    var dockBounds by remember { mutableStateOf(FloatArray(3)) } // [topPx, leftPx, rightPx]
    val curMonth = remember { Calendar.getInstance().get(Calendar.MONTH) + 1 }
    val isWinterMonth = curMonth == 12 || curMonth == 1 || curMonth == 2
    Box(modifier = Modifier.fillMaxSize().craftPaperBg(darkMode)) {
    Scaffold(
        containerColor = Color.Transparent,
        topBar = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(CraftPalette.card(darkMode))
                    .statusBarsPadding()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        modifier = Modifier.weight(1f).padding(end = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .craftCardChrome(darkMode, corner = 12.dp, bg = CraftPalette.card(darkMode), borderWidth = 1.8.dp, shadowOffset = 2.dp)
                                .padding(3.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Image(
                                bitmap = ImageBitmap.imageResource(R.drawable.brand_logo),
                                contentDescription = "Pixel Art",
                                filterQuality = FilterQuality.None,
                                modifier = Modifier.fillMaxSize().clip(RoundedCornerShape(8.dp))
                            )
                        }
                        Text(
                            text = when (selectedTab) {
                                0 -> "Библиотека"
                                1 -> "Ежедневно"
                                2 -> "Создать"
                                else -> "Моё"
                            },
                            fontSize = 20.sp,
                            fontWeight = FontWeight.Black,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        val streakBg = when {
                            darkMode && streakLitToday -> Color(0xFF4A2B31)
                            darkMode -> CraftPalette.DarkWell
                            streakLitToday -> CraftPalette.Honey
                            else -> CraftPalette.LightWell
                        }
                        Box(
                            modifier = Modifier
                                .craftCardChrome(darkMode, corner = 999.dp, bg = streakBg, borderWidth = 1.8.dp, shadowOffset = 2.dp)
                                .padding(horizontal = 11.dp, vertical = 6.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Image(
                                    bitmap = ImageBitmap.imageResource(
                                        if (darkMode) R.drawable.icon_streak_moon else R.drawable.icon_streak_fire
                                    ),
                                    contentDescription = null,
                                    filterQuality = FilterQuality.None,
                                    colorFilter = if (streakLitToday) null else sunGrayFilter,
                                    alpha = if (streakLitToday) 1f else 0.7f,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = "$streak",
                                    fontWeight = FontWeight.Black,
                                    fontSize = 14.sp,
                                    color = when {
                                        darkMode && streakLitToday -> Color(0xFFFDE68A)
                                        darkMode -> CraftPalette.DarkMuted
                                        streakLitToday -> CraftPalette.LightInk
                                        else -> CraftPalette.LightMuted
                                    }
                                )
                            }
                        }
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .craftCardChrome(darkMode, corner = 12.dp, bg = CraftPalette.card(darkMode), borderWidth = 1.8.dp, shadowOffset = 2.dp)
                                .clickable { showSettings = true },
                            contentAlignment = Alignment.Center
                        ) {
                            Image(
                                bitmap = ImageBitmap.imageResource(R.drawable.icon_settings),
                                contentDescription = "Настройки",
                                filterQuality = FilterQuality.None,
                                modifier = Modifier.size(21.dp)
                            )
                        }
                    }
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(1.8.dp)
                        .background(CraftPalette.ink(darkMode).copy(alpha = if (darkMode) 0.35f else 0.85f))
                )
            }
        },
        bottomBar = {
            // Floating Stickerbook "Pencil Case" Dock with crisp 36dp square icon buttons
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 14.dp, vertical = 8.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .onGloballyPositioned { coords ->
                            val pos = coords.positionInRoot()
                            val sz = coords.size
                            dockBounds = floatArrayOf(pos.y, pos.x, pos.x + sz.width)
                        }
                        .craftCardChrome(darkMode, corner = 24.dp, bg = CraftPalette.card(darkMode), borderWidth = 2.dp, shadowOffset = 3.dp)
                        .padding(horizontal = 8.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceAround,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val navItems = listOf(
                        Triple(0, "Библиотека", R.drawable.icon_nav_library),
                        Triple(1, "Ежедневно", R.drawable.icon_nav_daily),
                        Triple(2, "Создать", R.drawable.icon_nav_create),
                        Triple(3, "Моё", R.drawable.icon_nav_my)
                    )
                    for ((idx, label, iconRes) in navItems) {
                        val isSel = selectedTab == idx
                        val activeChipBg = if (darkMode) CraftPalette.Berry else CraftPalette.Honey
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(3.dp),
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(14.dp))
                                .clickable { selectedTab = idx }
                                .padding(vertical = 2.dp)
                        ) {
                            Box(
                                modifier = if (isSel) {
                                    Modifier
                                        .size(36.dp)
                                        .craftCardChrome(darkMode, corner = 12.dp, bg = activeChipBg, borderWidth = 1.8.dp, shadowOffset = 2.dp)
                                } else {
                                    Modifier.size(36.dp)
                                },
                                contentAlignment = Alignment.Center
                            ) {
                                Image(
                                    bitmap = ImageBitmap.imageResource(iconRes),
                                    contentDescription = label,
                                    filterQuality = FilterQuality.None,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                            Text(
                                text = label,
                                fontSize = 10.sp,
                                fontWeight = if (isSel) FontWeight.Black else FontWeight.SemiBold,
                                color = if (isSel) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            when (selectedTab) {
                0 -> {
                    // Tactile Craft Pill Category Tabs
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        items(categories) { cat ->
                            val isSel = cat == selectedCategory
                            val chipBg = when {
                                isSel && darkMode -> CraftPalette.Berry
                                isSel -> CraftPalette.Honey
                                else -> CraftPalette.card(darkMode)
                            }
                            val chipTxt = when {
                                isSel && darkMode -> Color(0xFF211918)
                                isSel -> CraftPalette.LightInk
                                else -> MaterialTheme.colorScheme.onSurface
                            }
                            Box(
                                modifier = Modifier
                                    .craftCardChrome(
                                        dark = darkMode,
                                        corner = 999.dp,
                                        bg = chipBg,
                                        borderWidth = 1.8.dp,
                                        shadowOffset = if (isSel) 2.5.dp else 1.5.dp
                                    )
                                    .clickable { selectedCategory = cat }
                                    .padding(horizontal = 14.dp, vertical = 7.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = if (cat == "Темы") "✦ Темы" else cat,
                                    fontSize = 13.sp,
                                    fontWeight = if (isSel) FontWeight.Black else FontWeight.Bold,
                                    color = chipTxt,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }
                    }

                    if (selectedCategory == "Темы") {
                        if (themes.isEmpty()) {
                            Box(
                                modifier = Modifier.fillMaxSize(),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "Раздел «Темы» пока пуст",
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = Color(0xFF6B7280)
                                )
                            }
                        } else {
                            ThemesScreen(
                                themes = themes,
                                selectedThemeId = selectedThemeId,
                                startedMap = startedMap,
                                seenIds = seenIds,
                                onSelectTheme = { selectedThemeId = it },
                                onBackToThemes = { selectedThemeId = null },
                                onOpen = ::openEntry
                            )
                        }
                    } else {
                        // Compact promo banner leading to "Ежедневно" when today's daily isn't completed yet
                        val todayDateKey = remember {
                            val c = Calendar.getInstance()
                            String.format(
                                java.util.Locale.US,
                                "%04d-%02d-%02d",
                                c.get(Calendar.YEAR),
                                c.get(Calendar.MONTH) + 1,
                                c.get(Calendar.DAY_OF_MONTH)
                            )
                        }
                        val todayDailyArt = remember(daily, todayDateKey) {
                            daily.firstOrNull { it.dateKey == todayDateKey } ?: daily.firstOrNull()
                        }
                        val todayDailyDone = todayDailyArt != null && startedMap[todayDailyArt.id] == true
                        if (todayDailyArt != null && !todayDailyDone) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 2.dp)
                                    .craftCardChrome(
                                        dark = darkMode,
                                        corner = 16.dp,
                                        bg = if (darkMode) CraftPalette.DarkWell else CraftPalette.Honey.copy(alpha = 0.55f),
                                        borderWidth = 1.6.dp,
                                        shadowOffset = 2.dp
                                    )
                                    .clickable { selectedTab = 1 }
                                    .padding(horizontal = 12.dp, vertical = 9.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Text("🎁", fontSize = 18.sp)
                                        Column {
                                            Text(
                                                text = "Картинка дня — награда за сегодня!",
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.Black,
                                                color = if (darkMode) Color(0xFFFFF3E6) else CraftPalette.LightInk,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = "+1 💣 Бомба  •  +1 ✨ Палочка  •  +1 🔍 Лупа",
                                                fontSize = 10.5.sp,
                                                fontWeight = FontWeight.ExtraBold,
                                                color = CraftPalette.Berry,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                    Surface(
                                        shape = RoundedCornerShape(999.dp),
                                        color = CraftPalette.Berry
                                    ) {
                                        Text(
                                            text = "Открыть ▸",
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Black,
                                            color = if (darkMode) Color(0xFF1D1514) else Color.White,
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                        )
                                    }
                                }
                            }
                            Spacer(Modifier.height(4.dp))
                        }

                        // Sort in-progress artworks (0% < pct < 100%) to the very top of Library!
                        val filtered = remember(library, selectedCategory, startedMap, progressPctMap) {
                            val base = if (selectedCategory == "Все") library else library.filter { it.category == selectedCategory }
                            val inProgress = ArrayList<ArtEntry>()
                            val others = ArrayList<ArtEntry>()
                            for (item in base) {
                                val isDone = startedMap[item.id] == true
                                val pct = progressPctMap[item.id] ?: 0
                                val isStartedUnfinished = !isDone && (pct in 1..99 || startedMap[item.id] == false)
                                if (isStartedUnfinished) inProgress.add(item) else others.add(item)
                            }
                            inProgress + others
                        }
                        ArtGrid(
                            itemsList = filtered,
                            repo = repo,
                            startedMap = startedMap,
                            progressPctMap = progressPctMap,
                            seenIds = seenIds,
                            onOpen = ::openEntry
                        )
                    }
                }
                1 -> {
                    DailyScreen(daily, repo, startedMap, progressPctMap, seenIds = seenIds, onOpen = ::openEntry)
                }
                2 -> {
                    CreateStudioScreen(
                        onCreated = { decoded ->
                            activeArt = decoded
                            scope.launch(Dispatchers.IO) {
                                repo.saveCustomArt(decoded.entry)
                                val updated = repo.loadCustomArts()
                                withContext(Dispatchers.Main) { customArts = updated }
                            }
                        }
                    )
                }
                3 -> {
                    MyWorksScreen(
                        allKnown = (library + daily + themes.flatMap { it.items }).distinctBy { it.id },
                        customArts = customArts,
                        repo = repo,
                        startedMap = startedMap,
                        progressPctMap = progressPctMap,
                        playerName = playerName,
                        playerNumber = playerNumber,
                        playerTitle = playerTitle,
                        selectedFrame = selectedFrame,
                        favoriteIds = favoriteIds,
                        onToggleFavorite = { id -> favoriteIds = repo.toggleFavorite(id) },
                        googleEmail = googleEmail,
                        authBusy = authBusy,
                        onEditProfile = { showProfileDialog = true },
                        onGoogleSignIn = {
                            if (!authBusy) {
                                authBusy = true
                                scope.launch {
                                    try {
                                        val res = GoogleAuthHelper.signIn(context)
                                        res.onSuccess { user ->
                                            val authRes = repo.authWithGoogle(user.idToken, user.displayName)
                                            authRes.onSuccess { (email, num, restored) ->
                                                PixelPreviewCache.clearAll()
                                                googleEmail = email
                                                playerNumber = num
                                                playerName = repo.getPlayerName()
                                                playerTitle = repo.getPlayerTitle()
                                                selectedFrame = repo.getSelectedFrame()
                                                streak = repo.getDailyStreak()
                                                streakLitToday = repo.isTodayActive()
                                                startedMap = repo.getStartedMap()
                                                progressPctMap = repo.getProgressPctMap()
                                                customArts = withContext(Dispatchers.IO) { repo.loadCustomArts() }
                                                scope.launch { repo.syncToCloud() }
                                                Toast.makeText(
                                                    context,
                                                    if (restored) "Вход выполнен, прогресс объединён ✓" else "Вход выполнен: $email",
                                                    Toast.LENGTH_SHORT
                                                ).show()
                                            }.onFailure { err ->
                                                Toast.makeText(context, "Ошибка сервера: ${err.message}", Toast.LENGTH_LONG).show()
                                            }
                                        }.onFailure { err ->
                                            Toast.makeText(context, err.localizedMessage ?: "Google вход отменён", Toast.LENGTH_SHORT).show()
                                        }
                                    } finally {
                                        authBusy = false
                                    }
                                }
                            }
                        },
                        onSyncNow = {
                            if (!authBusy) {
                                authBusy = true
                                scope.launch {
                                    try {
                                        val syncRes = repo.syncToCloudWithReason()
                                        syncRes.onSuccess {
                                            Toast.makeText(context, "Прогресс сохранён в облако ✓", Toast.LENGTH_SHORT).show()
                                        }.onFailure { err ->
                                            Toast.makeText(context, err.message ?: "Не удалось сохранить", Toast.LENGTH_LONG).show()
                                        }
                                    } finally {
                                        authBusy = false
                                    }
                                }
                            }
                        },
                        onGoogleSignOut = {
                            if (!authBusy) {
                                authBusy = true
                                scope.launch {
                                    try {
                                        // Save current progress to cloud before disconnecting, keep all local progress intact
                                        kotlinx.coroutines.withTimeoutOrNull(4_000L) {
                                            repo.syncToCloud()
                                        }
                                    } finally {
                                        repo.signOutGoogle()
                                        googleEmail = null
                                        authBusy = false
                                        Toast.makeText(context, "Вышли из Google (локальный прогресс сохранён)", Toast.LENGTH_SHORT).show()
                                    }
                                }
                            }
                        },
                        streak = streak,
                        achCollapsed = achCollapsed,
                        onToggleAch = {
                            achCollapsed = !achCollapsed
                            repo.setAchCollapsed(achCollapsed)
                        },
                        onClearCompleted = {
                            scope.launch(Dispatchers.IO) {
                                val removed = repo.clearCompleted()
                                val updatedMap = repo.getStartedMap()
                                val updatedPct = repo.getProgressPctMap()
                                withContext(Dispatchers.Main) {
                                    startedMap = updatedMap
                                    progressPctMap = updatedPct
                                    Toast.makeText(
                                        context,
                                        if (removed > 0) "Очищено работ: $removed" else "Завершённых работ нет",
                                        Toast.LENGTH_SHORT
                                    ).show()
                                }
                            }
                        },
                        onDeleteCustom = { id ->
                            customArts = customArts.filter { it.id != id }
                            scope.launch(Dispatchers.IO) {
                                repo.deleteCustomArt(id)
                                val updatedMap = repo.getStartedMap()
                                val updatedPct = repo.getProgressPctMap()
                                withContext(Dispatchers.Main) {
                                    startedMap = updatedMap
                                    progressPctMap = updatedPct
                                }
                            }
                        },
                        onDeleteProgress = { id ->
                            startedMap = startedMap.filterKeys { it != id }
                            progressPctMap = progressPctMap.filterKeys { it != id }
                            scope.launch(Dispatchers.IO) {
                                repo.deleteProgress(id)
                                val updatedMap = repo.getStartedMap()
                                val updatedPct = repo.getProgressPctMap()
                                withContext(Dispatchers.Main) {
                                    startedMap = updatedMap
                                    progressPctMap = updatedPct
                                }
                            }
                        },
                        onOpen = ::openEntry
                    )
                }
            }
        }
    }

    if (showSettings) {
        Dialog(onDismissRequest = { showSettings = false }) {
            Surface(shape = RoundedCornerShape(24.dp), color = MaterialTheme.colorScheme.surface, shadowElevation = 10.dp) {
                Column(
                    modifier = Modifier
                        .verticalScroll(rememberScrollState())
                        .padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text("Настройки игры", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    SettingSwitchRow("Звуковые эффекты", settings.sound) { v ->
                        settings = settings.copy(sound = v)
                        repo.saveSettings(settings)
                    }
                    SettingSwitchRow("Фоновая музыка", settings.musicEnabled) { v ->
                        settings = settings.copy(musicEnabled = v)
                        repo.saveSettings(settings)
                        PixelSoundEngine.configureMusic(v, settings.musicTrack)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        val tracks = listOf(1 to "Lo-Fi", 2 to "Пианино", 3 to "Релакс")
                        for ((tid, tLabel) in tracks) {
                            val sel = settings.musicEnabled && settings.musicTrack == tid
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = if (sel) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant,
                                modifier = Modifier
                                    .weight(1f)
                                    .clickable {
                                        settings = settings.copy(musicEnabled = true, musicTrack = tid)
                                        repo.saveSettings(settings)
                                        PixelSoundEngine.configureMusic(true, tid)
                                    }
                            ) {
                                Text(
                                    text = tLabel,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (sel) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    softWrap = false,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.padding(vertical = 8.dp, horizontal = 4.dp)
                                )
                            }
                        }
                    }
                    SettingSwitchRow("Виброотклик", settings.haptics) { v ->
                        settings = settings.copy(haptics = v)
                        repo.saveSettings(settings)
                    }
                    SettingSwitchRow("Авто-переключение цвета", settings.autoNext) { v ->
                        settings = settings.copy(autoNext = v)
                        repo.saveSettings(settings)
                    }
                    SettingSwitchRow("Тёмная тема", darkMode) { v ->
                        darkMode = v
                        repo.setDarkMode(v)
                    }
                    // Compact 1-row color palette selector (opens clean mini picker on tap)
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        border = BorderStroke(1.2.dp, CraftPalette.ink(darkMode).copy(alpha = 0.28f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { showColorPicker = true }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "Цвет оформления",
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(7.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(18.dp)
                                        .clip(CircleShape)
                                        .background(CraftPalette.Berry)
                                        .border(1.5.dp, CraftPalette.ink(darkMode), CircleShape)
                                )
                                Text(
                                    text = CraftPalette.hueLabel(settings.accentHue),
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = "▸",
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                    val curSeasonLabel = when (curMonth) {
                        12, 1, 2 -> "Зима ❄️"
                        3, 4, 5 -> "Весна 🌸"
                        6, 7, 8 -> "Лето ☀️"
                        else -> "Осень 🍁"
                    }
                    SettingSwitchRow("Сезонный эффект ($curSeasonLabel)", settings.seasonalEffect) { v ->
                        settings = settings.copy(seasonalEffect = v)
                        repo.saveSettings(settings)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                        val seasonChips = listOf(
                            Triple("❄️ Зима", curMonth in listOf(12, 1, 2), true),
                            Triple("🌸 Весна", curMonth in listOf(3, 4, 5), false),
                            Triple("☀️ Лето", curMonth in listOf(6, 7, 8), false),
                            Triple("🍁 Осень", curMonth in listOf(9, 10, 11), false)
                        )
                        for ((sLbl, isCurrent, _) in seasonChips) {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = if (isCurrent && settings.seasonalEffect) {
                                    if (darkMode) CraftPalette.Berry else CraftPalette.Honey
                                } else MaterialTheme.colorScheme.surfaceVariant,
                                modifier = Modifier.weight(1f)
                            ) {
                                Text(
                                    text = sLbl,
                                    fontSize = 10.sp,
                                    fontWeight = if (isCurrent) FontWeight.Black else FontWeight.SemiBold,
                                    color = if (isCurrent && settings.seasonalEffect) {
                                        if (darkMode) Color(0xFF211918) else CraftPalette.LightInk
                                    } else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = if (isCurrent) 0.9f else 0.45f),
                                    maxLines = 1,
                                    softWrap = false,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.padding(vertical = 6.dp, horizontal = 2.dp)
                                )
                            }
                        }
                    }
                    SettingSwitchRow("Напоминание о серии", reminderEnabled) { v ->
                        if (v) {
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                notifPermLauncher.launch(android.Manifest.permission.POST_NOTIFICATIONS)
                            } else {
                                reminderEnabled = true
                                repo.setReminderEnabled(true)
                                StreakReminderScheduler.ensureChannel(context)
                                StreakReminderScheduler.scheduleDaily(context, true)
                                Toast.makeText(context, "Напоминание в 20:00 включено ✓", Toast.LENGTH_SHORT).show()
                            }
                        } else {
                            reminderEnabled = false
                            repo.setReminderEnabled(false)
                            StreakReminderScheduler.scheduleDaily(context, false)
                        }
                    }
                    OutlinedButton(
                        onClick = {
                            if (!checkingUpdate) {
                                checkingUpdate = true
                                scope.launch {
                                    try {
                                        when (val upd = AppUpdater.checkForUpdate(context)) {
                                            is UpdateCheckResult.Available -> {
                                                showSettings = false
                                                updateInfo = upd.info
                                            }
                                            is UpdateCheckResult.UpToDate -> {
                                                Toast.makeText(
                                                    context,
                                                    "У вас последняя версия ($currentVersion)",
                                                    Toast.LENGTH_SHORT
                                                ).show()
                                            }
                                            is UpdateCheckResult.Error -> {
                                                Toast.makeText(context, upd.message, Toast.LENGTH_SHORT).show()
                                            }
                                        }
                                    } finally {
                                        checkingUpdate = false
                                    }
                                }
                            }
                        },
                        enabled = !checkingUpdate,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        if (checkingUpdate) {
                            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                            Spacer(Modifier.width(8.dp))
                            Text("Проверка обновлений...", fontSize = 13.sp)
                        } else {
                            Text("Проверить обновления (v$currentVersion)", fontSize = 13.sp)
                        }
                    }
                    Button(onClick = { showSettings = false }, modifier = Modifier.fillMaxWidth()) {
                        Text("Закрыть")
                    }
                }
            }
        }
    }

    if (showColorPicker) {
        var draftHue by remember { mutableIntStateOf(settings.accentHue) }
        val sliderHue = if (draftHue < 0) 347 else draftHue
        val previewAccent = CraftPalette.accentFor(draftHue)
        val previewCompanion = CraftPalette.companionFor(draftHue)
        val previewBg = if (darkMode) CraftPalette.darkBgFor(draftHue) else CraftPalette.lightBgFor(draftHue)
        val previewCard = if (darkMode) CraftPalette.darkCardFor(draftHue) else CraftPalette.LightCard
        val previewInk = if (darkMode) CraftPalette.darkInkFor(draftHue) else CraftPalette.lightInkFor(draftHue)

        fun commitHue(newHue: Int) {
            draftHue = newHue
            if (settings.accentHue != newHue) {
                settings = settings.copy(accentHue = newHue)
                CraftPalette.accentHue = newHue
                repo.saveSettings(settings)
            }
        }

        val presets = remember {
            listOf(
                Triple(-1, "Клубника", Color(0xFFFF6B8B)),
                Triple(152, "Матча", Color(0xFF5CC99B)),
                Triple(265, "Лаванда", Color(0xFFB48DF2)),
                Triple(205, "Небо", Color(0xFF6BB4F5)),
                Triple(26, "Персик", Color(0xFFFFA06B)),
                Triple(325, "Ягода", Color(0xFFE85D9E))
            )
        }
        val rainbowBrush = remember {
            Brush.horizontalGradient(
                listOf(
                    Color.hsl(0f, 0.85f, 0.65f),
                    Color.hsl(45f, 0.85f, 0.65f),
                    Color.hsl(95f, 0.72f, 0.60f),
                    Color.hsl(150f, 0.68f, 0.56f),
                    Color.hsl(200f, 0.80f, 0.62f),
                    Color.hsl(250f, 0.80f, 0.68f),
                    Color.hsl(300f, 0.75f, 0.66f),
                    Color.hsl(345f, 0.85f, 0.65f),
                    Color.hsl(360f, 0.85f, 0.65f)
                )
            )
        }
        Dialog(onDismissRequest = {
            commitHue(draftHue)
            showColorPicker = false
        }) {
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(2.dp, previewInk),
                shadowElevation = 12.dp
            ) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "Цвет оформления",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Black,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "Сбросить",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = previewAccent,
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { commitHue(-1) }
                                .padding(horizontal = 6.dp, vertical = 4.dp)
                        )
                    }

                    // 6 quick presets
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        for ((pHue, _, pColor) in presets) {
                            val selected = draftHue == pHue
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .size(38.dp)
                                    .clip(CircleShape)
                                    .background(pColor)
                                    .border(
                                        width = if (selected) 3.dp else 1.8.dp,
                                        color = if (selected) previewInk else previewInk.copy(alpha = 0.45f),
                                        shape = CircleShape
                                    )
                                    .clickable { commitHue(pHue) }
                            ) {
                                if (selected) {
                                    Text(
                                        text = "✓",
                                        fontSize = 15.sp,
                                        fontWeight = FontWeight.Black,
                                        color = Color.White
                                    )
                                }
                            }
                        }
                    }

                    // Full-spectrum smooth hue slider (updates local preview at 60fps, commits on release)
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "Любой оттенок",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = "${CraftPalette.hueLabel(draftHue)} (${sliderHue}°)",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(14.dp)
                                    .clip(CircleShape)
                                    .background(rainbowBrush)
                                    .border(1.5.dp, previewInk.copy(alpha = 0.6f), CircleShape)
                            )
                            Slider(
                                value = sliderHue.toFloat(),
                                onValueChange = { v ->
                                    draftHue = v.toInt().coerceIn(0, 359)
                                },
                                onValueChangeFinished = {
                                    commitHue(draftHue)
                                },
                                valueRange = 0f..359f,
                                colors = androidx.compose.material3.SliderDefaults.colors(
                                    thumbColor = Color.White,
                                    activeTrackColor = Color.Transparent,
                                    inactiveTrackColor = Color.Transparent
                                ),
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }

                    // Live harmony preview strip (updates instantly while sliding)
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = previewBg,
                        border = BorderStroke(1.dp, previewInk.copy(alpha = 0.28f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "Холст всегда белый",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = previewInk.copy(alpha = 0.8f)
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                val dots = listOf(previewBg, previewCard, previewAccent, previewCompanion)
                                for (c in dots) {
                                    Box(
                                        modifier = Modifier
                                            .size(16.dp)
                                            .clip(CircleShape)
                                            .background(c)
                                            .border(1.2.dp, previewInk, CircleShape)
                                    )
                                }
                            }
                        }
                    }

                    Button(
                        onClick = {
                            commitHue(draftHue)
                            showColorPicker = false
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = previewAccent,
                            contentColor = if (!darkMode && draftHue in 42..85) Color(0xFF2C221E) else if (darkMode) Color(0xFF1D1514) else Color.White
                        ),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Готово")
                    }
                }
            }
        }
    }

    miniMenuEntry?.let { entry ->
        Dialog(onDismissRequest = { miniMenuEntry = null }) {
            val dlgBg = CraftPalette.card(darkMode)
            val dlgTitleCol = if (darkMode) Color(0xFFFFF3E6) else CraftPalette.LightInk
            val dlgPreviewBg = CraftPalette.well(darkMode)
            val dlgAccent = CraftPalette.Berry
            val dlgAccentInk = if (darkMode) Color(0xFF1D1514) else Color.White
            val dlgBorder = if (darkMode) CraftPalette.Berry.copy(alpha = 0.72f) else CraftPalette.LightInk
            Surface(
                shape = RoundedCornerShape(26.dp),
                color = dlgBg,
                border = BorderStroke(2.dp, dlgBorder),
                shadowElevation = 16.dp
            ) {
                Column(
                    modifier = Modifier.padding(22.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    val bmp by produceState<ImageBitmap?>(initialValue = PixelPreviewCache.getCachedPreview(entry.id, true), entry.id) {
                        value = withContext(Dispatchers.Default) { PixelPreviewCache.getOrBuildPreview(entry, true) }
                    }
                    Surface(
                        color = CraftPalette.Mint.copy(alpha = if (darkMode) 0.22f else 0.16f),
                        shape = RoundedCornerShape(999.dp),
                        border = BorderStroke(1.dp, CraftPalette.Mint.copy(alpha = 0.55f))
                    ) {
                        Text(
                            text = "✓ РАСКРАШЕНО",
                            color = if (darkMode) Color(0xFF7CE0B6) else Color(0xFF0F766E),
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Black,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 3.dp)
                        )
                    }
                    Spacer(Modifier.height(10.dp))
                    Box(
                        modifier = Modifier
                            .size(168.dp)
                            .clip(RoundedCornerShape(20.dp))
                            .background(dlgPreviewBg)
                            .border(1.8.dp, CraftPalette.ink(darkMode).copy(alpha = 0.35f), RoundedCornerShape(20.dp))
                            .padding(10.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        bmp?.let {
                            Image(
                                bitmap = it,
                                contentDescription = entry.title,
                                filterQuality = FilterQuality.None,
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                    Text(
                        entry.title,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Black,
                        color = dlgTitleCol
                    )
                    Spacer(Modifier.height(16.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                        OutlinedButton(
                            onClick = {
                                scope.launch {
                                    val decoded = withContext(Dispatchers.Default) {
                                        PixelPreviewCache.getOrDecode(entry)
                                    }
                                    val ok = repo.savePngToGallery(decoded)
                                    miniMenuEntry = null
                                    Toast.makeText(
                                        context,
                                        if (ok) "Сохранено в Галерею" else "Ошибка сохранения",
                                        Toast.LENGTH_SHORT
                                    ).show()
                                }
                            },
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.5.dp, CraftPalette.ink(darkMode).copy(alpha = 0.45f)),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 10.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Image(
                                bitmap = ImageBitmap.imageResource(R.drawable.icon_save),
                                contentDescription = null,
                                filterQuality = FilterQuality.None,
                                modifier = Modifier.size(15.dp)
                            )
                            Spacer(Modifier.width(5.dp))
                            Text("Сохранить", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = dlgTitleCol, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
                        }
                        Button(
                            onClick = {
                                miniMenuEntry = null
                                repo.deleteProgress(entry.id)
                                PixelPreviewCache.invalidatePreview(entry.id)
                                startedMap = repo.getStartedMap()
                                progressPctMap = repo.getProgressPctMap()
                                scope.launch {
                                    val decoded = withContext(Dispatchers.Default) {
                                        PixelPreviewCache.getOrDecode(entry)
                                    }
                                    activeArt = decoded
                                }
                            },
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = dlgAccent, contentColor = dlgAccentInk),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 10.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Image(
                                bitmap = ImageBitmap.imageResource(R.drawable.icon_restart),
                                contentDescription = null,
                                filterQuality = FilterQuality.None,
                                modifier = Modifier.size(15.dp)
                            )
                            Spacer(Modifier.width(5.dp))
                            Text("Повторить", fontSize = 12.sp, fontWeight = FontWeight.Black, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        }
    }

    activeArt?.let { current ->
        PixelCanvasScreen(
            art = current,
            repo = repo,
            settings = settings,
            darkMode = darkMode,
            onSettingsChange = { updated ->
                settings = updated
                repo.saveSettings(updated)
            },
            onBack = {
                activeArt = null
                startedMap = repo.getStartedMap()
                progressPctMap = repo.getProgressPctMap()
                streak = repo.getDailyStreak()
                streakLitToday = repo.isTodayActive()
                scope.launch {
                    customArts = withContext(Dispatchers.IO) { repo.loadCustomArts() }
                }
            },
            onCompleted = {
                repo.recordDailyActivity()
                streak = repo.getDailyStreak()
                streakLitToday = repo.isTodayActive()
                startedMap = repo.getStartedMap()
                progressPctMap = repo.getProgressPctMap()
                if (googleEmail != null) {
                    scope.launch { repo.syncToCloud() }
                }
            }
        )
    }

    if (showProfileDialog) {
        var draftName by remember(playerName) { mutableStateOf(playerName) }
        Dialog(onDismissRequest = { showProfileDialog = false }) {
            Surface(shape = RoundedCornerShape(24.dp), color = MaterialTheme.colorScheme.surface, shadowElevation = 10.dp) {
                Column(modifier = Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("Профиль игрока", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    Text("Игрок №$playerNumber", fontSize = 13.sp, color = Color(0xFF7C3AED), fontWeight = FontWeight.Bold)
                    OutlinedTextField(
                        value = draftName,
                        onValueChange = { draftName = it },
                        label = { Text("Имя игрока") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    val curStats = remember(startedMap, streak) {
                        repo.computePlayerStats(startedMap.values.count { it }, streak)
                    }
                    Text("Рамка аватарки (Ур. ${curStats.level})", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    val frameRows = listOf(
                        listOf(Triple(0, "Лаванда", 1), Triple(1, "🌸 Сакура", 1), Triple(5, "🐱 Ушки", 1)),
                        listOf(Triple(2, "🌼 Цветы", 2), Triple(7, "❄ Снежинки", 2), Triple(3, "🚗 Машинка", 3)),
                        listOf(Triple(6, "👑 Корона", 4), Triple(4, "⭐ Звёзды", 5))
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                        for (rowItems in frameRows) {
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                                for ((fIdx, fName, reqLvl) in rowItems) {
                                    val unlocked = curStats.level >= reqLvl
                                    val active = selectedFrame == fIdx
                                    Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        color = if (active) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
                                        modifier = Modifier
                                            .weight(1f)
                                            .border(
                                                width = if (active) 2.dp else 0.dp,
                                                color = if (active) MaterialTheme.colorScheme.primary else Color.Transparent,
                                                shape = RoundedCornerShape(12.dp)
                                            )
                                            .clickable {
                                                if (unlocked) {
                                                    selectedFrame = fIdx
                                                    repo.setSelectedFrame(fIdx)
                                                } else {
                                                    Toast.makeText(context, "Откроется на $reqLvl уровне", Toast.LENGTH_SHORT).show()
                                                }
                                            }
                                    ) {
                                        Column(
                                            modifier = Modifier.padding(vertical = 7.dp, horizontal = 3.dp),
                                            horizontalAlignment = Alignment.CenterHorizontally
                                        ) {
                                            Text(if (unlocked) fName else "🔒 Ур. $reqLvl", fontSize = 10.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                                        }
                                    }
                                }
                            }
                        }
                    }
                    Text("Титул профиля", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    val titlesPool = listOf("", "Ночной художник", "Мастер пикселей", "Кошатник", "Ловец цвета", "Звёздный творец")
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(titlesPool) { t ->
                            val active = playerTitle == t
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant,
                                modifier = Modifier.clickable {
                                    playerTitle = t
                                    repo.setPlayerTitle(t)
                                }
                            ) {
                                Text(
                                    text = t.ifBlank { "Без титула" },
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (active) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    softWrap = false,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                )
                            }
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                        OutlinedButton(onClick = { showProfileDialog = false }, modifier = Modifier.weight(1f)) {
                            Text("Отмена")
                        }
                        Button(
                            onClick = {
                                repo.setPlayerName(draftName)
                                playerName = repo.getPlayerName()
                                showProfileDialog = false
                                if (googleEmail != null) {
                                    scope.launch { repo.syncToCloud() }
                                }
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Сохранить")
                        }
                    }
                }
            }
        }
    }

    updateInfo?.let { info ->
        Dialog(onDismissRequest = { if (updateProgress < 0f) updateInfo = null }) {
            Surface(shape = RoundedCornerShape(24.dp), color = MaterialTheme.colorScheme.surface, shadowElevation = 10.dp) {
                Column(modifier = Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("Доступно обновление v${info.versionName}", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    if (info.notes.isNotBlank()) {
                        Text(info.notes, fontSize = 13.sp, color = Color(0xFF4B5563))
                    }
                    if (updateProgress >= 0f) {
                        LinearProgressIndicator(
                            progress = { updateProgress },
                            modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(999.dp))
                        )
                        Text("Загрузка: ${(updateProgress * 100).toInt()}%", fontSize = 12.sp, color = Color(0xFF7C3AED), fontWeight = FontWeight.Bold)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                        if (updateProgress < 0f) {
                            OutlinedButton(onClick = { updateInfo = null }, modifier = Modifier.weight(1f)) {
                                Text("Позже")
                            }
                        }
                        Button(
                            onClick = {
                                if (updateProgress < 0f) {
                                    updateProgress = 0f
                                    scope.launch {
                                        val file = AppUpdater.downloadApk(context, info.apkUrl) { p ->
                                            updateProgress = p
                                        }
                                        updateProgress = -1f
                                        if (file != null) {
                                            val launched = AppUpdater.installApk(context, file)
                                            if (!launched) {
                                                Toast.makeText(
                                                    context,
                                                    "Разрешите установку и нажмите «Обновить» ещё раз",
                                                    Toast.LENGTH_LONG
                                                ).show()
                                            } else {
                                                updateInfo = null
                                            }
                                        } else {
                                            Toast.makeText(context, "Ошибка загрузки обновления", Toast.LENGTH_SHORT).show()
                                        }
                                    }
                                }
                            },
                            enabled = updateProgress < 0f,
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF7C3AED)),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(if (updateProgress < 0f) "Обновить" else "Загрузка...")
                        }
                    }
                }
            }
        }
    }

    if (settings.seasonalEffect && isWinterMonth && !isPreloading && activeArt == null && !showSettings && !showColorPicker) {
        WinterSnowOverlay(
            darkMode = darkMode,
            dockBounds = dockBounds
        )
    }

    AnimatedVisibility(
        visible = isPreloading,
        exit = fadeOut(tween(320))
    ) {
        PixelSplashOverlay()
    }
    }
    }
}

@Composable
private fun PixelSplashOverlay() {
    val pulse = rememberInfiniteTransition(label = "splashPulse")
    val logoScale by pulse.animateFloat(
        initialValue = 0.97f,
        targetValue = 1.03f,
        animationSpec = infiniteRepeatable(tween(900), RepeatMode.Reverse),
        label = "logoScale"
    )
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(Color(0xFFFAF8FF), Color(0xFFF3EEFF)))),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val accents = listOf(
                Color(0x227C3AED), Color(0x22EC4899), Color(0x22FACC15),
                Color(0x2210B981), Color(0x2238BDF8)
            )
            val spots = listOf(
                0.12f to 0.14f, 0.84f to 0.18f, 0.20f to 0.34f, 0.80f to 0.40f,
                0.14f to 0.72f, 0.86f to 0.76f, 0.28f to 0.88f, 0.72f to 0.86f
            )
            spots.forEachIndexed { idx, (fx, fy) ->
                val sz = (18 + (idx % 3) * 8).dp.toPx()
                drawRoundRect(
                    color = accents[idx % accents.size],
                    topLeft = androidx.compose.ui.geometry.Offset(size.width * fx, size.height * fy),
                    size = androidx.compose.ui.geometry.Size(sz, sz),
                    cornerRadius = CornerRadius(6.dp.toPx(), 6.dp.toPx())
                )
            }
        }

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(28.dp),
                shadowElevation = 10.dp,
                color = Color.White,
                modifier = Modifier.size((108 * logoScale).dp)
            ) {
                Image(
                    bitmap = ImageBitmap.imageResource(R.drawable.brand_logo),
                    contentDescription = "Pixel Art",
                    contentScale = ContentScale.Crop,
                    filterQuality = FilterQuality.None,
                    modifier = Modifier.fillMaxSize().padding(6.dp).clip(RoundedCornerShape(22.dp))
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Pixel", fontSize = 30.sp, fontWeight = FontWeight.ExtraBold, color = Color(0xFF7C3AED))
                Text("Art", fontSize = 30.sp, fontWeight = FontWeight.ExtraBold, color = Color(0xFFEC4899))
            }
        }
    }
}

private data class Tuple4<A, B, C, D>(val first: A, val second: B, val third: C, val fourth: D)

@Composable
private fun ThemesScreen(
    themes: List<ThemeCollection>,
    selectedThemeId: String?,
    startedMap: Map<String, Boolean>,
    seenIds: Set<String> = emptySet(),
    onSelectTheme: (String) -> Unit,
    onBackToThemes: () -> Unit,
    onOpen: (ArtEntry) -> Unit
) {
    val activeTheme = themes.find { it.id == selectedThemeId }
    if (activeTheme != null) {
        Column(modifier = Modifier.fillMaxSize()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = Color.White,
                    shadowElevation = 2.dp,
                    modifier = Modifier.clickable(onClick = onBackToThemes)
                ) {
                    Text(
                        text = "‹ Все темы",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFF7C3AED),
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp)
                    )
                }
                Text(
                    text = activeTheme.subtitle,
                    fontSize = 13.sp,
                    color = Color(0xFF6B7280),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            // Chain progression in Themes: first 2 artworks unlocked; 3rd unlocks when 2nd is 100%, 4th when 3rd is 100%, etc.
            val lockedThemeIds = remember(activeTheme.items, startedMap) {
                val locked = HashSet<String>()
                var unlockedSoFar = true
                activeTheme.items.forEachIndexed { idx, item ->
                    if (idx < 2) {
                        // First 2 artworks are always open
                    } else {
                        val prevDone = startedMap[activeTheme.items[idx - 1].id] == true
                        if (!prevDone || !unlockedSoFar) {
                            unlockedSoFar = false
                            locked.add(item.id)
                        }
                    }
                }
                locked
            }
            ArtGrid(
                itemsList = activeTheme.items,
                startedMap = startedMap,
                seenIds = seenIds,
                lockedIds = lockedThemeIds,
                onOpen = onOpen
            )
        }
        return
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        items(themes, key = { it.id }) { theme ->
            val previewEntry = theme.items.firstOrNull()
            val previewBmp by produceState<ImageBitmap?>(
                initialValue = previewEntry?.let { PixelPreviewCache.getCachedPreview(it.id, true) },
                previewEntry?.id
            ) {
                if (previewEntry != null) {
                    value = withContext(Dispatchers.Default) {
                        PixelPreviewCache.getOrBuildPreview(previewEntry, true)
                    }
                }
            }
            val startCol = runCatching { Color(android.graphics.Color.parseColor(theme.gradientStart)) }
                .getOrDefault(Color(0xFF7C3AED))
            val endCol = runCatching { Color(android.graphics.Color.parseColor(theme.gradientEnd)) }
                .getOrDefault(Color(0xFFA855F7))

            Surface(
                shape = RoundedCornerShape(22.dp),
                shadowElevation = 3.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(132.dp)
                    .clickable { onSelectTheme(theme.id) }
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Brush.linearGradient(listOf(startCol, endCol)))
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(
                        modifier = Modifier.weight(1f).padding(end = 12.dp),
                        verticalArrangement = Arrangement.Center
                    ) {
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = Color.White.copy(alpha = 0.22f)
                        ) {
                            Text(
                                text = "ТЕМА • ${theme.items.size} АРТА",
                                color = Color.White,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.ExtraBold,
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp)
                            )
                        }
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = theme.title,
                            color = Color.White,
                            fontSize = 20.sp,
                            fontWeight = FontWeight.ExtraBold
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = theme.subtitle,
                            color = Color.White.copy(alpha = 0.92f),
                            fontSize = 12.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Box(
                        modifier = Modifier
                            .size(92.dp)
                            .clip(RoundedCornerShape(18.dp))
                            .background(Color.White)
                            .padding(8.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        previewBmp?.let {
                            Image(
                                bitmap = it,
                                contentDescription = theme.title,
                                filterQuality = FilterQuality.None,
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DailyScreen(
    daily: List<ArtEntry>,
    repo: PixelRepository,
    startedMap: Map<String, Boolean>,
    progressPctMap: Map<String, Int>,
    seenIds: Set<String> = emptySet(),
    onOpen: (ArtEntry) -> Unit
) {
    val cal = remember { Calendar.getInstance() }
    val todayDay = remember { cal.get(Calendar.DAY_OF_MONTH) }
    val todayMonth = remember { cal.get(Calendar.MONTH) + 1 }
    val todayYear = remember { cal.get(Calendar.YEAR) }
    val todayKey = remember { String.format(java.util.Locale.US, "%04d-%02d-%02d", todayYear, todayMonth, todayDay) }
    val monthsRu = remember {
        listOf("Январь", "Февраль", "Март", "Апрель", "Май", "Июнь", "Июль", "Август", "Сентябрь", "Октябрь", "Ноябрь", "Декабрь")
    }

    // Strict deduplication: every daily art appears AT MOST ONCE, sorted newest -> oldest
    data class DailyDatedItem(val art: ArtEntry, val year: Int, val month: Int, val day: Int, val dateKey: String)

    val allItems = remember(daily, todayYear, todayMonth, todayDay) {
        val seenArtIds = HashSet<String>()
        val result = ArrayList<DailyDatedItem>()
        for ((idx, entry) in daily.withIndex()) {
            if (!seenArtIds.add(entry.id)) continue
            val parts = entry.dateKey.split("-")
            val (y, m, d, dk) = if (parts.size == 3) {
                val py = parts[0].toIntOrNull() ?: todayYear
                val pm = parts[1].toIntOrNull()?.coerceIn(1, 12) ?: todayMonth
                val pd = parts[2].toIntOrNull()?.coerceIn(1, 31) ?: (idx + 1)
                listOf(py, pm, pd, entry.dateKey)
            } else {
                val pd = (idx + 1).coerceAtMost(31)
                val genDk = String.format(java.util.Locale.US, "%04d-%02d-%02d", todayYear, todayMonth, pd)
                listOf(todayYear, todayMonth, pd, genDk)
            }
            val yInt = y as Int
            val mInt = m as Int
            val dInt = d as Int
            val dkStr = dk as String
            if (dkStr <= todayKey) {
                result.add(DailyDatedItem(entry, yInt, mInt, dInt, dkStr))
            }
        }
        result.sortByDescending { it.dateKey }
        result
    }

    val todayItem = remember(allItems, todayKey) {
        allItems.firstOrNull { it.dateKey == todayKey } ?: allItems.firstOrNull()
    }
    val archiveByMonth = remember(allItems, todayItem) {
        val rest = if (todayItem != null) allItems.filter { it.art.id != todayItem.art.id } else allItems
        rest.groupBy { it.year to it.month }
            .entries
            .sortedByDescending { it.key.first * 100 + it.key.second }
    }
    val collapsedMonths = remember { mutableStateMapOf<String, Boolean>() }

    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val cardBg = CraftPalette.card(isDark)
    val cardBorder = CraftPalette.ink(isDark)
    val accentPurple = CraftPalette.Berry
    val accentPurpleDark = CraftPalette.Berry
    val artInnerBg = CraftPalette.well(isDark)
    val badgeBg = if (isDark) Color(0xFF4A2B31) else CraftPalette.Honey
    val badgeText = if (isDark) Color(0xFFFFE4EA) else CraftPalette.LightInk

    androidx.compose.foundation.lazy.LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 92.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Hero "Сегодня" Card matching reference layout
        todayItem?.let { hero ->
            item(key = "daily_hero_${hero.art.id}") {
                val art = hero.art
                val done = startedMap[art.id] == true
                val pct = progressPctMap[art.id] ?: 0
                val bmp by produceState<ImageBitmap?>(
                    initialValue = PixelPreviewCache.getCachedPreview(art.id, done),
                    art.id, done, pct
                ) {
                    value = withContext(Dispatchers.Default) {
                        val filled = if (!done && startedMap.containsKey(art.id)) {
                            repo.loadProgress(art.id, art.cols * art.rows)
                        } else null
                        PixelPreviewCache.getOrBuildPartialPreview(art, filled, done, pct)
                    }
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(end = 3.dp, bottom = 3.dp)
                        .craftCardChrome(isDark, corner = 24.dp, bg = cardBg, borderWidth = 2.dp, shadowOffset = 3.dp)
                        .clickable { onOpen(art) }
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        // Left: Large square preview with diagonal "Сегодня" ribbon & checkmark
                        Box(
                            modifier = Modifier
                                .weight(1.15f)
                                .aspectRatio(1f)
                                .clip(RoundedCornerShape(18.dp))
                                .background(artInnerBg)
                                .border(1.dp, cardBorder, RoundedCornerShape(18.dp))
                        ) {
                            bmp?.let {
                                Image(
                                    bitmap = it,
                                    contentDescription = art.title,
                                    filterQuality = FilterQuality.None,
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .padding(12.dp)
                                )
                            }
                            // Corner ribbon "Сегодня"
                            Box(
                                modifier = Modifier
                                    .align(Alignment.TopStart)
                                    .offset(x = (-24).dp, y = 14.dp)
                                    .rotate(-45f)
                                    .background(badgeBg)
                                    .padding(horizontal = 26.dp, vertical = 3.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "Сегодня",
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = accentPurpleDark,
                                    maxLines = 1
                                )
                            }
                            // Bottom-right checkmark or progress pill
                            if (done) {
                                Surface(
                                    shape = RoundedCornerShape(topStart = 12.dp, bottomEnd = 16.dp),
                                    color = badgeBg,
                                    modifier = Modifier.align(Alignment.BottomEnd)
                                ) {
                                    Text(
                                        text = "✓",
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = Color(0xFF10B981),
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                    )
                                }
                            } else if (pct > 0) {
                                Surface(
                                    shape = RoundedCornerShape(topStart = 12.dp, bottomEnd = 16.dp),
                                    color = badgeBg,
                                    modifier = Modifier.align(Alignment.BottomEnd)
                                ) {
                                    Text(
                                        text = "$pct%",
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = badgeText,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                    )
                                }
                            }
                        }

                        // Right: ✦ МЕСЯЦ ✦  +  Big Day Number  +  Purple CTA Button
                        Column(
                            modifier = Modifier.weight(1f),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text("✦", fontSize = 11.sp, color = Color(0xFFC4B5FD))
                                Text(
                                    text = monthsRu[(hero.month - 1).coerceIn(0, 11)].uppercase(),
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.8f),
                                    maxLines = 1,
                                    softWrap = false
                                )
                                Text("✦", fontSize = 11.sp, color = Color(0xFFC4B5FD))
                            }
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = hero.day.toString(),
                                fontSize = 44.sp,
                                fontWeight = FontWeight.Black,
                                color = accentPurple,
                                lineHeight = 46.sp
                            )
                            Spacer(Modifier.height(6.dp))
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = if (done) CraftPalette.Mint.copy(alpha = 0.20f) else CraftPalette.Berry.copy(alpha = if (isDark) 0.22f else 0.14f),
                                border = BorderStroke(
                                    1.dp,
                                    if (done) CraftPalette.Mint.copy(alpha = 0.5f) else CraftPalette.Berry.copy(alpha = 0.5f)
                                )
                            ) {
                                Text(
                                    text = if (done) "✓ Награда дня получена!" else "🎁 Сегодня: +1 💣 +1 ✨ +1 🔍",
                                    fontSize = 10.5.sp,
                                    fontWeight = FontWeight.Black,
                                    color = if (done) {
                                        if (isDark) Color(0xFF7CE0B6) else Color(0xFF0F766E)
                                    } else CraftPalette.Berry,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                            Spacer(Modifier.height(8.dp))
                            Button(
                                onClick = { onOpen(art) },
                                shape = RoundedCornerShape(999.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = accentPurpleDark,
                                    contentColor = if (isDark) Color(0xFF1D1514) else Color.White
                                ),
                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = if (done) "Готово ✓" else "Раскрасить ✨",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }
                    }
                }
            }
        }

        // Monthly archive sections (2 clean square cards per row)
        for ((ym, itemsInMonth) in archiveByMonth) {
            val (y, m) = ym
            val monthKey = "$y-$m"
            val isCollapsed = collapsedMonths[monthKey] == true
            val monthTitle = if (y == todayYear) monthsRu[(m - 1).coerceIn(0, 11)] else "${monthsRu[(m - 1).coerceIn(0, 11)]} $y"

            item(key = "month_hdr_$monthKey") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { collapsedMonths[monthKey] = !isCollapsed }
                        .padding(vertical = 4.dp, horizontal = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = monthTitle,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        text = if (isCollapsed) "⌄" else "⌃",
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            if (!isCollapsed) {
                val rows = itemsInMonth.chunked(2)
                items(rows.size, key = { rIdx -> "month_${monthKey}_row_$rIdx" }) { rIdx ->
                    val pair = rows[rIdx]
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        for (cell in pair) {
                            val art = cell.art
                            val done = startedMap[art.id] == true
                            val pct = progressPctMap[art.id] ?: 0
                            val bmp by produceState<ImageBitmap?>(
                                initialValue = PixelPreviewCache.getCachedPreview(art.id, done),
                                art.id, done, pct
                            ) {
                                value = withContext(Dispatchers.Default) {
                                    val filled = if (!done && startedMap.containsKey(art.id)) {
                                        repo.loadProgress(art.id, art.cols * art.rows)
                                    } else null
                                    PixelPreviewCache.getOrBuildPartialPreview(art, filled, done, pct)
                                }
                            }
                            Surface(
                                shape = RoundedCornerShape(18.dp),
                                color = artInnerBg,
                                shadowElevation = if (isDark) 1.dp else 3.dp,
                                border = BorderStroke(1.dp, cardBorder),
                                modifier = Modifier
                                    .weight(1f)
                                    .aspectRatio(1f)
                                    .clickable { onOpen(art) }
                            ) {
                                Box(modifier = Modifier.fillMaxSize()) {
                                    bmp?.let {
                                        Image(
                                            bitmap = it,
                                            contentDescription = art.title,
                                            filterQuality = FilterQuality.None,
                                            modifier = Modifier
                                                .fillMaxSize()
                                                .padding(14.dp)
                                        )
                                    }
                                    // Top-left day number pill (e.g. 19, 18, 17...)
                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = badgeBg,
                                        modifier = Modifier
                                            .align(Alignment.TopStart)
                                            .padding(8.dp)
                                    ) {
                                        Text(
                                            text = cell.day.toString(),
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = badgeText,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                        )
                                    }
                                    // Bottom-right checkmark or progress
                                    if (done) {
                                        Surface(
                                            shape = RoundedCornerShape(topStart = 12.dp, bottomEnd = 16.dp),
                                            color = badgeBg,
                                            modifier = Modifier.align(Alignment.BottomEnd)
                                        ) {
                                            Text(
                                                text = "✓",
                                                fontSize = 13.sp,
                                                fontWeight = FontWeight.ExtraBold,
                                                color = Color(0xFF10B981),
                                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp)
                                            )
                                        }
                                    } else if (pct > 0) {
                                        Surface(
                                            shape = RoundedCornerShape(topStart = 12.dp, bottomEnd = 16.dp),
                                            color = badgeBg,
                                            modifier = Modifier.align(Alignment.BottomEnd)
                                        ) {
                                            Text(
                                                text = "$pct%",
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = badgeText,
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                        if (pair.size == 1) {
                            Spacer(modifier = Modifier.weight(1f))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CreateStudioScreen(onCreated: (DecodedArt) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var pickedBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var gridSize by remember { mutableFloatStateOf(48f) }
    var colorCount by remember { mutableFloatStateOf(16f) }
    var removeBg by remember { mutableStateOf(true) }
    var title by remember { mutableStateOf("") }
    var previewArt by remember { mutableStateOf<DecodedArt?>(null) }
    var previewBmp by remember { mutableStateOf<ImageBitmap?>(null) }

    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        if (uri != null) {
            scope.launch(Dispatchers.IO) {
                val bmp = try {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                        val src = ImageDecoder.createSource(context.contentResolver, uri)
                        ImageDecoder.decodeBitmap(src) { decoder, info, _ ->
                            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                            val maxSide = maxOf(info.size.width, info.size.height)
                            if (maxSide > 512) {
                                val scale = 512f / maxSide
                                decoder.setTargetSize(
                                    (info.size.width * scale).roundToInt().coerceAtLeast(1),
                                    (info.size.height * scale).roundToInt().coerceAtLeast(1)
                                )
                            }
                        }
                    } else {
                        @Suppress("DEPRECATION")
                        val raw = MediaStore.Images.Media.getBitmap(context.contentResolver, uri)
                        val maxSide = maxOf(raw.width, raw.height)
                        if (maxSide > 512) {
                            val scale = 512f / maxSide
                            val scaled = Bitmap.createScaledBitmap(
                                raw,
                                (raw.width * scale).roundToInt().coerceAtLeast(1),
                                (raw.height * scale).roundToInt().coerceAtLeast(1),
                                true
                            )
                            if (scaled != raw) raw.recycle()
                            scaled
                        } else {
                            raw
                        }
                    }
                } catch (_: Throwable) {
                    null
                }
                withContext(Dispatchers.Main) {
                    if (bmp != null) {
                        pickedBitmap = bmp
                    } else {
                        Toast.makeText(context, "Не удалось открыть изображение", Toast.LENGTH_SHORT).show()
                    }
                }
            }
        }
    }

    LaunchedEffect(pickedBitmap, gridSize, colorCount, removeBg) {
        val src = pickedBitmap ?: return@LaunchedEffect
        delay(80)
        val (decoded, bmp) = withContext(Dispatchers.Default) {
            val art = PixelQuantizer.bitmapToArt(
                source = src,
                title = title.ifBlank { "Моё фото" },
                targetSize = gridSize.roundToInt(),
                colorCount = colorCount.roundToInt(),
                removeWhiteBg = removeBg
            )
            val b = Bitmap.createBitmap(art.cols, art.rows, Bitmap.Config.ARGB_8888)
            val px = IntArray(art.cols * art.rows) { i ->
                val v = art.grid[i]
                if (v < 0 || v >= art.colors.size) android.graphics.Color.WHITE else art.colors[v]
            }
            b.setPixels(px, 0, art.cols, 0, 0, art.cols, art.rows)
            art to b.asImageBitmap()
        }
        previewArt = decoded
        previewBmp = bmp
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 18.dp, vertical = 14.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Spacer(Modifier.height(6.dp))

        // Clean centered dashed dropzone in muted Craft tones (light & dark aware)
        val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
        val wellBg = CraftPalette.well(isDark)
        val inkCol = CraftPalette.ink(isDark)
        Box(
            modifier = Modifier
                .size(216.dp)
                .craftCardChrome(isDark, corner = 24.dp, bg = wellBg, borderWidth = 2.dp, shadowOffset = 3.dp)
                .clip(RoundedCornerShape(24.dp))
                .clickable { launcher.launch("image/*") },
            contentAlignment = Alignment.Center
        ) {
            Canvas(modifier = Modifier.fillMaxSize().padding(6.dp)) {
                drawRoundRect(
                    color = inkCol.copy(alpha = 0.42f),
                    cornerRadius = CornerRadius(20.dp.toPx(), 20.dp.toPx()),
                    style = Stroke(
                        width = 1.8.dp.toPx(),
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(14f, 10f), 0f)
                    )
                )
            }
            val pb = previewBmp
            if (pb != null) {
                Image(
                    bitmap = pb,
                    contentDescription = "Предпросмотр",
                    filterQuality = FilterQuality.None,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize().padding(14.dp)
                )
            } else {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                    modifier = Modifier.padding(16.dp)
                ) {
                    Text(
                        text = "+",
                        fontSize = 40.sp,
                        fontWeight = FontWeight.Light,
                        color = CraftPalette.Berry
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "Добавить фото",
                        fontSize = 15.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        textAlign = TextAlign.Center
                    )
                }
            }
        }

        Spacer(Modifier.height(18.dp))

        // Muted Craft settings panel below dropzone
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(end = 3.dp, bottom = 3.dp)
                .craftCardChrome(isDark, corner = 24.dp, bg = CraftPalette.card(isDark), borderWidth = 2.dp, shadowOffset = 3.dp)
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text("Выберите детализацию", fontWeight = FontWeight.ExtraBold, fontSize = 15.sp, color = MaterialTheme.colorScheme.onSurface)

                val presets = listOf(
                    "Легко" to 32f,
                    "Средне" to 48f,
                    "Детально" to 80f,
                    "Макс" to 120f
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    for ((label, sz) in presets) {
                        val active = kotlin.math.abs(gridSize - sz) < 4f
                        val pBg = when {
                            active && isDark -> CraftPalette.Berry
                            active -> CraftPalette.Honey
                            else -> wellBg
                        }
                        val pTxt = when {
                            active && isDark -> Color(0xFF211918)
                            active -> CraftPalette.LightInk
                            else -> MaterialTheme.colorScheme.onSurface
                        }
                        val pSub = when {
                            active && isDark -> Color(0xFF3F2A28)
                            active -> CraftPalette.LightMuted
                            else -> MaterialTheme.colorScheme.onSurfaceVariant
                        }
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .craftCardChrome(
                                    dark = isDark,
                                    corner = 14.dp,
                                    bg = pBg,
                                    borderWidth = if (active) 2.dp else 1.4.dp,
                                    shadowOffset = if (active) 2.dp else 0.dp
                                )
                                .clickable { gridSize = sz }
                        ) {
                            Column(
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 10.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Text(
                                    label,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Black,
                                    color = pTxt,
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text("${sz.toInt()}px", fontSize = 10.sp, color = pSub, maxLines = 1, softWrap = false)
                            }
                        }
                    }
                }

                Text("Цветов в палитре: ${colorCount.roundToInt()}", fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                Slider(value = colorCount, onValueChange = { colorCount = it }, valueRange = 4f..32f)

                SettingSwitchRow("Убрать белый фон", removeBg) { removeBg = it }

                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Название (необязательно)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Button(
                    onClick = {
                        previewArt?.let { art ->
                            val finalEntry = art.entry.copy(
                                id = "custom_${System.currentTimeMillis()}",
                                title = title.ifBlank { "Моё фото" }
                            )
                            onCreated(art.copy(entry = finalEntry))
                        }
                    },
                    enabled = previewArt != null,
                    shape = RoundedCornerShape(999.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF7C3AED)),
                    modifier = Modifier.fillMaxWidth().height(50.dp)
                ) {
                    Text("Создать", fontSize = 16.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
private fun MyWorksScreen(
    allKnown: List<ArtEntry>,
    customArts: List<ArtEntry>,
    repo: PixelRepository,
    startedMap: Map<String, Boolean>,
    progressPctMap: Map<String, Int>,
    playerName: String,
    playerNumber: Int,
    playerTitle: String = "",
    selectedFrame: Int = 0,
    favoriteIds: Set<String> = emptySet(),
    onToggleFavorite: (String) -> Unit = {},
    googleEmail: String?,
    authBusy: Boolean,
    onEditProfile: () -> Unit,
    onGoogleSignIn: () -> Unit,
    onSyncNow: () -> Unit,
    onGoogleSignOut: () -> Unit,
    streak: Int,
    achCollapsed: Boolean,
    onToggleAch: () -> Unit,
    onClearCompleted: () -> Unit,
    onDeleteCustom: (String) -> Unit,
    onDeleteProgress: (String) -> Unit,
    onOpen: (ArtEntry) -> Unit
) {
    val completedCount = startedMap.values.count { it }
    val playerStats = remember(completedCount, streak) { repo.computePlayerStats(completedCount, streak) }
    val favArts = remember(allKnown, favoriteIds) { allKnown.filter { favoriteIds.contains(it.id) } }
    val collection = allKnown.filter { startedMap.containsKey(it.id) }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var avatarBmp by remember { mutableStateOf<ImageBitmap?>(null) }

    LaunchedEffect(Unit) {
        avatarBmp = withContext(Dispatchers.IO) { repo.loadAvatar()?.asImageBitmap() }
    }

    val avatarLauncher = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        if (uri != null) {
            scope.launch(Dispatchers.IO) {
                val saved = try {
                    val raw = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                        val src = ImageDecoder.createSource(context.contentResolver, uri)
                        ImageDecoder.decodeBitmap(src) { d, info, _ ->
                            d.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                            val m = maxOf(info.size.width, info.size.height)
                            if (m > 512) {
                                val s = 512f / m
                                d.setTargetSize(
                                    (info.size.width * s).roundToInt().coerceAtLeast(1),
                                    (info.size.height * s).roundToInt().coerceAtLeast(1)
                                )
                            }
                        }
                    } else {
                        @Suppress("DEPRECATION")
                        MediaStore.Images.Media.getBitmap(context.contentResolver, uri)
                    }
                    repo.saveAvatar(raw)
                } catch (_: Throwable) {
                    null
                }
                withContext(Dispatchers.Main) {
                    if (saved != null) {
                        avatarBmp = saved.asImageBitmap()
                        Toast.makeText(context, "Аватарка обновлена ✓", Toast.LENGTH_SHORT).show()
                    } else {
                        Toast.makeText(context, "Не удалось загрузить фото", Toast.LENGTH_SHORT).show()
                    }
                }
            }
        }
    }

    LazyVerticalGrid(
        columns = GridCells.Fixed(2),
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(14.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item(span = { GridItemSpan(2) }) {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surface,
                shadowElevation = 2.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            modifier = Modifier.weight(1f).padding(end = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            AvatarWithFrame(
                                avatarBmp = avatarBmp,
                                frameIdx = selectedFrame,
                                onClick = { avatarLauncher.launch("image/*") }
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    playerName,
                                    fontWeight = FontWeight.ExtraBold,
                                    fontSize = 15.sp,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (playerTitle.isNotBlank()) {
                                    Text(
                                        "✦ $playerTitle",
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = Color(0xFFEC4899),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Text(
                                    "Игрок №$playerNumber • нажми на фото",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        OutlinedButton(onClick = onEditProfile, contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)) {
                            Text("Профиль", fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                        }
                    }
                    // XP / Level / Rank bar + compact stats
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                "Ур. ${playerStats.level} · ${playerStats.rankTitle}",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                "${playerStats.xpIntoLevel}/${playerStats.xpPerLevel} XP",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        LinearProgressIndicator(
                            progress = { (playerStats.xpIntoLevel.toFloat() / playerStats.xpPerLevel.toFloat()).coerceIn(0f, 1f) },
                            modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(999.dp)),
                            color = MaterialTheme.colorScheme.primary,
                            trackColor = MaterialTheme.colorScheme.surfaceVariant,
                            gapSize = 0.dp,
                            drawStopIndicator = {}
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            listOf(
                                "Картин" to "${playerStats.completedCount}",
                                "Пикселей" to "${playerStats.totalPixels}",
                                "Рекорд" to "${playerStats.bestStreak} дн."
                            ).forEach { (lbl, value) ->
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = MaterialTheme.colorScheme.surfaceVariant,
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Column(
                                        modifier = Modifier.padding(vertical = 6.dp, horizontal = 4.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally
                                    ) {
                                        Text(value, fontSize = 13.sp, fontWeight = FontWeight.ExtraBold, color = MaterialTheme.colorScheme.onSurface, maxLines = 1, softWrap = false)
                                        Text(lbl, fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, softWrap = false)
                                    }
                                }
                            }
                        }
                    }
                    if (googleEmail.isNullOrBlank()) {
                        Button(
                            onClick = onGoogleSignIn,
                            enabled = !authBusy,
                            shape = RoundedCornerShape(999.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF7C3AED), contentColor = Color.White),
                            modifier = Modifier.fillMaxWidth().height(42.dp)
                        ) {
                            Text(
                                text = if (authBusy) "Подключение..." else "Войти через Google • Сохранить прогресс",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    } else {
                        Text(
                            text = "✓ Подключён Google: $googleEmail",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = Color(0xFF059669)
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            Button(
                                onClick = onSyncNow,
                                enabled = !authBusy,
                                shape = RoundedCornerShape(999.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = CraftPalette.Berry, contentColor = Color.White),
                                modifier = Modifier.weight(1f).height(38.dp)
                            ) {
                                Text(if (authBusy) "Сохранение..." else "Сохранить в облако", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            }
                            OutlinedButton(
                                onClick = onGoogleSignOut,
                                shape = RoundedCornerShape(999.dp),
                                modifier = Modifier.height(38.dp)
                            ) {
                                Text("Выйти", fontSize = 12.sp)
                            }
                        }
                    }
                }
            }
        }
        val achs = listOf(
            Triple("Первые шаги", "Завершите 1 картину", completedCount to 1),
            Triple("Любитель цвета", "Завершите 5 картин", completedCount to 5),
            Triple("Мастер галереи", "Завершите 15 картин", completedCount to 15),
            Triple("Легенда коллекции", "Завершите 30 картин", completedCount to 30),
            Triple("Разминка пальцев", "Закрасьте 500 пикселей", playerStats.totalPixels to 500),
            Triple("Пиксельный спринт", "Закрасьте 2 500 пикселей", playerStats.totalPixels to 2500),
            Triple("Мастер пикселей", "Закрасьте 10 000 пикселей", playerStats.totalPixels to 10000),
            Triple("Серия 3 дня", "Играйте 3 дня подряд", playerStats.bestStreak to 3),
            Triple("Неделя без пропусков", "Серия 7 дней подряд", playerStats.bestStreak to 7),
            Triple("Свой шедевр", "Создайте картину из фото", (if (customArts.isNotEmpty()) 1 else 0) to 1)
        )
        val unlockedAchCount = achs.count { it.third.first >= it.third.second }
        item(span = { GridItemSpan(2) }) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    "Достижения ($unlockedAchCount/${achs.size})",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.ExtraBold,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = MaterialTheme.colorScheme.surface,
                    shadowElevation = 1.dp,
                    modifier = Modifier.clickable(onClick = onToggleAch)
                ) {
                    Text(
                        text = if (achCollapsed) "Развернуть ▾" else "Свернуть ▴",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                    )
                }
            }
        }

        if (!achCollapsed) {
            item(span = { GridItemSpan(2) }) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    for ((t, d, prog) in achs) {
                        val (cur, target) = prog
                        val ok = cur >= target
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surface,
                            modifier = Modifier
                                .fillMaxWidth()
                                .border(
                                    1.dp,
                                    if (ok) Color(0xFF10B981) else MaterialTheme.colorScheme.outline,
                                    RoundedCornerShape(14.dp)
                                )
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                                    Text(t, fontWeight = FontWeight.Bold, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(d, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                                if (ok) {
                                    Text("✓", color = Color(0xFF10B981), fontWeight = FontWeight.ExtraBold, fontSize = 16.sp)
                                } else {
                                    Text(
                                        "${cur.coerceAtMost(target)}/$target",
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        if (customArts.isNotEmpty()) {
            item(span = { GridItemSpan(2) }) {
                Text(
                    "Загруженные мной",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.ExtraBold,
                    color = MaterialTheme.colorScheme.onBackground
                )
            }
            items(customArts, key = { "c_${it.id}" }) { entry ->
                MyWorkSquareTile(
                    entry = entry,
                    repo = repo,
                    started = startedMap.containsKey(entry.id),
                    completed = startedMap[entry.id] == true,
                    pct = progressPctMap[entry.id] ?: 0,
                    onOpen = { onOpen(entry) },
                    onDelete = { onDeleteCustom(entry.id) }
                )
            }
        }

        item(span = { GridItemSpan(2) }) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    "Моя коллекция",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.ExtraBold,
                    color = MaterialTheme.colorScheme.onBackground
                )
                OutlinedButton(onClick = onClearCompleted, contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)) {
                    Text("Очистить", fontSize = 12.sp)
                }
            }
        }

        if (collection.isEmpty()) {
            item(span = { GridItemSpan(2) }) {
                Text("Здесь появятся ваши начатые и завершённые картинки", color = Color(0xFF6B7280), fontSize = 13.sp)
            }
        } else {
            items(collection, key = { "m_${it.id}" }) { entry ->
                MyWorkSquareTile(
                    entry = entry,
                    repo = repo,
                    started = true,
                    completed = startedMap[entry.id] == true,
                    pct = progressPctMap[entry.id] ?: 0,
                    onOpen = { onOpen(entry) },
                    onDelete = { onDeleteProgress(entry.id) }
                )
            }
        }
    }
}

@Composable
private fun MyWorkSquareTile(
    entry: ArtEntry,
    repo: PixelRepository,
    started: Boolean,
    completed: Boolean,
    pct: Int,
    onOpen: () -> Unit,
    onDelete: () -> Unit
) {
    val bmp by produceState<ImageBitmap?>(
        initialValue = PixelPreviewCache.getCachedPreview(entry.id, completed),
        entry.id,
        completed,
        pct
    ) {
        value = withContext(Dispatchers.Default) {
            val filled = if (!completed && started) repo.loadProgress(entry.id, entry.cols * entry.rows) else null
            PixelPreviewCache.getOrBuildPartialPreview(entry, filled, completed, pct)
        }
    }
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        shadowElevation = 2.dp,
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(1f)
            .clickable(onClick = onOpen)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(10.dp),
            contentAlignment = Alignment.Center
        ) {
            bmp?.let {
                Image(
                    bitmap = it,
                    contentDescription = entry.title,
                    contentScale = ContentScale.Fit,
                    filterQuality = FilterQuality.None,
                    modifier = Modifier.fillMaxSize().padding(6.dp)
                )
            }
            Surface(
                shape = CircleShape,
                color = Color(0xFFF3F4F6),
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .size(26.dp)
                    .clickable(onClick = onDelete)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Image(
                        bitmap = ImageBitmap.imageResource(R.drawable.icon_close),
                        contentDescription = "Удалить",
                        filterQuality = FilterQuality.None,
                        modifier = Modifier.size(12.dp)
                    )
                }
            }
            if (completed) {
                Surface(
                    color = Color(0xFFF3F4F6),
                    shape = CircleShape,
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .size(24.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text("✓", color = Color(0xFF10B981), fontSize = 12.sp, fontWeight = FontWeight.ExtraBold)
                    }
                }
            } else if (pct > 0) {
                Surface(
                    color = Color(0xFFEDE9FE),
                    shape = RoundedCornerShape(999.dp),
                    modifier = Modifier.align(Alignment.BottomEnd)
                ) {
                    Text(
                        text = "$pct%",
                        color = Color(0xFF7C3AED),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.ExtraBold,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun AvatarWithFrame(
    avatarBmp: ImageBitmap?,
    frameIdx: Int,
    onClick: () -> Unit
) {
    val frameBrush = when (frameIdx) {
        1 -> Brush.linearGradient(listOf(Color(0xFFF9A8D4), Color(0xFFF472B6), Color(0xFFFBCFE8))) // Sakura
        2 -> Brush.sweepGradient(listOf(Color(0xFF34D399), Color(0xFFFBBF24), Color(0xFFF472B6), Color(0xFF34D399))) // Flowers
        3 -> Brush.linearGradient(listOf(Color(0xFF38BDF8), Color(0xFF2563EB), Color(0xFFEF4444))) // Car
        4 -> Brush.linearGradient(listOf(Color(0xFFFDE047), Color(0xFF8B5CF6), Color(0xFF38BDF8))) // Stars
        5 -> Brush.linearGradient(listOf(Color(0xFFF472B6), Color(0xFFA855F7), Color(0xFFF472B6))) // Cat ears
        6 -> Brush.linearGradient(listOf(Color(0xFFF59E0B), Color(0xFFFDE047), Color(0xFFD97706))) // Crown
        7 -> Brush.linearGradient(listOf(Color(0xFF7DD3FC), Color(0xFF38BDF8), Color(0xFFE0F2FE))) // Snowflakes
        else -> Brush.linearGradient(listOf(Color(0xFFD8B4FE), Color(0xFFA78BFA))) // Lavender
    }
    Box(
        modifier = Modifier
            .size(58.dp)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .size(50.dp)
                .clip(CircleShape)
                .border(3.dp, frameBrush, CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Image(
                bitmap = avatarBmp ?: ImageBitmap.imageResource(R.drawable.brand_logo),
                contentDescription = "Сменить аватарку",
                contentScale = ContentScale.Crop,
                filterQuality = if (avatarBmp == null) FilterQuality.None else FilterQuality.Low,
                modifier = Modifier.fillMaxSize()
            )
        }
        if (frameIdx in 1..7) {
            androidx.compose.foundation.Canvas(modifier = Modifier.fillMaxSize()) {
                val w = size.width
                val h = size.height
                val p = (w / 24f).coerceAtLeast(1.5f)
                when (frameIdx) {
                    1 -> {
                        // Sakura blossoms (top-right & bottom-left)
                        fun drawSakura(cx: Float, cy: Float) {
                            val pink = Color(0xFFF472B6)
                            val light = Color(0xFFFBCFE8)
                            drawCircle(pink, p * 1.4f, androidx.compose.ui.geometry.Offset(cx - p * 1.5f, cy - p * 0.5f))
                            drawCircle(pink, p * 1.4f, androidx.compose.ui.geometry.Offset(cx + p * 1.5f, cy - p * 0.5f))
                            drawCircle(light, p * 1.4f, androidx.compose.ui.geometry.Offset(cx, cy - p * 1.6f))
                            drawCircle(light, p * 1.4f, androidx.compose.ui.geometry.Offset(cx - p, cy + p * 1.2f))
                            drawCircle(pink, p * 1.4f, androidx.compose.ui.geometry.Offset(cx + p, cy + p * 1.2f))
                            drawCircle(Color(0xFFFDE047), p * 0.9f, androidx.compose.ui.geometry.Offset(cx, cy))
                        }
                        drawSakura(w * 0.82f, h * 0.18f)
                        drawSakura(w * 0.18f, h * 0.82f)
                    }
                    2 -> {
                        // Colorful spring flowers around rim
                        fun drawFlower(cx: Float, cy: Float, petal: Color) {
                            drawCircle(petal, p * 1.3f, androidx.compose.ui.geometry.Offset(cx, cy - p * 1.4f))
                            drawCircle(petal, p * 1.3f, androidx.compose.ui.geometry.Offset(cx, cy + p * 1.4f))
                            drawCircle(petal, p * 1.3f, androidx.compose.ui.geometry.Offset(cx - p * 1.4f, cy))
                            drawCircle(petal, p * 1.3f, androidx.compose.ui.geometry.Offset(cx + p * 1.4f, cy))
                            drawCircle(Color(0xFFFACC15), p * 0.9f, androidx.compose.ui.geometry.Offset(cx, cy))
                        }
                        drawFlower(w * 0.18f, h * 0.20f, Color(0xFFFB7185))
                        drawFlower(w * 0.84f, h * 0.24f, Color(0xFF60A5FA))
                        drawFlower(w * 0.78f, h * 0.84f, Color(0xFFA78BFA))
                    }
                    3 -> {
                        // Tiny pixel red car at bottom of rim
                        val cx = w * 0.5f
                        val cy = h * 0.86f
                        // Car roof
                        drawRect(Color(0xFFDC2626), androidx.compose.ui.geometry.Offset(cx - p * 2.6f, cy - p * 2.4f), androidx.compose.ui.geometry.Size(p * 5.2f, p * 1.6f))
                        // Window
                        drawRect(Color(0xFFBAE6FD), androidx.compose.ui.geometry.Offset(cx - p * 1.8f, cy - p * 2.1f), androidx.compose.ui.geometry.Size(p * 3.6f, p * 1.1f))
                        // Car body
                        drawRect(Color(0xFFEF4444), androidx.compose.ui.geometry.Offset(cx - p * 4.2f, cy - p * 0.9f), androidx.compose.ui.geometry.Size(p * 8.4f, p * 2.1f))
                        // Headlight
                        drawRect(Color(0xFFFDE047), androidx.compose.ui.geometry.Offset(cx + p * 3.4f, cy - p * 0.4f), androidx.compose.ui.geometry.Size(p * 0.9f, p * 0.9f))
                        // Wheels
                        drawCircle(Color(0xFF18181B), p * 1.1f, androidx.compose.ui.geometry.Offset(cx - p * 2.3f, cy + p * 1.3f))
                        drawCircle(Color(0xFF18181B), p * 1.1f, androidx.compose.ui.geometry.Offset(cx + p * 2.3f, cy + p * 1.3f))
                    }
                    4 -> {
                        // Twinkling pixel stars
                        fun drawStar(cx: Float, cy: Float, s: Float) {
                            drawRect(Color(0xFFFDE047), androidx.compose.ui.geometry.Offset(cx - s * 0.35f, cy - s * 1.6f), androidx.compose.ui.geometry.Size(s * 0.7f, s * 3.2f))
                            drawRect(Color(0xFFFDE047), androidx.compose.ui.geometry.Offset(cx - s * 1.6f, cy - s * 0.35f), androidx.compose.ui.geometry.Size(s * 3.2f, s * 0.7f))
                            drawRect(Color.White, androidx.compose.ui.geometry.Offset(cx - s * 0.4f, cy - s * 0.4f), androidx.compose.ui.geometry.Size(s * 0.8f, s * 0.8f))
                        }
                        drawStar(w * 0.83f, h * 0.18f, p * 1.3f)
                        drawStar(w * 0.16f, h * 0.78f, p * 1.1f)
                        drawStar(w * 0.82f, h * 0.82f, p * 0.85f)
                    }
                    5 -> {
                        // Cute pixel cat ears at top-left and top-right
                        val earOuter = Color(0xFF312E81)
                        val earInner = Color(0xFFF472B6)
                        val leftEar = androidx.compose.ui.graphics.Path().apply {
                            moveTo(w * 0.14f, h * 0.28f)
                            lineTo(w * 0.18f, h * 0.04f)
                            lineTo(w * 0.36f, h * 0.16f)
                            close()
                        }
                        val leftInner = androidx.compose.ui.graphics.Path().apply {
                            moveTo(w * 0.18f, h * 0.24f)
                            lineTo(w * 0.20f, h * 0.10f)
                            lineTo(w * 0.31f, h * 0.17f)
                            close()
                        }
                        val rightEar = androidx.compose.ui.graphics.Path().apply {
                            moveTo(w * 0.86f, h * 0.28f)
                            lineTo(w * 0.82f, h * 0.04f)
                            lineTo(w * 0.64f, h * 0.16f)
                            close()
                        }
                        val rightInner = androidx.compose.ui.graphics.Path().apply {
                            moveTo(w * 0.82f, h * 0.24f)
                            lineTo(w * 0.80f, h * 0.10f)
                            lineTo(w * 0.69f, h * 0.17f)
                            close()
                        }
                        drawPath(leftEar, earOuter)
                        drawPath(leftInner, earInner)
                        drawPath(rightEar, earOuter)
                        drawPath(rightInner, earInner)
                    }
                    6 -> {
                        // Golden pixel crown at top center
                        val gold = Color(0xFFFACC15)
                        val darkGold = Color(0xFFD97706)
                        val cx = w * 0.5f
                        val by = h * 0.18f
                        drawRect(darkGold, androidx.compose.ui.geometry.Offset(cx - p * 4.2f, by - p * 1.4f), androidx.compose.ui.geometry.Size(p * 8.4f, p * 1.8f))
                        drawRect(gold, androidx.compose.ui.geometry.Offset(cx - p * 4.2f, by - p * 3.4f), androidx.compose.ui.geometry.Size(p * 1.8f, p * 2.4f))
                        drawRect(gold, androidx.compose.ui.geometry.Offset(cx - p * 1.1f, by - p * 4.2f), androidx.compose.ui.geometry.Size(p * 2.2f, p * 3.2f))
                        drawRect(gold, androidx.compose.ui.geometry.Offset(cx + p * 2.4f, by - p * 3.4f), androidx.compose.ui.geometry.Size(p * 1.8f, p * 2.4f))
                        drawCircle(Color(0xFFEF4444), p * 0.7f, androidx.compose.ui.geometry.Offset(cx, by - p * 0.5f))
                    }
                    7 -> {
                        // Crystal snowflakes around rim
                        fun drawSnowflake(cx: Float, cy: Float, s: Float) {
                            val ice = Color(0xFF38BDF8)
                            drawLine(ice, androidx.compose.ui.geometry.Offset(cx - s, cy), androidx.compose.ui.geometry.Offset(cx + s, cy), strokeWidth = p * 0.75f)
                            drawLine(ice, androidx.compose.ui.geometry.Offset(cx, cy - s), androidx.compose.ui.geometry.Offset(cx, cy + s), strokeWidth = p * 0.75f)
                            drawLine(ice, androidx.compose.ui.geometry.Offset(cx - s * 0.7f, cy - s * 0.7f), androidx.compose.ui.geometry.Offset(cx + s * 0.7f, cy + s * 0.7f), strokeWidth = p * 0.65f)
                            drawLine(ice, androidx.compose.ui.geometry.Offset(cx - s * 0.7f, cy + s * 0.7f), androidx.compose.ui.geometry.Offset(cx + s * 0.7f, cy - s * 0.7f), strokeWidth = p * 0.65f)
                            drawCircle(Color.White, p * 0.65f, androidx.compose.ui.geometry.Offset(cx, cy))
                        }
                        drawSnowflake(w * 0.18f, h * 0.20f, p * 2.4f)
                        drawSnowflake(w * 0.84f, h * 0.80f, p * 2.4f)
                        drawSnowflake(w * 0.82f, h * 0.22f, p * 1.7f)
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingSwitchRow(label: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            fontWeight = FontWeight.SemiBold,
            fontSize = 14.sp,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f).padding(end = 12.dp)
        )
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun WinterSnowOverlay(
    darkMode: Boolean,
    dockBounds: FloatArray
) {
    val binCount = 48
    val edgeCaps = remember {
        FloatArray(binCount) { i ->
            val t = i.toFloat() / (binCount - 1)
            val edge = kotlin.math.sin(Math.PI * t).coerceAtLeast(0.0)
            Math.pow(edge, 0.35).toFloat() * 13f
        }
    }
    val pile = remember {
        FloatArray(binCount) { i ->
            val t = i.toFloat() / (binCount - 1)
            val wave = (0.72f + 0.28f * kotlin.math.sin(t * 17f) * kotlin.math.cos(t * 9f + 0.6f))
            (edgeCaps[i] / 13f) * 7f * wave
        }
    }
    val snowPath = remember { androidx.compose.ui.graphics.Path() }
    val snowGradColors = remember { listOf(Color(0xFFFFFFFF), Color(0xFFEAF2FF), Color(0xFFCFE0FA)) }
    class Flake(
        var x: Float,
        var y: Float,
        val r: Float,
        val vy: Float,
        val vx: Float,
        var phase: Float,
        val alpha: Float
    )
    val flakes = remember {
        val rnd = java.util.Random(202612L)
        List(36) {
            Flake(
                x = rnd.nextFloat(),
                y = rnd.nextFloat(),
                r = 1.4f + rnd.nextFloat() * 2.1f,
                vy = 0.0015f + rnd.nextFloat() * 0.0024f,
                vx = (rnd.nextFloat() - 0.5f) * 0.0006f,
                phase = rnd.nextFloat() * 6.28f,
                alpha = 0.48f + rnd.nextFloat() * 0.48f
            )
        }
    }
    var frameTick by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) {
        while (true) {
            kotlinx.coroutines.delay(33L)
            frameTick++
        }
    }

    Canvas(modifier = Modifier.fillMaxSize()) {
        val tick = frameTick
        if (tick < 0) return@Canvas
        val w = size.width
        val h = size.height
        if (w <= 1f || h <= 1f) return@Canvas

        val dpPx = density
        val maxDriftPx = 13f * dpPx
        val dockTop = dockBounds.getOrNull(0)?.takeIf { it > 100f } ?: (h - 92f * dpPx)
        val dockLeft = (dockBounds.getOrNull(1)?.takeIf { it >= 0f } ?: (14f * dpPx)) + 14f * dpPx
        val dockRight = (dockBounds.getOrNull(2)?.takeIf { it > dockLeft + 40f } ?: (w - 14f * dpPx)) - 14f * dpPx
        val span = (dockRight - dockLeft).coerceAtLeast(20f)
        val baseLineY = dockTop + 1.5f * dpPx

        // Update snowdrift smoothing & cap (zero Math.pow per frame!)
        for (i in 1 until binCount - 1) {
            val smoothed = pile[i] * 0.96f + (pile[i - 1] + pile[i + 1]) * 0.02f
            pile[i] = smoothed.coerceIn(0f, edgeCaps[i])
        }
        pile[0] = 0f
        pile[binCount - 1] = 0f

        // Reuse single Path object (zero GC churn per frame!)
        snowPath.reset()
        snowPath.moveTo(dockLeft, baseLineY)
        val invBins = 1f / (binCount - 1)
        for (i in 0 until binCount) {
            val x = dockLeft + (i * invBins) * span
            val y = baseLineY - pile[i] * dpPx
            if (i == 0) {
                snowPath.lineTo(x, y)
            } else {
                val px = dockLeft + ((i - 1) * invBins) * span
                val py = baseLineY - pile[i - 1] * dpPx
                snowPath.quadraticTo(px, py, (px + x) * 0.5f, (py + y) * 0.5f)
            }
        }
        snowPath.lineTo(dockRight, baseLineY)
        snowPath.close()

        val snowBrush = Brush.verticalGradient(
            colors = snowGradColors,
            startY = baseLineY - maxDriftPx,
            endY = baseLineY + 2f * dpPx
        )
        drawPath(path = snowPath, brush = snowBrush)
        if (!darkMode) {
            drawPath(
                path = snowPath,
                color = Color(0x8894B2DA),
                style = Stroke(width = 1.dp.toPx())
            )
        }

        // Update & draw falling snowflakes
        val flakeRgb = if (darkMode) Color(0xFFFFFCFF) else Color(0xFF7DB9FC)
        for (f in flakes) {
            f.phase += 0.045f
            f.x += f.vx + kotlin.math.sin(f.phase) * 0.00055f
            f.y += f.vy
            if (f.x < 0f) f.x += 1f
            if (f.x > 1f) f.x -= 1f

            val fx = f.x * w
            val fy = f.y * h

            // Check landing directly onto the dock snowdrift
            if (fx in dockLeft..dockRight) {
                val bin = (((fx - dockLeft) / span) * binCount).toInt().coerceIn(1, binCount - 2)
                val surfY = baseLineY - pile[bin] * dpPx
                if (fy >= surfY - 2f * dpPx && fy <= baseLineY + 4f * dpPx) {
                    pile[bin] = (pile[bin] + 0.75f).coerceAtMost(13f)
                    if (bin > 1) pile[bin - 1] = (pile[bin - 1] + 0.4f).coerceAtMost(13f)
                    if (bin < binCount - 2) pile[bin + 1] = (pile[bin + 1] + 0.4f).coerceAtMost(13f)
                    f.y = -0.02f
                    f.x = ((fx * 1.37f + tick * 0.13f) % w) / w
                    continue
                }
            }
            if (f.y > 1.02f) {
                f.y = -0.02f
            }

            drawCircle(
                color = flakeRgb.copy(alpha = f.alpha),
                radius = f.r * dpPx,
                center = androidx.compose.ui.geometry.Offset(fx, fy)
            )
        }
    }
}

@Composable
private fun ArtGrid(
    itemsList: List<ArtEntry>,
    repo: PixelRepository? = null,
    startedMap: Map<String, Boolean>,
    progressPctMap: Map<String, Int> = emptyMap(),
    seenIds: Set<String> = emptySet(),
    favoriteIds: Set<String> = emptySet(),
    lockedIds: Set<String> = emptySet(),
    onToggleFavorite: ((String) -> Unit)? = null,
    onOpen: (ArtEntry) -> Unit
) {
    val gridContext = LocalContext.current
    val gridState = rememberLazyGridState()
    var userScrolled by remember { mutableStateOf(false) }
    LaunchedEffect(gridState.isScrollInProgress) {
        if (gridState.isScrollInProgress) {
            userScrolled = true
        }
    }
    LaunchedEffect(itemsList.firstOrNull()?.id, itemsList.size) {
        if (!userScrolled) {
            gridState.scrollToItem(0)
        }
    }
    val screenWidthDp = LocalConfiguration.current.screenWidthDp
    val gridCols = if (screenWidthDp >= 600) 3 else 2
    val gridPad = if (screenWidthDp < 360) 10.dp else 14.dp
    val gridGap = if (screenWidthDp < 360) 8.dp else 12.dp
    LazyVerticalGrid(
        state = gridState,
        columns = GridCells.Fixed(gridCols),
        contentPadding = PaddingValues(gridPad),
        horizontalArrangement = Arrangement.spacedBy(gridGap),
        verticalArrangement = Arrangement.spacedBy(gridGap),
        modifier = Modifier.fillMaxSize()
    ) {
        items(itemsList, key = { it.id }) { entry ->
            val isStarted = startedMap.containsKey(entry.id)
            val isCompleted = startedMap[entry.id] == true
            val pct = progressPctMap[entry.id] ?: 0
            val bmp by produceState<ImageBitmap?>(
                initialValue = PixelPreviewCache.getCachedPreview(entry.id, isCompleted),
                entry.id,
                isCompleted,
                pct
            ) {
                value = withContext(Dispatchers.Default) {
                    val filled = if (!isCompleted && isStarted && repo != null) {
                        repo.loadProgress(entry.id, entry.cols * entry.rows)
                    } else null
                    PixelPreviewCache.getOrBuildPartialPreview(entry, filled, isCompleted, pct)
                }
            }
            val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
            val tapeCol = CraftPalette.TapeColors[(entry.id.hashCode() and 0x7FFFFFFF) % CraftPalette.TapeColors.size]
            val tapeAngle = if ((entry.id.hashCode() and 1) == 0) -2.5f else 2.5f
            val isLocked = lockedIds.contains(entry.id)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 6.dp, end = 3.dp, bottom = 3.dp)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .craftCardChrome(isDark, corner = 20.dp, bg = CraftPalette.card(isDark), borderWidth = 2.dp, shadowOffset = 3.dp)
                        .clickable {
                            if (isLocked) {
                                Toast.makeText(
                                    gridContext,
                                    "Сначала раскрась предыдущую картинку, чтобы открыть эту 🔒",
                                    Toast.LENGTH_SHORT
                                ).show()
                            } else {
                                onOpen(entry)
                            }
                        }
                ) {
                    Column(modifier = Modifier.padding(10.dp)) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .aspectRatio(1f)
                                .clip(RoundedCornerShape(14.dp))
                                .background(CraftPalette.well(isDark)),
                            contentAlignment = Alignment.Center
                        ) {
                            bmp?.let {
                                Image(
                                    bitmap = it,
                                    contentDescription = entry.title,
                                    contentScale = ContentScale.Fit,
                                    filterQuality = FilterQuality.None,
                                    alpha = if (isLocked) 0.28f else 1f,
                                    modifier = Modifier.fillMaxSize().padding(8.dp)
                                )
                            }
                            if (isLocked) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .background(
                                            if (isDark) Color.Black.copy(alpha = 0.42f) else Color.White.copy(alpha = 0.48f)
                                        ),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Column(
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Surface(
                                            shape = CircleShape,
                                            color = CraftPalette.card(isDark),
                                            border = BorderStroke(1.8.dp, CraftPalette.ink(isDark))
                                        ) {
                                            Text(
                                                text = "🔒",
                                                fontSize = 20.sp,
                                                modifier = Modifier.padding(10.dp)
                                            )
                                        }
                                        Text(
                                            text = "Пройди прошлый",
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.ExtraBold,
                                            color = CraftPalette.ink(isDark)
                                        )
                                    }
                                }
                            }
                            if (entry.isNew && !seenIds.contains(entry.id) && !startedMap.containsKey(entry.id)) {
                                Surface(
                                    color = CraftPalette.Berry,
                                    shape = RoundedCornerShape(999.dp),
                                    border = BorderStroke(1.2.dp, CraftPalette.ink(isDark)),
                                    modifier = Modifier.align(Alignment.TopStart).padding(6.dp)
                                ) {
                                    Text("NEW", color = Color.White, fontSize = 9.sp, fontWeight = FontWeight.Black, modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp))
                                }
                            }
                            if (onToggleFavorite != null) {
                                val isFav = favoriteIds.contains(entry.id)
                                Surface(
                                    color = CraftPalette.card(isDark).copy(alpha = 0.92f),
                                    shape = CircleShape,
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .padding(6.dp)
                                        .size(26.dp)
                                        .clickable { onToggleFavorite(entry.id) }
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Text(
                                            text = if (isFav) "♥" else "♡",
                                            color = if (isFav) CraftPalette.Berry else CraftPalette.LightMuted,
                                            fontSize = 14.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                            }
                            if (isCompleted) {
                                Surface(
                                    color = Color(0xFF10B981),
                                    shape = RoundedCornerShape(999.dp),
                                    border = BorderStroke(1.2.dp, CraftPalette.ink(isDark)),
                                    modifier = Modifier.align(Alignment.BottomEnd).padding(6.dp)
                                ) {
                                    Text("✓", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Black, modifier = Modifier.padding(horizontal = 7.dp, vertical = 1.dp))
                                }
                            } else if (pct > 0) {
                                Surface(
                                    color = CraftPalette.Berry,
                                    shape = RoundedCornerShape(999.dp),
                                    border = BorderStroke(1.2.dp, CraftPalette.ink(isDark)),
                                    modifier = Modifier.align(Alignment.BottomEnd).padding(6.dp)
                                ) {
                                    Text(
                                        text = "$pct%",
                                        color = Color.White,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Black,
                                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                    )
                                }
                            }
                        }
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = entry.title,
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 13.sp,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
                // Pastel Washi-Tape strip pinned at top center of the polaroid card
                Box(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .offset(y = (-6).dp)
                        .rotate(tapeAngle)
                        .width(44.dp)
                        .height(13.dp)
                        .clip(RoundedCornerShape(3.dp))
                        .background(tapeCol.copy(alpha = 0.92f))
                        .border(1.dp, CraftPalette.LightInk.copy(alpha = 0.35f), RoundedCornerShape(3.dp))
                )
            }
        }
    }
}
