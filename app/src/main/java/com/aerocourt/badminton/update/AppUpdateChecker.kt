package com.aerocourt.badminton.update

import android.app.DownloadManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Environment
import com.aerocourt.badminton.model.APP_VERSION_NAME
import com.aerocourt.badminton.model.UpdateInfo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

object AppUpdateChecker {
    private const val LATEST_RELEASE_API = "https://api.github.com/repos/obbglobal/aerocourt-badminton-ai/releases/latest"
    private const val FALLBACK_RELEASE_URL = "https://github.com/obbglobal/aerocourt-badminton-ai/releases"

    suspend fun checkLatestRelease(): UpdateInfo? = withContext(Dispatchers.IO) {
        var conn: HttpURLConnection? = null
        try {
            conn = (URL(LATEST_RELEASE_API).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 6000
                readTimeout = 6000
                setRequestProperty("Accept", "application/vnd.github+json")
                setRequestProperty("User-Agent", "AeroCourt-Android/$APP_VERSION_NAME")
            }
            if (conn.responseCode !in 200..299) return@withContext null
            val body = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            val json = JSONObject(body)

            val rawTag = json.optString("tag_name", "").removePrefix("v").removePrefix("V").trim()
            if (rawTag.isEmpty()) return@withContext null

            val title = json.optString("name", "v$rawTag")
            val notes = json.optString("body", "")
            val htmlUrl = json.optString("html_url", FALLBACK_RELEASE_URL)

            var apkUrl = ""
            val assets = json.optJSONArray("assets")
            if (assets != null) {
                for (i in 0 until assets.length()) {
                    val item = assets.optJSONObject(i) ?: continue
                    val dl = item.optString("browser_download_url", "")
                    if (dl.endsWith(".apk", ignoreCase = true)) {
                        apkUrl = dl
                        break
                    }
                }
            }
            if (apkUrl.isEmpty()) {
                apkUrl = "https://github.com/obbglobal/aerocourt-badminton-ai/releases/download/v$rawTag/AeroCourt-Badminton-AI-v$rawTag.apk"
            }

            UpdateInfo(
                latestVersion = rawTag,
                releaseTitle = title,
                releaseNotes = notes,
                apkDownloadUrl = apkUrl,
                releasePageUrl = htmlUrl,
                hasNewerVersion = compareSemver(rawTag, APP_VERSION_NAME) > 0
            )
        } catch (_: Exception) {
            null
        } finally {
            conn?.disconnect()
        }
    }

    fun startApkDownload(context: Context, info: UpdateInfo): Boolean {
        return try {
            val dm = context.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
            val fileName = "AeroCourt-Badminton-AI-v${info.latestVersion}.apk"
            val req = DownloadManager.Request(Uri.parse(info.apkDownloadUrl))
                .setTitle("AeroCourt AI v${info.latestVersion}")
                .setDescription(fileName)
                .setMimeType("application/vnd.android.package-archive")
                .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                .setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, fileName)
            dm.enqueue(req)
            true
        } catch (_: Exception) {
            try {
                val browserIntent = Intent(Intent.ACTION_VIEW, Uri.parse(info.apkDownloadUrl)).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(browserIntent)
            } catch (_: Exception) {}
            false
        }
    }

    fun compareSemver(a: String, b: String): Int {
        val pa = a.split(".", "-").mapNotNull { it.toIntOrNull() }
        val pb = b.split(".", "-").mapNotNull { it.toIntOrNull() }
        val n = maxOf(pa.size, pb.size)
        for (i in 0 until n) {
            val va = pa.getOrElse(i) { 0 }
            val vb = pb.getOrElse(i) { 0 }
            if (va != vb) return va.compareTo(vb)
        }
        return 0
    }
}
