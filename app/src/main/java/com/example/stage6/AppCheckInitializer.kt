package com.example.stage6

import android.content.Context
import android.content.Intent
import android.util.Log
import com.example.BuildConfig
import com.example.R
import com.google.firebase.FirebaseApp
import com.google.firebase.appcheck.FirebaseAppCheck
import com.google.firebase.appcheck.debug.DebugAppCheckProviderFactory
import com.google.firebase.appcheck.recaptcha.RecaptchaAppCheckProviderFactory
import java.util.UUID

private const val TAG = "AppCheckInit"

// App Check contract keys defined by the Firebase SDK and runtime harness.
private const val DEBUG_TOKEN_EXTRA = "FIREBASE_APPCHECK_DEBUG_TOKEN"
private const val DEBUG_STORE_PREFIX = "com.google.firebase.appcheck.debug.store."
private const val DEBUG_SECRET_KEY = "com.google.firebase.appcheck.debug.DEBUG_SECRET"
private const val RECAPTCHA_SITE_KEY_RES = "recaptcha_site_key"

// App-owned metadata prefs to remember when a genuine harness debug token was delivered via Intent.
private const val APP_CHECK_META_PREFS = "smartdoc_appcheck_meta"
private const val KEY_HARNESS_DEBUG_TOKEN = "harness_debug_token"

private enum class AppCheckActiveMode {
    NONE,
    DEBUG_HARNESS,
    DEBUG_LOCAL,
    RECAPTCHA,
}

@Volatile
private var appCheckProviderInstalled = false

@Volatile
private var activeAppCheckMode = AppCheckActiveMode.NONE

@Volatile
private var lastAppliedIntentDebugToken: String? = null

/**
 * Configures Firebase App Check before Compose UI, ViewModels, or any Firebase AI call.
 * Must be called from MainActivity.onCreate(savedInstanceState) with the launch Intent.
 */
fun configureAppCheck(context: Context, intent: Intent?) {
    val appContext = context.applicationContext ?: context
    try {
        val firebaseApp = if (FirebaseApp.getApps(appContext).isEmpty()) {
            FirebaseApp.initializeApp(appContext)
        } else {
            FirebaseApp.getInstance()
        }
        if (firebaseApp == null) {
            Log.e(TAG, "FirebaseApp initialization returned null; App Check cannot be configured.")
            return
        }

        if (BuildConfig.DEBUG) {
            val intentDebugToken = intent?.getStringExtra(DEBUG_TOKEN_EXTRA)?.trim().orEmpty()
            val metaPrefs = appContext.getSharedPreferences(APP_CHECK_META_PREFS, Context.MODE_PRIVATE)
            val savedHarnessToken = metaPrefs.getString(KEY_HARNESS_DEBUG_TOKEN, null)?.trim().orEmpty()

            val hasNewIntentToken =
                intentDebugToken.isNotEmpty() &&
                    (intentDebugToken != lastAppliedIntentDebugToken || activeAppCheckMode != AppCheckActiveMode.DEBUG_HARNESS)

            if (appCheckProviderInstalled && !hasNewIntentToken) {
                return
            }

            if (intentDebugToken.isNotEmpty() || savedHarnessToken.isNotEmpty()) {
                // Emulator / CI harness supplied a backend-registered debug token via launch Intent.
                val effectiveToken = intentDebugToken.ifEmpty { savedHarnessToken }
                val persistenceKey = firebaseApp.persistenceKey
                val debugPrefs = appContext.getSharedPreferences(
                    "$DEBUG_STORE_PREFIX$persistenceKey",
                    Context.MODE_PRIVATE,
                )
                // CRITICAL: MUST use synchronous commit() instead of apply() so the secret is written
                // before DebugAppCheckProviderFactory reads it.
                debugPrefs.edit()
                    .putString(DEBUG_SECRET_KEY, effectiveToken)
                    .commit()
                if (intentDebugToken.isNotEmpty()) {
                    metaPrefs.edit()
                        .putString(KEY_HARNESS_DEBUG_TOKEN, intentDebugToken)
                        .commit()
                }
                lastAppliedIntentDebugToken = effectiveToken

                FirebaseAppCheck.getInstance().installAppCheckProviderFactory(
                    DebugAppCheckProviderFactory.getInstance(),
                )
                activeAppCheckMode = AppCheckActiveMode.DEBUG_HARNESS
                appCheckProviderInstalled = true
                Log.d(TAG, "App Check debug secret configured from harness Intent; DebugAppCheckProviderFactory installed.")
            } else {
                // Real Android phone running a Debug APK from home screen (no launch Intent debug token):
                // Use the provisioned reCAPTCHA Enterprise site key so App Check works automatically
                // without requiring the user to manually register a debug token in Firebase Console.
                val siteKey = resolveRecaptchaSiteKey(appContext)
                if (!siteKey.isNullOrBlank()) {
                    FirebaseAppCheck.getInstance().installAppCheckProviderFactory(
                        RecaptchaAppCheckProviderFactory.getInstance(siteKey),
                    )
                    activeAppCheckMode = AppCheckActiveMode.RECAPTCHA
                    appCheckProviderInstalled = true
                    Log.d(TAG, "No harness debug token; installed RecaptchaAppCheckProviderFactory for device attestation.")
                } else {
                    val persistenceKey = firebaseApp.persistenceKey
                    val debugPrefs = appContext.getSharedPreferences(
                        "$DEBUG_STORE_PREFIX$persistenceKey",
                        Context.MODE_PRIVATE,
                    )
                    val existingSecret = debugPrefs.getString(DEBUG_SECRET_KEY, null)?.trim().orEmpty()
                    val localSecret = if (existingSecret.isEmpty()) {
                        val generatedSecret = UUID.randomUUID().toString()
                        debugPrefs.edit()
                            .putString(DEBUG_SECRET_KEY, generatedSecret)
                            .commit()
                        generatedSecret
                    } else {
                        existingSecret
                    }
                    Log.w(TAG, "recaptcha_site_key missing in debug build; falling back to local debug token: $localSecret")
                    FirebaseAppCheck.getInstance().installAppCheckProviderFactory(
                        DebugAppCheckProviderFactory.getInstance(),
                    )
                    activeAppCheckMode = AppCheckActiveMode.DEBUG_LOCAL
                    appCheckProviderInstalled = true
                }
            }
        } else {
            if (appCheckProviderInstalled) {
                return
            }

            val siteKey = resolveRecaptchaSiteKey(appContext)
            if (!siteKey.isNullOrBlank()) {
                FirebaseAppCheck.getInstance().installAppCheckProviderFactory(
                    RecaptchaAppCheckProviderFactory.getInstance(siteKey),
                )
                activeAppCheckMode = AppCheckActiveMode.RECAPTCHA
                appCheckProviderInstalled = true
                Log.d(TAG, "RecaptchaAppCheckProviderFactory installed.")
            } else {
                Log.e(
                    TAG,
                    "recaptcha_site_key string resource is missing or blank; release App Check provider was not installed.",
                )
            }
        }
    } catch (e: Exception) {
        Log.e(TAG, "Failed to initialize Firebase App Check", e)
    }
}

/**
 * Returns the locally generated Firebase App Check debug token only when a DEBUG build
 * is actively using the unregistered local debug provider (i.e. neither harness token nor reCAPTCHA).
 */
fun getLocalAppCheckDebugToken(context: Context): String? {
    if (!BuildConfig.DEBUG || activeAppCheckMode != AppCheckActiveMode.DEBUG_LOCAL) return null
    return try {
        val appContext = context.applicationContext ?: context
        val firebaseApp = if (FirebaseApp.getApps(appContext).isEmpty()) {
            FirebaseApp.initializeApp(appContext)
        } else {
            FirebaseApp.getInstance()
        } ?: return null
        val prefs = appContext.getSharedPreferences(
            "$DEBUG_STORE_PREFIX${firebaseApp.persistenceKey}",
            Context.MODE_PRIVATE,
        )
        prefs.getString(DEBUG_SECRET_KEY, null)?.trim()?.takeIf { it.isNotEmpty() }
    } catch (e: Exception) {
        Log.w(TAG, "Could not read local App Check debug token", e)
        null
    }
}

private fun resolveRecaptchaSiteKey(context: Context): String? {
    val resId = context.resources.getIdentifier(
        RECAPTCHA_SITE_KEY_RES,
        "string",
        context.packageName,
    )
    if (resId != 0) {
        val value = runCatching { context.getString(resId).trim() }.getOrNull()
        if (!value.isNullOrBlank()) {
            return value
        }
    }
    return runCatching { context.getString(R.string.recaptcha_site_key).trim() }
        .getOrNull()
        ?.takeIf { it.isNotBlank() }
}
