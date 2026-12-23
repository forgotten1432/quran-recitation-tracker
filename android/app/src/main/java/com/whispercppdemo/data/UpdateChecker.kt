package com.whispercppdemo.data

import com.whispercppdemo.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

data class AppUpdateInfo(
    val versionName: String,
    val downloadUrl: String,
    val releasePageUrl: String,
    val releaseNotes: String,
)

sealed interface UpdateCheckResult {
    data object UpToDate : UpdateCheckResult
    data class Available(val info: AppUpdateInfo) : UpdateCheckResult
    data class Unavailable(val message: String) : UpdateCheckResult
}

/**
 * Checks for newer app releases from either:
 * 1) A simple JSON manifest (`latest.json` hosted on a personal website), OR
 * 2) GitHub Releases `/releases/latest` API JSON.
 */
object UpdateChecker {
    suspend fun check(feedUrl: String = BuildConfig.UPDATE_FEED_URL): UpdateCheckResult =
        withContext(Dispatchers.IO) {
            var conn: HttpURLConnection? = null
            try {
                conn = (URL(feedUrl).openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    connectTimeout = 6000
                    readTimeout = 6000
                    setRequestProperty("Accept", "application/vnd.github+json, application/json")
                    setRequestProperty("User-Agent", "KuranEzberStudyosu/${BuildConfig.VERSION_NAME}")
                }
                val code = conn.responseCode
                if (code !in 200..299) {
                    return@withContext UpdateCheckResult.Unavailable(
                        "Güncelleme sunucusuna şu an ulaşılamadı (HTTP $code)."
                    )
                }
                val body = conn.inputStream.bufferedReader().use { it.readText() }
                val json = JSONObject(body)

                // Support both custom latest.json and GitHub Releases API schema.
                val remoteVersion = (json.optString("versionName").ifBlank {
                    json.optString("tag_name")
                }).trim().removePrefix("v").removePrefix("V")

                val remoteCode = json.optInt("versionCode", -1)
                val releaseUrl = json.optString("releaseUrl").ifBlank {
                    json.optString("html_url")
                }
                var apkUrl = json.optString("apkUrl")
                if (apkUrl.isBlank() && json.has("assets")) {
                    val assets = json.getJSONArray("assets")
                    for (i in 0 until assets.length()) {
                        val asset = assets.getJSONObject(i)
                        val name = asset.optString("name")
                        if (name.endsWith(".apk", ignoreCase = true)) {
                            apkUrl = asset.optString("browser_download_url")
                            break
                        }
                    }
                }
                val notes = json.optString("releaseNotes").ifBlank {
                    json.optString("body")
                }.trim()

                if (remoteVersion.isBlank()) {
                    return@withContext UpdateCheckResult.Unavailable("Sürüm bilgisi okunamadı.")
                }

                val isNewer = (remoteCode > 0 && remoteCode > BuildConfig.VERSION_CODE) ||
                    compareSemVer(remoteVersion, BuildConfig.VERSION_NAME) > 0

                if (isNewer) {
                    UpdateCheckResult.Available(
                        AppUpdateInfo(
                            versionName = remoteVersion,
                            downloadUrl = apkUrl.ifBlank { releaseUrl },
                            releasePageUrl = releaseUrl.ifBlank { apkUrl },
                            releaseNotes = notes.ifBlank { "Yeni iyileştirmeler ve hata düzeltmeleri içerir." },
                        )
                    )
                } else {
                    UpdateCheckResult.UpToDate
                }
            } catch (_: Exception) {
                UpdateCheckResult.Unavailable("İnternet bağlantısı yok veya güncelleme sunucusu erişilemiyor.")
            } finally {
                conn?.disconnect()
            }
        }

    internal fun compareSemVer(remote: String, current: String): Int {
        val rParts = remote.split(".", "-").mapNotNull { it.toIntOrNull() }
        val cParts = current.split(".", "-").mapNotNull { it.toIntOrNull() }
        val len = maxOf(rParts.size, cParts.size)
        for (i in 0 until len) {
            val r = rParts.getOrElse(i) { 0 }
            val c = cParts.getOrElse(i) { 0 }
            if (r != c) return r.compareTo(c)
        }
        return 0
    }
}
