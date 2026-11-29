package com.example

import android.content.Context
import android.content.Intent
import android.util.Log
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseOptions
import com.google.firebase.appcheck.FirebaseAppCheck
import com.google.firebase.appcheck.debug.DebugAppCheckProviderFactory
import com.google.firebase.appcheck.recaptcha.RecaptchaAppCheckProviderFactory

private const val TAG = "AppCheckInit"

private const val DEBUG_TOKEN_EXTRA = "FIREBASE_APPCHECK_DEBUG_TOKEN"
private const val DEBUG_STORE_PREFIX = "com.google.firebase.appcheck.debug.store."
private const val DEBUG_SECRET_KEY = "com.google.firebase.appcheck.debug.DEBUG_SECRET"
private const val RECAPTCHA_SITE_KEY_RES = "recaptcha_site_key"

/**
 * Guarantees that the default [FirebaseApp] is initialized if Firebase resources exist in the APK.
 * Falls back to explicit resource package lookup across [Context.getPackageName],
 * [BuildConfig.APPLICATION_ID], and the module namespace if [FirebaseOptions.fromResource]
 * returns null due to non-transitive R class / package resolution differences.
 */
fun ensureFirebaseInitialized(context: Context): FirebaseApp? {
    val appContext = context.applicationContext ?: context
    val existing = FirebaseApp.getApps(appContext)
    if (existing.isNotEmpty()) {
        return runCatching { FirebaseApp.getInstance() }.getOrElse { existing.first() }
    }

    FirebaseApp.initializeApp(appContext)?.let { return it }

    val candidatePackages = listOf(
        appContext.packageName,
        BuildConfig.APPLICATION_ID,
        "com.example"
    ).distinct()

    fun readResString(name: String): String? {
        for (pkg in candidatePackages) {
            val resId = appContext.resources.getIdentifier(name, "string", pkg)
            if (resId != 0) {
                val value = runCatching { appContext.getString(resId) }.getOrNull()
                if (!value.isNullOrBlank()) return value
            }
        }
        return null
    }

    val appId = readResString("google_app_id")
    val apiKey = readResString("google_api_key")
    if (appId.isNullOrBlank() || apiKey.isNullOrBlank()) {
        Log.e(
            TAG,
            "Firebase resources missing from APK (google_app_id=${appId != null}, google_api_key=${apiKey != null}). " +
                "Ensure app/google-services.json is present when building the APK."
        )
        return null
    }

    val optionsBuilder = FirebaseOptions.Builder()
        .setApplicationId(appId)
        .setApiKey(apiKey)

    readResString("project_id")?.let { optionsBuilder.setProjectId(it) }
    readResString("gcm_defaultSenderId")?.let { optionsBuilder.setGcmSenderId(it) }
    readResString("google_storage_bucket")?.let { optionsBuilder.setStorageBucket(it) }

    return try {
        FirebaseApp.initializeApp(appContext, optionsBuilder.build())
    } catch (e: IllegalStateException) {
        // Another thread initialized the default app concurrently.
        runCatching { FirebaseApp.getInstance() }.getOrNull()
    }
}

fun configureAppCheck(context: Context, intent: Intent?) {
    try {
        val firebaseApp = ensureFirebaseInitialized(context)
        if (firebaseApp == null) {
            Log.e(TAG, "Skipping App Check setup because default FirebaseApp could not be initialized.")
            return
        }

        if (BuildConfig.DEBUG) {
            val debugToken = intent?.getStringExtra(DEBUG_TOKEN_EXTRA)

            if (!debugToken.isNullOrEmpty()) {
                val persistenceKey = firebaseApp.persistenceKey
                val prefs = context.getSharedPreferences(
                    "$DEBUG_STORE_PREFIX$persistenceKey",
                    Context.MODE_PRIVATE
                )
                // Synchronous commit() is required before installing DebugAppCheckProviderFactory.
                prefs.edit()
                    .putString(DEBUG_SECRET_KEY, debugToken)
                    .commit()
                Log.d(TAG, "App Check debug secret configured successfully.")
            } else {
                Log.w(TAG, "No debug token found in Intent extra.")
            }

            FirebaseAppCheck.getInstance(firebaseApp).installAppCheckProviderFactory(
                DebugAppCheckProviderFactory.getInstance()
            )
            Log.d(TAG, "DebugAppCheckProviderFactory installed.")
        } else {
            val resId = context.resources.getIdentifier(
                RECAPTCHA_SITE_KEY_RES,
                "string",
                context.packageName
            )
            if (resId != 0) {
                val siteKey = context.getString(resId)
                if (siteKey.isNotBlank()) {
                    FirebaseAppCheck.getInstance(firebaseApp).installAppCheckProviderFactory(
                        RecaptchaAppCheckProviderFactory.getInstance(siteKey)
                    )
                    Log.d(TAG, "RecaptchaAppCheckProviderFactory installed.")
                } else {
                    Log.e(TAG, "recaptcha_site_key resource string is blank.")
                }
            } else {
                Log.e(TAG, "recaptcha_site_key string resource not found in package.")
            }
        }
    } catch (e: Exception) {
        Log.e(TAG, "Failed to initialize Firebase App Check", e)
    }
}
