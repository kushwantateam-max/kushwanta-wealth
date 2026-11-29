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
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.firebase.FirebaseNetworkException
import com.google.firebase.auth.AuthCredential
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthException
import com.google.firebase.auth.FirebaseAuthInvalidCredentialsException
import com.google.firebase.auth.FirebaseAuthInvalidUserException
import com.google.firebase.auth.FirebaseAuthUserCollisionException
import com.google.firebase.auth.FirebaseAuthWeakPasswordException
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.auth.UserProfileChangeRequest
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

/**
 * Live Firebase Authentication & Jetpack Credential Manager Google Sign-In bridge.
 * Auto-hydrates Gmail/Email displayName, email, and profile photoUrl across Profile Hub & RTDB `/users/{uid}`.
 */
object ProfileSyncManager {

    private const val TAG = "ProfileSyncManager"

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
                    credentialManager.getCredential(
                        context = activityContext,
                        request = fallbackRequest
                    )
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
                    val name = authResultUser.displayName?.takeIf { it.isNotBlank() }
                        ?: googleCredential.displayName?.takeIf { it.isNotBlank() }
                        ?: "Koshvanta Member"
                    val email = authResultUser.email?.takeIf { it.isNotBlank() }
                        ?: googleCredential.id
                    val photo = extractBestPhotoUrl(authResultUser)
                        ?: upgradeGooglePhotoResolution(googleCredential.profilePictureUri?.toString())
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
                Log.w(TAG, "Google Sign-In cancelled by user: ${e.message}")
                GoogleSignInOutcome.Cancelled
            } catch (e: NoCredentialException) {
                Log.w(TAG, "No Google credential available: ${e.message}", e)
                GoogleSignInOutcome.Error(
                    "No Google account credential found for this app. Verify a Google account is signed in on this device and the app signing SHA-1 is registered in Firebase."
                )
            } catch (e: GetCredentialException) {
                Log.e(TAG, "CredentialManager error during Google Sign-In", e)
                GoogleSignInOutcome.Error(
                    e.localizedMessage?.takeIf { it.isNotBlank() }
                        ?: "Google Sign-In failed (${e::class.java.simpleName})."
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
        return suspendCancellableCoroutine { cont ->
            runCatching {
                auth.signInWithEmailAndPassword(cleanEmail, password)
                    .addOnSuccessListener { res ->
                        val user = res.user
                        val name = user?.displayName
                        val resolvedEmail = user?.email ?: cleanEmail
                        val resolvedPhoto = extractBestPhotoUrl(user)
                        prefs.saveEmailSignedInProfile(
                            displayName = name,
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
                        if (cont.isActive) {
                            cont.resume(EmailAuthOutcome.Success(prefs.profileDisplayName.value, resolvedEmail))
                        }
                    }
                    .addOnFailureListener { err ->
                        Log.e(TAG, "Firebase signInWithEmailAndPassword failed", err)
                        if (cont.isActive) {
                            cont.resume(
                                EmailAuthOutcome.Error(
                                    formatFirebaseAuthError(err, "Sign in failed. Please check your email and password.")
                                )
                            )
                        }
                    }
            }.onFailure { err ->
                Log.e(TAG, "Firebase signInWithEmailAndPassword exception", err)
                if (cont.isActive) {
                    cont.resume(
                        EmailAuthOutcome.Error(
                            formatFirebaseAuthError(err, err.localizedMessage ?: "Sign in failed.")
                        )
                    )
                }
            }
        }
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
        return suspendCancellableCoroutine { cont ->
            runCatching {
                auth.createUserWithEmailAndPassword(cleanEmail, password)
                    .addOnSuccessListener { res ->
                        val user = res.user
                        if (user != null) {
                            val profileUpdates = UserProfileChangeRequest.Builder()
                                .setDisplayName(cleanName)
                                .build()
                            user.updateProfile(profileUpdates)
                                .addOnCompleteListener {
                                    prefs.saveEmailSignedInProfile(displayName = cleanName, email = cleanEmail)
                                    syncAuthenticatedUserToRtdb(
                                        context = context,
                                        user = user,
                                        fallbackName = cleanName,
                                        fallbackEmail = cleanEmail,
                                        fallbackPhotoUrl = extractBestPhotoUrl(user)
                                    )
                                    if (cont.isActive) {
                                        cont.resume(EmailAuthOutcome.Success(cleanName, cleanEmail))
                                    }
                                }
                        } else {
                            prefs.saveEmailSignedInProfile(displayName = cleanName, email = cleanEmail)
                            if (cont.isActive) {
                                cont.resume(EmailAuthOutcome.Success(cleanName, cleanEmail))
                            }
                        }
                    }
                    .addOnFailureListener { err ->
                        Log.e(TAG, "Firebase createUserWithEmailAndPassword failed", err)
                        if (cont.isActive) {
                            cont.resume(
                                EmailAuthOutcome.Error(
                                    formatFirebaseAuthError(err, "Could not create account. Please try again.")
                                )
                            )
                        }
                    }
            }.onFailure { err ->
                Log.e(TAG, "Firebase createUserWithEmailAndPassword exception", err)
                if (cont.isActive) {
                    cont.resume(
                        EmailAuthOutcome.Error(
                            formatFirebaseAuthError(err, err.localizedMessage ?: "Account creation failed.")
                        )
                    )
                }
            }
        }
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
        return suspendCancellableCoroutine { cont ->
            runCatching {
                auth.sendPasswordResetEmail(cleanEmail)
                    .addOnSuccessListener {
                        if (cont.isActive) {
                            cont.resume(PasswordResetOutcome.Sent("Password reset email sent to $cleanEmail."))
                        }
                    }
                    .addOnFailureListener { err ->
                        Log.e(TAG, "Firebase sendPasswordResetEmail failed", err)
                        if (cont.isActive) {
                            cont.resume(
                                PasswordResetOutcome.Error(
                                    formatFirebaseAuthError(err, "Unable to send reset email.")
                                )
                            )
                        }
                    }
            }.onFailure { err ->
                if (cont.isActive) {
                    cont.resume(
                        PasswordResetOutcome.Error(
                            formatFirebaseAuthError(err, err.localizedMessage ?: "Unable to send reset email.")
                        )
                    )
                }
            }
        }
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
                suspendCancellableCoroutine { cont ->
                    runCatching {
                        val user = auth.currentUser
                        if (user == null) {
                            if (cont.isActive) cont.resume(Unit)
                        } else {
                            user.delete()
                                .addOnCompleteListener {
                                    if (cont.isActive) cont.resume(Unit)
                                }
                        }
                    }.onFailure {
                        if (cont.isActive) cont.resume(Unit)
                    }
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
    ): Result<FirebaseUser> = suspendCancellableCoroutine { cont ->
        runCatching {
            auth.signInWithCredential(credential)
                .addOnSuccessListener { res ->
                    val user = res.user
                    if (cont.isActive) {
                        if (user != null) {
                            cont.resume(Result.success(user))
                        } else {
                            cont.resume(Result.failure(IllegalStateException("Firebase sign-in returned no user.")))
                        }
                    }
                }
                .addOnFailureListener { err ->
                    Log.e(TAG, "Firebase signInWithCredential failed", err)
                    if (cont.isActive) cont.resume(Result.failure(err))
                }
        }.onFailure { err ->
            Log.e(TAG, "Firebase signInWithCredential exception", err)
            if (cont.isActive) cont.resume(Result.failure(err))
        }
    }

    private fun formatFirebaseAuthError(err: Throwable, fallback: String): String = when (err) {
        is FirebaseNetworkException -> "Network error. Please check your internet connection and try again."
        is FirebaseAuthWeakPasswordException -> "Password is too weak. Use at least 6 characters."
        is FirebaseAuthUserCollisionException -> "An account with this email already exists. Try signing in instead."
        is FirebaseAuthInvalidUserException -> "No account found with this email address."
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
