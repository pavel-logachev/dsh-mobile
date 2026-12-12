package dev.dshmobile.app.voice

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.PackageManager
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.core.content.edit
import androidx.core.net.toUri
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.dshmobile.app.R
import dev.dshmobile.app.ui.MobileIcons
import dev.dshmobile.app.ui.chat.rememberActionHaptic
import dev.dshmobile.app.ui.components.Spinner
import dev.dshmobile.app.ui.components.StatusDot
import dev.dshmobile.app.ui.theme.IconSize
import dev.dshmobile.app.ui.theme.LocalMobileColors
import dev.dshmobile.app.ui.theme.Motion
import dev.dshmobile.app.ui.theme.Spacing
import dev.dshmobile.app.ui.theme.motionEnabled
import dev.dshmobile.app.ui.theme.tabular

@Composable
internal fun rememberVoiceDictation(
    key: Any?,
    onTranscript: (String) -> Unit,
): VoiceDictationController {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val config = LocalConfiguration.current
    val onTranscriptState by rememberUpdatedState(onTranscript)
    val controller = remember(key, context) {
        VoiceDictationController(
            context = context.applicationContext,
            scope = scope,
            languageTag = { config.locales[0]?.language ?: "ru" },
            onResult = { text -> onTranscriptState(text) },
        )
    }
    DisposableEffect(controller) {
        onDispose { controller.cancel() }
    }
    return controller
}

/**
 * Mic trigger button with on-demand RECORD_AUDIO rationale and settings fallback.
 * Never requests microphone permission until the user explicitly taps the mic.
 */
@Composable
internal fun VoiceMicButton(
    controller: VoiceDictationController,
    enabled: Boolean,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val haptic = rememberActionHaptic()
    val state by controller.state.collectAsStateWithLifecycle()
    val recording = state is VoiceState.Recording || state is VoiceState.Preparing || state is VoiceState.Finishing
    val prefs = remember(context) { context.getSharedPreferences("voice_permission", Context.MODE_PRIVATE) }
    var permissionDialog by remember { mutableStateOf<VoicePermissionDialog?>(null) }

    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) {
            haptic()
            controller.start()
        } else {
            val activity = context.findActivity()
            val rationale = activity?.let { ActivityCompat.shouldShowRequestPermissionRationale(it, Manifest.permission.RECORD_AUDIO) } ?: false
            if (!rationale && prefs.getBoolean("requested", false)) {
                permissionDialog = VoicePermissionDialog.SETTINGS
            }
        }
    }

    IconButton(
        onClick = {
            controller.clearError()
            if (recording) {
                haptic()
                controller.finish()
                return@IconButton
            }
            if (!context.packageManager.hasSystemFeature(PackageManager.FEATURE_MICROPHONE)) {
                return@IconButton
            }
            val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
            if (granted) {
                haptic()
                controller.start()
            } else {
                val requestedBefore = prefs.getBoolean("requested", false)
                val activity = context.findActivity()
                val rationale = activity?.let { ActivityCompat.shouldShowRequestPermissionRationale(it, Manifest.permission.RECORD_AUDIO) } ?: false
                permissionDialog = if (requestedBefore && !rationale) VoicePermissionDialog.SETTINGS else VoicePermissionDialog.RATIONALE
            }
        },
        enabled = enabled && state !is VoiceState.Finishing,
        modifier = modifier.testTag("voice_mic_button"),
    ) {
        Icon(
            imageVector = if (recording) MobileIcons.Check else MobileIcons.Mic,
            contentDescription = stringResource(if (recording) R.string.mobile_voice_finish else R.string.mobile_voice_start),
            modifier = Modifier.size(IconSize.Action),
            tint = if (recording) LocalMobileColors.current.success else if (enabled) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f),
        )
    }

    permissionDialog?.let { kind ->
        val settings = kind == VoicePermissionDialog.SETTINGS
        AlertDialog(
            onDismissRequest = { permissionDialog = null },
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            title = { Text(stringResource(R.string.mobile_voice_permission_title)) },
            text = { Text(stringResource(if (settings) R.string.mobile_voice_permission_settings else R.string.mobile_voice_permission_rationale)) },
            confirmButton = {
                TextButton(onClick = {
                    permissionDialog = null
                    if (settings) {
                        runCatching {
                            context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, "package:${context.packageName}".toUri()))
                        }
                    } else {
                        prefs.edit { putBoolean("requested", true) }
                        launcher.launch(Manifest.permission.RECORD_AUDIO)
                    }
                }) {
                    Text(stringResource(if (settings) R.string.mobile_open_app_settings else R.string.mobile_voice_permission_allow))
                }
            },
            dismissButton = {
                TextButton(onClick = { permissionDialog = null }) {
                    Text(stringResource(R.string.mobile_back))
                }
            },
        )
    }
}

private enum class VoicePermissionDialog { RATIONALE, SETTINGS }

/**
 * Compact live dictation panel shown directly above the composer while recording or finalizing.
 */
@Composable
internal fun VoiceRecordingPanel(
    controller: VoiceDictationController,
    modifier: Modifier = Modifier,
) {
    val state by controller.state.collectAsStateWithLifecycle()
    val motion = motionEnabled
    val haptic = rememberActionHaptic()
    val accents = LocalMobileColors.current

    AnimatedVisibility(
        visible = state !is VoiceState.Idle,
        enter = Motion.revealIn(motion),
        exit = Motion.revealOut(motion),
        label = "voice dictation panel",
        modifier = modifier,
    ) {
        when (val current = state) {
            VoiceState.Idle -> Unit
            VoiceState.Preparing, VoiceState.Finishing -> {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth().testTag("voice_panel"),
                ) {
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Spinner(size = 16.dp)
                        Text(
                            stringResource(if (current is VoiceState.Preparing) R.string.mobile_voice_preparing else R.string.mobile_voice_finishing),
                            Modifier.weight(1f).semantics { liveRegion = LiveRegionMode.Polite },
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        TextButton(onClick = { controller.cancel() }) {
                            Text(stringResource(R.string.mobile_cancel))
                        }
                    }
                }
            }
            is VoiceState.Recording -> {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, accents.success.copy(alpha = 0.55f)),
                    modifier = Modifier.fillMaxWidth().testTag("voice_panel"),
                ) {
                    Column(
                        Modifier.fillMaxWidth().padding(start = 14.dp, end = 8.dp, top = 10.dp, bottom = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Row(
                            Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            StatusDot(accents.success, pulse = true)
                            VoiceWaveBars(level = current.level, color = accents.success)
                            Text(
                                formatElapsed(current.elapsedMs),
                                style = MaterialTheme.typography.labelMedium.tabular(),
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Text(
                                stringResource(R.string.mobile_voice_offline_tag),
                                Modifier.weight(1f),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            IconButton(
                                onClick = { haptic(); controller.cancel() },
                                modifier = Modifier.size(40.dp).testTag("voice_cancel"),
                            ) {
                                Icon(MobileIcons.Close, stringResource(R.string.mobile_cancel), Modifier.size(IconSize.Row), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            FilledIconButton(
                                onClick = { haptic(); controller.finish() },
                                shape = CircleShape,
                                colors = IconButtonDefaults.filledIconButtonColors(containerColor = accents.action, contentColor = accents.onAction),
                                modifier = Modifier.size(40.dp).testTag("voice_done"),
                            ) {
                                Icon(MobileIcons.Check, stringResource(R.string.mobile_voice_finish), Modifier.size(IconSize.Row))
                            }
                        }
                        if (current.previewText.isNotBlank()) {
                            Text(
                                current.previewText,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 3,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.fillMaxWidth().padding(end = 6.dp).testTag("voice_preview"),
                            )
                        }
                    }
                }
            }
            is VoiceState.Error -> {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth().testTag("voice_error"),
                ) {
                    Row(
                        Modifier.fillMaxWidth().padding(start = 14.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            stringResource(when (current.reason) {
                                VoiceError.UNAVAILABLE -> R.string.mobile_voice_unavailable
                                VoiceError.MICROPHONE_BUSY -> R.string.mobile_voice_mic_busy
                                VoiceError.EMPTY_RESULT -> R.string.mobile_voice_empty
                                VoiceError.FAILED -> R.string.mobile_voice_failed
                            }),
                            Modifier.weight(1f).semantics { liveRegion = LiveRegionMode.Polite },
                            style = MaterialTheme.typography.bodySmall,
                            color = if (current.reason == VoiceError.EMPTY_RESULT) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.error,
                        )
                        IconButton(onClick = { controller.clearError() }) {
                            Icon(MobileIcons.Close, stringResource(R.string.mobile_cancel), Modifier.size(IconSize.Meta))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun VoiceWaveBars(level: Float, color: androidx.compose.ui.graphics.Color) {
    val weights = remember { floatArrayOf(0.45f, 0.85f, 1.0f, 0.72f, 0.5f) }
    val motion = motionEnabled
    Row(
        horizontalArrangement = Arrangement.spacedBy(3.dp),
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.height(20.dp),
    ) {
        weights.forEachIndexed { i, w ->
            val target = (4f + (level.coerceIn(0f, 1f) * 16f * w)).dp
            val animated by animateDpAsState(
                targetValue = target,
                animationSpec = if (motion) tween(durationMillis = 90) else tween(durationMillis = 0),
                label = "wave_$i",
            )
            Box(Modifier.width(3.dp).height(animated).clip(CircleShape).background(color))
        }
    }
}

private fun formatElapsed(ms: Long): String {
    val totalSec = (ms / 1000L).coerceAtLeast(0L)
    val min = totalSec / 60L
    val sec = totalSec % 60L
    return "%d:%02d".format(min, sec)
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
