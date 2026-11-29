package es.calendario.personal

import android.app.DownloadManager
import android.content.Context
import android.net.Uri
import android.os.Environment
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

data class AppUpdate(val versionName: String, val releaseNotes: String, val apkUrl: String)

object AppUpdateManager {
    private const val RELEASE_URL = "https://api.github.com/repos/rubenseglop/calendarioApp/releases/latest"

    suspend fun checkForUpdate(context: Context): AppUpdate? = withContext(Dispatchers.IO) {
        var connection: HttpURLConnection? = null
        try {
            connection = (URL(RELEASE_URL).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 8000
                readTimeout = 8000
                setRequestProperty("Accept", "application/vnd.github+json")
                setRequestProperty("X-GitHub-Api-Version", "2022-11-28")
                setRequestProperty("User-Agent", "Calendario-Android")
            }
            if (connection.responseCode != HttpURLConnection.HTTP_OK) return@withContext null
            val json = JSONObject(connection.inputStream.bufferedReader().use { it.readText() })
            if (json.optBoolean("draft", false) || json.optBoolean("prerelease", false)) return@withContext null
            val latest = json.optString("tag_name", "").removePrefix("v")
            if (latest.isBlank()) return@withContext null
            val current = context.packageManager.getPackageInfo(context.packageName, 0).versionName ?: "0"
            if (compareVersions(latest, current) <= 0) return@withContext null
            val assets = json.optJSONArray("assets") ?: return@withContext null
            var apk: String? = null
            for (i in 0 until assets.length()) {
                val asset = assets.optJSONObject(i) ?: continue
                if (asset.optString("name").endsWith(".apk", ignoreCase = true)) {
                    apk = asset.optString("browser_download_url")
                    if (!apk.isNullOrBlank()) break
                }
            }
            if (apk.isNullOrBlank()) return@withContext null
            AppUpdate(latest, json.optString("body", "").take(1200), apk)
        } catch (_: Exception) { null } finally { connection?.disconnect() }
    }

    fun downloadUpdate(context: Context, update: AppUpdate) {
        val request = DownloadManager.Request(Uri.parse(update.apkUrl)).apply {
            setTitle("Calendario ${update.versionName}")
            setDescription("Descargando actualización. Abre la notificación cuando termine para instalarla.")
            setMimeType("application/vnd.android.package-archive")
            setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
            setAllowedOverMetered(true)
            setAllowedOverRoaming(false)
            setDestinationInExternalFilesDir(context, Environment.DIRECTORY_DOWNLOADS, "Calendario-${update.versionName}.apk")
        }
        (context.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager).enqueue(request)
    }

    private fun compareVersions(first: String, second: String): Int {
        val a = first.split(".", "-", "_").map { it.toIntOrNull() ?: 0 }
        val b = second.split(".", "-", "_").map { it.toIntOrNull() ?: 0 }
        for (i in 0 until maxOf(a.size, b.size)) {
            val result = a.getOrElse(i) { 0 }.compareTo(b.getOrElse(i) { 0 })
            if (result != 0) return result
        }
        return 0
    }
}
