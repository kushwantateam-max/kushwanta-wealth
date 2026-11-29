package com.example.domain.util

import android.content.Context
import android.util.Log
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseOptions
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.database.FirebaseDatabase

/**
 * Centralized, crash-safe Firebase initialization for KUSHWANTA (`kushwanta-wealth`).
 * Ensures FirebaseApp, FirebaseAuth, and FirebaseDatabase are always available even if
 * FirebaseInitProvider or generated google-services XML resources are unavailable in any APK build.
 */
object FirebaseBootstrap {

    private const val TAG = "FirebaseBootstrap"

    const val PROJECT_ID = "kushwanta-wealth"
    const val APPLICATION_ID = "1:505474542383:android:838ab821ba346520f94fda"
    const val API_KEY = "AIzaSyBi1BNZlI_SkbUfYHRQmX5zmwQiKs1gfwU"
    const val GCM_SENDER_ID = "505474542383"
    const val STORAGE_BUCKET = "kushwanta-wealth.firebasestorage.app"
    const val RTDB_URL = "https://kushwanta-wealth-default-rtdb.asia-southeast1.firebasedatabase.app"
    const val VERIFIED_WEB_CLIENT_ID =
        "505474542383-vfs77nsjvcfn8rvrl54s294aqp24ceg3.apps.googleusercontent.com"

    @Synchronized
    fun ensureFirebaseApp(context: Context): FirebaseApp? {
        val appCtx = context.applicationContext ?: context
        runCatching { FirebaseApp.getApps(appCtx).firstOrNull() }.getOrNull()?.let { return it }

        val resourceInit = runCatching { FirebaseApp.initializeApp(appCtx) }.getOrNull()
        if (resourceInit != null) return resourceInit

        val fromResourceOptions = runCatching { FirebaseOptions.fromResource(appCtx) }.getOrNull()
        if (fromResourceOptions != null) {
            val withDbUrl = FirebaseOptions.Builder(fromResourceOptions)
                .apply {
                    if (fromResourceOptions.databaseUrl.isNullOrBlank()) {
                        setDatabaseUrl(RTDB_URL)
                    }
                }
                .build()
            val initializedFromRes = runCatching {
                FirebaseApp.initializeApp(appCtx, withDbUrl)
            }.getOrNull()
            if (initializedFromRes != null) return initializedFromRes
        }

        // Resilient programmatic fallback matching app/google-services.json
        val fallbackOptions = FirebaseOptions.Builder()
            .setApplicationId(APPLICATION_ID)
            .setApiKey(API_KEY)
            .setProjectId(PROJECT_ID)
            .setGcmSenderId(GCM_SENDER_ID)
            .setStorageBucket(STORAGE_BUCKET)
            .setDatabaseUrl(RTDB_URL)
            .build()

        return try {
            FirebaseApp.initializeApp(appCtx, fallbackOptions)
        } catch (alreadyExists: IllegalStateException) {
            Log.d(TAG, "Default FirebaseApp already initialized concurrently", alreadyExists)
            runCatching {
                FirebaseApp.getApps(appCtx).firstOrNull() ?: FirebaseApp.getInstance()
            }.getOrNull()
        } catch (t: Throwable) {
            Log.e(TAG, "Failed to initialize FirebaseApp", t)
            null
        }
    }

    fun getAuth(context: Context): FirebaseAuth? {
        if (ensureFirebaseApp(context) == null) return null
        return runCatching { FirebaseAuth.getInstance() }
            .onFailure { err -> Log.e(TAG, "FirebaseAuth.getInstance failed", err) }
            .getOrNull()
    }

    fun getDatabase(context: Context): FirebaseDatabase? {
        if (ensureFirebaseApp(context) == null) return null
        return runCatching { FirebaseDatabase.getInstance(RTDB_URL) }
            .onFailure { err -> Log.e(TAG, "FirebaseDatabase.getInstance failed", err) }
            .getOrNull()
    }

    fun resolveWebClientId(context: Context): String {
        val webClientIdRes = runCatching {
            context.resources.getIdentifier(
                "default_web_client_id",
                "string",
                context.packageName
            )
        }.getOrDefault(0)
        val resourceClientId = if (webClientIdRes != 0) {
            runCatching { context.getString(webClientIdRes) }.getOrNull().orEmpty().trim()
        } else {
            ""
        }
        return resourceClientId.ifBlank { VERIFIED_WEB_CLIENT_ID }
    }
}
