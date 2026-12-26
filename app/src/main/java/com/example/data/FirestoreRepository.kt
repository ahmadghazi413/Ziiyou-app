package com.example.data

import android.content.Context
import android.util.Log
import com.example.R
import com.example.model.AppUpdateInfo
import com.example.model.MeetingNote
import com.example.model.MeetingRecord
import com.example.model.MeetingStatus
import com.example.model.SiteAnnouncementInfo
import com.example.util.await
import com.google.firebase.Firebase
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale

enum class OperationType(val value: String) {
    CREATE("create"),
    UPDATE("update"),
    DELETE("delete"),
    LIST("list"),
    GET("get"),
    WRITE("write"),
}

fun handleFirestoreError(exception: Throwable, operationType: OperationType, path: String?): String {
    val causes = generateSequence(exception) { it.cause }
    val rootError = causes.firstOrNull { it is FirebaseFirestoreException }
        ?: causes.firstOrNull { it !is CancellationException }
        ?: exception

    val currentUser = Firebase.auth.currentUser
    val providerInfoList = currentUser?.providerData?.map { provider ->
        JSONObject().apply {
            put("providerId", provider.providerId)
            put("email", provider.email)
        }
    } ?: emptyList()

    val authInfoJson = JSONObject().apply {
        put("userId", currentUser?.uid)
        put("email", currentUser?.email)
        put("emailVerified", currentUser?.isEmailVerified)
        put("tenantId", currentUser?.tenantId)
        put("providerInfo", JSONArray(providerInfoList))
    }

    val errorInfoJson = JSONObject().apply {
        put("error", rootError.message ?: rootError.toString())
        put("operationType", operationType.value)
        put("path", path)
        put("authInfo", authInfoJson)
    }

    val jsonString = errorInfoJson.toString()
    Log.e("FirestoreError", "Firestore Error: $jsonString")
    return jsonString
}

/**
 * Repository wrapping the named AI Studio Firestore database (`R.string.firestore_database_id`)
 * with 1:1 schema and ownership parity against `/firestore.rules`.
 */
class FirestoreRepository(private val db: FirebaseFirestore) {

    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id),
        ),
    )

    private val auth = Firebase.auth

    private fun requireVerifiedUserId(): String {
        val user = auth.currentUser
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")
        check(user.isEmailVerified) {
            "Google account email must be verified to sync with Firestore."
        }
        return user.uid
    }

    suspend fun ensureUserProfile(user: FirebaseUser, displayNameOverride: String? = null): Result<Unit> {
        val uid = user.uid
        val path = "users/$uid"
        return try {
            check(user.isEmailVerified) { "Email must be verified" }
            val docRef = db.collection("users").document(uid)
            val snapshot = docRef.get().await()
            val resolvedName = (displayNameOverride?.takeIf { it.isNotBlank() }
                ?: user.displayName?.takeIf { it.isNotBlank() }
                ?: user.email?.substringBefore('@')
                ?: "Pengguna").trim().take(60)
            val photoUrl = user.photoUrl?.toString()?.take(500)

            if (!snapshot.exists()) {
                val payload = buildMap<String, Any> {
                    put("uid", uid)
                    put("displayName", resolvedName)
                    if (!photoUrl.isNullOrBlank()) put("photoUrl", photoUrl)
                    put("createdAt", FieldValue.serverTimestamp())
                    put("updatedAt", FieldValue.serverTimestamp())
                }
                docRef.set(payload).await()
            } else {
                val updates = buildMap<String, Any> {
                    put("displayName", resolvedName)
                    if (!photoUrl.isNullOrBlank()) put("photoUrl", photoUrl)
                    put("updatedAt", FieldValue.serverTimestamp())
                }
                docRef.update(updates).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun updateProfileDisplayName(displayName: String): Result<Unit> {
        var path = "users/unauthenticated"
        return try {
            val uid = requireVerifiedUserId()
            val clean = displayName.trim().take(60)
            if (clean.isEmpty()) return Result.success(Unit)
            path = "users/$uid"
            val docRef = db.collection("users").document(uid)
            val snapshot = docRef.get().await()
            if (snapshot.exists()) {
                docRef.update(
                    mapOf(
                        "displayName" to clean,
                        "updatedAt" to FieldValue.serverTimestamp(),
                    ),
                ).await()
            } else {
                val user = auth.currentUser ?: return Result.failure(IllegalStateException("No user"))
                return ensureUserProfile(user, clean)
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    fun observeMyMeetings(expectedUid: String): Flow<List<MeetingRecord>> = flow {
        val user = auth.currentUser
        if (user == null || user.uid != expectedUid || !user.isEmailVerified) {
            emit(emptyList())
            return@flow
        }
        val path = "meetings"
        emitAll(
            db.collection(path)
                .whereEqualTo("ownerId", expectedUid)
                .snapshots()
                .map { snapshot ->
                    snapshot.documents
                        .mapNotNull { doc -> docToMeetingRecord(doc) }
                        .sortedByDescending { it.updatedAt }
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == expectedUid) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                },
        )
    }

    suspend fun upsertMeeting(record: MeetingRecord): Result<Unit> {
        var path = "meetings/${record.id}"
        return try {
            val uid = requireVerifiedUserId()
            val safeId = sanitizeFirestoreId(record.id)
            path = "meetings/$safeId"
            val docRef = db.collection("meetings").document(safeId)
            val snapshot = docRef.get().await()

            val cleanRoomCode = sanitizeRoomCodeForRules(record.roomCode)
            val cleanTitle = record.title.trim().ifEmpty { "Rapat $cleanRoomCode" }.take(80)
            val cleanPasscode = record.passcode.trim().take(64)
            val targetStatus = record.status.toFirestoreValue()
            val safeCount = record.participantCount.coerceIn(1, 100)

            if (!snapshot.exists()) {
                val createStatus = if (targetStatus == "ended") "active" else targetStatus
                val payload = buildMap<String, Any> {
                    put("ownerId", uid)
                    put("roomCode", cleanRoomCode)
                    put("title", cleanTitle)
                    put("status", createStatus)
                    put("participantCount", safeCount)
                    record.scheduledAt?.takeIf { it >= 0L }?.let { put("scheduledAt", it) }
                    record.scheduledEndAt?.takeIf { it >= 0L }?.let { put("scheduledEndAt", it) }
                    put("hasPassword", record.hasPassword || cleanPasscode.isNotEmpty())
                    if (cleanPasscode.isNotEmpty()) put("passcode", cleanPasscode)
                    put("createdAt", FieldValue.serverTimestamp())
                    put("updatedAt", FieldValue.serverTimestamp())
                }
                docRef.set(payload).await()
            } else {
                val existingOwner = snapshot.getString("ownerId")
                val existingStatus = snapshot.getString("status") ?: "scheduled"
                // firestore.rules disallows updates from non-owners or once status == 'ended'
                if (existingOwner != uid || existingStatus == "ended") {
                    return Result.success(Unit)
                }
                val updates = when {
                    existingStatus == "scheduled" && targetStatus == "active" -> buildMap<String, Any> {
                        put("status", "active")
                        put("participantCount", safeCount)
                        put("hasPassword", record.hasPassword || cleanPasscode.isNotEmpty())
                        if (cleanPasscode.isNotEmpty()) put("passcode", cleanPasscode)
                        put("updatedAt", FieldValue.serverTimestamp())
                    }
                    targetStatus == "ended" -> mapOf(
                        "status" to "ended",
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                    else -> buildMap<String, Any> {
                        put("title", cleanTitle)
                        put("participantCount", safeCount)
                        record.scheduledAt?.takeIf { it >= 0L }?.let { put("scheduledAt", it) }
                        record.scheduledEndAt?.takeIf { it >= 0L }?.let { put("scheduledEndAt", it) }
                        put("hasPassword", record.hasPassword || cleanPasscode.isNotEmpty())
                        if (cleanPasscode.isNotEmpty()) put("passcode", cleanPasscode)
                        put("updatedAt", FieldValue.serverTimestamp())
                    }
                }
                docRef.update(updates).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun endMeeting(meetingId: String): Result<Unit> {
        val safeId = sanitizeFirestoreId(meetingId)
        val path = "meetings/$safeId"
        return try {
            val uid = requireVerifiedUserId()
            val docRef = db.collection("meetings").document(safeId)
            val snapshot = docRef.get().await()
            if (!snapshot.exists()) return Result.success(Unit)
            if (snapshot.getString("ownerId") != uid || snapshot.getString("status") == "ended") {
                return Result.success(Unit)
            }
            docRef.update(
                mapOf(
                    "status" to "ended",
                    "updatedAt" to FieldValue.serverTimestamp(),
                ),
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteMeeting(meetingId: String): Result<Unit> {
        val safeId = sanitizeFirestoreId(meetingId)
        val path = "meetings/$safeId"
        return try {
            requireVerifiedUserId()
            db.collection("meetings").document(safeId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    fun observeNotesForMeeting(meetingId: String, roomCode: String, expectedUid: String): Flow<List<MeetingNote>> = flow {
        val user = auth.currentUser
        if (user == null || user.uid != expectedUid || !user.isEmailVerified) {
            emit(emptyList())
            return@flow
        }
        val safeMeetingId = sanitizeFirestoreId(meetingId)
        val path = "meetings/$safeMeetingId/notes"
        emitAll(
            db.collection("meetings").document(safeMeetingId).collection("notes")
                .snapshots()
                .map { snapshot ->
                    snapshot.documents.mapNotNull { doc ->
                        val data = doc.getData(DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) ?: return@mapNotNull null
                        val content = data["content"] as? String ?: return@mapNotNull null
                        val authorId = data["authorId"] as? String ?: ""
                        val authorName = data["authorName"] as? String ?: "Peserta"
                        val createdMs = (data["createdAt"] as? Timestamp)?.toDate()?.time ?: System.currentTimeMillis()
                        MeetingNote(
                            id = doc.id,
                            roomCode = roomCode,
                            authorId = authorId,
                            authorName = authorName,
                            content = content,
                            createdAt = createdMs,
                        )
                    }.sortedBy { it.createdAt }
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == expectedUid) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                },
        )
    }

    suspend fun addNote(meetingId: String, note: MeetingNote): Result<Unit> {
        val safeMeetingId = sanitizeFirestoreId(meetingId)
        val safeNoteId = sanitizeFirestoreId(note.id)
        val path = "meetings/$safeMeetingId/notes/$safeNoteId"
        return try {
            val uid = requireVerifiedUserId()
            val cleanAuthorName = note.authorName.trim().ifEmpty { "Peserta" }.take(60)
            val cleanContent = note.content.trim().take(1000)
            if (cleanContent.isEmpty()) return Result.success(Unit)

            val payload = mapOf(
                "authorId" to uid,
                "authorName" to cleanAuthorName,
                "content" to cleanContent,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp(),
            )
            db.collection("meetings").document(safeMeetingId)
                .collection("notes").document(safeNoteId)
                .set(payload)
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteNote(meetingId: String, noteId: String): Result<Unit> {
        val safeMeetingId = sanitizeFirestoreId(meetingId)
        val safeNoteId = sanitizeFirestoreId(noteId)
        val path = "meetings/$safeMeetingId/notes/$safeNoteId"
        return try {
            requireVerifiedUserId()
            db.collection("meetings").document(safeMeetingId)
                .collection("notes").document(safeNoteId)
                .delete()
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun findMeetingByRoomCode(roomCode: String): MeetingRecord? {
        val user = auth.currentUser ?: return null
        if (!user.isEmailVerified) return null
        val cleanCode = sanitizeRoomCodeForRules(roomCode)
        val path = "meetings"
        return try {
            val snapshot = db.collection(path)
                .whereEqualTo("roomCode", cleanCode)
                .limit(10)
                .get()
                .await()
            snapshot.documents
                .mapNotNull { docToMeetingRecord(it) }
                .sortedByDescending { it.updatedAt }
                .firstOrNull { it.status != MeetingStatus.ENDED }
                ?: snapshot.documents
                    .mapNotNull { docToMeetingRecord(it) }
                    .maxByOrNull { it.updatedAt }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.LIST, path)
            null
        }
    }

    suspend fun getDomainTransitionHost(): String? {
        val path = "appSettings/domainTransition"
        return try {
            val doc = db.collection("appSettings").document("domainTransition").get().await()
            if (!doc.exists()) return null
            val enabled = doc.getBoolean("enabled") ?: true
            if (!enabled) return null
            doc.getString("newDomain")?.trim()?.takeIf { it.isNotBlank() }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, path)
            null
        }
    }

    private fun parseAppDownloadsDoc(doc: DocumentSnapshot): AppUpdateInfo? {
        if (!doc.exists()) return null
        val enabled = doc.getBoolean("enabled") ?: true
        val androidUrl = doc.getString("androidUrl")?.trim().orEmpty()
        val androidVersion = doc.getString("androidVersion")?.trim().orEmpty()
        val androidFileSize = doc.getString("androidFileSize")?.trim().orEmpty()
        if (!enabled || (androidUrl.isBlank() && androidVersion.isBlank())) return null
        return AppUpdateInfo(
            latestVersion = androidVersion.ifBlank { "1.0.0" },
            downloadUrl = androidUrl,
            fileSize = androidFileSize,
            sourceLabel = "Link Resmi Admin",
        )
    }

    suspend fun getAppDownloadsConfig(): AppUpdateInfo? {
        val path = "appSettings/appDownloads"
        return try {
            val doc = db.collection("appSettings").document("appDownloads").get().await()
            parseAppDownloadsDoc(doc)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, path)
            null
        }
    }

    fun observeAppDownloadsConfig(): Flow<AppUpdateInfo?> {
        val path = "appSettings/appDownloads"
        return db.collection("appSettings").document("appDownloads")
            .snapshots()
            .map { doc -> parseAppDownloadsDoc(doc) }
            .catch { e ->
                if (e is CancellationException) throw e
                handleFirestoreError(e, OperationType.GET, path)
                emit(null)
            }
    }

    private fun parseSiteAnnouncementDoc(doc: DocumentSnapshot): SiteAnnouncementInfo? {
        if (!doc.exists()) return null
        val enabled = doc.getBoolean("enabled") ?: false
        val title = doc.getString("title")?.trim().orEmpty()
        val message = doc.getString("message")?.trim().orEmpty()
        val buttonUrl = doc.getString("buttonUrl")?.trim().orEmpty()
        val buttonText = doc.getString("buttonText")?.trim().orEmpty()
        val targetSite = doc.getString("targetSite")?.trim()?.lowercase(Locale.ROOT).orEmpty().ifBlank { "both" }
        val displayMode = doc.getString("displayMode")?.trim()?.lowercase(Locale.ROOT).orEmpty().ifBlank { "popup" }
        val showTransitionLogo = doc.getBoolean("showTransitionLogo") ?: false
        val transitionBadgeText = doc.getString("transitionBadgeText")?.trim().orEmpty()
        val updatedAtMs = doc.getTimestamp("updatedAt")?.toDate()?.time ?: 0L
        return SiteAnnouncementInfo(
            enabled = enabled,
            title = title,
            message = message,
            buttonUrl = buttonUrl,
            buttonText = buttonText,
            targetSite = targetSite,
            displayMode = displayMode,
            showTransitionLogo = showTransitionLogo,
            transitionBadgeText = transitionBadgeText,
            updatedAtMs = updatedAtMs,
        )
    }

    suspend fun getSiteAnnouncement(): SiteAnnouncementInfo? {
        val path = "appSettings/siteAnnouncement"
        return try {
            val doc = db.collection("appSettings").document("siteAnnouncement").get().await()
            parseSiteAnnouncementDoc(doc)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, path)
            null
        }
    }

    fun observeSiteAnnouncement(): Flow<SiteAnnouncementInfo?> {
        val path = "appSettings/siteAnnouncement"
        return db.collection("appSettings").document("siteAnnouncement")
            .snapshots()
            .map { doc -> parseSiteAnnouncementDoc(doc) }
            .catch { e ->
                if (e is CancellationException) throw e
                handleFirestoreError(e, OperationType.GET, path)
                emit(null)
            }
    }

    suspend fun saveSiteAnnouncement(
        enabled: Boolean,
        title: String,
        message: String,
        buttonUrl: String = "",
        buttonText: String = "",
    ): Result<Unit> {
        val path = "appSettings/siteAnnouncement"
        return try {
            requireVerifiedUserId()
            check(auth.currentUser?.email?.equals("ahmadghazi413@gmail.com", ignoreCase = true) == true) {
                "Only admin can update official announcements."
            }
            val cleanTitle = title.trim().take(120)
            val cleanMessage = message.trim().take(2000)
            val cleanButtonUrl = buttonUrl.trim().take(500)
            val cleanButtonText = buttonText.trim().take(60)
            if (cleanButtonUrl.isNotEmpty() &&
                !cleanButtonUrl.startsWith("https://", ignoreCase = true) &&
                !cleanButtonUrl.startsWith("http://", ignoreCase = true)
            ) {
                return Result.failure(IllegalArgumentException("Link tombol harus diawali https:// atau http://"))
            }
            if (enabled && cleanTitle.isBlank() && cleanMessage.isBlank()) {
                return Result.failure(IllegalArgumentException("Judul atau isi pengumuman tidak boleh kosong."))
            }

            val docRef = db.collection("appSettings").document("siteAnnouncement")
            val existing = runCatching { docRef.get().await() }.getOrNull()
            val showTransitionLogo = existing?.getBoolean("showTransitionLogo") ?: false
            val transitionBadgeText = existing?.getString("transitionBadgeText")?.take(60).orEmpty()
            val existingDisplayMode = existing?.getString("displayMode")?.trim()?.lowercase(Locale.ROOT)
            val displayMode = if (existingDisplayMode == "fullscreen") "fullscreen" else "popup"
            val existingTargetSite = existing?.getString("targetSite")?.trim()?.lowercase(Locale.ROOT)
            val targetSite = when (existingTargetSite) {
                "ziiyou", "both" -> existingTargetSite
                else -> "both"
            }

            val payload = mapOf(
                "enabled" to enabled,
                "showTransitionLogo" to showTransitionLogo,
                "transitionBadgeText" to transitionBadgeText,
                "title" to cleanTitle,
                "message" to cleanMessage,
                "displayMode" to displayMode,
                "targetSite" to targetSite,
                "buttonUrl" to cleanButtonUrl,
                "buttonText" to cleanButtonText,
                "updatedAt" to FieldValue.serverTimestamp(),
            )
            docRef.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun saveAppDownloadsAndroidUpdate(
        androidUrl: String,
        androidVersion: String,
        androidFileSize: String = "",
    ): Result<Unit> {
        val path = "appSettings/appDownloads"
        return try {
            requireVerifiedUserId()
            val cleanUrl = androidUrl.trim().take(500)
            val cleanVer = androidVersion.trim().removePrefix("v").removePrefix("V").take(40)
            val cleanSize = androidFileSize.trim().take(40)
            if (cleanUrl.isNotEmpty() &&
                !cleanUrl.startsWith("https://", ignoreCase = true) &&
                !cleanUrl.startsWith("http://", ignoreCase = true)
            ) {
                return Result.failure(IllegalArgumentException("Link harus diawali https:// atau http://"))
            }
            val docRef = db.collection("appSettings").document("appDownloads")
            val existing = runCatching { docRef.get().await() }.getOrNull()
            val existingWindowsUrl = existing?.getString("windowsUrl")?.take(500).orEmpty()
            val payload = mapOf(
                "enabled" to (cleanUrl.isNotEmpty() || existingWindowsUrl.isNotEmpty()),
                "windowsUrl" to existingWindowsUrl,
                "windowsVersion" to (existing?.getString("windowsVersion")?.take(40).orEmpty()),
                "windowsFileSize" to (existing?.getString("windowsFileSize")?.take(40).orEmpty()),
                "androidUrl" to cleanUrl,
                "androidVersion" to cleanVer,
                "androidFileSize" to cleanSize,
                "updatedAt" to FieldValue.serverTimestamp(),
            )
            if (existing?.exists() == true) {
                docRef.update(payload).await()
            } else {
                docRef.set(payload).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun getTurnSettings(): com.example.model.TurnServerConfig? {
        val path = "turnSettings/default"
        return try {
            val doc = db.collection("turnSettings").document("default").get().await()
            if (!doc.exists()) return null
            val rawUrl = doc.getString("url")?.trim().orEmpty()
            if (rawUrl.isBlank()) return null
            val urls = rawUrl
                .split(',', ';', '\n', ' ')
                .map { it.trim() }
                .filter { it.isNotBlank() }
            if (urls.isEmpty()) return null
            val username = doc.getString("username")?.trim().orEmpty()
            val credential = doc.getString("credential")?.trim().orEmpty()
            val updatedAt = (doc.getTimestamp("updatedAt")?.toDate()?.time)
                ?: System.currentTimeMillis()
            com.example.model.TurnServerConfig(
                urls = urls,
                username = username,
                credential = credential,
                updatedAt = updatedAt,
                source = "Firestore",
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, path)
            null
        }
    }

    private fun docToMeetingRecord(doc: DocumentSnapshot): MeetingRecord? {
        val data = doc.getData(DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) ?: return null
        val roomCode = data["roomCode"] as? String ?: return null
        val title = data["title"] as? String ?: roomCode
        val statusRaw = (data["status"] as? String ?: "scheduled").uppercase(Locale.ROOT)
        val status = enumValues<MeetingStatus>().firstOrNull { it.name == statusRaw } ?: MeetingStatus.SCHEDULED
        val participantCount = (data["participantCount"] as? Number)?.toInt()?.coerceIn(1, 100) ?: 1
        val scheduledAt = (data["scheduledAt"] as? Number)?.toLong()
        val scheduledEndAt = (data["scheduledEndAt"] as? Number)?.toLong()
        val hasPassword = data["hasPassword"] as? Boolean ?: false
        val passcode = data["passcode"] as? String ?: ""
        val createdAt = (data["createdAt"] as? Timestamp)?.toDate()?.time ?: System.currentTimeMillis()
        val updatedAt = (data["updatedAt"] as? Timestamp)?.toDate()?.time ?: createdAt
        return MeetingRecord(
            id = doc.id,
            ownerId = data["ownerId"] as? String ?: "",
            roomCode = roomCode,
            title = title,
            status = status,
            participantCount = participantCount,
            scheduledAt = scheduledAt,
            scheduledEndAt = scheduledEndAt,
            hasPassword = hasPassword,
            passcode = passcode,
            createdAt = createdAt,
            updatedAt = updatedAt,
        )
    }

    private fun MeetingStatus.toFirestoreValue(): String = when (this) {
        MeetingStatus.SCHEDULED -> "scheduled"
        MeetingStatus.ACTIVE -> "active"
        MeetingStatus.ENDED -> "ended"
    }

    private fun sanitizeFirestoreId(raw: String): String {
        val clean = raw.replace(Regex("[^a-zA-Z0-9_\\-]"), "-").take(128)
        return clean.ifEmpty { "doc-${System.currentTimeMillis()}" }
    }

    private fun sanitizeRoomCodeForRules(raw: String): String {
        val clean = raw.lowercase(Locale.ROOT)
            .replace(Regex("[^a-z0-9\\-_]"), "-")
            .trim('-')
            .take(48)
        return if (clean.length >= 3) clean else "ziiyou-$clean".padEnd(10, '0').take(48)
    }
}
