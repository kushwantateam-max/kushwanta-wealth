package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.prefs.AppPreferences
import com.example.domain.util.EmailAuthOutcome
import com.example.domain.util.FirebaseBootstrap
import com.example.domain.util.PasswordResetOutcome
import com.example.domain.util.ProfileSyncManager
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class FirebaseAuthBootstrapTest {

    @Test
    fun `kushwanta application initializes firebase app auth rtdb and verified web client id`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        assertTrue(context is KushwantaApplication)

        val app = FirebaseBootstrap.ensureFirebaseApp(context)
        assertNotNull(app)
        assertEquals(FirebaseBootstrap.PROJECT_ID, app!!.options.projectId)
        assertEquals(FirebaseBootstrap.APPLICATION_ID, app.options.applicationId)
        assertEquals(FirebaseBootstrap.RTDB_URL, app.options.databaseUrl)

        assertTrue(ProfileSyncManager.isFirebaseAvailable(context))
        assertNotNull(FirebaseBootstrap.getAuth(context))
        assertNotNull(FirebaseBootstrap.getDatabase(context))
        assertEquals(
            "505474542383-vfs77nsjvcfn8rvrl54s294aqp24ceg3.apps.googleusercontent.com",
            FirebaseBootstrap.resolveWebClientId(context)
        )
    }

    @Test
    fun `email auth validation returns clear errors and never reports service unavailable`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val prefs = AppPreferences(context)

        val invalidEmail = ProfileSyncManager.signInWithEmail(context, "not-an-email", "secret123", prefs)
        assertTrue(invalidEmail is EmailAuthOutcome.Error)
        assertFalse((invalidEmail as EmailAuthOutcome.Error).message.contains("unavailable", ignoreCase = true))

        val shortPassword = ProfileSyncManager.createAccountWithEmail(context, "Test User", "user@example.com", "123", prefs)
        assertTrue(shortPassword is EmailAuthOutcome.Error)
        assertFalse((shortPassword as EmailAuthOutcome.Error).message.contains("unavailable", ignoreCase = true))

        val invalidReset = ProfileSyncManager.sendPasswordResetEmail(context, "bad")
        assertTrue(invalidReset is PasswordResetOutcome.Error)
        assertFalse((invalidReset as PasswordResetOutcome.Error).message.contains("unavailable", ignoreCase = true))
    }
}
