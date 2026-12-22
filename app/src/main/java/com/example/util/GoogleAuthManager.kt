package com.example.util

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import androidx.credentials.exceptions.GetCredentialProviderConfigurationException
import androidx.credentials.exceptions.GetCredentialUnsupportedException
import androidx.credentials.exceptions.NoCredentialException
import com.example.R
import com.example.model.AppLang
import com.google.android.gms.tasks.Task
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential.Companion.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
import com.google.firebase.Firebase
import com.google.firebase.auth.AuthResult
import com.google.firebase.auth.FirebaseAuthException
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.auth.OAuthProvider
import com.google.firebase.auth.auth
import java.security.MessageDigest
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

private const val AUTH_LOG_TAG = "Auth"

tailrec fun Context?.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

suspend fun <T> Task<T>.await(): T = suspendCancellableCoroutine { continuation ->
    addOnSuccessListener { result ->
        if (continuation.isActive) continuation.resume(result)
    }
    addOnFailureListener { exception ->
        if (continuation.isActive) continuation.resumeWithException(exception)
    }
    addOnCanceledListener {
        if (continuation.isActive) continuation.cancel()
    }
}

sealed interface GoogleSignInOutcome {
    data class Success(val result: AuthResult) : GoogleSignInOutcome
    data class Cancelled(val detail: String? = null) : GoogleSignInOutcome
    data class Error(val message: String, val cause: Throwable? = null) : GoogleSignInOutcome
}

private fun resolveWebClientId(context: Context): String? {
    return try {
        context.applicationContext.getString(R.string.default_web_client_id)
            .takeIf { it.isNotBlank() && !it.startsWith("TODO", ignoreCase = true) }
    } catch (_: Exception) {
        null
    }
}

/**
 * Returns the SHA-1 fingerprint of the APK currently running on this device so users/admins
 * can verify Firebase OAuth setup when building from GitHub Actions.
 */
fun getAppSigningSha1(context: Context): String? {
    return runCatching {
        val pm = context.packageManager
        val pkg = context.packageName
        val signatures = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val info = pm.getPackageInfo(pkg, PackageManager.GET_SIGNING_CERTIFICATES)
            info.signingInfo?.apkContentsSigners ?: emptyArray()
        } else {
            @Suppress("DEPRECATION")
            pm.getPackageInfo(pkg, PackageManager.GET_SIGNATURES).signatures ?: emptyArray()
        }
        val certBytes = signatures.firstOrNull()?.toByteArray() ?: return null
        val digest = MessageDigest.getInstance("SHA-1").digest(certBytes)
        digest.joinToString(":") { "%02X".format(it) }
    }.getOrNull()
}

/**
 * Consumes any pending Firebase OAuth redirect result if the Activity resumed/recreated
 * during Chrome Custom Tabs sign-in.
 */
suspend fun consumePendingGoogleSignIn(): AuthResult? {
    return try {
        Firebase.auth.pendingAuthResult?.await()
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Log.w(AUTH_LOG_TAG, "Pending OAuth check failed: ${e.message}")
        null
    }
}

/**
 * Silent startup auto sign-in using a single GetGoogleIdOption per request.
 * Also completes any pending OAuth redirect flow if Activity was recreated.
 */
suspend fun attemptSilentGoogleSignIn(context: Context): Boolean {
    if (Firebase.auth.currentUser != null) return true
    if (consumePendingGoogleSignIn()?.user != null) return true

    val activity = context.findActivity() ?: return false
    val clientId = resolveWebClientId(context) ?: return false
    val credentialManager = CredentialManager.create(activity)

    val googleIdOption = GetGoogleIdOption.Builder()
        .setFilterByAuthorizedAccounts(true)
        .setServerClientId(clientId)
        .setAutoSelectEnabled(true)
        .build()

    val request = GetCredentialRequest.Builder()
        .addCredentialOption(googleIdOption)
        .build()

    return try {
        val credential = credentialManager.getCredential(activity, request).credential
        if (credential is CustomCredential && credential.type == TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
            val idToken = GoogleIdTokenCredential.createFrom(credential.data).idToken
            Firebase.auth.signInWithCredential(GoogleAuthProvider.getCredential(idToken, null)).await()
            true
        } else {
            false
        }
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        false
    }
}

/**
 * Interactive Google Sign-In using Jetpack Credential Manager (`GetSignInWithGoogleOption` ->
 * `GetGoogleIdOption`), with automatic fallback to Firebase Auth OAuth (`google.com`) and
 * unmasked multi-layer diagnostics if sign-in fails.
 */
suspend fun signInWithGoogleCredential(context: Context, lang: AppLang): GoogleSignInOutcome {
    val activity = context.findActivity()
        ?: return GoogleSignInOutcome.Error(
            tr(
                lang,
                "Tidak dapat membuka dialog Google Sign-In tanpa konteks layar.",
                "Unable to launch Google Sign-In without an Activity context.",
            ),
        )

    // Complete any pending redirect sign-in first if one exists
    consumePendingGoogleSignIn()?.let { pending ->
        return GoogleSignInOutcome.Success(pending)
    }

    val clientId = resolveWebClientId(context)
    if (clientId == null) {
        return signInViaFirebaseGoogleOAuth(
            activity = activity,
            lang = lang,
            primaryError = tr(
                lang,
                "default_web_client_id tidak ditemukan di google-services.json.",
                "default_web_client_id missing from google-services.json.",
            ),
        )
    }

    val credentialManager = CredentialManager.create(activity)
    var primaryError: String? = null

    // 1. Primary native flow: explicit Google Sign-In bottom sheet
    val signInOption = GetSignInWithGoogleOption.Builder(serverClientId = clientId).build()
    val signInRequest = GetCredentialRequest.Builder()
        .addCredentialOption(signInOption)
        .build()

    try {
        val credential = credentialManager.getCredential(activity, signInRequest).credential
        if (credential is CustomCredential && credential.type == TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
            val idToken = GoogleIdTokenCredential.createFrom(credential.data).idToken
            return exchangeGoogleIdTokenWithFirebase(idToken, lang)
        } else {
            primaryError = tr(lang, "Jenis kredensial Google tidak dikenali.", "Unexpected Google credential type.")
        }
    } catch (e: GetCredentialCancellationException) {
        val raw = e.message.orEmpty().trim()
        Log.w(AUTH_LOG_TAG, "Google Sign-In cancelled or dismissed: $raw", e)
        if (looksLikeCredentialFailure(raw)) {
            primaryError = friendlyCancellationOrError(raw, lang)
        } else {
            return GoogleSignInOutcome.Cancelled(
                tr(
                    lang,
                    "Dialog Google ditutup atau ditolak${if (raw.isNotBlank()) " ($raw)" else ""}. Jika terjadi setelah memilih akun, cek APK SHA-1 di bawah atau tekan \"Login Google via Browser\".",
                    "Google dialog closed or rejected${if (raw.isNotBlank()) " ($raw)" else ""}. If this happened after choosing an account, check APK SHA-1 below or tap \"Sign in with Browser\".",
                ),
            )
        }
    } catch (e: CancellationException) {
        throw e
    } catch (e: GetCredentialException) {
        Log.w(AUTH_LOG_TAG, "GetSignInWithGoogleOption failed (${e.javaClass.simpleName}): ${e.message}", e)
        primaryError = friendlyCredentialError(e, lang)
    } catch (e: Exception) {
        Log.e(AUTH_LOG_TAG, "GetSignInWithGoogleOption unexpected failure", e)
        primaryError = "${e.javaClass.simpleName}: ${e.localizedMessage ?: "error"}"
    }

    // 2. Secondary native attempt: GetGoogleIdOption (non-filtered accounts)
    val googleIdOption = GetGoogleIdOption.Builder()
        .setFilterByAuthorizedAccounts(false)
        .setServerClientId(clientId)
        .setAutoSelectEnabled(false)
        .build()
    val googleIdRequest = GetCredentialRequest.Builder()
        .addCredentialOption(googleIdOption)
        .build()

    try {
        val credential = credentialManager.getCredential(activity, googleIdRequest).credential
        if (credential is CustomCredential && credential.type == TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
            val idToken = GoogleIdTokenCredential.createFrom(credential.data).idToken
            return exchangeGoogleIdTokenWithFirebase(idToken, lang)
        }
    } catch (e: GetCredentialCancellationException) {
        val raw = e.message.orEmpty().trim()
        Log.w(AUTH_LOG_TAG, "GoogleIdOption cancelled: $raw")
        if (!looksLikeCredentialFailure(raw)) {
            return GoogleSignInOutcome.Cancelled(
                primaryError ?: tr(
                    lang,
                    "Dialog Google ditutup atau ditolak${if (raw.isNotBlank()) " ($raw)" else ""}. Coba tombol \"Login Google via Browser\".",
                    "Google dialog closed or rejected${if (raw.isNotBlank()) " ($raw)" else ""}. Try \"Sign in with Browser\".",
                ),
            )
        }
        if (primaryError.isNullOrBlank()) {
            primaryError = friendlyCancellationOrError(raw, lang)
        }
    } catch (e: CancellationException) {
        throw e
    } catch (e: GetCredentialException) {
        Log.w(AUTH_LOG_TAG, "GetGoogleIdOption failed (${e.javaClass.simpleName}): ${e.message}")
        if (primaryError.isNullOrBlank()) {
            primaryError = friendlyCredentialError(e, lang)
        }
    } catch (e: Exception) {
        Log.w(AUTH_LOG_TAG, "GetGoogleIdOption unexpected failure: ${e.message}")
        if (primaryError.isNullOrBlank()) {
            primaryError = "${e.javaClass.simpleName}: ${e.localizedMessage ?: "error"}"
        }
    }

    // 3. Browser / Chrome Custom Tabs Firebase OAuth fallback
    return signInViaFirebaseGoogleOAuth(activity, lang, primaryError)
}

/**
 * Direct browser / Chrome Custom Tabs Google Sign-In via Firebase Auth OAuth (`google.com`).
 * Bypasses Android Credential Manager SHA-1 / Play Services issues while staying 100% real Google Sign-In.
 */
suspend fun signInWithGoogleBrowser(context: Context, lang: AppLang): GoogleSignInOutcome {
    val activity = context.findActivity()
        ?: return GoogleSignInOutcome.Error(
            tr(
                lang,
                "Tidak dapat membuka browser login tanpa konteks layar.",
                "Unable to launch browser sign-in without an Activity context.",
            ),
        )
    consumePendingGoogleSignIn()?.let { pending ->
        return GoogleSignInOutcome.Success(pending)
    }
    return signInViaFirebaseGoogleOAuth(activity, lang, primaryError = null)
}

private suspend fun exchangeGoogleIdTokenWithFirebase(idToken: String, lang: AppLang): GoogleSignInOutcome {
    return try {
        val authResult = Firebase.auth
            .signInWithCredential(GoogleAuthProvider.getCredential(idToken, null))
            .await()
        GoogleSignInOutcome.Success(authResult)
    } catch (e: CancellationException) {
        throw e
    } catch (e: FirebaseAuthException) {
        Log.e(AUTH_LOG_TAG, "Firebase signInWithCredential failed [${e.errorCode}]: ${e.message}", e)
        GoogleSignInOutcome.Error(
            "Firebase Auth gagal [${e.errorCode}]: ${e.localizedMessage ?: e.message ?: "error"}",
            cause = e,
        )
    } catch (e: Exception) {
        Log.e(AUTH_LOG_TAG, "Firebase signInWithCredential unexpected failure", e)
        GoogleSignInOutcome.Error(
            tr(
                lang,
                "Gagal verifikasi akun ke Firebase: ${e.localizedMessage ?: e.javaClass.simpleName}",
                "Failed to verify Google account with Firebase: ${e.localizedMessage ?: e.javaClass.simpleName}",
            ),
            cause = e,
        )
    }
}

private fun looksLikeCredentialFailure(raw: String): Boolean {
    if (raw.isBlank()) return false
    val markers = listOf(
        "28444", "28436", "developer", "sha", "config", "mismatch",
        "blocked", "reauth", "fail", "denied", "invalid", "unable", "error", "10:", "16:",
    )
    return markers.any { raw.contains(it, ignoreCase = true) }
}

private fun friendlyCancellationOrError(raw: String, lang: AppLang): String {
    return if (raw.contains("28444", true) || raw.contains("28436", true) ||
        raw.contains("developer", true) || raw.contains("sha", true) || raw.contains("10:", true)
    ) {
        tr(
            lang,
            "SHA-1 APK / OAuth Client tidak cocok di Firebase ($raw).",
            "APK SHA-1 / OAuth Client mismatch in Firebase ($raw).",
        )
    } else {
        tr(
            lang,
            "Google Credential Manager gagal ($raw).",
            "Google Credential Manager failed ($raw).",
        )
    }
}

private suspend fun signInViaFirebaseGoogleOAuth(
    activity: Activity,
    lang: AppLang,
    primaryError: String?,
): GoogleSignInOutcome {
    return try {
        val provider = OAuthProvider.newBuilder("google.com")
            .addCustomParameter("prompt", "select_account")
            .build()
        val result = Firebase.auth
            .startActivityForSignInWithProvider(activity, provider)
            .await()
        GoogleSignInOutcome.Success(result)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        val msg = e.message.orEmpty()
        if (msg.contains("canceled", ignoreCase = true) ||
            msg.contains("cancelled", ignoreCase = true) ||
            (e is FirebaseAuthException && e.errorCode == "ERROR_WEB_CONTEXT_CANCELED")
        ) {
            Log.w(AUTH_LOG_TAG, "Firebase Google OAuth cancelled by user: $msg")
            return GoogleSignInOutcome.Cancelled(
                tr(
                    lang,
                    "Login Google via browser dibatalkan${if (msg.isNotBlank()) " ($msg)" else ""}.",
                    "Browser Google sign-in cancelled${if (msg.isNotBlank()) " ($msg)" else ""}.",
                ),
            )
        }
        Log.e(AUTH_LOG_TAG, "Firebase Google OAuth fallback failed", e)

        val fallbackError = when {
            e is FirebaseAuthException &&
                (e.errorCode == "ERROR_OPERATION_NOT_ALLOWED" || msg.contains("OPERATION_NOT_ALLOWED", true)) -> tr(
                lang,
                "Provider Google Sign-In belum aktif di Firebase Authentication Console.",
                "Google Sign-In provider is not enabled in Firebase Authentication Console.",
            )
            e is FirebaseAuthException &&
                (e.errorCode == "ERROR_UNAUTHORIZED_DOMAIN" || msg.contains("UNAUTHORIZED_DOMAIN", true)) -> tr(
                lang,
                "Domain otorisasi Firebase belum terdaftar.",
                "Firebase authorized domain is missing.",
            )
            msg.contains("No browser", ignoreCase = true) || msg.contains("CustomTabs", ignoreCase = true) -> tr(
                lang,
                "Browser/Chrome Custom Tabs tidak tersedia di perangkat untuk OAuth.",
                "No browser/Chrome Custom Tabs available for OAuth fallback.",
            )
            msg.contains("network", ignoreCase = true) -> tr(
                lang,
                "Tidak ada koneksi internet. Periksa jaringan lalu coba lagi.",
                "No internet connection. Check your network and try again.",
            )
            else -> {
                val codeSuffix = if (e is FirebaseAuthException && e.errorCode.isNotBlank()) " [${e.errorCode}]" else ""
                (e.localizedMessage ?: "Firebase OAuth gagal") + codeSuffix
            }
        }

        val combined = buildString {
            append(fallbackError)
            if (!primaryError.isNullOrBlank() && !fallbackError.equals(primaryError, ignoreCase = true)) {
                append("\n")
                append(tr(lang, "One-Tap: $primaryError", "Credential Manager: $primaryError"))
            }
        }
        GoogleSignInOutcome.Error(combined, cause = e)
    }
}

private fun friendlyCredentialError(e: GetCredentialException, lang: AppLang): String {
    val msg = e.message.orEmpty()
    return when {
        e is GetCredentialProviderConfigurationException -> tr(
            lang,
            "Layanan Credential Manager/Play Services belum tersedia atau kedaluwarsa.",
            "Credential Manager/Play Services provider unavailable or outdated.",
        )
        e is GetCredentialUnsupportedException -> tr(
            lang,
            "Perangkat tidak mendukung Credential Manager native.",
            "Device does not support native Credential Manager.",
        )
        msg.contains("network", ignoreCase = true) -> tr(
            lang,
            "Koneksi internet bermasalah.",
            "Network error during Google Sign-In.",
        )
        msg.contains("temporarily blocked", ignoreCase = true) -> tr(
            lang,
            "Dialog Google One-Tap sedang cooldown; mencoba browser OAuth.",
            "Google One-Tap temporarily cooled down; trying browser OAuth.",
        )
        msg.contains("developer", ignoreCase = true) ||
            msg.contains("28444") ||
            msg.contains("28436") ||
            msg.contains("10:") ||
            msg.contains("sha", ignoreCase = true) -> tr(
            lang,
            "SHA-1 APK / Web Client ID belum cocok di Firebase Console (project ziiyou-app).",
            "APK SHA-1 or Web Client ID mismatch in Firebase Console (project ziiyou-app).",
        )
        e is NoCredentialException -> tr(
            lang,
            "Tidak ada kredensial Google One-Tap aktif di perangkat.",
            "No active Google One-Tap credentials on device.",
        )
        else -> msg.ifBlank {
            tr(
                lang,
                "Gagal membuka Google Credential Manager.",
                "Failed to launch Google Credential Manager.",
            )
        }
    }
}

/**
 * Clears Credential Manager state and signs out from Firebase Auth inside NonCancellable
 * so UI disposal cannot interrupt session cleanup.
 */
suspend fun signOutGoogleAndFirebase(context: Context) {
    withContext(NonCancellable) {
        try {
            val credentialManager = CredentialManager.create(context.applicationContext)
            credentialManager.clearCredentialState(ClearCredentialStateRequest())
        } catch (e: Exception) {
            Log.w(AUTH_LOG_TAG, "Failed to clear credential state: ${e.message}")
        } finally {
            Firebase.auth.signOut()
        }
    }
}
