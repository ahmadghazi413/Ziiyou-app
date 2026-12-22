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
    data object Cancelled : GoogleSignInOutcome
    data class Error(val message: String, val cause: Throwable? = null) : GoogleSignInOutcome
}

private fun resolveWebClientId(context: Context): String? {
    return try {
        context.applicationContext.getString(R.string.default_web_client_id)
            .takeIf { it.isNotBlank() }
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
 * Silent startup auto sign-in using a single GetGoogleIdOption per request.
 * Also completes any pending OAuth redirect flow if Activity was recreated.
 */
suspend fun attemptSilentGoogleSignIn(context: Context): Boolean {
    if (Firebase.auth.currentUser != null) return true
    runCatching {
        val pending = Firebase.auth.pendingAuthResult?.await()
        if (pending?.user != null) return true
    }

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
 * Interactive Google Sign-In using Jetpack Credential Manager (`GetSignInWithGoogleOption`),
 * with automatic fallback to Firebase Auth OAuth (`google.com`) when Credential Manager
 * fails due to APK SHA-1 mismatch (e.g. GitHub Actions debug keystore) or missing device credentials.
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

    val clientId = resolveWebClientId(context)
    if (clientId == null) {
        // Even if default_web_client_id is absent, try Firebase Auth web OAuth flow first
        return signInViaFirebaseGoogleOAuth(activity, lang, primaryError = null)
    }

    val credentialManager = CredentialManager.create(activity)
    val signInOption = GetSignInWithGoogleOption.Builder(serverClientId = clientId).build()
    val request = GetCredentialRequest.Builder()
        .addCredentialOption(signInOption)
        .build()

    return try {
        val credential = credentialManager.getCredential(activity, request).credential
        if (credential is CustomCredential && credential.type == TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
            val idToken = GoogleIdTokenCredential.createFrom(credential.data).idToken
            val authResult = Firebase.auth
                .signInWithCredential(GoogleAuthProvider.getCredential(idToken, null))
                .await()
            GoogleSignInOutcome.Success(authResult)
        } else {
            signInViaFirebaseGoogleOAuth(
                activity,
                lang,
                primaryError = tr(lang, "Jenis kredensial Google tidak dikenali.", "Unexpected Google credential type."),
            )
        }
    } catch (e: GetCredentialCancellationException) {
        Log.w(AUTH_LOG_TAG, "Google Sign-In cancelled or dismissed: ${e.message}", e)
        GoogleSignInOutcome.Cancelled
    } catch (e: CancellationException) {
        // Rethrow so LeftCompositionCancellationException on unmount never logs as failure
        throw e
    } catch (e: NoCredentialException) {
        Log.w(AUTH_LOG_TAG, "No Google credential from CredentialManager; falling back to Firebase OAuth: ${e.message}")
        signInViaFirebaseGoogleOAuth(
            activity,
            lang,
            primaryError = tr(
                lang,
                "Tidak ada kredensial Google One-Tap di perangkat.",
                "No Google One-Tap credentials on device.",
            ),
        )
    } catch (e: GetCredentialException) {
        Log.w(AUTH_LOG_TAG, "Credential Manager error (${e.type}); falling back to Firebase OAuth: ${e.message}")
        signInViaFirebaseGoogleOAuth(
            activity,
            lang,
            primaryError = friendlyCredentialError(e, lang),
        )
    } catch (e: Exception) {
        Log.e(AUTH_LOG_TAG, "Google Sign-In primary step failed", e)
        signInViaFirebaseGoogleOAuth(
            activity,
            lang,
            primaryError = e.localizedMessage,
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
        if (msg.contains("canceled", ignoreCase = true) || msg.contains("cancelled", ignoreCase = true)) {
            Log.w(AUTH_LOG_TAG, "Firebase Google OAuth cancelled by user")
            return GoogleSignInOutcome.Cancelled
        }
        Log.e(AUTH_LOG_TAG, "Firebase Google OAuth fallback failed", e)
        val detail = when {
            e is FirebaseAuthException && (e.errorCode == "ERROR_OPERATION_NOT_ALLOWED" || msg.contains("OPERATION_NOT_ALLOWED", true)) -> tr(
                lang,
                "Provider Google Sign-In belum aktif di Firebase Authentication.",
                "Google Sign-In provider is not enabled in Firebase Authentication.",
            )
            msg.contains("network", ignoreCase = true) -> tr(
                lang,
                "Tidak ada koneksi internet. Periksa jaringan lalu coba lagi.",
                "No internet connection. Check your network and try again.",
            )
            else -> primaryError ?: e.localizedMessage ?: tr(
                lang,
                "Gagal masuk dengan Google. Pastikan koneksi internet aktif & aplikasi memiliki SHA-1 terdaftar di Firebase.",
                "Google Sign-In failed. Ensure internet is active and APK SHA-1 is registered in Firebase.",
            )
        }
        GoogleSignInOutcome.Error(detail, cause = e)
    }
}

private fun friendlyCredentialError(e: GetCredentialException, lang: AppLang): String {
    val msg = e.message.orEmpty()
    return when {
        msg.contains("network", ignoreCase = true) -> tr(
            lang,
            "Tidak ada koneksi internet. Periksa jaringan lalu coba lagi.",
            "No internet connection. Check your network and try again.",
        )
        msg.contains("developer", ignoreCase = true) || msg.contains("10:", ignoreCase = true) || msg.contains("28436") -> tr(
            lang,
            "Sertifikat SHA-1 APK berbeda dengan konfigurasi Firebase.",
            "APK SHA-1 certificate does not match Firebase configuration.",
        )
        else -> e.localizedMessage ?: tr(
            lang,
            "Gagal masuk dengan Google. Silakan coba lagi.",
            "Failed to sign in with Google. Please try again.",
        )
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
