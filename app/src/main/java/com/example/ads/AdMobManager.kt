package com.example.ads

import android.app.Activity
import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import com.google.android.gms.ads.AdError
import com.google.android.gms.ads.AdRequest
import com.google.android.gms.ads.FullScreenContentCallback
import com.google.android.gms.ads.LoadAdError
import com.google.android.gms.ads.MobileAds
import com.google.android.gms.ads.interstitial.InterstitialAd
import com.google.android.gms.ads.interstitial.InterstitialAdLoadCallback
import com.google.android.ump.ConsentInformation
import com.google.android.ump.ConsentRequestParameters
import com.google.android.ump.UserMessagingPlatform
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * UX-first, policy-compliant Google AdMob & UMP Consent manager.
 *
 * Key user-experience guarantees:
 * - Never blocks cold start: MobileAds.initialize runs asynchronously on Dispatchers.IO.
 * - Never shows an interstitial while opening a PDF, editing, scanning, or pressing Back.
 * - Only shows a preloaded interstitial at natural post-export pauses, with strict frequency
 *   and cooldown limits (first export ad-free, max once per 3 minutes and every 2 exports).
 * - Never shows a loading spinner or delays the user if an ad isn't already ready in memory.
 * - Fails silently when offline or on devices without Play Services.
 */
object AdMobManager {
    private const val TAG = "AdMobManager"

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val mainHandler = Handler(Looper.getMainLooper())
    private val consentStarted = AtomicBoolean(false)
    private val sdkInitStarted = AtomicBoolean(false)
    private val interstitialLoading = AtomicBoolean(false)

    private val _canRequestAds = MutableStateFlow(false)
    val canRequestAds: StateFlow<Boolean> = _canRequestAds.asStateFlow()

    private val _isSdkInitialized = MutableStateFlow(false)
    val isSdkInitialized: StateFlow<Boolean> = _isSdkInitialized.asStateFlow()

    private val _isPrivacyOptionsRequired = MutableStateFlow(false)
    val isPrivacyOptionsRequired: StateFlow<Boolean> = _isPrivacyOptionsRequired.asStateFlow()

    @Volatile
    private var loadedInterstitial: InterstitialAd? = null

    @Volatile
    private var completedExportsCount: Int = 0

    @Volatile
    private var lastInterstitialShownElapsedMs: Long = 0L

    @Volatile
    private var isShowingInterstitial: Boolean = false

    /**
     * Runs Google UMP consent check (only displays a consent form if required by region, e.g. EEA/UK)
     * and initializes the Mobile Ads SDK off the main thread once ads are permitted.
     */
    fun startConsentAndInitialize(activity: Activity) {
        val appContext = activity.applicationContext
        if (!consentStarted.compareAndSet(false, true)) {
            refreshConsentFlags(appContext)
            if (_canRequestAds.value) {
                initializeMobileAdsAsync(appContext)
            }
            return
        }

        runCatching {
            val consentInfo = UserMessagingPlatform.getConsentInformation(activity)
            val params = ConsentRequestParameters.Builder().build()

            if (consentInfo.canRequestAds()) {
                _canRequestAds.value = true
                updatePrivacyOptionsFlag(consentInfo)
                initializeMobileAdsAsync(appContext)
            }

            consentInfo.requestConsentInfoUpdate(
                activity,
                params,
                {
                    if (activity.isFinishing || activity.isDestroyed) return@requestConsentInfoUpdate
                    UserMessagingPlatform.loadAndShowConsentFormIfRequired(activity) { formError ->
                        if (formError != null) {
                            Log.w(TAG, "UMP consent form notice: ${formError.message}")
                        }
                        updatePrivacyOptionsFlag(consentInfo)
                        if (consentInfo.canRequestAds()) {
                            _canRequestAds.value = true
                            initializeMobileAdsAsync(appContext)
                        }
                    }
                },
                { requestError ->
                    Log.w(TAG, "UMP consent info update skipped: ${requestError.message}")
                    updatePrivacyOptionsFlag(consentInfo)
                    if (consentInfo.canRequestAds()) {
                        _canRequestAds.value = true
                        initializeMobileAdsAsync(appContext)
                    }
                },
            )
        }.onFailure { err ->
            Log.w(TAG, "UMP/AdMob bootstrap skipped safely: ${err.localizedMessage}")
        }
    }

    /**
     * Opens the Google UMP Ad Privacy Options dialog from Settings when required by regional law.
     */
    fun showPrivacyOptionsForm(activity: Activity, onDismissed: () -> Unit = {}) {
        runCatching {
            UserMessagingPlatform.showPrivacyOptionsForm(activity) { formError ->
                if (formError != null) {
                    Log.w(TAG, "UMP privacy options form error: ${formError.message}")
                }
                refreshConsentFlags(activity.applicationContext)
                onDismissed()
            }
        }.onFailure {
            onDismissed()
        }
    }

    /**
     * Call after a user completes saving/exporting a document (natural task completion pause).
     * Shows an already-preloaded interstitial ONLY when frequency & cooldown rules allow;
     * otherwise returns immediately without delaying the user.
     */
    fun onDocumentExportCompleted(activity: Activity?) {
        completedExportsCount += 1
        val appContext = activity?.applicationContext ?: return
        if (!_canRequestAds.value || !_isSdkInitialized.value) return
        if (isShowingInterstitial) return
        if (activity.isFinishing || activity.isDestroyed) return

        val count = completedExportsCount
        val meetsCountCadence = count >= AdMobConfig.MIN_COMPLETED_EXPORTS_BEFORE_FIRST_AD &&
            (count - AdMobConfig.MIN_COMPLETED_EXPORTS_BEFORE_FIRST_AD) % AdMobConfig.EXPORTS_PER_INTERSTITIAL == 0

        val now = SystemClock.elapsedRealtime()
        val cooldownSatisfied = lastInterstitialShownElapsedMs == 0L ||
            (now - lastInterstitialShownElapsedMs) >= AdMobConfig.INTERSTITIAL_COOLDOWN_MS

        if (!meetsCountCadence || !cooldownSatisfied) {
            if (loadedInterstitial == null) {
                preloadInterstitial(appContext)
            }
            return
        }

        val ad = loadedInterstitial
        if (ad == null) {
            // Never stall the user waiting for an ad; silently preload for a future export.
            preloadInterstitial(appContext)
            return
        }

        mainHandler.post {
            if (activity.isFinishing || activity.isDestroyed || isShowingInterstitial) return@post
            val readyAd = loadedInterstitial ?: return@post
            loadedInterstitial = null
            isShowingInterstitial = true
            readyAd.fullScreenContentCallback = object : FullScreenContentCallback() {
                override fun onAdShowedFullScreenContent() {
                    lastInterstitialShownElapsedMs = SystemClock.elapsedRealtime()
                }

                override fun onAdDismissedFullScreenContent() {
                    isShowingInterstitial = false
                    lastInterstitialShownElapsedMs = SystemClock.elapsedRealtime()
                    preloadInterstitial(appContext)
                }

                override fun onAdFailedToShowFullScreenContent(adError: AdError) {
                    Log.w(TAG, "Interstitial failed to show: ${adError.message}")
                    isShowingInterstitial = false
                    preloadInterstitial(appContext)
                }
            }
            runCatching {
                readyAd.show(activity)
            }.onFailure { err ->
                Log.w(TAG, "Interstitial show threw safely: ${err.localizedMessage}")
                isShowingInterstitial = false
            }
        }
    }

    private fun refreshConsentFlags(appContext: Context) {
        runCatching {
            val consentInfo = UserMessagingPlatform.getConsentInformation(appContext)
            _canRequestAds.value = consentInfo.canRequestAds()
            updatePrivacyOptionsFlag(consentInfo)
        }
    }

    private fun updatePrivacyOptionsFlag(consentInfo: ConsentInformation) {
        _isPrivacyOptionsRequired.value =
            consentInfo.privacyOptionsRequirementStatus ==
            ConsentInformation.PrivacyOptionsRequirementStatus.REQUIRED
    }

    private fun initializeMobileAdsAsync(appContext: Context) {
        if (!sdkInitStarted.compareAndSet(false, true)) return
        scope.launch {
            runCatching {
                MobileAds.initialize(appContext) {
                    _isSdkInitialized.value = true
                    Log.d(TAG, "MobileAds SDK initialized cleanly in background.")
                    preloadInterstitial(appContext)
                }
            }.onFailure { err ->
                sdkInitStarted.set(false)
                Log.w(TAG, "MobileAds initialization skipped safely: ${err.localizedMessage}")
            }
        }
    }

    private fun preloadInterstitial(appContext: Context) {
        if (!_canRequestAds.value || !_isSdkInitialized.value) return
        if (loadedInterstitial != null || !isNetworkConnected(appContext)) return
        if (!interstitialLoading.compareAndSet(false, true)) return

        mainHandler.post {
            runCatching {
                val request = AdRequest.Builder().build()
                InterstitialAd.load(
                    appContext,
                    AdMobConfig.interstitialAdUnitId,
                    request,
                    object : InterstitialAdLoadCallback() {
                        override fun onAdLoaded(interstitialAd: InterstitialAd) {
                            loadedInterstitial = interstitialAd
                            interstitialLoading.set(false)
                            Log.d(TAG, "Interstitial preloaded and ready.")
                        }

                        override fun onAdFailedToLoad(loadAdError: LoadAdError) {
                            loadedInterstitial = null
                            interstitialLoading.set(false)
                            Log.w(TAG, "Interstitial preload skipped: ${loadAdError.message}")
                        }
                    },
                )
            }.onFailure {
                interstitialLoading.set(false)
            }
        }
    }

    fun isNetworkConnected(context: Context): Boolean {
        return runCatching {
            val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
                ?: return false
            val active = cm.activeNetwork ?: return false
            val caps = cm.getNetworkCapabilities(active) ?: return false
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
                caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
        }.getOrDefault(false)
    }
}
