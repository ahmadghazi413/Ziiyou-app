package com.example.util

import android.content.Context
import android.content.Intent
import android.net.Uri
import com.example.BuildConfig
import com.example.data.FirestoreRepository
import com.example.model.AppUpdateInfo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject

object UpdateChecker {

    private const val GITHUB_LATEST_RELEASE_URL =
        "https://api.github.com/repos/ahmadghazi413/Ruangtemu-zoom/releases/latest"
    private const val GITHUB_RELEASES_LIST_URL =
        "https://api.github.com/repos/ahmadghazi413/Ruangtemu-zoom/releases?per_page=1"
    const val GITHUB_RELEASES_WEB_URL =
        "https://github.com/ahmadghazi413/Ruangtemu-zoom/releases"

    suspend fun checkForUpdates(
        httpClient: OkHttpClient,
        firestore: FirestoreRepository,
    ): AppUpdateInfo = withContext(Dispatchers.IO) {
        val currentVersion = BuildConfig.VERSION_NAME
        val now = System.currentTimeMillis()

        val firestoreInfo = runCatching { firestore.getAppDownloadsConfig() }.getOrNull()
        val githubInfo = runCatching { fetchLatestGithubRelease(httpClient) }.getOrNull()

        val candidates = listOfNotNull(firestoreInfo, githubInfo)
        val best = candidates.maxWithOrNull { a, b ->
            compareSemVer(a.latestVersion, b.latestVersion)
        }

        if (best == null) {
            return@withContext AppUpdateInfo(
                currentVersion = currentVersion,
                latestVersion = currentVersion,
                downloadUrl = GITHUB_RELEASES_WEB_URL,
                sourceLabel = "GitHub",
                hasUpdate = false,
                checkedAt = now,
                error = "Tidak ada rilis baru ditemukan atau jaringan sedang offline.",
            )
        }

        val hasUpdate = compareSemVer(best.latestVersion, currentVersion) > 0
        best.copy(
            currentVersion = currentVersion,
            downloadUrl = best.downloadUrl.ifBlank { GITHUB_RELEASES_WEB_URL },
            hasUpdate = hasUpdate,
            checkedAt = now,
            error = null,
        )
    }

    private fun fetchLatestGithubRelease(httpClient: OkHttpClient): AppUpdateInfo? {
        val latest = queryGithubReleaseObject(httpClient, GITHUB_LATEST_RELEASE_URL)
        if (latest != null) return latest

        val req = Request.Builder()
            .url(GITHUB_RELEASES_LIST_URL)
            .header("Accept", "application/vnd.github+json")
            .header("User-Agent", "ZiiYou-Android/${BuildConfig.VERSION_NAME}")
            .build()
        return httpClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return@use null
            val raw = resp.body?.string().orEmpty()
            val arr = JSONArray(raw)
            if (arr.length() == 0) return@use null
            parseGithubRelease(arr.getJSONObject(0))
        }
    }

    private fun queryGithubReleaseObject(httpClient: OkHttpClient, url: String): AppUpdateInfo? {
        val req = Request.Builder()
            .url(url)
            .header("Accept", "application/vnd.github+json")
            .header("User-Agent", "ZiiYou-Android/${BuildConfig.VERSION_NAME}")
            .build()
        return httpClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return@use null
            val raw = resp.body?.string().orEmpty()
            parseGithubRelease(JSONObject(raw))
        }
    }

    private fun parseGithubRelease(obj: JSONObject): AppUpdateInfo {
        val tag = obj.optString("tag_name").trim().removePrefix("v").removePrefix("V")
        val htmlUrl = obj.optString("html_url").ifBlank { GITHUB_RELEASES_WEB_URL }
        val body = obj.optString("body").trim()
        val assets = obj.optJSONArray("assets") ?: JSONArray()

        var apkUrl = ""
        var apkSize = ""
        for (i in 0 until assets.length()) {
            val asset = assets.optJSONObject(i) ?: continue
            val name = asset.optString("name")
            if (name.endsWith(".apk", ignoreCase = true)) {
                apkUrl = asset.optString("browser_download_url")
                val sizeBytes = asset.optLong("size", 0L)
                if (sizeBytes > 0L) apkSize = formatBytes(sizeBytes)
                break
            }
        }

        return AppUpdateInfo(
            latestVersion = tag.ifBlank { BuildConfig.VERSION_NAME },
            downloadUrl = apkUrl.ifBlank { htmlUrl },
            fileSize = apkSize,
            releaseNotes = body.take(240),
            sourceLabel = "GitHub Releases",
        )
    }

    fun compareSemVer(a: String, b: String): Int {
        val partsA = a.removePrefix("v").removePrefix("V")
            .split('.', '-', '+')
            .mapNotNull { it.toIntOrNull() }
        val partsB = b.removePrefix("v").removePrefix("V")
            .split('.', '-', '+')
            .mapNotNull { it.toIntOrNull() }
        val maxLen = maxOf(partsA.size, partsB.size)
        for (i in 0 until maxLen) {
            val va = partsA.getOrElse(i) { 0 }
            val vb = partsB.getOrElse(i) { 0 }
            if (va != vb) return va.compareTo(vb)
        }
        return 0
    }

    fun openUpdateUrl(context: Context, url: String): Boolean {
        val safeUrl = url.trim().ifBlank { GITHUB_RELEASES_WEB_URL }
        return runCatching {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(safeUrl)).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            true
        }.getOrDefault(false)
    }
}
