package com.geekulator.app.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material3.ContainedLoadingIndicator
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.geekulator.app.R
import kotlinx.coroutines.delay

enum class AppTransitionOverlayReason {
    FONT,
    LANGUAGE,
}

/**
 * Full-screen Material 3 Expressive loading overlay using [ContainedLoadingIndicator]
 * (official expressive polygon morphing animation) displayed above all sheets and system bars
 * when switching the app font or language.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun FullscreenExpressiveLoadingOverlay(
    reason: AppTransitionOverlayReason?,
) {
    var retainedReason by remember { mutableStateOf(reason) }
    var dialogMounted by remember { mutableStateOf(reason != null) }

    LaunchedEffect(reason) {
        if (reason != null) {
            retainedReason = reason
            dialogMounted = true
        } else if (dialogMounted) {
            delay(220L)
            dialogMounted = false
        }
    }

    if (!dialogMounted) return

    val activeReason = reason ?: retainedReason ?: return
    val message = when (activeReason) {
        AppTransitionOverlayReason.FONT -> stringResource(R.string.loading_applying_font)
        AppTransitionOverlayReason.LANGUAGE -> stringResource(R.string.loading_applying_language)
    }

    Dialog(
        onDismissRequest = {},
        properties = DialogProperties(
            dismissOnBackPress = false,
            dismissOnClickOutside = false,
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
        ),
    ) {
        AnimatedVisibility(
            visible = reason != null,
            enter = fadeIn(tween(180)) + scaleIn(
                initialScale = 0.94f,
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioNoBouncy,
                    stiffness = Spring.StiffnessMediumLow,
                ),
            ),
            exit = fadeOut(tween(200)) + scaleOut(
                targetScale = 1.03f,
                animationSpec = tween(200),
            ),
            modifier = Modifier.fillMaxSize(),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.surface),
                contentAlignment = Alignment.Center,
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(20.dp),
                ) {
                    ContainedLoadingIndicator(
                        modifier = Modifier.size(72.dp),
                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                        indicatorColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    )
                    Text(
                        text = message,
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontWeight = FontWeight.Medium,
                        ),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}
