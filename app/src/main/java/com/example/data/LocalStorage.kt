package com.example.data

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.model.AppLang
import com.example.model.MeetingNote
import com.example.model.MeetingRecord
import com.example.model.MeetingStatus
import com.example.model.RecordedClip
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject

private val Context.ziiYouDataStore by preferencesDataStore(name = "ziiyou_prefs")

data class PersistedAppPrefs(
    val darkTheme: Boolean = false,
    val lang: AppLang = AppLang.ID,
    val displayName: String = "",
    val serverUrl: String = DEFAULT_SERVER_URL,
    val mirrorSelfView: Boolean = true,
    val bgMirror: Boolean = false,
    val notificationsEnabled: Boolean = true,
    val lastNotifiedUpdateVersion: String = "",
    val lastNotifiedAnnouncementKey: String = "",
    val savedMeetings: List<MeetingRecord> = emptyList(),
    val savedNotes: List<MeetingNote> = emptyList(),
    val recordings: List<RecordedClip> = emptyList(),
)

const val DEFAULT_SERVER_URL = "https://ziiyou.web.id"
const val FALLBACK_CLOUD_RUN_SERVER_URL = "https://ais-pre-b74xf3anuirx7ijuo6hmbk-125735184603.asia-southeast1.run.app"

class LocalStorage(private val context: Context) {
    private object Keys {
        val DARK_THEME = booleanPreferencesKey("dark_theme")
        val LANG = stringPreferencesKey("lang")
        val DISPLAY_NAME = stringPreferencesKey("display_name")
        val SERVER_URL = stringPreferencesKey("server_url")
        val MIRROR_SELF = booleanPreferencesKey("mirror_self_view")
        val BG_MIRROR = booleanPreferencesKey("bg_mirror")
        val NOTIFICATIONS_ENABLED = booleanPreferencesKey("notifications_enabled")
        val LAST_NOTIFIED_UPDATE_VERSION = stringPreferencesKey("last_notified_update_version")
        val LAST_NOTIFIED_ANNOUNCEMENT_KEY = stringPreferencesKey("last_notified_announcement_key")
        val MEETINGS_JSON = stringPreferencesKey("meetings_json")
        val NOTES_JSON = stringPreferencesKey("notes_json")
        val RECORDINGS_JSON = stringPreferencesKey("recordings_json")
    }

    val prefsFlow: Flow<PersistedAppPrefs> = context.ziiYouDataStore.data.map { prefs ->
        val now = System.currentTimeMillis()
        PersistedAppPrefs(
            darkTheme = prefs[Keys.DARK_THEME] ?: false,
            lang = if (prefs[Keys.LANG] == "en") AppLang.EN else AppLang.ID,
            displayName = prefs[Keys.DISPLAY_NAME] ?: "",
            serverUrl = DEFAULT_SERVER_URL,
            mirrorSelfView = prefs[Keys.MIRROR_SELF] ?: true,
            bgMirror = prefs[Keys.BG_MIRROR] ?: false,
            notificationsEnabled = prefs[Keys.NOTIFICATIONS_ENABLED] ?: true,
            lastNotifiedUpdateVersion = prefs[Keys.LAST_NOTIFIED_UPDATE_VERSION] ?: "",
            lastNotifiedAnnouncementKey = prefs[Keys.LAST_NOTIFIED_ANNOUNCEMENT_KEY] ?: "",
            savedMeetings = decodeMeetings(prefs[Keys.MEETINGS_JSON]),
            savedNotes = decodeNotes(prefs[Keys.NOTES_JSON]),
            recordings = decodeRecordings(prefs[Keys.RECORDINGS_JSON]).filter { it.expiresAt > now },
        )
    }

    suspend fun setDarkTheme(dark: Boolean) {
        context.ziiYouDataStore.edit { it[Keys.DARK_THEME] = dark }
    }

    suspend fun setLang(lang: AppLang) {
        context.ziiYouDataStore.edit { it[Keys.LANG] = lang.code }
    }

    suspend fun setDisplayName(name: String) {
        context.ziiYouDataStore.edit { it[Keys.DISPLAY_NAME] = name.take(40) }
    }

    suspend fun setServerUrl(@Suppress("UNUSED_PARAMETER") url: String) {
        context.ziiYouDataStore.edit { it[Keys.SERVER_URL] = DEFAULT_SERVER_URL }
    }

    suspend fun setMirrorSelfView(mirror: Boolean) {
        context.ziiYouDataStore.edit { it[Keys.MIRROR_SELF] = mirror }
    }

    suspend fun setBgMirror(mirror: Boolean) {
        context.ziiYouDataStore.edit { it[Keys.BG_MIRROR] = mirror }
    }

    suspend fun setNotificationsEnabled(enabled: Boolean) {
        context.ziiYouDataStore.edit { it[Keys.NOTIFICATIONS_ENABLED] = enabled }
    }

    suspend fun setLastNotifiedUpdateVersion(version: String) {
        context.ziiYouDataStore.edit { it[Keys.LAST_NOTIFIED_UPDATE_VERSION] = version.take(60) }
    }

    suspend fun setLastNotifiedAnnouncementKey(key: String) {
        context.ziiYouDataStore.edit { it[Keys.LAST_NOTIFIED_ANNOUNCEMENT_KEY] = key.take(200) }
    }

    suspend fun saveMeetings(meetings: List<MeetingRecord>) {
        context.ziiYouDataStore.edit { it[Keys.MEETINGS_JSON] = encodeMeetings(meetings) }
    }

    suspend fun saveNotes(notes: List<MeetingNote>) {
        context.ziiYouDataStore.edit { it[Keys.NOTES_JSON] = encodeNotes(notes) }
    }

    suspend fun saveRecordings(recordings: List<RecordedClip>) {
        context.ziiYouDataStore.edit { it[Keys.RECORDINGS_JSON] = encodeRecordings(recordings) }
    }

    private fun encodeMeetings(items: List<MeetingRecord>): String {
        val arr = JSONArray()
        items.take(30).forEach { m ->
            arr.put(
                JSONObject().apply {
                    put("id", m.id)
                    put("ownerId", m.ownerId)
                    put("roomCode", m.roomCode)
                    put("title", m.title)
                    put("status", m.status.name)
                    put("participantCount", m.participantCount)
                    if (m.scheduledAt != null) put("scheduledAt", m.scheduledAt)
                    if (m.scheduledEndAt != null) put("scheduledEndAt", m.scheduledEndAt)
                    put("hasPassword", m.hasPassword)
                    put("passcode", m.passcode)
                    put("createdAt", m.createdAt)
                    put("updatedAt", m.updatedAt)
                },
            )
        }
        return arr.toString()
    }

    private fun decodeMeetings(raw: String?): List<MeetingRecord> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val statusName = o.optString("status", MeetingStatus.SCHEDULED.name)
                    val status = enumValues<MeetingStatus>().firstOrNull { it.name == statusName }
                        ?: MeetingStatus.SCHEDULED
                    add(
                        MeetingRecord(
                            id = o.optString("id"),
                            ownerId = o.optString("ownerId", ""),
                            roomCode = o.optString("roomCode"),
                            title = o.optString("title", "Rapat"),
                            status = status,
                            participantCount = o.optInt("participantCount", 1),
                            scheduledAt = if (o.has("scheduledAt")) o.optLong("scheduledAt") else null,
                            scheduledEndAt = if (o.has("scheduledEndAt")) o.optLong("scheduledEndAt") else null,
                            hasPassword = o.optBoolean("hasPassword", false),
                            passcode = o.optString("passcode", ""),
                            createdAt = o.optLong("createdAt", System.currentTimeMillis()),
                            updatedAt = o.optLong("updatedAt", System.currentTimeMillis()),
                        ),
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    private fun encodeNotes(items: List<MeetingNote>): String {
        val arr = JSONArray()
        items.take(100).forEach { n ->
            arr.put(
                JSONObject().apply {
                    put("id", n.id)
                    put("roomCode", n.roomCode)
                    put("authorId", n.authorId)
                    put("authorName", n.authorName)
                    put("content", n.content)
                    put("createdAt", n.createdAt)
                },
            )
        }
        return arr.toString()
    }

    private fun decodeNotes(raw: String?): List<MeetingNote> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    add(
                        MeetingNote(
                            id = o.optString("id"),
                            roomCode = o.optString("roomCode"),
                            authorId = o.optString("authorId"),
                            authorName = o.optString("authorName", "Peserta"),
                            content = o.optString("content"),
                            createdAt = o.optLong("createdAt", System.currentTimeMillis()),
                        ),
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    private fun encodeRecordings(items: List<RecordedClip>): String {
        val arr = JSONArray()
        items.take(25).forEach { r ->
            arr.put(
                JSONObject().apply {
                    put("id", r.id)
                    put("roomCode", r.roomCode)
                    put("filename", r.filename)
                    put("localFilePath", r.localFilePath)
                    put("durationSec", r.durationSec)
                    put("createdAt", r.createdAt)
                    put("expiresAt", r.expiresAt)
                    put("sizeBytes", r.sizeBytes)
                    put("autoStopped", r.autoStopped)
                    put("includeWatermark", r.includeWatermark)
                },
            )
        }
        return arr.toString()
    }

    private fun decodeRecordings(raw: String?): List<RecordedClip> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    add(
                        RecordedClip(
                            id = o.optString("id"),
                            roomCode = o.optString("roomCode"),
                            filename = o.optString("filename", "ziiyou-recording.m4a"),
                            localFilePath = o.optString("localFilePath", ""),
                            durationSec = o.optInt("durationSec", 0),
                            createdAt = o.optLong("createdAt", System.currentTimeMillis()),
                            expiresAt = o.optLong("expiresAt", System.currentTimeMillis()),
                            sizeBytes = o.optLong("sizeBytes", 0L),
                            autoStopped = o.optBoolean("autoStopped", false),
                            includeWatermark = o.optBoolean("includeWatermark", true),
                        ),
                    )
                }
            }
        }.getOrDefault(emptyList())
    }
}
