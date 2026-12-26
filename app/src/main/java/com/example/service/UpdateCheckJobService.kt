package com.example.service

import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context
import android.util.Log
import com.example.data.FirestoreRepository
import com.example.data.LocalStorage
import com.example.util.AppAlertNotifier
import com.example.util.UpdateChecker
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient

class UpdateCheckJobService : JobService() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var activeJob: Job? = null

    override fun onStartJob(params: JobParameters?): Boolean {
        activeJob?.cancel()
        activeJob = scope.launch {
            try {
                val appContext = applicationContext
                val storage = LocalStorage(appContext)
                val prefs = storage.prefsFlow.first()
                if (!prefs.notificationsEnabled || !AppAlertNotifier.hasNotificationPermission(appContext)) {
                    return@launch
                }
                val firestore = FirestoreRepository(appContext)

                val updateInfo = UpdateChecker.checkForUpdates(
                    httpClient = OkHttpClient(),
                    firestore = firestore,
                )
                if (updateInfo.hasUpdate && updateInfo.latestVersion != prefs.lastNotifiedUpdateVersion) {
                    val sent = AppAlertNotifier.notifyUpdateAvailable(
                        context = appContext,
                        info = updateInfo,
                        lang = prefs.lang,
                    )
                    if (sent) {
                        storage.setLastNotifiedUpdateVersion(updateInfo.latestVersion)
                    }
                }

                val announcement = firestore.getSiteAnnouncement()
                if (announcement != null && announcement.isVisibleOnZiiYou) {
                    val key = announcement.notificationKey
                    if (key.isNotBlank() && key != prefs.lastNotifiedAnnouncementKey) {
                        val sent = AppAlertNotifier.notifyAnnouncement(
                            context = appContext,
                            announcement = announcement,
                            lang = prefs.lang,
                        )
                        if (sent) {
                            storage.setLastNotifiedAnnouncementKey(key)
                        }
                    }
                }
            } catch (t: Throwable) {
                Log.w(TAG, "Periodic update/announcement check skipped: ${t.message}")
            } finally {
                jobFinished(params, false)
            }
        }
        return true
    }

    override fun onStopJob(params: JobParameters?): Boolean {
        activeJob?.cancel()
        return true
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    companion object {
        private const val TAG = "UpdateCheckJobService"
        private const val JOB_ID = 4209
        private const val CHECK_INTERVAL_MS = 2L * 60L * 60L * 1000L

        fun schedule(context: Context) {
            val scheduler = context.getSystemService(JobScheduler::class.java) ?: return
            val existing = scheduler.allPendingJobs.any { it.id == JOB_ID }
            if (existing) return
            val component = ComponentName(context, UpdateCheckJobService::class.java)
            val jobInfo = JobInfo.Builder(JOB_ID, component)
                .setPeriodic(CHECK_INTERVAL_MS)
                .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
                .setPersisted(false)
                .build()
            runCatching { scheduler.schedule(jobInfo) }
        }

        fun cancel(context: Context) {
            val scheduler = context.getSystemService(JobScheduler::class.java) ?: return
            runCatching { scheduler.cancel(JOB_ID) }
        }
    }
}
