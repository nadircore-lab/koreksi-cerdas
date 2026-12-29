package com.example.ui.auth

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.util.Log
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential.Companion.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
import com.google.firebase.Firebase
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.auth.auth
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext

private const val TAG = "Auth"

// Recursively unwrap ContextWrapper (e.g., ContextThemeWrapper in Compose dialogs) to host Activity
tailrec fun Context?.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

fun isFirebaseReady(context: Context): Boolean = try {
    if (FirebaseApp.getApps(context).isNotEmpty()) {
        true
    } else {
        FirebaseApp.initializeApp(context) != null
    }
} catch (e: Exception) {
    Log.w(TAG, "Firebase belum terinisialisasi: ${e.message}")
    false
}

@Suppress("DiscouragedApi")
private fun Context.getDefaultWebClientId(): String? {
    val resId = resources.getIdentifier("default_web_client_id", "string", packageName)
    if (resId == 0) return null
    return getString(resId).takeIf { it.isNotBlank() }
}

/**
 * Silent auto sign-in on startup using GetGoogleIdOption (one option per request).
 */
fun attemptAutoSignIn(
    context: Context,
    credentialManager: CredentialManager?,
    scope: CoroutineScope,
    onAuthSuccess: () -> Unit,
    onUnauthenticated: () -> Unit
) {
    if (!isFirebaseReady(context) || credentialManager == null) {
        onUnauthenticated()
        return
    }
    val hasUser = try {
        Firebase.auth.currentUser != null
    } catch (e: Exception) {
        Log.w(TAG, "FirebaseAuth tidak tersedia saat auto sign-in: ${e.message}")
        onUnauthenticated()
        return
    }
    if (hasUser) {
        onAuthSuccess()
        return
    }
    val activity = context.findActivity() ?: run {
        onUnauthenticated()
        return
    }
    val clientId = context.getDefaultWebClientId() ?: run {
        onUnauthenticated()
        return
    }
    val googleIdOption = GetGoogleIdOption.Builder()
        .setFilterByAuthorizedAccounts(true)
        .setServerClientId(clientId)
        .setAutoSelectEnabled(true)
        .build()
    val request = GetCredentialRequest.Builder()
        .addCredentialOption(googleIdOption)
        .build()

    scope.launch {
        try {
            val credential = credentialManager.getCredential(activity, request).credential
            if (credential is CustomCredential && credential.type == TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                val idToken = GoogleIdTokenCredential.createFrom(credential.data).idToken
                Firebase.auth.signInWithCredential(GoogleAuthProvider.getCredential(idToken, null)).await()
                onAuthSuccess()
            } else {
                onUnauthenticated()
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            onUnauthenticated()
        }
    }
}

/**
 * Interactive Google Sign-In using GetSignInWithGoogleOption (one option per request).
 */
fun onGoogleSignInClicked(
    context: Context,
    credentialManager: CredentialManager?,
    scope: CoroutineScope,
    onAuthSuccess: () -> Unit,
    onAuthError: (String) -> Unit,
    onAuthCancelled: () -> Unit
) {
    if (!isFirebaseReady(context)) {
        onAuthError("Konfigurasi Firebase belum ditemukan. Tambahkan app/google-services.json saat build APK.")
        return
    }
    if (credentialManager == null) {
        onAuthError("Layanan Login Google (Credential Manager) tidak tersedia di perangkat ini.")
        return
    }
    val activity = context.findActivity() ?: run {
        onAuthError("Tidak dapat membuka dialog login Google tanpa konteks Activity.")
        return
    }
    val clientId = context.getDefaultWebClientId() ?: run {
        onAuthError("Konfigurasi Google Sign-In belum ditemukan (default_web_client_id). Pastikan app/google-services.json disertakan saat build.")
        return
    }
    val signInOption = GetSignInWithGoogleOption.Builder(serverClientId = clientId).build()
    val request = GetCredentialRequest.Builder()
        .addCredentialOption(signInOption)
        .build()

    scope.launch {
        try {
            val credential = credentialManager.getCredential(activity, request).credential
            if (credential is CustomCredential && credential.type == TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                val idToken = GoogleIdTokenCredential.createFrom(credential.data).idToken
                Firebase.auth.signInWithCredential(GoogleAuthProvider.getCredential(idToken, null)).await()
                onAuthSuccess()
            } else {
                onAuthError("Jenis kredensial Google tidak dikenali. Silakan coba lagi.")
            }
        } catch (e: GetCredentialCancellationException) {
            Log.w(TAG, "Google Sign-In cancelled or dismissed: ${e.message}", e)
            val detail = e.message?.takeIf { it.isNotBlank() }
            if (detail != null && (detail.contains("28444") || detail.contains("Developer console", ignoreCase = true) || detail.contains("not set up", ignoreCase = true))) {
                onAuthError("Sertifikat SHA-1 APK belum terdaftar di Firebase ($detail).")
            } else {
                onAuthCancelled()
            }
        } catch (e: CancellationException) {
            // Re-throw so LeftCompositionCancellationException on unmount is not logged as failure
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Google Sign-In failed", e)
            val typeName = e.javaClass.simpleName
            val detail = e.localizedMessage?.takeIf { it.isNotBlank() }
                ?: "Gagal masuk dengan akun Google. Periksa koneksi internet dan kecocokan SHA-1 di Firebase."
            onAuthError("$detail ($typeName)")
        }
    }
}

/**
 * Sign out safely inside NonCancellable so Credential Manager cleanup completes before Firebase signOut.
 */
fun signOutGoogleAccount(
    credentialManager: CredentialManager?,
    scope: CoroutineScope,
    onSignOutComplete: () -> Unit = {}
) {
    scope.launch {
        withContext(NonCancellable) {
            try {
                credentialManager?.clearCredentialState(ClearCredentialStateRequest())
            } catch (e: Exception) {
                Log.w(TAG, "Failed to clear credential state: ${e.message}")
            } finally {
                try {
                    Firebase.auth.signOut()
                } catch (e: Exception) {
                    Log.w(TAG, "Firebase signOut skipped: ${e.message}")
                }
                onSignOutComplete()
            }
        }
    }
}
