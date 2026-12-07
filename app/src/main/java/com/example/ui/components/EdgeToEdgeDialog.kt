package com.example.ui.components

import android.graphics.Color as AndroidColor
import android.graphics.drawable.ColorDrawable
import android.os.Build
import android.view.Gravity
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import com.example.ui.theme.LocalSmartDocColors
import java.util.concurrent.atomic.AtomicLong

private val nextOverlayId = AtomicLong(1L)

internal class SmartDocOverlayEntry(
    val id: Long = nextOverlayId.getAndIncrement(),
    val isFullScreen: Boolean,
    val dismissOnBackPress: () -> Boolean,
    val dismissOnClickOutside: () -> Boolean,
    val onDismissRequest: () -> Unit,
    val content: @Composable () -> Unit,
)

@Stable
class SmartDocOverlayHostState {
    internal val entries = mutableStateListOf<SmartDocOverlayEntry>()

    internal fun add(entry: SmartDocOverlayEntry) {
        if (entries.none { it.id == entry.id }) {
            entries.add(entry)
        }
    }

    internal fun remove(entry: SmartDocOverlayEntry) {
        entries.removeAll { it.id == entry.id }
    }
}

val LocalSmartDocOverlayHost = staticCompositionLocalOf<SmartDocOverlayHostState?> { null }

/**
 * Root-level overlay container rendered inside the Activity's own edge-to-edge Window.
 *
 * On Android 14/15/16 (targetSdk 35/36) and OEM ROMs (MIUI / HyperOS / ColorOS / OneUI),
 * separate Android Dialog windows can still be offset downward by the status bar height while
 * measuring to full screen height, clipping bottom buttons off-screen. Rendering full-screen
 * and card overlays directly inside the Activity window guarantees pixel-accurate status-bar,
 * navigation-bar, display-cutout, and IME insets on every device.
 */
@Composable
fun SmartDocOverlayHostContainer(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val hostState = remember { SmartDocOverlayHostState() }

    CompositionLocalProvider(LocalSmartDocOverlayHost provides hostState) {
        Box(modifier = modifier.fillMaxSize()) {
            content()

            hostState.entries.forEach { entry ->
                key(entry.id) {
                    BackHandler(enabled = entry.dismissOnBackPress()) {
                        entry.onDismissRequest()
                    }

                    val scrimInteraction = remember { MutableInteractionSource() }
                    val contentInteraction = remember { MutableInteractionSource() }

                    if (entry.isFullScreen) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .semantics { isTraversalGroup = true }
                                .clickable(
                                    interactionSource = scrimInteraction,
                                    indication = null,
                                    onClick = {
                                        if (entry.dismissOnClickOutside()) {
                                            entry.onDismissRequest()
                                        }
                                    },
                                ),
                        ) {
                            entry.content()
                        }
                    } else {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(Color.Black.copy(alpha = 0.55f))
                                .semantics { isTraversalGroup = true }
                                .clickable(
                                    interactionSource = scrimInteraction,
                                    indication = null,
                                    onClick = {
                                        if (entry.dismissOnClickOutside()) {
                                            entry.onDismissRequest()
                                        }
                                    },
                                )
                                .safeDrawingPadding()
                                .padding(vertical = 12.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Box(
                                modifier = Modifier.clickable(
                                    interactionSource = contentInteraction,
                                    indication = null,
                                    onClick = {},
                                ),
                            ) {
                                entry.content()
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Full-screen edge-to-edge overlay safe for Android 15/16 (targetSdk 35/36) and all OEM ROMs.
 * Uses [LocalSmartDocOverlayHost] inside the Activity's own edge-to-edge Window when available,
 * and falls back to a properly configured full-screen [Dialog] when rendered standalone (e.g. tests).
 */
@Composable
fun FullScreenEdgeToEdgeDialog(
    onDismissRequest: () -> Unit,
    dismissOnBackPress: Boolean = true,
    dismissOnClickOutside: Boolean = false,
    content: @Composable () -> Unit,
) {
    val overlayHost = LocalSmartDocOverlayHost.current
    if (overlayHost != null) {
        val latestOnDismiss by rememberUpdatedState(onDismissRequest)
        val latestDismissBack by rememberUpdatedState(dismissOnBackPress)
        val latestDismissOutside by rememberUpdatedState(dismissOnClickOutside)
        val latestContent by rememberUpdatedState(content)

        val entry = remember {
            SmartDocOverlayEntry(
                isFullScreen = true,
                dismissOnBackPress = { latestDismissBack },
                dismissOnClickOutside = { latestDismissOutside },
                onDismissRequest = { latestOnDismiss() },
                content = { latestContent() },
            )
        }

        DisposableEffect(overlayHost, entry) {
            overlayHost.add(entry)
            onDispose { overlayHost.remove(entry) }
        }
        return
    }

    Dialog(
        onDismissRequest = onDismissRequest,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
            dismissOnBackPress = dismissOnBackPress,
            dismissOnClickOutside = dismissOnClickOutside,
        ),
    ) {
        ConfigureEdgeToEdgeDialogWindow(isFullScreen = true)
        content()
    }
}

/**
 * Centered floating card dialog safe for Android 15/16 (targetSdk 35/36) with full
 * status-bar, navigation-bar, display-cutout, and IME (keyboard) inset protection.
 */
@Composable
fun SafeCardDialog(
    onDismissRequest: () -> Unit,
    dismissOnBackPress: Boolean = true,
    dismissOnClickOutside: Boolean = true,
    content: @Composable () -> Unit,
) {
    val overlayHost = LocalSmartDocOverlayHost.current
    if (overlayHost != null) {
        val latestOnDismiss by rememberUpdatedState(onDismissRequest)
        val latestDismissBack by rememberUpdatedState(dismissOnBackPress)
        val latestDismissOutside by rememberUpdatedState(dismissOnClickOutside)
        val latestContent by rememberUpdatedState(content)

        val entry = remember {
            SmartDocOverlayEntry(
                isFullScreen = false,
                dismissOnBackPress = { latestDismissBack },
                dismissOnClickOutside = { latestDismissOutside },
                onDismissRequest = { latestOnDismiss() },
                content = { latestContent() },
            )
        }

        DisposableEffect(overlayHost, entry) {
            overlayHost.add(entry)
            onDispose { overlayHost.remove(entry) }
        }
        return
    }

    Dialog(
        onDismissRequest = onDismissRequest,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
            dismissOnBackPress = dismissOnBackPress,
            dismissOnClickOutside = dismissOnClickOutside,
        ),
    ) {
        ConfigureEdgeToEdgeDialogWindow(isFullScreen = false)
        val dismissInteraction = remember { MutableInteractionSource() }
        val contentInteraction = remember { MutableInteractionSource() }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .then(
                    if (dismissOnClickOutside) {
                        Modifier.clickable(
                            interactionSource = dismissInteraction,
                            indication = null,
                            onClick = onDismissRequest,
                        )
                    } else {
                        Modifier
                    },
                )
                .safeDrawingPadding()
                .padding(vertical = 12.dp),
            contentAlignment = Alignment.Center,
        ) {
            Box(
                modifier = Modifier.clickable(
                    interactionSource = contentInteraction,
                    indication = null,
                    onClick = {},
                ),
            ) {
                content()
            }
        }
    }
}

@Composable
private fun ConfigureEdgeToEdgeDialogWindow(isFullScreen: Boolean) {
    val view = LocalView.current
    val isDark = LocalSmartDocColors.current.isDark

    DisposableEffect(view, isDark, isFullScreen) {
        val window = (view.parent as? DialogWindowProvider)?.window
        if (window != null) {
            WindowCompat.setDecorFitsSystemWindows(window, false)
            window.setLayout(
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.MATCH_PARENT,
            )
            window.setGravity(Gravity.FILL)
            window.setBackgroundDrawable(ColorDrawable(AndroidColor.TRANSPARENT))
            window.addFlags(
                WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS or
                    WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            )
            if (isFullScreen) {
                window.setDimAmount(0f)
                window.clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
            } else {
                window.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
                window.setDimAmount(0.55f)
            }
            @Suppress("DEPRECATION")
            window.statusBarColor = AndroidColor.TRANSPARENT
            @Suppress("DEPRECATION")
            window.navigationBarColor = AndroidColor.TRANSPARENT
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                window.isNavigationBarContrastEnforced = false
                window.isStatusBarContrastEnforced = false
            }
            window.attributes = window.attributes.apply {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    fitInsetsTypes = 0
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    layoutInDisplayCutoutMode =
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                            WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
                        } else {
                            WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
                        }
                }
            }
            val controller = WindowCompat.getInsetsController(window, view)
            controller.isAppearanceLightStatusBars = !isDark
            controller.isAppearanceLightNavigationBars = !isDark
            ViewCompat.requestApplyInsets(view)
        }
        onDispose {}
    }
}
