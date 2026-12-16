package com.example.pixelart.ui.main

import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.example.pixelart.R
import com.example.pixelart.data.AppUpdateInfo
import com.example.pixelart.data.AppUpdater
import com.example.pixelart.data.GoogleAuthHelper
import com.example.pixelart.data.PixelRepository
import com.example.pixelart.data.UpdateCheckResult
import com.example.pixelart.model.ArtEntry
import com.example.pixelart.model.DecodedArt
import com.example.pixelart.model.PixelPreviewCache
import com.example.pixelart.model.PixelQuantizer
import com.example.pixelart.model.RleDecoder
import com.example.pixelart.model.ThemeCollection
import com.example.pixelart.ui.PixelCanvasScreen
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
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
    var achCollapsed by remember { mutableStateOf(repo.isAchCollapsed()) }
    var miniMenuEntry by remember { mutableStateOf<ArtEntry?>(null) }

    LaunchedEffect(Unit) {
        val (baseLib, dailyList, loadedCustom, loadedThemes) = withContext(Dispatchers.IO) {
            listOf(repo.loadLibrary(), repo.loadDaily(), repo.loadCustomArts(), repo.loadThemes())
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

        // Pre-warm top visible cards on background threads for instant scroll & open
        scope.launch(Dispatchers.Default) {
            baseLib.take(10).forEach { PixelPreviewCache.getOrBuildPreview(it, false) }
        }

        scope.launch {
            val serverNum = repo.registerServerPlayerNumberIfNeeded()
            if (serverNum > 0) playerNumber = serverNum
        }

        scope.launch {
            val res = AppUpdater.checkForUpdate(context)
            if (res is UpdateCheckResult.Available) updateInfo = res.info
        }

        scope.launch {
            val extras = withContext(Dispatchers.IO) { repo.fetchVpsExtras() }
            if (extras.isNotEmpty()) {
                val seen = baseLib.map { it.id }.toHashSet()
                library = extras.filter { seen.add(it.id) } + baseLib
            }
        }
    }

    val categories = remember(library) {
        listOf("Все", "Темы") + library.map { it.category }.filter { it.isNotBlank() && it != "Темы" }.distinct()
    }

    fun openEntry(entry: ArtEntry) {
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

    Box(modifier = Modifier.fillMaxSize()) {
    Scaffold(
        containerColor = Color(0xFFF8F7FC),
        topBar = {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color.White)
                    .statusBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Image(
                        bitmap = ImageBitmap.imageResource(R.drawable.brand_logo),
                        contentDescription = "Pixel Art",
                        filterQuality = FilterQuality.None,
                        modifier = Modifier.size(34.dp).clip(RoundedCornerShape(10.dp))
                    )
                    Text(
                        text = when (selectedTab) {
                            0 -> "Библиотека"
                            1 -> "Ежедневно"
                            2 -> "Создать"
                            else -> "Моё"
                        },
                        fontSize = 22.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = Color(0xFF18181B),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = if (streakLitToday) Color(0xFFFEF3C7) else Color(0xFFF3F4F6)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Image(
                                bitmap = ImageBitmap.imageResource(R.drawable.icon_streak_fire),
                                contentDescription = null,
                                filterQuality = FilterQuality.None,
                                colorFilter = if (streakLitToday) null else sunGrayFilter,
                                alpha = if (streakLitToday) 1f else 0.7f,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = "$streak",
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 14.sp,
                                color = if (streakLitToday) Color(0xFFD97706) else Color(0xFF6B7280)
                            )
                        }
                    }
                    IconButton(onClick = { showSettings = true }, modifier = Modifier.size(36.dp)) {
                        Image(
                            bitmap = ImageBitmap.imageResource(R.drawable.icon_settings),
                            contentDescription = "Настройки",
                            filterQuality = FilterQuality.None,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
            }
        },
        bottomBar = {
            NavigationBar(containerColor = Color.White, tonalElevation = 4.dp) {
                val navItems = listOf(
                    Triple(0, "Библиотека", R.drawable.icon_nav_library),
                    Triple(1, "Ежедневно", R.drawable.icon_nav_daily),
                    Triple(2, "Создать", R.drawable.icon_nav_create),
                    Triple(3, "Моё", R.drawable.icon_nav_my)
                )
                for ((idx, label, iconRes) in navItems) {
                    NavigationBarItem(
                        selected = selectedTab == idx,
                        onClick = { selectedTab = idx },
                        colors = NavigationBarItemDefaults.colors(
                            indicatorColor = Color(0xFFEDE9FE),
                            selectedTextColor = Color(0xFF7C3AED),
                            unselectedTextColor = Color(0xFF9CA3AF)
                        ),
                        icon = {
                            Image(
                                bitmap = ImageBitmap.imageResource(iconRes),
                                contentDescription = label,
                                filterQuality = FilterQuality.None,
                                modifier = Modifier.size(22.dp)
                            )
                        },
                        label = { Text(label, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                    )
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
                    // Light Category Tabs: Все -> Темы -> Животные -> Еда -> ...
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.spacedBy(18.dp)
                    ) {
                        items(categories) { cat ->
                            val isSel = cat == selectedCategory
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier.clickable { selectedCategory = cat }
                            ) {
                                Text(
                                    text = cat,
                                    fontSize = 15.sp,
                                    fontWeight = if (isSel) FontWeight.ExtraBold else FontWeight.Medium,
                                    color = if (isSel) Color(0xFF7C3AED) else Color(0xFF6B7280)
                                )
                                Spacer(Modifier.height(4.dp))
                                Box(
                                    modifier = Modifier
                                        .width(24.dp)
                                        .height(3.dp)
                                        .clip(RoundedCornerShape(2.dp))
                                        .background(if (isSel) Color(0xFF7C3AED) else Color.Transparent)
                                )
                            }
                        }
                    }

                    if (selectedCategory == "Темы") {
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
                        val filtered = if (selectedCategory == "Все") library else library.filter { it.category == selectedCategory }
                        ArtGrid(filtered, repo, startedMap, progressPctMap, onOpen = ::openEntry)
                    }
                }
                1 -> {
                    DailyScreen(daily, repo, startedMap, progressPctMap, onOpen = ::openEntry)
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
                                                googleEmail = email
                                                playerNumber = num
                                                playerName = repo.getPlayerName()
                                                streak = repo.getDailyStreak()
                                                streakLitToday = repo.isTodayActive()
                                                startedMap = repo.getStartedMap()
                                                progressPctMap = repo.getProgressPctMap()
                                                customArts = withContext(Dispatchers.IO) { repo.loadCustomArts() }
                                                if (!restored) {
                                                    scope.launch { repo.syncToCloud() }
                                                }
                                                Toast.makeText(context, "Вход выполнен: $email", Toast.LENGTH_SHORT).show()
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
                                        val ok = repo.syncToCloud()
                                        Toast.makeText(
                                            context,
                                            if (ok) "Прогресс сохранён в облако ✓" else "Не удалось сохранить",
                                            Toast.LENGTH_SHORT
                                        ).show()
                                    } finally {
                                        authBusy = false
                                    }
                                }
                            }
                        },
                        onGoogleSignOut = {
                            repo.signOutGoogle()
                            googleEmail = null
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
            Surface(shape = RoundedCornerShape(24.dp), color = Color.White, shadowElevation = 10.dp) {
                Column(modifier = Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("Настройки игры", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    SettingSwitchRow("Звуковые эффекты", settings.sound) { v ->
                        settings = settings.copy(sound = v)
                        repo.saveSettings(settings)
                    }
                    SettingSwitchRow("Виброотклик", settings.haptics) { v ->
                        settings = settings.copy(haptics = v)
                        repo.saveSettings(settings)
                    }
                    SettingSwitchRow("Авто-переключение цвета", settings.autoNext) { v ->
                        settings = settings.copy(autoNext = v)
                        repo.saveSettings(settings)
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

    miniMenuEntry?.let { entry ->
        Dialog(onDismissRequest = { miniMenuEntry = null }) {
            Surface(shape = RoundedCornerShape(24.dp), color = Color.White, shadowElevation = 10.dp) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    val bmp by produceState<ImageBitmap?>(initialValue = PixelPreviewCache.getCachedPreview(entry.id, true), entry.id) {
                        value = withContext(Dispatchers.Default) { PixelPreviewCache.getOrBuildPreview(entry, true) }
                    }
                    Box(
                        modifier = Modifier
                            .size(160.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(Color(0xFFF8F7FC))
                            .padding(8.dp),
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
                    Spacer(Modifier.height(10.dp))
                    Text(entry.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(14.dp))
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
                            modifier = Modifier.weight(1f)
                        ) {
                            Image(
                                bitmap = ImageBitmap.imageResource(R.drawable.icon_save),
                                contentDescription = null,
                                filterQuality = FilterQuality.None,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text("Сохранить", fontSize = 13.sp)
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
                            modifier = Modifier.weight(1f)
                        ) {
                            Image(
                                bitmap = ImageBitmap.imageResource(R.drawable.icon_restart),
                                contentDescription = null,
                                filterQuality = FilterQuality.None,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text("Повторить", fontSize = 13.sp)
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
            Surface(shape = RoundedCornerShape(24.dp), color = Color.White, shadowElevation = 10.dp) {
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
            Surface(shape = RoundedCornerShape(24.dp), color = Color.White, shadowElevation = 10.dp) {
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
    }
}

private data class Tuple4<A, B, C, D>(val first: A, val second: B, val third: C, val fourth: D)

@Composable
private fun ThemesScreen(
    themes: List<ThemeCollection>,
    selectedThemeId: String?,
    startedMap: Map<String, Boolean>,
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
            ArtGrid(itemsList = activeTheme.items, startedMap = startedMap, onOpen = onOpen)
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
    onOpen: (ArtEntry) -> Unit
) {
    Column(modifier = Modifier.fillMaxSize()) {
        daily.firstOrNull()?.let { today ->
            val todayDone = startedMap[today.id] == true
            val todayPct = progressPctMap[today.id] ?: 0
            val bmp by produceState<ImageBitmap?>(
                initialValue = PixelPreviewCache.getCachedPreview(today.id, todayDone),
                today.id,
                todayDone,
                todayPct
            ) {
                value = withContext(Dispatchers.Default) {
                    val filled = if (!todayDone && startedMap.containsKey(today.id)) {
                        repo.loadProgress(today.id, today.cols * today.rows)
                    } else null
                    PixelPreviewCache.getOrBuildPartialPreview(today, filled, todayDone, todayPct)
                }
            }
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = Color(0xFFEDE9FE),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(14.dp)
                    .clickable { onOpen(today) }
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(92.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(Color.White)
                            .padding(6.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        bmp?.let {
                            Image(bitmap = it, contentDescription = today.title, filterQuality = FilterQuality.None, modifier = Modifier.fillMaxSize())
                        }
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text("КАРТИНКА ДНЯ", fontSize = 11.sp, fontWeight = FontWeight.ExtraBold, color = Color(0xFF7C3AED))
                        Text(today.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.height(4.dp))
                        Text("Награда +1 к каждому бустеру", fontSize = 12.sp, color = Color(0xFF5B21B6))
                    }
                }
            }
        }
        ArtGrid(daily, repo, startedMap, progressPctMap, onOpen = onOpen)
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
        val (decoded, bmp) = withContext(Dispatchers.Default) {
            val art = PixelQuantizer.bitmapToArt(
                source = src,
                title = title.ifBlank { "Моё фото" },
                targetSize = gridSize.roundToInt(),
                colorCount = colorCount.roundToInt(),
                removeWhiteBg = removeBg
            )
            art to PixelPreviewCache.getOrBuildPreview(art.entry, true)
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

        // Clean centered dashed dropzone matching reference screenshot #1
        Box(
            modifier = Modifier
                .size(216.dp)
                .clip(RoundedCornerShape(24.dp))
                .background(Color.White)
                .clickable { launcher.launch("image/*") },
            contentAlignment = Alignment.Center
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                drawRoundRect(
                    color = Color(0xFFD8B4FE),
                    cornerRadius = CornerRadius(24.dp.toPx(), 24.dp.toPx()),
                    style = Stroke(
                        width = 2.dp.toPx(),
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
                        color = Color(0xFF7C3AED)
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "Добавить фото",
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFF7C3AED),
                        textAlign = TextAlign.Center
                    )
                }
            }
        }

        Spacer(Modifier.height(18.dp))

        // Clean white settings panel below dropzone
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = Color.White,
            shadowElevation = 2.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text("Выберите детализацию", fontWeight = FontWeight.Bold, fontSize = 15.sp, color = Color(0xFF18181B))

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
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = if (active) Color(0xFFEDE9FE) else Color(0xFFF3F4F6),
                            modifier = Modifier
                                .weight(1f)
                                .border(
                                    width = if (active) 2.dp else 0.dp,
                                    color = if (active) Color(0xFF7C3AED) else Color.Transparent,
                                    shape = RoundedCornerShape(14.dp)
                                )
                                .clickable { gridSize = sz }
                        ) {
                            Column(
                                modifier = Modifier.padding(vertical = 10.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Text(label, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = if (active) Color(0xFF7C3AED) else Color(0xFF374151))
                                Text("${sz.toInt()}px", fontSize = 10.sp, color = Color(0xFF6B7280))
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
                            onCreated(RleDecoder.buildDecoded(finalEntry))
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
    val collection = allKnown.filter { startedMap.containsKey(it.id) }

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
                color = Color.White,
                shadowElevation = 2.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            Image(
                                bitmap = ImageBitmap.imageResource(R.drawable.brand_logo),
                                contentDescription = null,
                                filterQuality = FilterQuality.None,
                                modifier = Modifier.size(44.dp).clip(RoundedCornerShape(12.dp))
                            )
                            Column {
                                Text(playerName, fontWeight = FontWeight.ExtraBold, fontSize = 16.sp, color = Color(0xFF18181B))
                                Text("Игрок №$playerNumber", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color(0xFF7C3AED))
                            }
                        }
                        OutlinedButton(onClick = onEditProfile, contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)) {
                            Text("Имя", fontSize = 12.sp, fontWeight = FontWeight.Bold)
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
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF7C3AED)),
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
        item(span = { GridItemSpan(2) }) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Достижения", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = Color.White,
                    shadowElevation = 1.dp,
                    modifier = Modifier.clickable(onClick = onToggleAch)
                ) {
                    Text(
                        text = if (achCollapsed) "Развернуть ▾" else "Свернуть ▴",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFF7C3AED),
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                    )
                }
            }
        }

        if (!achCollapsed) {
            item(span = { GridItemSpan(2) }) {
                val achs = listOf(
                    Triple("Первые шаги", "Завершите 1 картину", completedCount >= 1),
                    Triple("Серия 3 дня", "Играйте 3 дня подряд", streak >= 3),
                    Triple("Коллекционер", "Завершите 5 картин", completedCount >= 5),
                    Triple("Художник", "Создайте своё фото", customArts.isNotEmpty())
                )
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    for ((t, d, ok) in achs) {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = Color.White,
                            modifier = Modifier
                                .fillMaxWidth()
                                .border(
                                    1.dp,
                                    if (ok) Color(0xFF10B981) else Color(0xFFE5E7EB),
                                    RoundedCornerShape(14.dp)
                                )
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column {
                                    Text(t, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                                    Text(d, fontSize = 12.sp, color = Color(0xFF6B7280))
                                }
                                if (ok) Text("✓", color = Color(0xFF10B981), fontWeight = FontWeight.ExtraBold, fontSize = 16.sp)
                            }
                        }
                    }
                }
            }
        }

        if (customArts.isNotEmpty()) {
            item(span = { GridItemSpan(2) }) {
                Text("Загруженные мной", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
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
                Text("Моя коллекция", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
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
        color = Color.White,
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
private fun SettingSwitchRow(label: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, fontWeight = FontWeight.SemiBold)
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun ArtGrid(
    itemsList: List<ArtEntry>,
    repo: PixelRepository? = null,
    startedMap: Map<String, Boolean>,
    progressPctMap: Map<String, Int> = emptyMap(),
    onOpen: (ArtEntry) -> Unit
) {
    LazyVerticalGrid(
        columns = GridCells.Fixed(2),
        contentPadding = PaddingValues(14.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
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
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = Color.White,
                shadowElevation = 2.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onOpen(entry) }
            ) {
                Column(modifier = Modifier.padding(10.dp)) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(1f)
                            .clip(RoundedCornerShape(14.dp))
                            .background(Color(0xFFFAFAFC)),
                        contentAlignment = Alignment.Center
                    ) {
                        bmp?.let {
                            Image(
                                bitmap = it,
                                contentDescription = entry.title,
                                contentScale = ContentScale.Fit,
                                filterQuality = FilterQuality.None,
                                modifier = Modifier.fillMaxSize().padding(8.dp)
                            )
                        }
                        if (entry.isNew && !startedMap.containsKey(entry.id)) {
                            Surface(
                                color = Color(0xFF7C3AED),
                                shape = RoundedCornerShape(999.dp),
                                modifier = Modifier.align(Alignment.TopStart).padding(6.dp)
                            ) {
                                Text("NEW", color = Color.White, fontSize = 9.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp))
                            }
                        }
                        if (isCompleted) {
                            Surface(
                                color = Color(0xFFF3F4F6),
                                shape = CircleShape,
                                modifier = Modifier.align(Alignment.BottomEnd).padding(6.dp).size(24.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text("✓", color = Color(0xFF10B981), fontSize = 12.sp, fontWeight = FontWeight.ExtraBold)
                                }
                            }
                        } else if (pct > 0) {
                            Surface(
                                color = Color(0xFFEDE9FE),
                                shape = RoundedCornerShape(999.dp),
                                modifier = Modifier.align(Alignment.BottomEnd).padding(6.dp)
                            ) {
                                Text(
                                    text = "$pct%",
                                    color = Color(0xFF7C3AED),
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                )
                            }
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    Text(entry.title, fontWeight = FontWeight.Bold, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}
