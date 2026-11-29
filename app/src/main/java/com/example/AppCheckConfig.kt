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
private const val APPCHECK_META_PREFS = "onyx_appcheck_meta"
private const val KEY_HAS_INJECTED_DEBUG_TOKEN = "has_injected_debug_token"

enum class AppCheckMode {
    UNINITIALIZED,
    DEBUG_TOKEN,
    RECAPTCHA_ENTERPRISE
}

@Volatile
var activeAppCheckMode: AppCheckMode = AppCheckMode.UNINITIALIZED
    private set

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

    val appId = readFirebaseResString(appContext, "google_app_id")
    val apiKey = readFirebaseResString(appContext, "google_api_key")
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

    readFirebaseResString(appContext, "project_id")?.let { optionsBuilder.setProjectId(it) }
    readFirebaseResString(appContext, "gcm_defaultSenderId")?.let { optionsBuilder.setGcmSenderId(it) }
    readFirebaseResString(appContext, "google_storage_bucket")?.let { optionsBuilder.setStorageBucket(it) }

    return try {
        FirebaseApp.initializeApp(appContext, optionsBuilder.build())
    } catch (_: IllegalStateException) {
        // Another thread initialized the default app concurrently.
        runCatching { FirebaseApp.getInstance() }.getOrNull()
    }
}

private fun readFirebaseResString(context: Context, name: String): String? {
    val candidatePackages = listOf(
        context.packageName,
        BuildConfig.APPLICATION_ID,
        "com.example"
    ).distinct()

    for (pkg in candidatePackages) {
        val resId = context.resources.getIdentifier(name, "string", pkg)
        if (resId != 0) {
            val value = runCatching { context.getString(resId) }.getOrNull()
            if (!value.isNullOrBlank()) return value
        }
    }
    return null
}

fun configureAppCheck(context: Context, intent: Intent?) {
    try {
        val firebaseApp = ensureFirebaseInitialized(context)
        if (firebaseApp == null) {
            Log.e(TAG, "Skipping App Check setup because default FirebaseApp could not be initialized.")
            return
        }

        val appCheck = FirebaseAppCheck.getInstance(firebaseApp)
        val siteKey = readFirebaseResString(context, RECAPTCHA_SITE_KEY_RES)

        if (BuildConfig.DEBUG) {
            val debugToken = intent?.getStringExtra(DEBUG_TOKEN_EXTRA)?.trim()
            val metaPrefs = context.getSharedPreferences(APPCHECK_META_PREFS, Context.MODE_PRIVATE)
            val persistenceKey = firebaseApp.persistenceKey
            val debugStorePrefs = context.getSharedPreferences(
                "$DEBUG_STORE_PREFIX$persistenceKey",
                Context.MODE_PRIVATE
            )

            if (!debugToken.isNullOrEmpty()) {
                // Synchronous commit() is required before installing DebugAppCheckProviderFactory.
                debugStorePrefs.edit()
                    .putString(DEBUG_SECRET_KEY, debugToken)
                    .commit()
                metaPrefs.edit()
                    .putBoolean(KEY_HAS_INJECTED_DEBUG_TOKEN, true)
                    .commit()
                Log.d(TAG, "App Check debug secret configured from launch Intent.")

                appCheck.installAppCheckProviderFactory(
                    DebugAppCheckProviderFactory.getInstance()
                )
                activeAppCheckMode = AppCheckMode.DEBUG_TOKEN
                Log.d(TAG, "DebugAppCheckProviderFactory installed.")
            } else {
                val hasPersistedHarnessToken =
                    metaPrefs.getBoolean(KEY_HAS_INJECTED_DEBUG_TOKEN, false) &&
                        !debugStorePrefs.getString(DEBUG_SECRET_KEY, null).isNullOrBlank()

                if (hasPersistedHarnessToken) {
                    appCheck.installAppCheckProviderFactory(
                        DebugAppCheckProviderFactory.getInstance()
                    )
                    activeAppCheckMode = AppCheckMode.DEBUG_TOKEN
                    Log.d(TAG, "DebugAppCheckProviderFactory installed with persisted debug secret.")
                } else if (!siteKey.isNullOrBlank()) {
                    // On physical devices running a sideloaded debug APK without a harness-injected
                    // debug token, DebugAppCheckProviderFactory generates an unregistered random UUID
                    // that Firebase rejects with "Firebase App Check token is invalid."
                    // Installing RecaptchaAppCheckProviderFactory performs real device attestation.
                    appCheck.installAppCheckProviderFactory(
                        RecaptchaAppCheckProviderFactory.getInstance(siteKey)
                    )
                    activeAppCheckMode = AppCheckMode.RECAPTCHA_ENTERPRISE
                    Log.d(TAG, "RecaptchaAppCheckProviderFactory installed (no debug token in Intent).")
                } else {
                    Log.w(TAG, "No debug token in Intent and no recaptcha_site_key found; falling back to Debug provider.")
                    appCheck.installAppCheckProviderFactory(
                        DebugAppCheckProviderFactory.getInstance()
                    )
                    activeAppCheckMode = AppCheckMode.DEBUG_TOKEN
                }
            }
        } else {
            if (!siteKey.isNullOrBlank()) {
                appCheck.installAppCheckProviderFactory(
                    RecaptchaAppCheckProviderFactory.getInstance(siteKey)
                )
                activeAppCheckMode = AppCheckMode.RECAPTCHA_ENTERPRISE
                Log.d(TAG, "RecaptchaAppCheckProviderFactory installed.")
            } else {
                Log.e(TAG, "recaptcha_site_key string resource not found or blank in package.")
            }
        }
    } catch (e: Exception) {
        Log.e(TAG, "Failed to initialize Firebase App Check", e)
    }
}
