package com.example.ads

import android.util.Log
import android.view.ViewGroup
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ui.theme.LocalSmartDocColors
import com.google.android.gms.ads.AdListener
import com.google.android.gms.ads.AdRequest
import com.google.android.gms.ads.AdSize
import com.google.android.gms.ads.AdView
import com.google.android.gms.ads.LoadAdError

private const val BANNER_TAG = "AdaptiveBannerAdBar"

/**
 * Non-intrusive Anchored Adaptive Banner anchored cleanly at the bottom of top-level
 * browsing screens (Home, Files, Tools) ONLY.
 *
 * UX guarantees:
 * - Occupies 0dp while loading, offline, or when an ad fails to fill (no empty gray placeholder).
 * - Never placed over PDF Viewer, PDF Editor, Camera Scanner, Sign, or AI screens.
 * - Cleans up its native AdView reliably on disposal to prevent memory leaks.
 */
@Composable
fun AdaptiveBannerAdBar(
    visible: Boolean,
    modifier: Modifier = Modifier,
) {
    val canRequestAds by AdMobManager.canRequestAds.collectAsStateWithLifecycle()
    val isSdkInitialized by AdMobManager.isSdkInitialized.collectAsStateWithLifecycle()
    val context = LocalContext.current

    val shouldMount = canRequestAds && isSdkInitialized && AdMobManager.isNetworkConnected(context)
    if (!shouldMount) return

    var adLoaded by remember { mutableStateOf(false) }
    var adViewRef by remember { mutableStateOf<AdView?>(null) }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, adViewRef) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> runCatching { adViewRef?.resume() }
                Lifecycle.Event.ON_PAUSE -> runCatching { adViewRef?.pause() }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            runCatching { adViewRef?.destroy() }
            adViewRef = null
        }
    }

    // Keep AdView mounted quietly so switching between Home / Files / Tools reuses the loaded banner
    // without re-fetching, while collapsing to 0dp on non-banner screens or before load completes.
    val showBannerUi = visible && adLoaded
    val extended = LocalSmartDocColors.current

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .wrapContentHeight(),
    ) {
        val widthDp = maxWidth.value.toInt().coerceAtLeast(320)

        Surface(
            color = MaterialTheme.colorScheme.surfaceContainer,
            modifier = Modifier
                .fillMaxWidth()
                .then(
                    if (showBannerUi) {
                        Modifier
                            .navigationBarsPadding()
                            .testTag("admob_adaptive_banner")
                    } else {
                        Modifier.height(0.dp)
                    },
                ),
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                AnimatedVisibility(
                    visible = showBannerUi,
                    enter = expandVertically() + fadeIn(),
                    exit = shrinkVertically() + fadeOut(),
                ) {
                    HorizontalDivider(color = extended.cardBorder)
                }

                Box(
                    modifier = Modifier.fillMaxWidth(),
                    contentAlignment = Alignment.Center,
                ) {
                    AndroidView(
                        factory = { ctx ->
                            val adSize = AdSize.getCurrentOrientationAnchoredAdaptiveBannerAdSize(
                                ctx.applicationContext,
                                widthDp,
                            )
                            AdView(ctx).apply {
                                layoutParams = ViewGroup.LayoutParams(
                                    ViewGroup.LayoutParams.MATCH_PARENT,
                                    ViewGroup.LayoutParams.WRAP_CONTENT,
                                )
                                setAdSize(adSize)
                                adUnitId = AdMobConfig.bannerAdUnitId
                                adListener = object : AdListener() {
                                    override fun onAdLoaded() {
                                        adLoaded = true
                                    }

                                    override fun onAdFailedToLoad(error: LoadAdError) {
                                        adLoaded = false
                                        Log.w(BANNER_TAG, "Banner skipped: ${error.message}")
                                    }
                                }
                                adViewRef = this
                                runCatching {
                                    loadAd(AdRequest.Builder().build())
                                }.onFailure { err ->
                                    adLoaded = false
                                    Log.w(BANNER_TAG, "Banner load error: ${err.localizedMessage}")
                                }
                            }
                        },
                        onRelease = { view ->
                            if (adViewRef === view) adViewRef = null
                            runCatching { view.destroy() }
                        },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }
    }
}
