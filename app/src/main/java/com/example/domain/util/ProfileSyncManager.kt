package com.example.domain.util

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.util.Log
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import androidx.credentials.exceptions.NoCredentialException
import com.example.data.prefs.AppPreferences
import com.google.android.gms.tasks.Task
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.firebase.FirebaseNetworkException
import com.google.firebase.auth.AuthCredential
import com.google.firebase.auth.AuthResult
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthException
import com.google.firebase.auth.FirebaseAuthInvalidCredentialsException
import com.google.firebase.auth.FirebaseAuthInvalidUserException
import com.google.firebase.auth.FirebaseAuthUserCollisionException
import com.google.firebase.auth.FirebaseAuthWeakPasswordException
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.auth.UserProfileChangeRequest
import com.google.firebase.database.DataSnapshot
import com.google.firebase.database.ServerValue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume

sealed class GoogleSignInOutcome {
    data class Success(val displayName: String, val email: String) : GoogleSignInOutcome()
    data object Cancelled : GoogleSignInOutcome()
    data class Error(val message: String) : GoogleSignInOutcome()
}

sealed class EmailAuthOutcome {
    data class Success(val displayName: String, val email: String) : EmailAuthOutcome()
    data class Error(val message: String) : EmailAuthOutcome()
}

sealed class PasswordResetOutcome {
    data class Sent(val message: String) : PasswordResetOutcome()
    data class Error(val message: String) : PasswordResetOutcome()
}

private data class CloudUserSnapshot(
    val name: String? = null,
    val photoUrl: String? = null,
    val xp: Long = 0L,
    val streak: Int = 0
)

/**
 * Live Firebase Authentication & Jetpack Credential Manager Google Sign-In bridge.
 * Auto-hydrates Gmail/Email displayName, email, photoUrl, and cloud XP/streak progress
 * across Profile Hub, Home Screen & RTDB `/users/{uid}`.
 */
object ProfileSyncManager {

    private const val TAG = "ProfileSyncManager"
    private const val ARENA_PREFS_NAME = "kushwanta_mind_arena_prefs"
    private const val KEY_ARENA_TOTAL_XP = "arena_total_xp"

    private tailrec fun Context.findActivity(): Activity? = when (this) {
        is Activity -> this
        is ContextWrapper -> baseContext.findActivity()
        else -> null
    }

    fun isFirebaseAvailable(context: Context): Boolean =
        FirebaseBootstrap.ensureFirebaseApp(context) != null

    private fun requireFirebaseAuth(context: Context): Result<FirebaseAuth> {
        val app = FirebaseBootstrap.ensureFirebaseApp(context)
            ?: return Result.failure(
                IllegalStateException("FirebaseApp initialization returned null for ${FirebaseBootstrap.PROJECT_ID}.")
            )
        return runCatching { FirebaseAuth.getInstance(app) }
    }

    private fun extractBestPhotoUrl(user: FirebaseUser?): String? {
        if (user == null) return null
        val raw = user.photoUrl?.toString()?.takeIf { it.isNotBlank() }
            ?: user.providerData.firstNotNullOfOrNull { info ->
                info.photoUrl?.toString()?.takeIf { it.isNotBlank() }
            }
        return upgradeGooglePhotoResolution(raw)
    }

    private fun upgradeGooglePhotoResolution(url: String?): String? {
        val clean = url?.trim()?.takeIf { it.isNotBlank() } ?: return null
        return clean
            .replace("=s96-c", "=s256-c")
            .replace("/s96-c/", "/s256-c/")
    }

    private suspend fun hydrateCloudProgressFromRtdb(
        context: Context,
        user: FirebaseUser,
        prefs: AppPreferences
    ): CloudUserSnapshot? {
        if (user.isAnonymous) return null
        val db = FirebaseBootstrap.getDatabase(context) ?: return null
        val snapshot = withTimeoutOrNull(1800L) {
            awaitTaskResult(db.getReference("users").child(user.uid).get()).getOrNull()
        } ?: return null

        if (!snapshot.exists()) return null

        val cloudName = snapshot.child("name").getValue(String::class.java)?.trim()?.takeIf { it.isNotBlank() }
        val cloudPhoto = upgradeGooglePhotoResolution(snapshot.child("photoUrl").getValue(String::class.java))
        val cloudXp = (snapshot.child("xp").value as? Number)?.toLong()?.coerceAtLeast(0L) ?: 0L
        val cloudStreak = (snapshot.child("streak").value as? Number)?.toInt()?.coerceAtLeast(0) ?: 0

        if (cloudXp > 0L) {
            runCatching {
                val arenaPrefs = context.applicationContext
                    .getSharedPreferences(ARENA_PREFS_NAME, Context.MODE_PRIVATE)
                val localXp = arenaPrefs.getLong(KEY_ARENA_TOTAL_XP, 0L).coerceAtLeast(0L)
                if (cloudXp > localXp) {
                    arenaPrefs.edit().putLong(KEY_ARENA_TOTAL_XP, cloudXp).apply()
                }
            }
        }
        if (cloudStreak > 0) {
            runCatching { prefs.restoreCloudStreakIfHigher(cloudStreak) }
        }

        return CloudUserSnapshot(
            name = cloudName,
            photoUrl = cloudPhoto,
            xp = cloudXp,
            streak = cloudStreak
        )
    }

    private fun syncAuthenticatedUserToRtdb(
        context: Context,
        user: FirebaseUser?,
        fallbackName: String?,
        fallbackEmail: String?,
        fallbackPhotoUrl: String?
    ) {
        val uid = user?.uid?.takeIf { it.isNotBlank() } ?: return
        if (user.isAnonymous) return
        val db = FirebaseBootstrap.getDatabase(context) ?: return

        val resolvedName = user.displayName?.trim()?.takeIf { it.isNotBlank() }
            ?: fallbackName?.trim()?.takeIf { it.isNotBlank() }
            ?: "Koshvanta Member"
        val resolvedEmail = user.email?.trim()?.takeIf { it.isNotBlank() }
            ?: fallbackEmail?.trim().orEmpty()
        val resolvedPhoto = extractBestPhotoUrl(user)
            ?: upgradeGooglePhotoResolution(fallbackPhotoUrl)
            .orEmpty()

        val updates = mutableMapOf<String, Any>(
            "name" to resolvedName,
            "isOnline" to true,
            "lastActive" to ServerValue.TIMESTAMP
        )
        if (resolvedEmail.isNotBlank()) {
            updates["email"] = resolvedEmail
        }
        if (resolvedPhoto.isNotBlank()) {
            updates["photoUrl"] = resolvedPhoto
        }

        runCatching {
            db.getReference("users").child(uid).updateChildren(updates)
        }.onFailure { err ->
            Log.w(TAG, "Non-fatal RTDB /users/$uid sync failure: ${err.message}")
        }
    }

    fun syncCurrentFirebaseUser(context: Context, prefs: AppPreferences): Boolean = runCatching {
        val auth = requireFirebaseAuth(context).getOrNull() ?: return@runCatching false
        val user = auth.currentUser?.takeIf { !it.isAnonymous } ?: return@runCatching false
        val resolvedPhoto = extractBestPhotoUrl(user)
        val hasGoogleProvider = user.providerData.any { it.providerId == GoogleAuthProvider.PROVIDER_ID }
        if (hasGoogleProvider || resolvedPhoto != null) {
            prefs.saveGoogleSyncedProfile(
                displayName = user.displayName,
                email = user.email,
                photoUrl = resolvedPhoto
            )
            if (hasGoogleProvider) {
                prefs.markGoogleAuthCompleted()
            }
        }
        syncAuthenticatedUserToRtdb(
            context = context,
            user = user,
            fallbackName = user.displayName ?: prefs.profileDisplayName.value,
            fallbackEmail = user.email ?: prefs.profileEmail.value,
            fallbackPhotoUrl = resolvedPhoto ?: prefs.profilePhotoUri.value
        )
        true
    }.getOrDefault(false)

    suspend fun signInWithGoogle(context: Context, prefs: AppPreferences): GoogleSignInOutcome {
        val auth = requireFirebaseAuth(context).getOrElse { err ->
            Log.e(TAG, "FirebaseAuth unavailable during Google Sign-In", err)
            return GoogleSignInOutcome.Error(
                err.localizedMessage?.takeIf { it.isNotBlank() }
                    ?: "Firebase Auth initialization error: ${err::class.java.simpleName}"
            )
        }
        val webClientId = FirebaseBootstrap.resolveWebClientId(context)
        val activityContext: Context = context.findActivity() ?: context

        return withContext(Dispatchers.Main.immediate) {
            try {
                val credentialManager = CredentialManager.create(activityContext)
                val primaryRequest = GetCredentialRequest.Builder()
                    .addCredentialOption(
                        GetSignInWithGoogleOption.Builder(serverClientId = webClientId).build()
                    )
                    .build()

                val result = try {
                    credentialManager.getCredential(
                        context = activityContext,
                        request = primaryRequest
                    )
                } catch (cancel: GetCredentialCancellationException) {
                    throw cancel
                } catch (primaryErr: GetCredentialException) {
                    Log.w(TAG, "Primary GetSignInWithGoogleOption failed, trying GetGoogleIdOption: ${primaryErr.message}")
                    val fallbackRequest = GetCredentialRequest.Builder()
                        .addCredentialOption(
                            GetGoogleIdOption.Builder()
                                .setFilterByAuthorizedAccounts(false)
                                .setServerClientId(webClientId)
                                .setAutoSelectEnabled(false)
                                .build()
                        )
                        .build()
                    try {
                        credentialManager.getCredential(
                            context = activityContext,
                            request = fallbackRequest
                        )
                    } catch (fallbackCancel: GetCredentialCancellationException) {
                        val primaryMsg = primaryErr.localizedMessage.orEmpty()
                        if (primaryMsg.contains("10") ||
                            primaryMsg.contains("DEVELOPER_ERROR", ignoreCase = true) ||
                            primaryMsg.contains("caller", ignoreCase = true)
                        ) {
                            throw primaryErr
                        }
                        throw fallbackCancel
                    }
                }
                val credential = result.credential
                if (credential is CustomCredential &&
                    credential.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
                ) {
                    val googleCredential = GoogleIdTokenCredential.createFrom(credential.data)
                    val firebaseCred = GoogleAuthProvider.getCredential(googleCredential.idToken, null)
                    val firebaseResult = signInFirebaseCredential(auth, firebaseCred)
                    val authResultUser = firebaseResult.getOrElse { err ->
                        return@withContext GoogleSignInOutcome.Error(
                            formatFirebaseAuthError(err, "Google Sign-In failed with Firebase.")
                        )
                    }
                    val cloudSnapshot = hydrateCloudProgressFromRtdb(context, authResultUser, prefs)
                    val name = authResultUser.displayName?.takeIf { it.isNotBlank() }
                        ?: googleCredential.displayName?.takeIf { it.isNotBlank() }
                        ?: cloudSnapshot?.name
                        ?: "Koshvanta Member"
                    val email = authResultUser.email?.takeIf { it.isNotBlank() }
                        ?: googleCredential.id
                    val photo = extractBestPhotoUrl(authResultUser)
                        ?: upgradeGooglePhotoResolution(googleCredential.profilePictureUri?.toString())
                        ?: cloudSnapshot?.photoUrl
                    prefs.saveGoogleSyncedProfile(
                        displayName = name,
                        email = email,
                        photoUrl = photo
                    )
                    prefs.markGoogleAuthCompleted()
                    syncAuthenticatedUserToRtdb(
                        context = context,
                        user = authResultUser,
                        fallbackName = name,
                        fallbackEmail = email,
                        fallbackPhotoUrl = photo
                    )
                    GoogleSignInOutcome.Success(name, email)
                } else {
                    GoogleSignInOutcome.Error("Unsupported credential type returned by Google.")
                }
            } catch (e: GetCredentialCancellationException) {
                val msg = e.localizedMessage.orEmpty()
                if (msg.contains("10") ||
                    msg.contains("DEVELOPER_ERROR", ignoreCase = true) ||
                    msg.contains("sha", ignoreCase = true)
                ) {
                    Log.e(TAG, "Google Sign-In failed due to SHA-1 / OAuth configuration: $msg", e)
                    GoogleSignInOutcome.Error(
                        "Google Sign-In configuration error (SHA-1 not registered in Firebase Console). Please verify the app SHA-1 or use Email Sign-In."
                    )
                } else {
                    Log.w(TAG, "Google Sign-In cancelled: $msg")
                    GoogleSignInOutcome.Cancelled
                }
            } catch (e: NoCredentialException) {
                Log.w(TAG, "No Google credential available: ${e.message}", e)
                GoogleSignInOutcome.Error(
                    "No Google account credential found. Ensure a Google account is signed in on this device and the app SHA-1 is added in Firebase Console."
                )
            } catch (e: GetCredentialException) {
                Log.e(TAG, "CredentialManager error during Google Sign-In", e)
                GoogleSignInOutcome.Error(
                    formatCredentialManagerError(e)
                )
            } catch (t: Throwable) {
                Log.e(TAG, "Unexpected error during Google Sign-In", t)
                GoogleSignInOutcome.Error(
                    t.localizedMessage?.takeIf { it.isNotBlank() }
                        ?: "Google Sign-In failed (${t::class.java.simpleName})."
                )
            }
        }
    }

    suspend fun signInWithEmail(
        context: Context,
        email: String,
        password: String,
        prefs: AppPreferences
    ): EmailAuthOutcome {
        val cleanEmail = email.trim()
        if (cleanEmail.isBlank() || !cleanEmail.contains("@") || !cleanEmail.contains(".")) {
            return EmailAuthOutcome.Error("Please enter a valid email address.")
        }
        if (password.length < 6) {
            return EmailAuthOutcome.Error("Password must be at least 6 characters.")
        }
        val auth = requireFirebaseAuth(context).getOrElse { err ->
            Log.e(TAG, "FirebaseAuth unavailable during Email Sign-In", err)
            return EmailAuthOutcome.Error(
                err.localizedMessage?.takeIf { it.isNotBlank() }
                    ?: "Firebase Auth initialization error: ${err::class.java.simpleName}"
            )
        }
        val authResult = awaitTaskResult(auth.signInWithEmailAndPassword(cleanEmail, password))
        val res = authResult.getOrElse { err ->
            Log.e(TAG, "Firebase signInWithEmailAndPassword failed", err)
            return EmailAuthOutcome.Error(
                formatEmailSignInError(err)
            )
        }
        val user = res.user
        val cloudSnapshot = if (user != null) {
            hydrateCloudProgressFromRtdb(context, user, prefs)
        } else {
            null
        }
        val resolvedName = user?.displayName?.takeIf { it.isNotBlank() } ?: cloudSnapshot?.name
        val resolvedEmail = user?.email ?: cleanEmail
        val resolvedPhoto = extractBestPhotoUrl(user) ?: cloudSnapshot?.photoUrl
        prefs.saveEmailSignedInProfile(
            displayName = resolvedName,
            email = resolvedEmail,
            photoUrl = resolvedPhoto
        )
        syncAuthenticatedUserToRtdb(
            context = context,
            user = user,
            fallbackName = prefs.profileDisplayName.value,
            fallbackEmail = resolvedEmail,
            fallbackPhotoUrl = resolvedPhoto
        )
        return EmailAuthOutcome.Success(prefs.profileDisplayName.value, resolvedEmail)
    }

    suspend fun createAccountWithEmail(
        context: Context,
        fullName: String,
        email: String,
        password: String,
        prefs: AppPreferences
    ): EmailAuthOutcome {
        val cleanName = fullName.trim()
        val cleanEmail = email.trim()
        if (cleanName.length < 2) {
            return EmailAuthOutcome.Error("Please enter your full name.")
        }
        if (cleanEmail.isBlank() || !cleanEmail.contains("@") || !cleanEmail.contains(".")) {
            return EmailAuthOutcome.Error("Please enter a valid email address.")
        }
        if (password.length < 6) {
            return EmailAuthOutcome.Error("Password must be at least 6 characters.")
        }
        val auth = requireFirebaseAuth(context).getOrElse { err ->
            Log.e(TAG, "FirebaseAuth unavailable during Create Account", err)
            return EmailAuthOutcome.Error(
                err.localizedMessage?.takeIf { it.isNotBlank() }
                    ?: "Firebase Auth initialization error: ${err::class.java.simpleName}"
            )
        }
        val createResult = awaitTaskResult(auth.createUserWithEmailAndPassword(cleanEmail, password))
        val res = createResult.getOrElse { err ->
            Log.e(TAG, "Firebase createUserWithEmailAndPassword failed", err)
            return EmailAuthOutcome.Error(
                formatFirebaseAuthError(err, "Could not create account. Please try again.")
            )
        }
        val user = res.user
        if (user != null) {
            val profileUpdates = UserProfileChangeRequest.Builder()
                .setDisplayName(cleanName)
                .build()
            withTimeoutOrNull(2000L) {
                awaitTaskResult(user.updateProfile(profileUpdates))
            }
            prefs.saveEmailSignedInProfile(displayName = cleanName, email = cleanEmail)
            syncAuthenticatedUserToRtdb(
                context = context,
                user = user,
                fallbackName = cleanName,
                fallbackEmail = cleanEmail,
                fallbackPhotoUrl = extractBestPhotoUrl(user)
            )
        } else {
            prefs.saveEmailSignedInProfile(displayName = cleanName, email = cleanEmail)
        }
        return EmailAuthOutcome.Success(cleanName, cleanEmail)
    }

    suspend fun sendPasswordResetEmail(
        context: Context,
        email: String
    ): PasswordResetOutcome {
        val cleanEmail = email.trim()
        if (cleanEmail.isBlank() || !cleanEmail.contains("@") || !cleanEmail.contains(".")) {
            return PasswordResetOutcome.Error("Enter your email address first to reset your password.")
        }
        val auth = requireFirebaseAuth(context).getOrElse { err ->
            Log.e(TAG, "FirebaseAuth unavailable during password reset", err)
            return PasswordResetOutcome.Error(
                err.localizedMessage?.takeIf { it.isNotBlank() }
                    ?: "Firebase Auth initialization error: ${err::class.java.simpleName}"
            )
        }
        val resetResult = awaitTaskResult(auth.sendPasswordResetEmail(cleanEmail))
        return resetResult.fold(
            onSuccess = {
                PasswordResetOutcome.Sent("Password reset email sent to $cleanEmail.")
            },
            onFailure = { err ->
                Log.e(TAG, "Firebase sendPasswordResetEmail failed", err)
                PasswordResetOutcome.Error(
                    formatFirebaseAuthError(err, "Unable to send reset email.")
                )
            }
        )
    }

    suspend fun signOutGoogle(context: Context, prefs: AppPreferences) {
        withContext(Dispatchers.Main.immediate + NonCancellable) {
            withTimeoutOrNull(800L) {
                runCatching {
                    CredentialManager.create(context).clearCredentialState(ClearCredentialStateRequest())
                }
            }
            requireFirebaseAuth(context).getOrNull()?.let { auth ->
                runCatching { auth.signOut() }
            }
        }
        prefs.clearGoogleSyncState()
    }

    suspend fun deleteActiveFirebaseUser(context: Context) {
        val auth = requireFirebaseAuth(context).getOrNull() ?: return
        withContext(Dispatchers.Main.immediate + NonCancellable) {
            withTimeoutOrNull(1500L) {
                val user = auth.currentUser
                if (user != null) {
                    awaitTaskResult(user.delete())
                }
            }
            withTimeoutOrNull(800L) {
                runCatching {
                    CredentialManager.create(context).clearCredentialState(ClearCredentialStateRequest())
                }
            }
            runCatching { auth.signOut() }
        }
    }

    private suspend fun signInFirebaseCredential(
        auth: FirebaseAuth,
        credential: AuthCredential
    ): Result<FirebaseUser> {
        val res = awaitTaskResult(auth.signInWithCredential(credential))
        return res.mapCatching { authRes: AuthResult ->
            authRes.user ?: throw IllegalStateException("Firebase sign-in returned no user.")
        }
    }

    private suspend fun <T> awaitTaskResult(task: Task<T>): Result<T> =
        suspendCancellableCoroutine { cont ->
            runCatching {
                task
                    .addOnSuccessListener { result ->
                        if (cont.isActive) cont.resume(Result.success(result))
                    }
                    .addOnFailureListener { err ->
                        if (cont.isActive) cont.resume(Result.failure(err))
                    }
                    .addOnCanceledListener {
                        if (cont.isActive) {
                            cont.resume(Result.failure(IllegalStateException("Operation was cancelled.")))
                        }
                    }
            }.onFailure { err ->
                if (cont.isActive) cont.resume(Result.failure(err))
            }
        }

    private fun formatCredentialManagerError(err: GetCredentialException): String {
        val msg = err.localizedMessage.orEmpty()
        return when {
            msg.contains("DEVELOPER_ERROR", ignoreCase = true) ||
                msg.contains(": 10") ||
                msg.contains("10:") ||
                msg.contains("Caller not whitelisted", ignoreCase = true) ->
                "Google Sign-In SHA-1 mismatch (DEVELOPER_ERROR). Ensure the app signing SHA-1 is added in Firebase Console."
            msg.isNotBlank() -> msg
            else -> "Google Sign-In could not complete (${err::class.java.simpleName})."
        }
    }

    private fun formatEmailSignInError(err: Throwable): String = when (err) {
        is FirebaseAuthInvalidUserException ->
            "No account found for this email. Please tap \"Create Account\" first to register."
        is FirebaseAuthInvalidCredentialsException ->
            "Email not registered or incorrect password. First time here? Tap \"Create Account\" to register first."
        else -> formatFirebaseAuthError(err, "Sign in failed. Please check your email and password.")
    }

    private fun formatFirebaseAuthError(err: Throwable, fallback: String): String = when (err) {
        is FirebaseNetworkException -> "Network error. Please check your internet connection and try again."
        is FirebaseAuthWeakPasswordException -> "Password is too weak. Use at least 6 characters."
        is FirebaseAuthUserCollisionException -> "An account with this email already exists. Please tap \"Sign In\" to log in."
        is FirebaseAuthInvalidUserException -> "No account found with this email. Tap \"Create Account\" first to register."
        is FirebaseAuthInvalidCredentialsException -> "Invalid email or password. Please check your credentials and try again."
        is FirebaseAuthException -> when (err.errorCode) {
            "ERROR_OPERATION_NOT_ALLOWED" ->
                "This sign-in provider is not enabled in Firebase Authentication settings."
            "ERROR_TOO_MANY_REQUESTS" ->
                "Too many attempts right now. Please wait a moment and try again."
            "ERROR_USER_DISABLED" ->
                "This account has been disabled. Please contact support."
            else -> err.localizedMessage?.takeIf { it.isNotBlank() }
                ?: "$fallback (${err.errorCode})"
        }
        else -> err.localizedMessage?.takeIf { it.isNotBlank() } ?: fallback
    }
}
