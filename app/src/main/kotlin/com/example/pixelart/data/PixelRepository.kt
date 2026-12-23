package com.example.pixelart.data

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.util.Base64
import com.example.pixelart.model.ArtEntry
import com.example.pixelart.model.DecodedArt
import com.example.pixelart.model.ThemeCollection
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

@Serializable
data class BoosterState(
    val hint: Int = 5,
    val wand: Int = 5,
    val bomb: Int = 5
)

@Serializable
data class CloudBackup(
    val playerName: String = "Игрок",
    val streakDays: List<String> = emptyList(),
    val startedMapEncoded: String = "",
    val pctMap: Map<String, Int> = emptyMap(),
    val customArts: List<ArtEntry> = emptyList(),
    val progressFilesB64: Map<String, String> = emptyMap(),
    val boosters: BoosterState = BoosterState(),
    val totalPixels: Int = 0,
    val bestStreak: Int = 0,
    val selectedFrame: Int = 0,
    val playerTitle: String = ""
)

data class AppSettings(
    val sound: Boolean = true,
    val musicEnabled: Boolean = false,
    val musicTrack: Int = 1, // 1=Листва, 2=Дождь, 3=Мелодия
    val haptics: Boolean = true,
    val autoNext: Boolean = true,
    val seasonalEffect: Boolean = true,
    val accentHue: Int = -1, // -1 = стандартная (Клубника/Мёд/Какао), 0..359 = свой оттенок
    val accentVivid: Boolean = false
)

data class PlayerStats(
    val level: Int,
    val rankTitle: String,
    val xp: Int,
    val xpIntoLevel: Int,
    val xpPerLevel: Int,
    val totalPixels: Int,
    val bestStreak: Int,
    val completedCount: Int
)

class PixelRepository(private val context: Context) {
    private val json = Json { ignoreUnknownKeys = true }
    private val prefs = context.getSharedPreferences("pixel_art_prefs", Context.MODE_PRIVATE)
    private val customFile = File(context.filesDir, "custom_arts.json")
    private val vpsLibCacheFile = File(context.filesDir, "vps_library_cache.json")
    private val vpsThemesCacheFile = File(context.filesDir, "vps_themes_cache.json")
    private val vpsDailyCacheFile = File(context.filesDir, "vps_daily_cache.json")

    suspend fun loadLibrary(): List<ArtEntry> = withContext(Dispatchers.IO) {
        try {
            val raw = context.assets.open("catalog.json").bufferedReader().use { it.readText() }
            json.decodeFromString<List<ArtEntry>>(raw)
        } catch (_: Exception) {
            emptyList()
        }
    }

    suspend fun loadDaily(): List<ArtEntry> = withContext(Dispatchers.IO) {
        try {
            val raw = context.assets.open("daily.json").bufferedReader().use { it.readText() }
            val items = json.decodeFromString<List<ArtEntry>>(raw)
            val mapped = items.mapIndexed { idx, item ->
                val id = item.id.ifBlank {
                    if (item.dateKey.isNotBlank()) "daily-${item.dateKey}" else "daily-slot-${idx + 1}"
                }
                item.copy(id = id, category = item.category.ifBlank { "Ежедневное" })
            }
            if (mapped.isEmpty()) return@withContext emptyList()
            val cal = java.util.Calendar.getInstance()
            val todayKey = String.format(
                java.util.Locale.US,
                "%04d-%02d-%02d",
                cal.get(java.util.Calendar.YEAR),
                cal.get(java.util.Calendar.MONTH) + 1,
                cal.get(java.util.Calendar.DAY_OF_MONTH)
            )
            val exactIdx = mapped.indexOfFirst { it.dateKey == todayKey }
            val startIdx = if (exactIdx >= 0) exactIdx else (cal.get(java.util.Calendar.DAY_OF_MONTH) - 1) % mapped.size
            // Order today first, then previous days backwards without duplicates
            val ordered = ArrayList<ArtEntry>(mapped.size)
            for (offset in 0 until mapped.size) {
                val i = ((startIdx - offset) % mapped.size + mapped.size) % mapped.size
                ordered.add(mapped[i])
            }
            ordered
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun loadCachedVpsExtras(): List<ArtEntry> {
        return try {
            if (!vpsLibCacheFile.exists()) return emptyList()
            json.decodeFromString<List<ArtEntry>>(vpsLibCacheFile.readText())
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun loadCachedVpsThemes(): List<ThemeCollection> {
        return try {
            if (!vpsThemesCacheFile.exists()) return emptyList()
            json.decodeFromString<List<ThemeCollection>>(vpsThemesCacheFile.readText())
        } catch (_: Exception) {
            emptyList()
        }
    }

    suspend fun fetchVpsExtras(): List<ArtEntry> = withContext(Dispatchers.IO) {
        var conn: HttpURLConnection? = null
        try {
            val url = URL("https://pixel-art.duckdns.org:8888/data/vps-library.json?t=${System.currentTimeMillis()}")
            conn = (url.openConnection() as HttpURLConnection).apply {
                connectTimeout = 5000
                readTimeout = 6000
            }
            if (conn.responseCode != 200) return@withContext loadCachedVpsExtras()
            val body = conn.inputStream.bufferedReader().use { it.readText() }
            val parsed = json.decodeFromString<List<ArtEntry>>(body)
            if (parsed.isNotEmpty()) {
                vpsLibCacheFile.writeText(body)
            }
            parsed
        } catch (_: Exception) {
            loadCachedVpsExtras()
        } finally {
            conn?.disconnect()
        }
    }

    suspend fun fetchVpsThemes(): List<ThemeCollection> = withContext(Dispatchers.IO) {
        var conn: HttpURLConnection? = null
        try {
            val url = URL("https://pixel-art.duckdns.org:8888/data/vps-themes.json?t=${System.currentTimeMillis()}")
            conn = (url.openConnection() as HttpURLConnection).apply {
                connectTimeout = 5000
                readTimeout = 6000
            }
            if (conn.responseCode != 200) return@withContext loadCachedVpsThemes()
            val body = conn.inputStream.bufferedReader().use { it.readText() }
            val parsed = json.decodeFromString<List<ThemeCollection>>(body)
            if (parsed.isNotEmpty()) {
                vpsThemesCacheFile.writeText(body)
            }
            parsed
        } catch (_: Exception) {
            loadCachedVpsThemes()
        } finally {
            conn?.disconnect()
        }
    }

    fun loadCachedVpsDaily(): List<ArtEntry> {
        return try {
            if (!vpsDailyCacheFile.exists()) return emptyList()
            json.decodeFromString<List<ArtEntry>>(vpsDailyCacheFile.readText()).mapIndexed { idx, item ->
                val id = item.id.ifBlank {
                    if (item.dateKey.isNotBlank()) "daily-${item.dateKey}" else "daily-slot-${idx + 1}"
                }
                item.copy(id = id, category = item.category.ifBlank { "Ежедневное" })
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    suspend fun fetchVpsDaily(): List<ArtEntry> = withContext(Dispatchers.IO) {
        var conn: HttpURLConnection? = null
        try {
            val url = URL("https://pixel-art.duckdns.org:8888/data/vps-daily.json?t=${System.currentTimeMillis()}")
            conn = (url.openConnection() as HttpURLConnection).apply {
                connectTimeout = 5000
                readTimeout = 6000
            }
            if (conn.responseCode != 200) return@withContext loadCachedVpsDaily()
            val body = conn.inputStream.bufferedReader().use { it.readText() }
            val parsed = json.decodeFromString<List<ArtEntry>>(body)
            if (parsed.isNotEmpty()) {
                vpsDailyCacheFile.writeText(body)
            }
            parsed.mapIndexed { idx, item ->
                val id = item.id.ifBlank {
                    if (item.dateKey.isNotBlank()) "daily-${item.dateKey}" else "daily-slot-${idx + 1}"
                }
                item.copy(id = id, category = item.category.ifBlank { "Ежедневное" })
            }
        } catch (_: Exception) {
            loadCachedVpsDaily()
        } finally {
            conn?.disconnect()
        }
    }

    fun loadThemes(): List<ThemeCollection> {
        return try {
            val raw = context.assets.open("themes.json").bufferedReader().use { it.readText() }
            json.decodeFromString<List<ThemeCollection>>(raw)
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun loadCustomArts(): List<ArtEntry> {
        return try {
            if (!customFile.exists()) return emptyList()
            json.decodeFromString<List<ArtEntry>>(customFile.readText())
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun saveCustomArt(entry: ArtEntry) {
        val list = loadCustomArts().filter { it.id != entry.id }.toMutableList()
        list.add(0, entry)
        customFile.writeText(json.encodeToString(list.take(30)))
    }

    fun deleteCustomArt(artId: String) {
        val list = loadCustomArts().filter { it.id != artId }
        customFile.writeText(json.encodeToString(list))
        deleteProgress(artId)
    }

    fun loadProgress(artId: String, totalCells: Int): BooleanArray? {
        val f = File(context.filesDir, "prog_${artId.replace(Regex("[^a-zA-Z0-9_-]"), "_")}.dat")
        if (f.exists()) {
            val bytes = f.readBytes()
            if (bytes.size == totalCells) {
                return BooleanArray(totalCells) { bytes[it].toInt() != 0 }
            }
        }
        // Self-heal: if art is marked 100% completed but .dat file was missing, show it fully colored
        if (prefs.getInt("pct_$artId", 0) >= 100) {
            return BooleanArray(totalCells) { true }
        }
        return null
    }

    fun saveProgress(
        artId: String,
        filled: BooleanArray,
        completed: Boolean,
        hasPaintedCells: Boolean = true,
        pct: Int = if (completed) 100 else 0
    ) {
        try {
            val safeName = artId.replace(Regex("[^a-zA-Z0-9_-]"), "_")
            val f = File(context.filesDir, "prog_$safeName.dat")
            if (!hasPaintedCells) {
                if (f.exists()) f.delete()
                removeStartedId(artId)
                return
            }
            val bytes = ByteArray(filled.size) { if (filled[it]) 1 else 0 }
            f.writeBytes(bytes)
            markStartedId(artId, completed, pct)
        } catch (_: Exception) {
            // Ignore disk write errors
        }
    }

    fun deleteProgress(artId: String) {
        val safeName = artId.replace(Regex("[^a-zA-Z0-9_-]"), "_")
        val f = File(context.filesDir, "prog_$safeName.dat")
        if (f.exists()) f.delete()
        removeStartedId(artId)
    }

    fun clearCompleted(): Int {
        val map = LinkedHashMap(getStartedMap())
        var count = 0
        for ((id, done) in map.entries.toList()) {
            if (done) {
                deleteProgress(id)
                count++
            }
        }
        return count
    }

    fun getStartedMap(): Map<String, Boolean> {
        val raw = prefs.getString("started_map", "") ?: ""
        val map = LinkedHashMap<String, Boolean>()
        if (raw.isNotBlank()) {
            for (part in raw.split('|')) {
                val eq = part.indexOf('=')
                if (eq > 0) {
                    map[part.substring(0, eq)] = part.substring(eq + 1) == "1"
                }
            }
        }
        // Self-heal: any art with saved pct_ >= 100 is completed (true), 1..99 is in-progress (false)
        var healed = false
        for ((k, v) in prefs.all) {
            if (k.startsWith("pct_") && v is Int && v > 0) {
                val id = k.removePrefix("pct_")
                if (v >= 100 && map[id] != true) {
                    map[id] = true
                    healed = true
                } else if (v in 1..99 && !map.containsKey(id)) {
                    map[id] = false
                    healed = true
                }
            }
        }
        if (healed) {
            val encoded = map.entries.joinToString("|") { "${it.key}=${if (it.value) 1 else 0}" }
            prefs.edit().putString("started_map", encoded).apply()
        }
        return map
    }

    private fun markStartedId(artId: String, completed: Boolean, pct: Int = if (completed) 100 else 0) {
        val map = LinkedHashMap(getStartedMap())
        map[artId] = completed
        val encoded = map.entries.joinToString("|") { "${it.key}=${if (it.value) 1 else 0}" }
        prefs.edit()
            .putString("started_map", encoded)
            .putInt("pct_$artId", if (completed) 100 else pct.coerceIn(0, 99))
            .apply()
    }

    private fun removeStartedId(artId: String) {
        val map = LinkedHashMap(getStartedMap())
        map.remove(artId)
        val encoded = map.entries.joinToString("|") { "${it.key}=${if (it.value) 1 else 0}" }
        prefs.edit()
            .putString("started_map", encoded)
            .remove("pct_$artId")
            .apply()
    }

    fun getProgressPctMap(): Map<String, Int> {
        val out = HashMap<String, Int>()
        for ((k, v) in prefs.all) {
            if (k.startsWith("pct_") && v is Int) {
                out[k.removePrefix("pct_")] = v
            }
        }
        return out
    }

    fun getOrAssignPlayerNumber(): Int {
        val existing = prefs.getInt("player_number", 0)
        if (existing > 0) return existing
        val num = (1000..99999).random()
        prefs.edit().putInt("player_number", num).apply()
        return num
    }

    fun getPlayerName(): String =
        prefs.getString("player_name", "Игрок") ?: "Игрок"

    fun setPlayerName(name: String) {
        val clean = name.trim().ifBlank { "Игрок" }.take(24)
        prefs.edit().putString("player_name", clean).apply()
    }

    fun saveAvatar(source: Bitmap): Bitmap? {
        return try {
            val size = minOf(source.width, source.height).coerceAtLeast(1)
            val x = (source.width - size) / 2
            val y = (source.height - size) / 2
            val cropped = Bitmap.createBitmap(source, x, y, size, size)
            val scaled = Bitmap.createScaledBitmap(cropped, 192, 192, true)
            if (cropped != source && cropped != scaled) cropped.recycle()
            File(context.filesDir, "avatar.png").outputStream().use { out ->
                scaled.compress(Bitmap.CompressFormat.PNG, 95, out)
            }
            scaled
        } catch (_: Throwable) {
            null
        }
    }

    fun loadAvatar(): Bitmap? {
        return try {
            val f = File(context.filesDir, "avatar.png")
            if (!f.exists()) null else android.graphics.BitmapFactory.decodeFile(f.absolutePath)
        } catch (_: Throwable) {
            null
        }
    }

    fun recordDailyActivity() {
        val today = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
        val set = HashSet(prefs.getStringSet("streak_days", emptySet()) ?: emptySet())
        if (set.add(today)) {
            prefs.edit().putStringSet("streak_days", set).apply()
        }
        val cur = getDailyStreak()
        if (cur > prefs.getInt("best_streak", 0)) {
            prefs.edit().putInt("best_streak", cur).apply()
        }
    }

    fun getBestStreak(): Int = maxOf(prefs.getInt("best_streak", 0), getDailyStreak())

    fun loadFavorites(): Set<String> = prefs.getStringSet("favorite_art_ids", emptySet())?.toSet() ?: emptySet()

    fun toggleFavorite(id: String): Set<String> {
        val cur = HashSet(prefs.getStringSet("favorite_art_ids", emptySet()) ?: emptySet())
        if (!cur.add(id)) cur.remove(id)
        prefs.edit().putStringSet("favorite_art_ids", cur).apply()
        return cur
    }

    fun addPixelsPainted(delta: Int) {
        if (delta <= 0) return
        val total = prefs.getInt("total_pixels_painted", 0) + delta
        prefs.edit().putInt("total_pixels_painted", total).apply()
    }

    fun getTotalPixelsPainted(completedCount: Int): Int {
        val stored = prefs.getInt("total_pixels_painted", 0)
        return maxOf(stored, completedCount * 450)
    }

    fun getSelectedFrame(): Int = prefs.getInt("avatar_frame", 0)
    fun setSelectedFrame(idx: Int) = prefs.edit().putInt("avatar_frame", idx).apply()

    fun getPlayerTitle(): String = prefs.getString("player_title", "") ?: ""
    fun setPlayerTitle(title: String) = prefs.edit().putString("player_title", title.trim().take(28)).apply()

    fun isReminderEnabled(): Boolean = prefs.getBoolean("streak_reminder_enabled", false)
    fun setReminderEnabled(enabled: Boolean) = prefs.edit().putBoolean("streak_reminder_enabled", enabled).apply()

    fun computePlayerStats(completedCount: Int, streak: Int): PlayerStats {
        val best = maxOf(getBestStreak(), streak)
        val pixels = getTotalPixelsPainted(completedCount)
        val xp = completedCount * 120 + best * 40 + (pixels / 25)
        val xpPerLevel = 250
        val level = 1 + (xp / xpPerLevel)
        val rank = when {
            level >= 12 -> "Легенда пикселей"
            level >= 8 -> "Виртуоз"
            level >= 5 -> "Пиксель-мастер"
            level >= 3 -> "Художник"
            level >= 2 -> "Любитель"
            else -> "Новичок"
        }
        return PlayerStats(
            level = level,
            rankTitle = rank,
            xp = xp,
            xpIntoLevel = xp % xpPerLevel,
            xpPerLevel = xpPerLevel,
            totalPixels = pixels,
            bestStreak = best,
            completedCount = completedCount
        )
    }

    fun isTodayActive(): Boolean {
        val today = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
        val set = prefs.getStringSet("streak_days", emptySet()) ?: emptySet()
        return set.contains(today)
    }

    fun getDailyStreak(): Int {
        val set = prefs.getStringSet("streak_days", emptySet()) ?: emptySet()
        if (set.isEmpty()) return 0
        val fmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        val cal = Calendar.getInstance()
        var streak = 0
        for (i in 0 until 365) {
            val key = fmt.format(cal.time)
            if (set.contains(key)) {
                streak++
            } else if (i > 0) {
                break
            }
            cal.add(Calendar.DAY_OF_YEAR, -1)
        }
        return streak
    }

    fun grantDailyReward(artId: String): Boolean {
        if (!artId.startsWith("daily")) return false
        val rewarded = HashSet(prefs.getStringSet("daily_rewarded", emptySet()) ?: emptySet())
        if (!rewarded.add(artId)) return false
        prefs.edit()
            .putStringSet("daily_rewarded", rewarded)
            .putInt("b_hint", prefs.getInt("b_hint", 5) + 1)
            .putInt("b_wand", prefs.getInt("b_wand", 5) + 1)
            .putInt("b_bomb", prefs.getInt("b_bomb", 5) + 1)
            .apply()
        return true
    }

    fun loadBoosters(): BoosterState {
        return BoosterState(
            hint = prefs.getInt("b_hint", 5),
            wand = prefs.getInt("b_wand", 5),
            bomb = prefs.getInt("b_bomb", 5)
        )
    }

    fun consumeBooster(kind: String): Boolean {
        val key = "b_$kind"
        val cur = prefs.getInt(key, 5)
        if (cur <= 0) return false
        prefs.edit().putInt(key, cur - 1).apply()
        return true
    }

    fun loadSettings(): AppSettings {
        val savedTrack = prefs.getInt("s_music_track", 1)
        val enabled = prefs.getBoolean("s_music_enabled", savedTrack > 0 && prefs.contains("s_music_track"))
        return AppSettings(
            sound = prefs.getBoolean("s_sound", true),
            musicEnabled = enabled,
            musicTrack = savedTrack.coerceIn(1, 3),
            haptics = prefs.getBoolean("s_haptics", true),
            autoNext = prefs.getBoolean("s_auto_next", true),
            seasonalEffect = prefs.getBoolean("s_seasonal_effect", true),
            accentHue = prefs.getInt("s_accent_hue", -1),
            accentVivid = prefs.getBoolean("s_accent_vivid", false)
        )
    }

    fun saveSettings(s: AppSettings) {
        prefs.edit()
            .putBoolean("s_sound", s.sound)
            .putBoolean("s_music_enabled", s.musicEnabled)
            .putInt("s_music_track", s.musicTrack.coerceIn(1, 3))
            .putBoolean("s_haptics", s.haptics)
            .putBoolean("s_auto_next", s.autoNext)
            .putBoolean("s_seasonal_effect", s.seasonalEffect)
            .putInt("s_accent_hue", s.accentHue)
            .putBoolean("s_accent_vivid", s.accentVivid)
            .apply()
    }

    fun isDarkMode(): Boolean = prefs.getBoolean("dark_mode", false)
    fun setDarkMode(dark: Boolean) = prefs.edit().putBoolean("dark_mode", dark).apply()

    fun loadSeenIds(): Set<String> = prefs.getStringSet("seen_art_ids", emptySet())?.toSet() ?: emptySet()

    fun markArtSeen(id: String) {
        val current = HashSet(prefs.getStringSet("seen_art_ids", emptySet()) ?: emptySet())
        if (current.add(id)) {
            prefs.edit().putStringSet("seen_art_ids", current).apply()
        }
    }
    fun isAchCollapsed(): Boolean = prefs.getBoolean("ach_collapsed", false)
    fun setAchCollapsed(collapsed: Boolean) = prefs.edit().putBoolean("ach_collapsed", collapsed).apply()
    fun isTutorialSeen(): Boolean = prefs.getBoolean("canvas_tutorial_seen", false)
    fun setTutorialSeen(seen: Boolean) = prefs.edit().putBoolean("canvas_tutorial_seen", seen).apply()

    suspend fun savePngToGallery(art: DecodedArt): Boolean = withContext(Dispatchers.IO) {
        var bmp: Bitmap? = null
        try {
            val maxDim = maxOf(art.cols, art.rows, 1)
            val scale = maxOf(4, 720 / maxDim).coerceAtMost(12)
            bmp = Bitmap.createBitmap(art.cols * scale, art.rows * scale, Bitmap.Config.ARGB_8888)
            val canvas = android.graphics.Canvas(bmp)
            canvas.drawColor(android.graphics.Color.WHITE)
            val paint = android.graphics.Paint()
            for (r in 0 until art.rows) {
                for (c in 0 until art.cols) {
                    val idx = art.grid[r * art.cols + c]
                    if (idx >= 0 && idx < art.colors.size) {
                        paint.color = art.colors[idx]
                        canvas.drawRect(
                            (c * scale).toFloat(),
                            (r * scale).toFloat(),
                            ((c + 1) * scale).toFloat(),
                            ((r + 1) * scale).toFloat(),
                            paint
                        )
                    }
                }
            }
            val filename = "PixelArt_${System.currentTimeMillis()}.png"
            val values = ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, filename)
                put(MediaStore.Images.Media.MIME_TYPE, "image/png")
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    put(MediaStore.Images.Media.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/PixelArt")
                }
            }
            val uri = context.contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                ?: return@withContext false
            val saved = context.contentResolver.openOutputStream(uri)?.use { out ->
                bmp.compress(Bitmap.CompressFormat.PNG, 100, out)
            } ?: false
            if (!saved) {
                context.contentResolver.delete(uri, null, null)
            }
            saved
        } catch (_: Throwable) {
            false
        } finally {
            bmp?.recycle()
        }
    }

    fun getGoogleEmail(): String? = prefs.getString("google_email", null)

    fun signOutGoogle() {
        prefs.edit()
            .remove("google_email")
            .remove("google_id_token")
            .remove("sync_token")
            .apply()
    }

    suspend fun registerServerPlayerNumberIfNeeded(): Int = withContext(Dispatchers.IO) {
        if (prefs.getBoolean("player_number_from_server", false)) {
            return@withContext getOrAssignPlayerNumber()
        }
        var conn: HttpURLConnection? = null
        try {
            val url = URL("https://pixel-art.duckdns.org:8888/api/player/register")
            conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = 5000
                readTimeout = 5000
                doOutput = true
            }
            if (conn.responseCode == 200) {
                val raw = conn.inputStream.bufferedReader().use { it.readText() }
                val obj = json.parseToJsonElement(raw).jsonObject
                val num = obj["playerNumber"]?.jsonPrimitive?.intOrNull ?: 0
                if (num > 0) {
                    prefs.edit()
                        .putInt("player_number", num)
                        .putBoolean("player_number_from_server", true)
                        .apply()
                    return@withContext num
                }
            }
        } catch (_: Exception) {
        } finally {
            conn?.disconnect()
        }
        getOrAssignPlayerNumber()
    }

    private fun buildBackup(): CloudBackup {
        val progMap = HashMap<String, String>()
        context.filesDir.listFiles()?.forEach { f ->
            if (f.name.startsWith("prog_") && f.name.endsWith(".dat")) {
                progMap[f.name] = Base64.encodeToString(f.readBytes(), Base64.NO_WRAP)
            }
        }
        return CloudBackup(
            playerName = getPlayerName(),
            streakDays = (prefs.getStringSet("streak_days", emptySet()) ?: emptySet()).toList(),
            startedMapEncoded = prefs.getString("started_map", "") ?: "",
            pctMap = getProgressPctMap(),
            customArts = loadCustomArts(),
            progressFilesB64 = progMap,
            boosters = loadBoosters(),
            totalPixels = prefs.getInt("total_pixels_painted", 0),
            bestStreak = getBestStreak(),
            selectedFrame = getSelectedFrame(),
            playerTitle = getPlayerTitle()
        )
    }

    private fun isBackupEmpty(b: CloudBackup): Boolean {
        return b.startedMapEncoded.isBlank() &&
            b.pctMap.isEmpty() &&
            b.streakDays.isEmpty() &&
            b.customArts.isEmpty() &&
            b.progressFilesB64.isEmpty() &&
            b.totalPixels <= 0 &&
            b.bestStreak <= 0
    }

    private fun mergeBackup(backup: CloudBackup) {
        // Never wipe local progress with an empty cloud backup
        if (isBackupEmpty(backup)) return

        val editor = prefs.edit()

        // Keep non-default player name
        val localName = getPlayerName()
        if (backup.playerName.isNotBlank() && backup.playerName != "Игрок") {
            editor.putString("player_name", backup.playerName)
        } else if (localName.isBlank()) {
            editor.putString("player_name", "Игрок")
        }

        // Union streak days
        val localStreak = prefs.getStringSet("streak_days", emptySet()) ?: emptySet()
        editor.putStringSet("streak_days", localStreak + backup.streakDays)

        // Merge started_map (true = completed wins over false = in progress)
        val mergedStarted = LinkedHashMap<String, Boolean>(getStartedMap())
        if (backup.startedMapEncoded.isNotBlank()) {
            backup.startedMapEncoded.split("|").forEach { token ->
                val eq = token.indexOf('=')
                if (eq > 0) {
                    val k = token.substring(0, eq)
                    val v = token.substring(eq + 1) == "1"
                    val prev = mergedStarted[k]
                    if (prev == null || v) mergedStarted[k] = v
                }
            }
        }
        val encodedStarted = mergedStarted.entries.joinToString("|") { (k, v) -> "$k=${if (v) 1 else 0}" }
        editor.putString("started_map", encodedStarted)

        // Merge progress percentages (keep max %) and keep started_map in sync
        val localPct = getProgressPctMap()
        val allPctKeys = localPct.keys + backup.pctMap.keys
        for (k in allPctKeys) {
            val lv = localPct[k] ?: 0
            val cv = backup.pctMap[k] ?: 0
            val best = maxOf(lv, cv)
            if (best > 0) editor.putInt("pct_$k", best)
            if (best >= 100) {
                mergedStarted[k] = true
            } else if (best in 1..99 && !mergedStarted.containsKey(k)) {
                mergedStarted[k] = false
            }
        }
        val finalEncodedStarted = mergedStarted.entries.joinToString("|") { (k, v) -> "$k=${if (v) 1 else 0}" }
        editor.putString("started_map", finalEncodedStarted)

        // Boosters: keep max of each
        val lb = loadBoosters()
        editor.putInt("b_hint", maxOf(lb.hint, backup.boosters.hint))
        editor.putInt("b_wand", maxOf(lb.wand, backup.boosters.wand))
        editor.putInt("b_bomb", maxOf(lb.bomb, backup.boosters.bomb))

        // Stats: keep max
        val localPixels = prefs.getInt("total_pixels_painted", 0)
        editor.putInt("total_pixels_painted", maxOf(localPixels, backup.totalPixels))
        editor.putInt("best_streak", maxOf(getBestStreak(), backup.bestStreak))

        if (backup.selectedFrame != 0) editor.putInt("avatar_frame", backup.selectedFrame)
        if (backup.playerTitle.isNotBlank()) editor.putString("player_title", backup.playerTitle)
        editor.apply()

        // Merge custom arts by id (preserve both local and cloud)
        val localCustom = loadCustomArts()
        val byId = LinkedHashMap<String, ArtEntry>()
        for (a in localCustom) byId[a.id] = a
        for (a in backup.customArts) {
            if (!byId.containsKey(a.id)) byId[a.id] = a
        }
        if (byId.isNotEmpty()) {
            customFile.writeText(json.encodeToString(byId.values.toList()))
        }

        // Merge progress files: write from cloud if missing locally or if cloud has higher progress
        for ((name, b64) in backup.progressFilesB64) {
            if (name.startsWith("prog_") && name.endsWith(".dat") && !name.contains("..")) {
                val target = File(context.filesDir, name)
                val cloudBytes = Base64.decode(b64, Base64.DEFAULT)
                if (!target.exists()) {
                    target.writeBytes(cloudBytes)
                } else {
                    val localBytes = target.readBytes()
                    val localFilled = localBytes.count { it != 0.toByte() }
                    val cloudFilled = cloudBytes.count { it != 0.toByte() }
                    if (cloudFilled > localFilled) {
                        target.writeBytes(cloudBytes)
                    }
                }
            }
        }
    }

    suspend fun authWithGoogle(idToken: String, fallbackName: String?): Result<Triple<String, Int, Boolean>> {
        val result = withTimeoutOrNull(35_000L) {
            withContext(Dispatchers.IO) {
                var lastErr: Throwable? = null
                for (attempt in 1..3) {
                    var conn: HttpURLConnection? = null
                    try {
                        val url = URL("https://pixel-art.duckdns.org:8888/api/auth/google")
                        conn = (url.openConnection() as HttpURLConnection).apply {
                            requestMethod = "POST"
                            connectTimeout = 10_000
                            readTimeout = 20_000
                            doOutput = true
                            useCaches = false
                            setRequestProperty("Content-Type", "application/json")
                            setRequestProperty("Connection", "close")
                        }
                        val body = """{"idToken":${json.encodeToString(idToken)},"playerNumber":${getOrAssignPlayerNumber()}}"""
                        conn.outputStream.use { it.write(body.toByteArray()) }
                        val code = conn.responseCode
                        val raw = (if (code in 200..299) conn.inputStream else conn.errorStream)
                            ?.bufferedReader()?.use { it.readText() } ?: ""
                        if (code != 200) {
                            return@withContext Result.failure(IllegalStateException("HTTP $code: $raw"))
                        }
                        val obj = json.parseToJsonElement(raw).jsonObject
                        val email = obj["email"]?.jsonPrimitive?.content ?: ""
                        val num = obj["playerNumber"]?.jsonPrimitive?.intOrNull ?: getOrAssignPlayerNumber()
                        val syncTok = obj["syncToken"]?.jsonPrimitive?.content
                        val ed = prefs.edit()
                            .putString("google_id_token", idToken)
                            .putString("google_email", email)
                            .putInt("player_number", num)
                            .putBoolean("player_number_from_server", true)
                        if (!syncTok.isNullOrBlank()) ed.putString("sync_token", syncTok)
                        ed.apply()
                        if (!fallbackName.isNullOrBlank() && getPlayerName() == "Игрок") {
                            setPlayerName(fallbackName)
                        }
                        val backupElem = obj["backup"]
                        val restored = if (backupElem is JsonObject && backupElem.isNotEmpty()) {
                            val backup = json.decodeFromJsonElement(CloudBackup.serializer(), backupElem)
                            val hadData = !isBackupEmpty(backup)
                            mergeBackup(backup)
                            hadData
                        } else {
                            false
                        }
                        return@withContext Result.success(Triple(email, num, restored))
                    } catch (t: Throwable) {
                        lastErr = t
                        if (attempt < 3) {
                            try { Thread.sleep(600L) } catch (_: InterruptedException) {}
                        }
                    } finally {
                        conn?.disconnect()
                    }
                }
                Result.failure(lastErr ?: IllegalStateException("Ошибка соединения с сервером"))
            }
        }
        return result ?: Result.failure(IllegalStateException("Таймаут ответа сервера"))
    }

    suspend fun syncToCloud(): Boolean = syncToCloudWithReason().isSuccess

    suspend fun syncToCloudWithReason(): Result<Unit> {
        val syncTok = prefs.getString("sync_token", null)
        val idTok = prefs.getString("google_id_token", null)
        if (syncTok == null && idTok == null) {
            return Result.failure(IllegalStateException("Сначала войдите в Google-аккаунт"))
        }
        val res = withTimeoutOrNull(22_000L) {
            withContext(Dispatchers.IO) {
                val backupJson = json.encodeToString(buildBackup())
                val bodyBytes = buildString {
                    append('{')
                    if (syncTok != null) {
                        append("\"syncToken\":").append(json.encodeToString(syncTok)).append(',')
                    } else if (idTok != null) {
                        append("\"idToken\":").append(json.encodeToString(idTok)).append(',')
                    }
                    append("\"backup\":").append(backupJson).append('}')
                }.toByteArray(Charsets.UTF_8)

                var lastErr = "Нет связи с сервером"
                for (attempt in 1..2) {
                    var conn: HttpURLConnection? = null
                    try {
                        val url = URL("https://pixel-art.duckdns.org:8888/api/sync/save")
                        conn = (url.openConnection() as HttpURLConnection).apply {
                            requestMethod = "POST"
                            connectTimeout = 7_000
                            readTimeout = 12_000
                            doOutput = true
                            useCaches = false
                            setFixedLengthStreamingMode(bodyBytes.size)
                            setRequestProperty("Content-Type", "application/json; charset=utf-8")
                            setRequestProperty("Connection", "close")
                        }
                        conn.outputStream.use { it.write(bodyBytes) }
                        val code = conn.responseCode
                        if (code == 200) return@withContext Result.success(Unit)
                        val errBody = conn.errorStream?.bufferedReader()?.use { it.readText() }?.take(120) ?: ""
                        if (code == 401 || code == 403) {
                            return@withContext Result.failure(
                                IllegalStateException("Сессия устарела — нажмите «Выйти» и войдите заново")
                            )
                        }
                        if (code == 413) {
                            return@withContext Result.failure(
                                IllegalStateException("Слишком большой размер бэкапа (HTTP 413)")
                            )
                        }
                        lastErr = "Ошибка сервера HTTP $code" + if (errBody.isNotBlank()) ": $errBody" else ""
                        if (code in 400..499) break
                    } catch (e: Exception) {
                        lastErr = "Нет связи с сервером (${e.javaClass.simpleName})"
                        if (attempt < 2) {
                            try { Thread.sleep(500L) } catch (_: InterruptedException) {}
                        }
                    } finally {
                        conn?.disconnect()
                    }
                }
                Result.failure(IllegalStateException(lastErr))
            }
        }
        return res ?: Result.failure(IllegalStateException("Превышено время ожидания сервера"))
    }
}
