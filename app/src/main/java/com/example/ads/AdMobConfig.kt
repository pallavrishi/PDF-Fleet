package com.example.ads

import com.example.BuildConfig

/**
 * Centralized Google AdMob configuration.
 *
 * How to go live for Play Store release:
 * 1. Replace `manifestPlaceholders["admobAppId"]` inside the `release` block of `app/build.gradle.kts`
 *    with your real AdMob App ID (`ca-app-pub-XXXXXXXXXXXXXXXX~YYYYYYYYYY`).
 * 2. Replace [RELEASE_BANNER_AD_UNIT_ID] and [RELEASE_INTERSTITIAL_AD_UNIT_ID] below with your
 *    real Ad Unit IDs from Google AdMob Console.
 *
 * Debug builds ALWAYS use Google's official test Ad Unit IDs automatically so testing on real
 * phones or emulators never risks invalid-traffic policy violations.
 */
object AdMobConfig {
    // Google official AdMob test IDs (safe for development & QA)
    const val TEST_BANNER_AD_UNIT_ID = "ca-app-pub-3940256099942544/9214589741"
    const val TEST_INTERSTITIAL_AD_UNIT_ID = "ca-app-pub-3940256099942544/1033173712"

    // Production AdMob Ad Unit IDs used automatically in release builds.
    private const val RELEASE_BANNER_AD_UNIT_ID = "ca-app-pub-8507947457295646/1522254516"
    private const val RELEASE_INTERSTITIAL_AD_UNIT_ID = "ca-app-pub-8507947457295646/1699841779"

    val bannerAdUnitId: String
        get() = if (BuildConfig.DEBUG) TEST_BANNER_AD_UNIT_ID else RELEASE_BANNER_AD_UNIT_ID

    val interstitialAdUnitId: String
        get() = if (BuildConfig.DEBUG) TEST_INTERSTITIAL_AD_UNIT_ID else RELEASE_INTERSTITIAL_AD_UNIT_ID

    // Strict UX guardrails so ads never interrupt or annoy users:
    // - First completed PDF export in a session is ALWAYS 100% ad-free.
    const val MIN_COMPLETED_EXPORTS_BEFORE_FIRST_AD = 2
    // - After that, at most 1 interstitial every 2 completed exports.
    const val EXPORTS_PER_INTERSTITIAL = 2
    // - Minimum 3-minute cooldown between any two interstitial ads.
    const val INTERSTITIAL_COOLDOWN_MS = 3L * 60L * 1000L
}
