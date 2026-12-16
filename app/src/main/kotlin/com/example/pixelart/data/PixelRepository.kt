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
import java.net.Proxy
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
    val boosters: BoosterState = BoosterState()
)

data class AppSettings(
    val sound: Boolean = true,
    val haptics: Boolean = true,
    val autoNext: Boolean = true
)

class PixelRepository(private val context: Context) {
    private val json = Json { ignoreUnknownKeys = true }
    private val prefs = context.getSharedPreferences("pixel_art_prefs", Context.MODE_PRIVATE)
    private val customFile = File(context.filesDir, "custom_arts.json")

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
            items.mapIndexed { idx, item ->
                val id = item.id.ifBlank {
                    if (item.dateKey.isNotBlank()) "daily-${item.dateKey}" else "daily-slot-${idx + 1}"
                }
                item.copy(id = id, category = item.category.ifBlank { "Ежедневное" })
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    suspend fun fetchVpsExtras(): List<ArtEntry> = withContext(Dispatchers.IO) {
        var conn: HttpURLConnection? = null
        try {
            val url = URL("https://pixel-art.duckdns.org:8888/data/vps-library.json?t=${System.currentTimeMillis()}")
            conn = (url.openConnection(Proxy.NO_PROXY) as HttpURLConnection).apply {
                connectTimeout = 5000
                readTimeout = 6000
            }
            if (conn.responseCode != 200) return@withContext emptyList()
            val body = conn.inputStream.bufferedReader().use { it.readText() }
            json.decodeFromString<List<ArtEntry>>(body)
        } catch (_: Exception) {
            emptyList()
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
        if (!f.exists()) return null
        val bytes = f.readBytes()
        if (bytes.size != totalCells) return null
        return BooleanArray(totalCells) { bytes[it].toInt() != 0 }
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
        if (raw.isBlank()) return emptyMap()
        val map = LinkedHashMap<String, Boolean>()
        for (part in raw.split('|')) {
            val eq = part.indexOf('=')
            if (eq > 0) {
                map[part.substring(0, eq)] = part.substring(eq + 1) == "1"
            }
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

    fun recordDailyActivity() {
        val today = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
        val set = HashSet(prefs.getStringSet("streak_days", emptySet()) ?: emptySet())
        if (set.add(today)) {
            prefs.edit().putStringSet("streak_days", set).apply()
        }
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
        return AppSettings(
            sound = prefs.getBoolean("s_sound", true),
            haptics = prefs.getBoolean("s_haptics", true),
            autoNext = prefs.getBoolean("s_auto_next", true)
        )
    }

    fun saveSettings(s: AppSettings) {
        prefs.edit()
            .putBoolean("s_sound", s.sound)
            .putBoolean("s_haptics", s.haptics)
            .putBoolean("s_auto_next", s.autoNext)
            .apply()
    }

    fun isDarkMode(): Boolean = prefs.getBoolean("dark_mode", false)
    fun setDarkMode(dark: Boolean) = prefs.edit().putBoolean("dark_mode", dark).apply()
    fun isAchCollapsed(): Boolean = prefs.getBoolean("ach_collapsed", false)
    fun setAchCollapsed(collapsed: Boolean) = prefs.edit().putBoolean("ach_collapsed", collapsed).apply()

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
            conn = (url.openConnection(Proxy.NO_PROXY) as HttpURLConnection).apply {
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
            boosters = loadBoosters()
        )
    }

    private fun applyBackup(backup: CloudBackup) {
        val editor = prefs.edit()
        editor.putString("player_name", backup.playerName.ifBlank { "Игрок" })
        editor.putStringSet("streak_days", backup.streakDays.toSet())
        editor.putString("started_map", backup.startedMapEncoded)
        for ((k, v) in backup.pctMap) {
            editor.putInt("pct_$k", v)
        }
        editor.putInt("b_hint", backup.boosters.hint)
        editor.putInt("b_wand", backup.boosters.wand)
        editor.putInt("b_bomb", backup.boosters.bomb)
        editor.apply()

        customFile.writeText(json.encodeToString(backup.customArts))
        for ((name, b64) in backup.progressFilesB64) {
            if (name.startsWith("prog_") && name.endsWith(".dat") && !name.contains("..")) {
                val bytes = Base64.decode(b64, Base64.DEFAULT)
                File(context.filesDir, name).writeBytes(bytes)
            }
        }
    }

    suspend fun authWithGoogle(idToken: String, fallbackName: String?): Result<Triple<String, Int, Boolean>> {
        val result = withTimeoutOrNull(12_000L) {
            withContext(Dispatchers.IO) {
                var conn: HttpURLConnection? = null
                try {
                    val url = URL("https://pixel-art.duckdns.org:8888/api/auth/google")
                    conn = (url.openConnection(Proxy.NO_PROXY) as HttpURLConnection).apply {
                        requestMethod = "POST"
                        connectTimeout = 6000
                        readTimeout = 8000
                        doOutput = true
                        setRequestProperty("Content-Type", "application/json")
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
                    val restored = if (backupElem is JsonObject) {
                        val backup = json.decodeFromJsonElement(CloudBackup.serializer(), backupElem)
                        applyBackup(backup)
                        true
                    } else {
                        false
                    }
                    Result.success(Triple(email, num, restored))
                } catch (t: Throwable) {
                    Result.failure(t)
                } finally {
                    conn?.disconnect()
                }
            }
        }
        return result ?: Result.failure(IllegalStateException("Таймаут ответа сервера"))
    }

    suspend fun syncToCloud(): Boolean {
        val syncTok = prefs.getString("sync_token", null)
        val idTok = prefs.getString("google_id_token", null)
        if (syncTok == null && idTok == null) return false
        return withTimeoutOrNull(12_000L) {
            withContext(Dispatchers.IO) {
                var conn: HttpURLConnection? = null
                try {
                    val url = URL("https://pixel-art.duckdns.org:8888/api/sync/save")
                    conn = (url.openConnection(Proxy.NO_PROXY) as HttpURLConnection).apply {
                        requestMethod = "POST"
                        connectTimeout = 6000
                        readTimeout = 8000
                        doOutput = true
                        setRequestProperty("Content-Type", "application/json")
                    }
                    val backupJson = json.encodeToString(buildBackup())
                    val body = buildString {
                        append('{')
                        if (syncTok != null) {
                            append("\"syncToken\":").append(json.encodeToString(syncTok)).append(',')
                        } else if (idTok != null) {
                            append("\"idToken\":").append(json.encodeToString(idTok)).append(',')
                        }
                        append("\"backup\":").append(backupJson).append('}')
                    }
                    conn.outputStream.use { it.write(body.toByteArray()) }
                    conn.responseCode == 200
                } catch (_: Exception) {
                    false
                } finally {
                    conn?.disconnect()
                }
            }
        } ?: false
    }
}
