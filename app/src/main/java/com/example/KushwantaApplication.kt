package com.example

import android.app.Application
import com.example.domain.util.FirebaseBootstrap

/**
 * Custom Application entry point ensuring Firebase is initialized early for Auth, RTDB, and Mind Arena.
 */
class KushwantaApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        FirebaseBootstrap.ensureFirebaseApp(this)
    }
}
