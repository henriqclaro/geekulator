package com.geekulator.app.ui.features.updates

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.geekulator.app.R
import com.geekulator.app.domain.model.AppUpdateErrorKind
import com.geekulator.app.domain.model.AppUpdateUiState
import com.geekulator.app.domain.model.AppVersion
import com.geekulator.app.domain.model.GitHubReleaseInfo
import com.geekulator.app.domain.model.ReleaseNotesFormatter
import com.geekulator.app.ui.components.ExpressiveIconBadge
import com.geekulator.app.ui.components.GeekulatorIcons
import com.geekulator.app.ui.theme.LocalUserThemePreferences
import com.geekulator.app.ui.theme.PillShape
import kotlin.math.roundToInt

/**
 * Reusable formatted bullet list of GitHub Release changelog highlights.
 */
@Composable
fun ReleaseNotesHighlightsList(
    rawReleaseNotes: String,
    maxItems: Int = 6,
    modifier: Modifier = Modifier,
) {
    val highlights = remember(rawReleaseNotes, maxItems) {
        ReleaseNotesFormatter.extractHighlights(rawReleaseNotes, maxItems = maxItems)
    }
    if (highlights.isEmpty()) return

    val colors = MaterialTheme.colorScheme
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = colors.surfaceContainerLow,
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(
                text = stringResource(R.string.updates_changelog_heading),
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                color = colors.primary,
            )
            highlights.forEach { item ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.Top,
                ) {
                    Box(
                        modifier = Modifier
                            .padding(top = 6.dp)
                            .size(5.dp)
                            .clip(CircleShape)
                            .background(colors.primary.copy(alpha = 0.8f)),
                    )
                    Text(
                        text = item,
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.onSurfaceVariant,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
    }
}

/**
 * Material 3 Expressive startup update popup sharing the exact same safe download/install
 * state machine as Settings, with both session-only dismiss ("Later") and persistent
 * version skip ("Skip this version").
 */
@Composable
fun UpdateAvailableDialog(
    updateUiState: AppUpdateUiState,
    onDownloadOrInstall: () -> Unit,
    onCancelDownload: () -> Unit,
    onRetryCheck: () -> Unit,
    onDismissForSession: () -> Unit,
    onSkipVersion: (String) -> Unit,
) {
    val release: GitHubReleaseInfo? = when (updateUiState) {
        is AppUpdateUiState.UpdateAvailable -> updateUiState.release
        is AppUpdateUiState.Downloading -> updateUiState.release
        is AppUpdateUiState.ReadyToInstall -> updateUiState.release
        is AppUpdateUiState.AwaitingInstallPermission -> updateUiState.release
        else -> null
    }
    if (release == null && updateUiState !is AppUpdateUiState.Error) return

    val colors = MaterialTheme.colorScheme
    val prefs = LocalUserThemePreferences.current
    val haptic = LocalHapticFeedback.current
    val isDownloading = updateUiState is AppUpdateUiState.Downloading

    Dialog(
        onDismissRequest = {
            if (!isDownloading) onDismissForSession()
        },
        properties = DialogProperties(
            dismissOnBackPress = !isDownloading,
            dismissOnClickOutside = !isDownloading,
        ),
    ) {
        Surface(
            shape = RoundedCornerShape(28.dp),
            color = colors.surfaceContainerHigh,
            tonalElevation = 6.dp,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                // Header
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    ExpressiveIconBadge(
                        icon = GeekulatorIcons.SystemUpdate,
                        tint = colors.onPrimaryContainer,
                        containerColor = colors.primaryContainer,
                        size = 42.dp,
                        iconSize = 22.dp,
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.updates_popup_title),
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontWeight = FontWeight.SemiBold,
                            ),
                            color = colors.onSurface,
                        )
                        if (release != null) {
                            Text(
                                text = "${AppVersion.current.displayTag} → v${release.versionName}",
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontFeatureSettings = "tnum",
                                ),
                                color = colors.primary,
                            )
                        }
                    }
                }

                // Scrollable changelog highlights
                if (release != null && release.releaseNotes.isNotBlank()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 220.dp)
                            .verticalScroll(rememberScrollState()),
                    ) {
                        ReleaseNotesHighlightsList(
                            rawReleaseNotes = release.releaseNotes,
                            maxItems = 10,
                        )
                    }
                }

                // Action / Progress area — keyed by state class so progress ticks NEVER flicker
                AnimatedContent(
                    targetState = updateUiState,
                    contentKey = { it::class },
                    transitionSpec = {
                        (fadeIn(tween(180)) togetherWith fadeOut(tween(130)))
                            .using(SizeTransform(clip = false))
                    },
                    label = "update_popup_action_state",
                ) { state ->
                    when (state) {
                        is AppUpdateUiState.UpdateAvailable -> {
                            Button(
                                onClick = {
                                    if (prefs.hapticsEnabled) {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    }
                                    onDownloadOrInstall()
                                },
                                shape = PillShape,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text(
                                    text = stringResource(
                                        if (state.alreadyDownloaded) {
                                            R.string.settings_updates_install_ready
                                        } else {
                                            R.string.settings_updates_download_install
                                        },
                                    ),
                                )
                            }
                        }

                        is AppUpdateUiState.Downloading -> {
                            val rawFraction = state.progressFraction
                            val animatedFraction by animateFloatAsState(
                                targetValue = rawFraction ?: 0f,
                                animationSpec = tween(160, easing = FastOutSlowInEasing),
                                label = "popup_download_progress",
                            )
                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Text(
                                    text = if (rawFraction != null) {
                                        stringResource(
                                            R.string.settings_updates_downloading,
                                            (rawFraction * 100f).roundToInt(),
                                        )
                                    } else {
                                        stringResource(R.string.settings_updates_downloading_indeterminate)
                                    },
                                    style = MaterialTheme.typography.bodySmall.copy(
                                        fontFeatureSettings = "tnum",
                                    ),
                                    color = colors.primary,
                                )
                                if (rawFraction != null) {
                                    LinearProgressIndicator(
                                        progress = { animatedFraction },
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(PillShape),
                                    )
                                } else {
                                    LinearProgressIndicator(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(PillShape),
                                    )
                                }
                                FilledTonalButton(
                                    onClick = {
                                        if (prefs.hapticsEnabled) {
                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        }
                                        onCancelDownload()
                                    },
                                    shape = PillShape,
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Text(text = stringResource(R.string.settings_updates_cancel))
                                }
                            }
                        }

                        is AppUpdateUiState.ReadyToInstall -> {
                            Button(
                                onClick = {
                                    if (prefs.hapticsEnabled) {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    }
                                    onDownloadOrInstall()
                                },
                                shape = PillShape,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text(text = stringResource(R.string.settings_updates_install_ready))
                            }
                        }

                        is AppUpdateUiState.AwaitingInstallPermission -> {
                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Text(
                                    text = stringResource(R.string.settings_updates_permission_required),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.primary,
                                )
                                Button(
                                    onClick = {
                                        if (prefs.hapticsEnabled) {
                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        }
                                        onDownloadOrInstall()
                                    },
                                    shape = PillShape,
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Text(text = stringResource(R.string.settings_updates_install_ready))
                                }
                            }
                        }

                        is AppUpdateUiState.Error -> {
                            val errorMsg = when (state.kind) {
                                AppUpdateErrorKind.NETWORK ->
                                    stringResource(R.string.settings_updates_error_network)
                                AppUpdateErrorKind.NO_RELEASE_FOUND ->
                                    stringResource(R.string.settings_updates_error_no_release)
                                AppUpdateErrorKind.NO_APK_ASSET ->
                                    stringResource(R.string.settings_updates_error_no_apk)
                                AppUpdateErrorKind.DOWNLOAD_FAILED ->
                                    stringResource(R.string.settings_updates_error_download)
                                AppUpdateErrorKind.INSTALL_FAILED ->
                                    stringResource(R.string.settings_updates_error_install)
                            }
                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Text(
                                    text = errorMsg,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.error,
                                )
                                FilledTonalButton(
                                    onClick = {
                                        if (prefs.hapticsEnabled) {
                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        }
                                        onRetryCheck()
                                    },
                                    shape = PillShape,
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Text(text = stringResource(R.string.settings_updates_retry))
                                }
                            }
                        }

                        else -> Spacer(modifier = Modifier.size(0.dp))
                    }
                }

                // Dismiss row: Skip this version (persistent) + Later (session-only)
                if (!isDownloading) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (release != null) {
                            TextButton(
                                onClick = {
                                    if (prefs.hapticsEnabled) {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    }
                                    onSkipVersion(release.versionName)
                                },
                            ) {
                                Text(
                                    text = stringResource(R.string.updates_popup_skip_version),
                                    color = colors.onSurfaceVariant,
                                )
                            }
                        } else {
                            Spacer(modifier = Modifier.size(0.dp))
                        }
                        TextButton(
                            onClick = {
                                if (prefs.hapticsEnabled) {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                }
                                onDismissForSession()
                            },
                        ) {
                            Text(text = stringResource(R.string.updates_popup_later))
                        }
                    }
                }
            }
        }
    }
}
