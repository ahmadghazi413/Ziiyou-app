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

object UpdateChecker {

    suspend fun checkForUpdates(
        @Suppress("UNUSED_PARAMETER") httpClient: OkHttpClient,
        firestore: FirestoreRepository,
    ): AppUpdateInfo = withContext(Dispatchers.IO) {
        val currentVersion = BuildConfig.VERSION_NAME
        val now = System.currentTimeMillis()

        val firestoreInfo = runCatching { firestore.getAppDownloadsConfig() }.getOrNull()
        resolve(firestoreInfo)
    }

    fun resolve(firestoreInfo: AppUpdateInfo?): AppUpdateInfo {
        val currentVersion = BuildConfig.VERSION_NAME
        val now = System.currentTimeMillis()
        if (firestoreInfo == null) {
            return AppUpdateInfo(
                currentVersion = currentVersion,
                latestVersion = currentVersion,
                downloadUrl = "",
                sourceLabel = "Link Admin",
                hasUpdate = false,
                checkedAt = now,
                error = null,
            )
        }

        val cleanUrl = firestoreInfo.downloadUrl.trim()
        val isHttpUrl = cleanUrl.startsWith("https://", ignoreCase = true) ||
            cleanUrl.startsWith("http://", ignoreCase = true)
        val hasUpdate = isHttpUrl &&
            firestoreInfo.latestVersion.isNotBlank() &&
            compareSemVer(firestoreInfo.latestVersion, currentVersion) > 0

        return firestoreInfo.copy(
            currentVersion = currentVersion,
            downloadUrl = if (isHttpUrl) cleanUrl else "",
            sourceLabel = "Link Resmi Admin",
            hasUpdate = hasUpdate,
            checkedAt = now,
            error = null,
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
        val safeUrl = url.trim()
        if (!safeUrl.startsWith("https://", ignoreCase = true) &&
            !safeUrl.startsWith("http://", ignoreCase = true)
        ) {
            return false
        }
        return runCatching {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(safeUrl)).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            true
        }.getOrDefault(false)
    }
}
