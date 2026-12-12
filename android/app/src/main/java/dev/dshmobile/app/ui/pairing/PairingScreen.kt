package dev.dshmobile.app.ui.pairing

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.PackageManager
import androidx.core.net.toUri
import androidx.core.content.edit
import android.provider.Settings
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import android.content.ClipData
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.platform.LocalClipboard
import kotlinx.coroutines.launch
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import dev.dshmobile.app.R
import dev.dshmobile.app.data.MobileFailure
import dev.dshmobile.app.model.MobileState
import dev.dshmobile.app.ui.*
import dev.dshmobile.app.ui.components.ErrorText
import dev.dshmobile.app.ui.theme.LocalMobileColors
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.graphics.Color
import dev.dshmobile.app.ui.theme.MonoFamily
import dev.dshmobile.app.ui.theme.Spacing
import dev.dshmobile.app.ui.theme.ControlSize
import dev.dshmobile.app.ui.theme.IconSize
import java.net.URI

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun PairingScreen(state: MobileState, model: MobileViewModel, onDemo: (() -> Unit)? = null) {
    var trust by remember { mutableStateOf<InvitationReview?>(null) }
    // Error keys are non-secret resource keys; saving them keeps the message across Activity recreation.
    var previewError by rememberSaveable { mutableStateOf<String?>(null) }
    var manual by rememberSaveable { mutableStateOf(false) }
    var reset by remember { mutableStateOf(false) }
    val defaultName = stringResource(R.string.mobile_default_device)
    val accents = LocalMobileColors.current
    val context = LocalContext.current
    // Only this non-secret route flag survives rotation; payload/review stay memory-only.
    var scanning by rememberSaveable { mutableStateOf(false) }
    var permissionDialog by remember { mutableStateOf<CameraPermissionAction?>(null) }
    val currentBusy by rememberUpdatedState(state.busy)
    val cameraPreferences = remember(context) { context.getSharedPreferences("camera_permission", Context.MODE_PRIVATE) }
    fun permissionAction(granted: Boolean): CameraPermissionAction = cameraPermissionAction(
        context.packageManager.hasSystemFeature(PackageManager.FEATURE_CAMERA_ANY), granted,
        cameraPreferences.getBoolean("requested", false),
        context.activity()?.let { ActivityCompat.shouldShowRequestPermissionRationale(it, Manifest.permission.CAMERA) } ?: false,
    )
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (!currentBusy) {
            if (granted) { previewError = null; scanning = true }
            else {
                previewError = "invitation_camera_denied"
                if (permissionAction(false) == CameraPermissionAction.Settings) permissionDialog = CameraPermissionAction.Settings
            }
        }
    }
    val importer = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null && !currentBusy) { scanning = false; trust = null; previewError = null; model.importInvitation(uri) }
    }
    if (scanning) {
        InvitationScannerScreen(onBack = { scanning = false }, onResult = { result ->
            scanning = false
            if (!currentBusy) when (val outcome = handleInvitationScan(result)) {
                is PairingScanOutcome.Review -> { model.editInvitation(outcome.json); previewError = null; trust = outcome.review }
                is PairingScanOutcome.Error -> { model.editInvitation(""); trust = null; previewError = outcome.key }
                PairingScanOutcome.Cancelled -> Unit
            }
        })
        return
    }
    Scaffold(containerColor = MaterialTheme.colorScheme.background, topBar = {
        CenterAlignedTopAppBar(title = { Text(stringResource(R.string.mobile_brand), style = MaterialTheme.typography.titleMedium) },
            colors = TopAppBarDefaults.centerAlignedTopAppBarColors(containerColor = MaterialTheme.colorScheme.background))
    }) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).consumeWindowInsets(padding).imePadding().verticalScroll(rememberScrollState())
            .padding(horizontal = Spacing.Gutter, vertical = 20.dp), verticalArrangement = Arrangement.spacedBy(20.dp)) {
            Box(Modifier.size(ControlSize.TouchTarget).background(MaterialTheme.colorScheme.surfaceContainerHigh, CircleShape), contentAlignment = Alignment.Center) {
                Icon(MobileIcons.Computer, null, Modifier.size(IconSize.Action))
            }
            Text(stringResource(R.string.mobile_pair_title), style = MaterialTheme.typography.headlineMedium, modifier = Modifier.semantics { heading() })
            Text(stringResource(R.string.mobile_pair_subtitle), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                listOf(R.string.mobile_pair_step_one, R.string.mobile_pair_step_two, R.string.mobile_pair_step_three).forEachIndexed { index, text ->
                    val stepLabel = stringResource(R.string.mobile_pair_step_number, index + 1)
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Surface(color = Color.Transparent, border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline), shape = CircleShape, modifier = Modifier.sizeIn(minWidth = 32.dp, minHeight = 32.dp).padding(4.dp).semantics { contentDescription = stepLabel }) {
                            Box(contentAlignment = Alignment.Center) { Text("${index + 1}", style = MaterialTheme.typography.labelMedium) }
                        }
                        Text(stringResource(text), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                    }
                }
            }
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = {
                    if (!currentBusy) {
                        model.supersedeInvitationImport()
                        trust = null
                        previewError = null
                        val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
                        when (val action = permissionAction(granted)) {
                            CameraPermissionAction.Scan -> scanning = true
                            CameraPermissionAction.Unavailable -> previewError = "invitation_scan_unavailable"
                            else -> permissionDialog = action
                        }
                    }
                }, enabled = !state.busy && !scanning, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp).testTag("pairing_scan"),
                    colors = ButtonDefaults.buttonColors(containerColor = accents.action, contentColor = accents.onAction), shape = CircleShape) {
                    Text(stringResource(R.string.mobile_scan_qr))
                }
                // The hint belongs to Scan: 8dp below it, 16dp before the next action.
                Text(stringResource(R.string.mobile_scan_hint), Modifier.padding(bottom = Spacing.S), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                OutlinedButton(onClick = { importer.launch("*/*") }, enabled = !state.busy && !scanning,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp).testTag("pairing_import"), shape = CircleShape, border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.onSurface)) { Text(stringResource(R.string.mobile_import)) }
                // Text starts on the gutter like the buttons above (no inner TextButton inset).
                TextButton(onClick = { model.supersedeInvitationImport(); manual = !manual }, enabled = !state.busy && !scanning, modifier = Modifier.heightIn(min = 48.dp).testTag("pairing_manual"),
                    contentPadding = PaddingValues(horizontal = 0.dp, vertical = Spacing.S),
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.onSurface)) {
                    Text(stringResource(if (manual) R.string.mobile_hide_json else R.string.mobile_paste_json))
                }
            }
            val anyError = previewError != null || model.importError != null || state.error != null
            // "Loaded" and an error never show together; the error wins.
            if (model.invitation.isNotBlank() && !anyError) Text(stringResource(R.string.mobile_invitation_ready), style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
            if (manual) OutlinedTextField(value = model.invitation, onValueChange = { model.editInvitation(it); previewError = null; trust = null },
                label = { Text(stringResource(R.string.mobile_invitation)) },
                // The secret hint stays neutral grey even in the error state; the field's own error sits right under it.
                supportingText = { Column(verticalArrangement = Arrangement.spacedBy(Spacing.XS)) {
                    Text(stringResource(R.string.mobile_invitation_hint), color = MaterialTheme.colorScheme.onSurfaceVariant)
                    previewError?.let { ErrorText(it) }
                } },
                visualTransformation = PasswordVisualTransformation(), isError = previewError != null, minLines = 2, maxLines = 4, enabled = !state.busy && !scanning,
                shape = MaterialTheme.shapes.medium, colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = MaterialTheme.colorScheme.onSurface, unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth().testTag("pairing_invitation"))
            // Scan/import errors (no field to attach to) sit right after the actions that caused them.
            if (!manual) previewError?.let { ErrorText(it) }
            model.importError?.let { ErrorText(it) }
            OutlinedTextField(value = model.deviceName, onValueChange = model::editDeviceName, label = { Text(stringResource(R.string.mobile_device_name)) },
                placeholder = { Text(defaultName) }, singleLine = true, enabled = !state.busy && !scanning, shape = MaterialTheme.shapes.medium,
                colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = MaterialTheme.colorScheme.onSurface, unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth().testTag("pairing_device_name"))
            state.error?.let { ErrorText(it) }
            OutlinedButton(onClick = {
                try { trust = InvitationReview.parse(model.invitation); previewError = null }
                catch (failure: MobileFailure) { trust = null; previewError = failure.key }
                catch (_: Exception) { trust = null; previewError = "invitation_invalid" }
            }, enabled = model.invitation.isNotBlank() && !state.busy && !model.importingInvitation && !scanning, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp).testTag("pairing_preview"),
                shape = CircleShape, border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant), colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.onSurface)) {
                Text(stringResource(if (state.busy) R.string.mobile_connecting else R.string.mobile_preview_host))
            }
            if (state.busy || model.importingInvitation) LinearProgressIndicator(Modifier.fillMaxWidth(), color = MaterialTheme.colorScheme.onSurface, trackColor = MaterialTheme.colorScheme.surfaceContainerHigh)
            if (state.error != null) OutlinedButton(onClick = { reset = true }, enabled = !state.busy, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("reset_connection"),
                shape = CircleShape, colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error)) {
                Text(stringResource(R.string.mobile_reset_connection))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Icon(MobileIcons.Shield, null, Modifier.size(IconSize.Row), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(stringResource(R.string.mobile_pair_security), Modifier.weight(1f), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (onDemo != null) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    shape = androidx.compose.foundation.shape.RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(stringResource(R.string.mobile_try_demo_hint), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        OutlinedButton(
                            onClick = onDemo,
                            enabled = !state.busy && !scanning,
                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("pairing_demo"),
                            shape = CircleShape,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.onSurface),
                        ) {
                            Icon(MobileIcons.Play, null, Modifier.size(IconSize.Meta))
                            Spacer(Modifier.width(8.dp))
                            Text(stringResource(R.string.mobile_try_demo))
                        }
                    }
                }
            }
        }
    }
    permissionDialog?.let { action ->
        val settings = action == CameraPermissionAction.Settings
        AlertDialog(onDismissRequest = { permissionDialog = null }, title = { Text(stringResource(R.string.mobile_camera_permission_title)) },
            text = { Text(stringResource(if (settings) R.string.mobile_camera_permission_settings else R.string.mobile_camera_permission_rationale)) },
            confirmButton = { TextButton(onClick = {
                permissionDialog = null
                if (settings) {
                    try { context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, "package:${context.packageName}".toUri())) }
                    catch (_: Exception) { previewError = "invitation_camera_denied" }
                } else {
                    cameraPreferences.edit { putBoolean("requested", true) }
                    permission.launch(Manifest.permission.CAMERA)
                }
            }, enabled = !state.busy) { Text(stringResource(if (settings) R.string.mobile_open_app_settings else R.string.mobile_camera_permission_allow)) } },
            dismissButton = { TextButton(onClick = { permissionDialog = null }) { Text(stringResource(R.string.mobile_back)) } })
    }
    trust?.let { review ->
        val preview = review.preview
        androidx.compose.ui.window.Dialog(onDismissRequest = { if (!state.busy) trust = null },
            properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false)) {
            TrustReviewContent(preview, state.busy, onBack = { trust = null }, onConnect = { trust = null; model.pair(review, defaultName) })
        }
    }
    if (reset) AlertDialog(onDismissRequest = { reset = false }, title = { Text(stringResource(R.string.mobile_forget_title)) }, text = { Text(stringResource(R.string.mobile_forget_confirmation)) },
        confirmButton = { TextButton(onClick = { reset = false; trust = null; previewError = null; model.forget() }, enabled = !state.busy, modifier = Modifier.testTag("reset_connection_confirm")) { Text(stringResource(R.string.mobile_reset_connection)) } },
        dismissButton = { TextButton(onClick = { reset = false }) { Text(stringResource(R.string.mobile_back)) } })
}

/** Review is memory-only. A bounded scroll keeps identity and both actions reachable at 2x/landscape. */
@Composable
internal fun TrustReviewContent(preview: TrustPreview, busy: Boolean, onBack: () -> Unit, onConnect: () -> Unit) {
    Surface(Modifier.fillMaxSize().safeDrawingPadding(), color = MaterialTheme.colorScheme.background) {
        Column(Modifier.fillMaxSize().padding(horizontal = 20.dp)) {
            TextButton(onClick = onBack, enabled = !busy, modifier = Modifier.heightIn(min = 48.dp).testTag("trust_back"),
                colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.onSurface)) {
                Icon(MobileIcons.ChevronLeft, null)
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.mobile_back))
            }
            Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(stringResource(R.string.mobile_trust_title), style = MaterialTheme.typography.headlineSmall, modifier = Modifier.semantics { heading() })
                Text(stringResource(R.string.mobile_trust_intro))
                IdentityBlock(stringResource(R.string.mobile_invitation_host), URI(preview.endpoint).host.orEmpty())
                Text(stringResource(R.string.mobile_host_name_before_pair), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                IdentityBlock(stringResource(R.string.mobile_endpoint), preview.endpoint)
                if (preview.debugHttp) Text(stringResource(R.string.mobile_debug_http), color = MaterialTheme.colorScheme.error)
                else FingerprintBlock(preview.pin)
                preview.relayOrigin?.let { origin ->
                    Text(stringResource(R.string.mobile_remote_mode), style = MaterialTheme.typography.titleSmall)
                    SelectionContainer { Text(stringResource(R.string.mobile_relay_host, origin), Modifier.testTag("pairing_relay"), fontFamily = MonoFamily) }
                    Text(stringResource(R.string.mobile_remote_explanation))
                    Text(stringResource(R.string.mobile_pc_online_required))
                }
                if (preview.customCertificate) Text(stringResource(R.string.mobile_custom_certificate))
                Text(stringResource(R.string.mobile_trust_verify))
                Button(onClick = onConnect, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp).testTag("pairing_connect"), shape = CircleShape,
                    colors = ButtonDefaults.buttonColors(containerColor = LocalMobileColors.current.action, contentColor = LocalMobileColors.current.onAction)) {
                    Text(stringResource(R.string.mobile_trust_connect))
                }
            }
        }
    }
}

@Composable
internal fun FingerprintBlock(pin: String) {
    val clipboard = LocalClipboard.current
    val scope = rememberCoroutineScope()
    val haptic = dev.dshmobile.app.ui.chat.rememberActionHaptic()
    var copied by remember(pin) { mutableStateOf(false) }
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        // Short chunks wrap even on narrow dialogs at 2x; clipboard retains the exact original pin.
        IdentityBlock(stringResource(R.string.mobile_host_fingerprint), pin.chunked(8).joinToString(" "))
        OutlinedButton(onClick = { scope.launch {
            clipboard.setClipEntry(ClipEntry(ClipData.newPlainText("SHA-256", pin)))
            haptic()
            copied = true
        } }, modifier = Modifier.heightIn(min = 48.dp).testTag("copy_fingerprint"), shape = CircleShape,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant), colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.onSurface)) {
            Text(stringResource(if (copied) R.string.mobile_copied else R.string.mobile_copy_fingerprint))
        }
    }
}

private tailrec fun Context.activity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.activity()
    else -> null
}

@Composable
private fun IdentityBlock(label: String, value: String) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Surface(color = MaterialTheme.colorScheme.surfaceContainer, shape = MaterialTheme.shapes.small, border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)) {
            SelectionContainer { Text(value, Modifier.fillMaxWidth().padding(12.dp), style = MaterialTheme.typography.bodyMedium, fontFamily = MonoFamily) }
        }
    }
}
