package com.example.pixelart.data

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

data class AppUpdateInfo(
    val versionCode: Int = 0,
    val versionName: String = "",
    val apkUrl: String = "",
    val notes: String = ""
)

sealed interface UpdateCheckResult {
    data class Available(val info: AppUpdateInfo) : UpdateCheckResult
    data object UpToDate : UpdateCheckResult
    data class Error(val message: String) : UpdateCheckResult
}

object AppUpdater {
    private const val VERSION_URL = "https://pixel-art.duckdns.org:8888/data/version.json"

    fun currentVersionCode(context: Context): Long {
        val info = context.packageManager.getPackageInfo(context.packageName, 0)
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            info.longVersionCode
        } else {
            @Suppress("DEPRECATION")
            info.versionCode.toLong()
        }
    }

    fun currentVersionName(context: Context): String =
        context.packageManager.getPackageInfo(context.packageName, 0).versionName ?: "1.0"

    suspend fun checkForUpdate(context: Context): UpdateCheckResult {
        val res = withTimeoutOrNull(6500L) {
            withContext(Dispatchers.IO) {
                var conn: HttpURLConnection? = null
                try {
                    val url = URL("$VERSION_URL?t=${System.currentTimeMillis()}")
                    conn = (url.openConnection() as HttpURLConnection).apply {
                        connectTimeout = 6000
                        readTimeout = 6000
                        useCaches = false
                        setRequestProperty("Connection", "close")
                    }
                    if (conn.responseCode != 200) {
                        return@withContext UpdateCheckResult.Error("Ошибка сервера: HTTP ${conn.responseCode}")
                    }
                    val raw = conn.inputStream.bufferedReader().use { it.readText() }
                    val obj = JSONObject(raw)
                    val remote = AppUpdateInfo(
                        versionCode = obj.optInt("versionCode", 0),
                        versionName = obj.optString("versionName", ""),
                        apkUrl = obj.optString("apkUrl", ""),
                        notes = obj.optString("notes", obj.optString("changelog", ""))
                    )
                    if (remote.versionCode > currentVersionCode(context) && remote.apkUrl.isNotBlank()) {
                        UpdateCheckResult.Available(remote)
                    } else {
                        UpdateCheckResult.UpToDate
                    }
                } catch (e: Exception) {
                    UpdateCheckResult.Error(e.localizedMessage ?: "Нет связи с сервером")
                } finally {
                    conn?.disconnect()
                }
            }
        }
        return res ?: UpdateCheckResult.Error("Таймаут проверки обновлений")
    }

    suspend fun downloadApk(
        context: Context,
        apkUrl: String,
        onProgress: (Float) -> Unit
    ): File? = withContext(Dispatchers.IO) {
        var conn: HttpURLConnection? = null
        try {
            val dir = File(context.cacheDir, "updates").apply { mkdirs() }
            val outFile = File(dir, "PixelArt.apk")
            val url = URL(apkUrl)
            conn = (url.openConnection() as HttpURLConnection).apply {
                connectTimeout = 10000
                readTimeout = 30000
                useCaches = false
                setRequestProperty("Accept-Encoding", "identity")
                setRequestProperty("Connection", "close")
            }
            if (conn.responseCode != 200) return@withContext null
            val total = conn.contentLengthLong.takeIf { it > 0L } ?: -1L
            conn.inputStream.buffered(64 * 1024).use { input ->
                outFile.outputStream().buffered(64 * 1024).use { output ->
                    val buf = ByteArray(64 * 1024)
                    var readTotal = 0L
                    var lastReportMs = 0L
                    while (true) {
                        val n = input.read(buf)
                        if (n <= 0) break
                        output.write(buf, 0, n)
                        readTotal += n
                        if (total > 0L) {
                            val now = System.currentTimeMillis()
                            if (now - lastReportMs >= 80L || readTotal >= total) {
                                lastReportMs = now
                                onProgress((readTotal.toFloat() / total).coerceIn(0f, 1f))
                            }
                        }
                    }
                    output.flush()
                }
            }
            outFile
        } catch (_: Exception) {
            null
        } finally {
            conn?.disconnect()
        }
    }

    fun installApk(context: Context, file: File): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && !context.packageManager.canRequestPackageInstalls()) {
            val permIntent = Intent(
                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:${context.packageName}")
            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(permIntent)
            return false
        }
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
        return true
    }
}
