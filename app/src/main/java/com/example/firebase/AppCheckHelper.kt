package com.example.firebase

import android.content.Context
import android.content.Intent
import android.util.Log
import com.example.BuildConfig
import com.google.firebase.FirebaseApp
import com.google.firebase.appcheck.FirebaseAppCheck
import com.google.firebase.appcheck.debug.DebugAppCheckProviderFactory
import com.google.firebase.appcheck.recaptcha.RecaptchaAppCheckProviderFactory

private const val TAG = "AppCheckInit"
private const val DEBUG_TOKEN_EXTRA = "FIREBASE_APPCHECK_DEBUG_TOKEN"
private const val DEBUG_STORE_PREFIX = "com.google.firebase.appcheck.debug.store."
private const val DEBUG_SECRET_KEY = "com.google.firebase.appcheck.debug.DEBUG_SECRET"
private const val RECAPTCHA_SITE_KEY_RES = "recaptcha_site_key"

private const val PENDING_SITE_KEY = "recaptcha-site-key-pending-publish"

@Volatile
private var appCheckInstalled = false

/**
 * Installs Firebase App Check BEFORE any Firebase AI Logic or Firestore calls.
 * - Debug builds with FIREBASE_APPCHECK_DEBUG_TOKEN Intent extra (AI Studio harness):
 *   persists the token synchronously via commit() and uses DebugAppCheckProviderFactory.
 * - Sideloaded debug APKs on physical phones (no Intent extra) & release builds:
 *   uses RecaptchaAppCheckProviderFactory with the provisioned recaptcha_site_key
 *   so requests are never rejected with an unregistered random debug UUID.
 */
fun configureAppCheck(context: Context, intent: Intent?) {
    if (appCheckInstalled) return
    try {
        if (FirebaseApp.getApps(context).isEmpty()) {
            FirebaseApp.initializeApp(context)
        }

        if (BuildConfig.DEBUG) {
            val debugToken = intent?.getStringExtra(DEBUG_TOKEN_EXTRA)
            if (!debugToken.isNullOrEmpty()) {
                val persistenceKey = FirebaseApp.getInstance().persistenceKey
                val prefs = context.getSharedPreferences(
                    "$DEBUG_STORE_PREFIX$persistenceKey",
                    Context.MODE_PRIVATE,
                )
                prefs.edit()
                    .putString(DEBUG_SECRET_KEY, debugToken)
                    .commit()
                FirebaseAppCheck.getInstance().installAppCheckProviderFactory(
                    DebugAppCheckProviderFactory.getInstance(),
                )
                appCheckInstalled = true
                Log.d(TAG, "DebugAppCheckProviderFactory installed with provided debug token.")
                return
            }
            Log.w(TAG, "No debug token Intent extra; falling back to reCAPTCHA App Check for real-device APK.")
            if (installRecaptchaProvider(context)) {
                appCheckInstalled = true
                return
            }
            FirebaseAppCheck.getInstance().installAppCheckProviderFactory(
                DebugAppCheckProviderFactory.getInstance(),
            )
            appCheckInstalled = true
            Log.w(TAG, "Installed DebugAppCheckProviderFactory as last-resort fallback.")
        } else {
            if (installRecaptchaProvider(context)) {
                appCheckInstalled = true
            }
        }
    } catch (e: Exception) {
        Log.e(TAG, "Failed to initialize Firebase App Check", e)
    }
}

private fun installRecaptchaProvider(context: Context): Boolean {
    val resId = context.resources.getIdentifier(RECAPTCHA_SITE_KEY_RES, "string", context.packageName)
    if (resId == 0) {
        Log.e(TAG, "recaptcha_site_key string resource not found in package.")
        return false
    }
    val siteKey = context.getString(resId)
    if (siteKey.isBlank() || siteKey == PENDING_SITE_KEY) {
        Log.e(TAG, "recaptcha_site_key resource string is blank or pending.")
        return false
    }
    FirebaseAppCheck.getInstance().installAppCheckProviderFactory(
        RecaptchaAppCheckProviderFactory.getInstance(siteKey),
    )
    Log.d(TAG, "RecaptchaAppCheckProviderFactory installed.")
    return true
}
