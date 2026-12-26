package com.example.util

import android.Manifest
import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.model.AppLang
import com.example.model.AppUpdateInfo
import com.example.model.SiteAnnouncementInfo

object AppAlertNotifier {
    const val CHANNEL_ID_ALERTS = "ziiyou_updates_announcements"
    const val NOTIFICATION_ID_UPDATE = 4201
    const val NOTIFICATION_ID_ANNOUNCEMENT = 4202
    const val EXTRA_OPEN_MODAL = "open_modal"
    const val MODAL_PROFILE = "login"

    fun hasNotificationPermission(context: Context): Boolean {
        val runtimeGranted = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
        if (!runtimeGranted) return false
        return NotificationManagerCompat.from(context).areNotificationsEnabled()
    }

    fun hasRuntimePostNotificationsPermission(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    fun openAppNotificationSettings(context: Context) {
        val intent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
                putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
            }
        } else {
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                data = Uri.fromParts("package", context.packageName, null)
            }
        }.apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivity(intent) }
    }

    fun ensureChannel(context: Context, lang: AppLang = AppLang.ID) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        val existing = manager.getNotificationChannel(CHANNEL_ID_ALERTS)
        if (existing != null) return
        val name = tr(lang, "Update & Pengumuman", "Updates & Announcements")
        val descriptionText = tr(
            lang,
            "Pemberitahuan pembaruan versi aplikasi dan pengumuman resmi Zii You!",
            "Notifications for app version updates and official Zii You! announcements",
        )
        val channel = NotificationChannel(
            CHANNEL_ID_ALERTS,
            name,
            NotificationManager.IMPORTANCE_HIGH,
        ).apply {
            description = descriptionText
        }
        manager.createNotificationChannel(channel)
    }

    @SuppressLint("MissingPermission")
    fun notifyUpdateAvailable(
        context: Context,
        info: AppUpdateInfo,
        lang: AppLang = AppLang.ID,
    ): Boolean {
        if (!info.hasUpdate || !hasNotificationPermission(context)) return false
        ensureChannel(context, lang)
        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_OPEN_MODAL, MODAL_PROFILE)
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            NOTIFICATION_ID_UPDATE,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val title = tr(
            lang,
            "Update Zii You! v${info.latestVersion} Tersedia",
            "Zii You! Update v${info.latestVersion} Available",
        )
        val body = buildString {
            append(
                tr(
                    lang,
                    "Update tersedia, silakan download di menu Profil.",
                    "An update is available, please download it in the Profile menu.",
                ),
            )
            if (info.fileSize.isNotBlank()) {
                append(" (${info.fileSize})")
            }
        }
        val notification = NotificationCompat.Builder(context, CHANNEL_ID_ALERTS)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .build()

        return runCatching {
            NotificationManagerCompat.from(context).notify(NOTIFICATION_ID_UPDATE, notification)
            true
        }.getOrDefault(false)
    }

    @SuppressLint("MissingPermission")
    fun notifyAnnouncement(
        context: Context,
        announcement: SiteAnnouncementInfo,
        lang: AppLang = AppLang.ID,
    ): Boolean {
        if (!announcement.isVisibleOnZiiYou || !hasNotificationPermission(context)) return false
        ensureChannel(context, lang)
        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            NOTIFICATION_ID_ANNOUNCEMENT,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val title = announcement.title.ifBlank {
            tr(lang, "Pengumuman Zii You!", "Zii You! Announcement")
        }
        val body = announcement.message.ifBlank { title }
        val notification = NotificationCompat.Builder(context, CHANNEL_ID_ALERTS)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .build()

        return runCatching {
            NotificationManagerCompat.from(context).notify(NOTIFICATION_ID_ANNOUNCEMENT, notification)
            true
        }.getOrDefault(false)
    }
}
