package com.example.util

import com.example.model.AppLang
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.max
import kotlin.random.Random

const val ROOM_CODE_PREFIX = "ziiyou-"

fun generateRoomSuffix(): String = Random.nextInt(1000, 10000).toString()

fun generateRoomCode(): String = "$ROOM_CODE_PREFIX${generateRoomSuffix()}"

fun normalizeRoomInput(raw: String): String {
    return raw
        .lowercase(Locale.ROOT)
        .replace(Regex("\\s+"), "-")
        .replace(Regex("[^a-z0-9\\-_]"), "")
        .replace(Regex("-{2,}"), "-")
        .take(48)
}

fun extractRoomSuffix(raw: String): String {
    var text = raw.trim()
    val match = Regex("[?&]room=([^&#]+)", RegexOption.IGNORE_CASE).find(text)
    if (match != null) {
        text = java.net.URLDecoder.decode(match.groupValues[1], "UTF-8")
    }
    val normalized = normalizeRoomInput(text)
    val withoutPrefix = when {
        normalized.startsWith(ROOM_CODE_PREFIX) -> normalized.removePrefix(ROOM_CODE_PREFIX)
        normalized.startsWith("ziiyouroom-") -> normalized.removePrefix("ziiyouroom-")
        else -> normalized
    }
    return withoutPrefix.trimStart('-').take(48 - ROOM_CODE_PREFIX.length)
}

fun combineRoomWithPrefix(suffixOrFull: String): String {
    val clean = extractRoomSuffix(suffixOrFull)
    if (clean.isEmpty()) return ""
    return "$ROOM_CODE_PREFIX$clean".take(48)
}

fun getInitials(name: String): String {
    val parts = name.trim().split(Regex("\\s+")).filter { it.isNotBlank() }
    if (parts.isEmpty()) return "P"
    if (parts.size == 1) return parts[0].take(2).uppercase(Locale.ROOT)
    return "${parts.first().first()}${parts.last().first()}".uppercase(Locale.ROOT)
}

fun formatDuration(totalSeconds: Int): String {
    val sec = max(0, totalSeconds)
    val hrs = sec / 3600
    val mins = (sec % 3600) / 60
    val rem = sec % 60
    return if (hrs > 0) {
        String.format(Locale.ROOT, "%02d:%02d:%02d", hrs, mins, rem)
    } else {
        String.format(Locale.ROOT, "%02d:%02d", mins, rem)
    }
}

fun formatBytes(bytes: Long): String {
    return when {
        bytes < 1024L -> "$bytes B"
        bytes < 1024L * 1024L -> String.format(Locale.ROOT, "%.1f KB", bytes / 1024.0)
        else -> String.format(Locale.ROOT, "%.1f MB", bytes / (1024.0 * 1024.0))
    }
}

fun getAppLocale(lang: AppLang): Locale =
    if (lang == AppLang.EN) Locale.US else Locale.forLanguageTag("id-ID")

fun formatLiveClock(date: Date, lang: AppLang): String =
    SimpleDateFormat("HH:mm", getAppLocale(lang)).format(date)

fun formatLiveDate(date: Date, lang: AppLang): String =
    SimpleDateFormat("EEEE, d MMMM yyyy", getAppLocale(lang)).format(date)

fun formatScheduleRange(startMs: Long, endMs: Long?, lang: AppLang): String {
    val locale = getAppLocale(lang)
    val fullFmt = SimpleDateFormat("EEEE, d MMM yyyy HH:mm", locale)
    val startStr = fullFmt.format(Date(startMs))
    if (endMs == null || endMs <= startMs) return startStr
    val dayFmt = SimpleDateFormat("yyyyMMdd", locale)
    return if (dayFmt.format(Date(startMs)) == dayFmt.format(Date(endMs))) {
        val timeFmt = SimpleDateFormat("HH:mm", locale)
        "$startStr – ${timeFmt.format(Date(endMs))}"
    } else {
        "$startStr – ${fullFmt.format(Date(endMs))}"
    }
}

fun formatRemainingRetention(expiresAt: Long, nowMs: Long, lang: AppLang): String {
    val remainingMs = max(0L, expiresAt - nowMs)
    val hours = remainingMs / (60L * 60L * 1000L)
    val mins = (remainingMs % (60L * 60L * 1000L)) / (60L * 1000L)
    return if (remainingMs <= 0L) {
        tr(lang, "Kedaluwarsa", "Expired")
    } else if (hours > 0L) {
        tr(lang, "Sisa ${hours}j ${mins}m", "${hours}h ${mins}m left")
    } else {
        tr(lang, "Sisa ${mins}m", "${mins}m left")
    }
}

fun formatInviteMessage(
    title: String?,
    roomCode: String,
    scheduledAt: Long? = null,
    scheduledEndAt: Long? = null,
    password: String? = null,
    lang: AppLang = AppLang.ID,
): String {
    val lines = mutableListOf<String>()
    val cleanTitle = title?.trim().orEmpty()
    lines.add(
        if (lang == AppLang.EN) {
            "Zii You! Meeting Invitation${if (cleanTitle.isNotEmpty()) ": $cleanTitle" else ""}"
        } else {
            "Undangan Rapat Zii You!${if (cleanTitle.isNotEmpty()) ": $cleanTitle" else ""}"
        },
    )
    if (scheduledAt != null && scheduledAt > 0L) {
        val range = formatScheduleRange(scheduledAt, scheduledEndAt, lang)
        lines.add(
            if (lang == AppLang.EN) "Schedule: $range" else "Jadwal: $range",
        )
    }
    lines.add("${if (lang == AppLang.EN) "Room Name" else "Nama Ruangan"}: $roomCode")
    if (!password.isNullOrBlank()) {
        lines.add("Password: ${password.trim()}")
    }
    lines.add("${if (lang == AppLang.EN) "Join Link" else "Link Gabung"}: https://ziiyou.web.id/?room=$roomCode")
    return lines.joinToString("\n")
}
