package dev.dshmobile.app.ui.chat

import androidx.compose.animation.AnimatedVisibility
import dev.dshmobile.app.ui.theme.AnimatedKeyed
import dev.dshmobile.app.ui.theme.Motion
import dev.dshmobile.app.ui.theme.motionEnabled

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.dshmobile.app.R
import dev.dshmobile.app.model.*
import dev.dshmobile.app.ui.MobileIcons
import dev.dshmobile.app.ui.components.Spinner
import dev.dshmobile.app.ui.theme.LocalMobileColors

/** Length-prefixed provider keeps separators inside either host identifier unambiguous. */
internal fun modelCatalogKey(provider: String, id: String) = "${provider.length}:$provider$id"

@Composable
internal fun SendControl(enabled: Boolean, working: Boolean, steerSupported: Boolean, onSend: (String?) -> Unit) {
    var menu by remember { mutableStateOf(false) }
    val steer = stringResource(R.string.mobile_send_steer); val queue = stringResource(R.string.mobile_send_queue)
    val label = stringResource(R.string.mobile_send)
    val haptic = androidx.compose.ui.platform.LocalHapticFeedback.current
    val colors = LocalMobileColors.current
    Box {
        Box(Modifier.size(48.dp).testTag("send_message").combinedClickable(enabled = enabled, role = Role.Button,
            onClick = { onSend(null) }, onLongClick = if (working && steerSupported) ({ haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress); menu = true }) else null)
            .semantics {
                contentDescription = label
                if (working && steerSupported) customActions = listOf(
                    CustomAccessibilityAction(steer) { menu = true; true }, CustomAccessibilityAction(queue) { onSend(null); true })
            }, contentAlignment = Alignment.Center) {
            Box(Modifier.size(40.dp).background(if (enabled) colors.action else MaterialTheme.colorScheme.surfaceContainerHighest, CircleShape), contentAlignment = Alignment.Center) {
                Icon(MobileIcons.Send, null, Modifier.size(24.dp), tint = if (enabled) colors.onAction else MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        // Opening does not dispatch: a fresh, separate click is required to select an action.
        DropdownMenu(menu, { menu = false }, containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            shape = RoundedCornerShape(14.dp), border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant), shadowElevation = 6.dp) {
            DropdownMenuItem(text = { Column { Text(steer); Text(stringResource(R.string.mobile_send_steer_hint), style = MaterialTheme.typography.bodySmall) } },
                leadingIcon = { Icon(MobileIcons.Steer, null) }, modifier = Modifier.testTag("send_steer"), onClick = { menu = false; onSend("steer") })
            HorizontalDivider()
            DropdownMenuItem(text = { Column { Text(queue); Text(stringResource(R.string.mobile_send_queue_hint), style = MaterialTheme.typography.bodySmall) } },
                leadingIcon = { Icon(MobileIcons.Clock, null) }, modifier = Modifier.testTag("send_queue"), onClick = { menu = false; onSend("queue") })
        }
    }
}

@Composable
internal fun QueueGroup(items: List<QueueItem>, enabled: Boolean, working: Boolean, acting: String?, error: String?, keyboardOpen: Boolean, failedAction: String? = null, steerSupported: Boolean = true, onAction: (String, String) -> Unit) {
    if (items.isEmpty()) return
    var expanded by rememberSaveable { mutableStateOf(true) }
    LaunchedEffect(items.size >= 3, keyboardOpen) { if (items.size >= 3 || keyboardOpen) expanded = false }
    Surface(color = MaterialTheme.colorScheme.surfaceContainer, shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant), modifier = Modifier.fillMaxWidth().testTag("queue_group")) {
        Column {
            Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable { expanded = !expanded }.padding(start = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(MobileIcons.Clock, null, Modifier.size(16.dp)); Spacer(Modifier.width(8.dp))
                Text(pluralStringResource(R.plurals.mobile_queue_count, items.size, items.size), Modifier.weight(1f), style = MaterialTheme.typography.labelMedium)
                IconButton(onClick = { expanded = !expanded }) { Icon(if (expanded) MobileIcons.ChevronDown else MobileIcons.ChevronRight,
                    stringResource(if (expanded) R.string.mobile_queue_collapse else R.string.mobile_queue_expand)) }
            }
            // The list unfolds under its header; items join and leave the open list with the same reveal.
            val motion = motionEnabled
            AnimatedVisibility(expanded, enter = Motion.revealIn(motion), exit = Motion.revealOut(motion), label = "queue items") { Column {
            AnimatedKeyed(items, key = { it.id }, enter = Motion.revealIn(motion), exit = Motion.revealOut(motion)) { item -> Column {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Row(Modifier.fillMaxWidth().heightIn(min = 52.dp).padding(start = 12.dp).testTag("queue_${item.id}"), verticalAlignment = Alignment.CenterVertically) {
                    if (item.attachments.isNotEmpty()) { Icon(MobileIcons.Attach, null, Modifier.size(14.dp)); Text("${item.attachments.size}", style = MaterialTheme.typography.labelSmall); Spacer(Modifier.width(6.dp)) }
                    Column(Modifier.weight(1f)) {
                        Text(item.text.ifBlank { item.attachments.firstOrNull()?.name.orEmpty() }, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyMedium)
                        if (acting?.startsWith("queue:${item.id}:") == true) Row(verticalAlignment = Alignment.CenterVertically) { Spinner(size = 12.dp); Text(stringResource(if (acting.endsWith(":remove")) R.string.mobile_queue_removing else R.string.mobile_queue_steering), style = MaterialTheme.typography.bodySmall) }
                        if (error != null && acting == null && failedAction?.startsWith("queue:${item.id}:") == true) PhoneError(stringResource(if (failedAction.endsWith(":remove")) R.string.mobile_queue_remove_failed else R.string.mobile_queue_steer_failed))
                    }
                    if (steerSupported) IconButton(onClick = { onAction(item.id, "steer") }, enabled = enabled && working && acting == null, modifier = Modifier.testTag("queue_steer_${item.id}")) {
                        Icon(MobileIcons.Steer, stringResource(if (working) R.string.mobile_queue_steer_now else R.string.mobile_queue_steer_unavailable)) }
                    IconButton(onClick = { onAction(item.id, "remove") }, enabled = enabled && acting == null, modifier = Modifier.testTag("queue_remove_${item.id}")) { Icon(MobileIcons.Close, stringResource(R.string.mobile_queue_remove)) }
                }
            } }
            } }
        }
    }
}

@Composable internal fun PhoneError(text: String) { Text(text, Modifier.semantics { liveRegion = LiveRegionMode.Polite }, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }

@Composable
internal fun RenameDialog(title: String, busy: Boolean, error: Boolean, onDismiss: () -> Unit, onSave: (String) -> Unit) {
    var field by remember { mutableStateOf(TextFieldValue(title, TextRange(0, title.length))) }
    val focus = remember { FocusRequester() }; val keyboard = LocalSoftwareKeyboardController.current
    val valid = PhoneRules.validTitle(field.text)
    LaunchedEffect(Unit) { focus.requestFocus(); keyboard?.show() }
    AlertDialog(onDismissRequest = { if (!busy) onDismiss() }, containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        title = { Text(stringResource(R.string.mobile_rename_title)) }, text = {
            Column {
                OutlinedTextField(field, { field = it.copy(text = it.text.filterNot(Char::isISOControl)) }, enabled = !busy, maxLines = 3,
                    modifier = Modifier.focusRequester(focus).testTag("rename_input"), keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { if (valid && !busy) onSave(field.text) }),
                    colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = MaterialTheme.colorScheme.onSurface),
                    trailingIcon = { IconButton(onClick = { field = TextFieldValue("") }, enabled = !busy) { Icon(MobileIcons.Close, stringResource(R.string.mobile_rename_clear)) } })
                if (!valid) PhoneError(stringResource(if (field.text.toByteArray().size > 256) R.string.mobile_rename_too_long else R.string.mobile_rename_empty))
                if (error) PhoneError(stringResource(R.string.mobile_rename_failed))
            }
        }, confirmButton = { TextButton(onClick = { onSave(field.text) }, enabled = valid && !busy, modifier = Modifier.testTag("rename_save")) {
            if (busy) Spinner(size = 16.dp); Text(stringResource(R.string.mobile_rename_save)) } },
        dismissButton = { TextButton(onClick = onDismiss, enabled = !busy) { Text(stringResource(R.string.mobile_cancel)) } })
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ModelSheet(catalog: ModelCatalog?, current: ModelSelection?, loading: Boolean, failed: Boolean, busy: Boolean, imagesNeeded: Boolean,
    onRetry: () -> Unit, onDismiss: () -> Unit, savesDefault: Boolean = true, onUseDefault: (() -> Unit)? = null, onSelect: (ModelSelection) -> Unit) {
    // A new chat has no running request, but it can go back to the computer's own default.
    val newChat = onUseDefault != null
    var search by rememberSaveable { mutableStateOf("") }
    var pendingKey by rememberSaveable { mutableStateOf<String?>(null) }
    val allItems = catalog?.items.orEmpty()
    val pending = pendingKey?.let { key -> allItems.firstOrNull { modelCatalogKey(it.provider, it.id) == key } }
    fun choose(item: CatalogModel) {
        if (item.reasoningEfforts.isEmpty()) onSelect(ModelSelection(item.provider, item.id))
        else pendingKey = modelCatalogKey(item.provider, item.id)
    }
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = MaterialTheme.colorScheme.surfaceContainerLow) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).navigationBarsPadding().padding(bottom = 16.dp)) {
            if (pending == null) {
                Text(stringResource(R.string.mobile_model_title), style = MaterialTheme.typography.titleLarge)
                if (savesDefault) ModelDefaultNote() else Spacer(Modifier.height(12.dp))
                if (imagesNeeded) Text(stringResource(R.string.mobile_model_images_needed), color = LocalMobileColors.current.warning, style = MaterialTheme.typography.bodySmall)
                // A refresh of a list already on screen stays silent: a spinner would change the height while the sheet opens.
                if (loading && catalog == null) Spinner(Modifier.padding(20.dp).testTag("models_loading"), size = 20.dp)
                if (failed) { PhoneError(stringResource(R.string.mobile_model_load_failed)); TextButton(onClick = onRetry) { Text(stringResource(R.string.mobile_retry_generic)) } }
                if (catalog?.items?.isEmpty() == true) Text(stringResource(R.string.mobile_model_empty))
                if ((catalog?.items?.size ?: 0) > 8) OutlinedTextField(search, { search = it }, placeholder = { Text(stringResource(R.string.mobile_model_search)) }, modifier = Modifier.fillMaxWidth())
                LazyColumn(Modifier.heightIn(max = 440.dp).selectableGroup()) {
                    if (onUseDefault != null && search.isBlank()) item(key = "host-default") {
                        EffortRow(stringResource(R.string.mobile_host_default), current == null, !busy, "model_default", onUseDefault)
                    }
                    items(allItems.filter { search.isBlank() || it.name.contains(search, true) || it.provider.contains(search, true) }, key = { modelCatalogKey(it.provider, it.id) }) { item ->
                        val selected = current?.let { it.provider == item.provider && it.model == item.id } == true
                        val selectedEffort = if (selected) currentEffortName(current, catalog) else null
                        val itemLabel = if (selectedEffort != null) stringResource(R.string.mobile_model_with_effort, item.name, selectedEffort) else item.name
                        Row(Modifier.fillMaxWidth().background(if (selected) MaterialTheme.colorScheme.surfaceContainerHigh else MaterialTheme.colorScheme.surfaceContainerLow, RoundedCornerShape(10.dp))
                            .selectable(selected, enabled = !busy, role = Role.RadioButton, onClick = { choose(item) })
                            .heightIn(min = 56.dp).padding(horizontal = 12.dp, vertical = 8.dp).testTag("model_${item.id}"), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) { Text(itemLabel, style = MaterialTheme.typography.bodyLarge); Text(item.provider, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                            Box(Modifier.width(28.dp)) { if (item.supportsImages == true) Icon(MobileIcons.Image, stringResource(R.string.mobile_model_supports_images), Modifier.size(18.dp)) }
                            Box(Modifier.width(24.dp)) { if (selected) Icon(MobileIcons.Check, null, Modifier.size(20.dp)) }
                        }
                    }
                }
                HorizontalDivider(Modifier.padding(vertical = 8.dp))
                Row(verticalAlignment = Alignment.CenterVertically) { Icon(MobileIcons.Image, null, Modifier.size(18.dp)); Spacer(Modifier.width(8.dp)); Text(stringResource(R.string.mobile_model_images_legend), style = MaterialTheme.typography.bodySmall) }
                if (!newChat) Text(stringResource(R.string.mobile_model_applies_next_turn), Modifier.padding(top = 8.dp), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            } else {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = { pendingKey = null }, enabled = !busy) { Icon(MobileIcons.ChevronLeft, stringResource(R.string.mobile_model_choose_other)) }
                    Column(Modifier.weight(1f)) { Text(pending.name, style = MaterialTheme.typography.titleLarge); Text(pending.provider, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                }
                if (savesDefault) ModelDefaultNote()
                Text(stringResource(R.string.mobile_model_effort_title), Modifier.padding(top = 16.dp), style = MaterialTheme.typography.titleMedium)
                val defaultName = pending.reasoningEfforts.firstOrNull { it.id == pending.defaultEffort }?.name
                Column(Modifier.fillMaxWidth().padding(top = 8.dp).selectableGroup().testTag("model_effort_picker")) {
                    val same = current?.provider == pending.provider && current.model == pending.id
                    EffortRow(if (defaultName != null) stringResource(R.string.mobile_model_effort_default_named, defaultName) else stringResource(R.string.mobile_model_effort_default),
                        same && current?.reasoningEffort == null, !busy, "effort_default") { onSelect(ModelSelection(pending.provider, pending.id)) }
                    pending.reasoningEfforts.forEach { effort ->
                        EffortRow(effort.name, same && current?.reasoningEffort == effort.id, !busy, "effort_${effort.id}") {
                            onSelect(ModelSelection(pending.provider, pending.id, effort.id))
                        }
                    }
                }
                if (!newChat) Text(stringResource(R.string.mobile_model_applies_next_turn), Modifier.padding(top = 12.dp), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

/** Only for a computer without sessionModelSelection: there the choice also becomes the DSH default. */
@Composable
internal fun ModelDefaultNote(modifier: Modifier = Modifier) = Text(stringResource(R.string.mobile_model_saves_default),
    modifier.padding(vertical = 8.dp).testTag("model_default_note"), style = MaterialTheme.typography.bodySmall,
    color = MaterialTheme.colorScheme.onSurfaceVariant)

@Composable
private fun EffortRow(label: String, selected: Boolean, enabled: Boolean, tag: String, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().background(if (selected) MaterialTheme.colorScheme.surfaceContainerHigh else MaterialTheme.colorScheme.surfaceContainerLow, RoundedCornerShape(10.dp))
        .selectable(selected, enabled = enabled, role = Role.RadioButton, onClick = onClick)
        .heightIn(min = 56.dp).padding(horizontal = 12.dp, vertical = 8.dp).testTag(tag), verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
        if (selected) Icon(MobileIcons.Check, null, Modifier.size(20.dp))
    }
}
