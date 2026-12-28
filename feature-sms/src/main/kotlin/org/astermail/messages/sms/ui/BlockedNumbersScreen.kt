//
// Aster Communications Inc.
//
// Copyright (c) 2026 Aster Communications Inc.
//
// This file is part of this project.
//
// This program is free software: you can redistribute it and/or modify
// it under the terms of the GNU Affero General Public License as published by
// the Free Software Foundation, either version 3 of the License, or
// (at your option) any later version.
//
// This program is distributed in the hope that it will be useful,
// but WITHOUT ANY WARRANTY; without even the implied warranty of
// MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE. See the
// GNU Affero General Public License for more details.
//
// You should have received a copy of the GNU Affero General Public License
// along with this program. If not, see <https://www.gnu.org/licenses/>.
//

package org.astermail.messages.sms.ui

import android.Manifest
import org.astermail.android.design.components.app_toast
import android.os.SystemClock
import android.content.ActivityNotFoundException
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import compose.icons.TablerIcons
import compose.icons.tablericons.Ban
import compose.icons.tablericons.Download
import compose.icons.tablericons.Plus
import compose.icons.tablericons.Upload
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.astermail.android.design.AsterSpacing
import org.astermail.android.design.SquircleShape
import org.astermail.android.design.aster_side_insets
import org.astermail.android.design.components.AsterAlertDialog
import org.astermail.android.design.components.AsterTextField
import org.astermail.android.design.components.AsterTopBar
import org.astermail.android.design.components.DialogConfirmStyle
import org.astermail.android.design.local_aster_colors
import org.astermail.messages.sms.R
import org.astermail.messages.sms.SmsGraph
import org.astermail.messages.sms.contacts.device_country_iso
import org.astermail.messages.sms.contacts.has_contacts_permission
import org.astermail.messages.sms.contacts.local_hide_contact_numbers
import org.astermail.messages.sms.contacts.shown_label
import org.astermail.messages.sms.model.Contact
import org.astermail.messages.sms.settings.ParityPrefs
import org.astermail.messages.sms.spam.BlockPatterns
import org.astermail.messages.sms.spam.BlockedAddress
import org.astermail.messages.sms.spam.SpamStore
import org.astermail.messages.sms.spam.block_list_contents
import org.astermail.messages.sms.spam.block_list_file
import org.astermail.messages.sms.spam.pattern_add_result
import org.astermail.messages.sms.spam.remember_spam_undo_state
import org.astermail.messages.sms.spam.spam_settings
import org.astermail.messages.sms.ui.components.ContactAvatar
import org.astermail.messages.sms.ui.components.settings_footnote
import org.astermail.messages.sms.ui.components.settings_panel_row
import org.astermail.messages.sms.ui.components.settings_card_item
import org.astermail.messages.sms.ui.components.settings_card_divider
import org.astermail.messages.sms.ui.components.settings_panel
import org.astermail.messages.sms.ui.components.settings_section_label
import org.astermail.messages.sms.ui.components.settings_slice
import org.astermail.messages.sms.ui.components.settings_slice_for
import org.astermail.messages.sms.ui.components.remember_tap_guard
import org.astermail.messages.sms.ui.components.settings_toggle_row
import org.astermail.messages.sms.util.format_for_display
import org.astermail.messages.sms.util.normalize_address
import org.astermail.messages.sms.util.to_e164

private val blocked_avatar_size = 34.dp
private val blocked_row_min_height = 60.dp
private val text_button_shape = SquircleShape(10.dp)
private val blocked_divider_inset = 58.dp
private const val max_number_input = 32
private const val max_sender_id_length = 11
private const val permission_silent_denial_ms = 400L

internal fun is_blockable_number(raw: String, country_iso: String): Boolean {
    val normalized = normalize_address(raw)
    if (normalized.isEmpty() || normalized.length > max_number_input) return false
    if (normalized.any { it.isLetter() }) {
        return normalized.length in 2..max_sender_id_length && normalized.all { it.isLetterOrDigit() || it == ' ' || it == '-' || it == '.' }
    }
    if (to_e164(normalized, country_iso) != null) return true
    val digits = normalized.count { it.isDigit() }
    return if (normalized.startsWith("+")) digits in 8..15 else digits in 3..15
}

private enum class blocked_dialog { number, pattern }

private sealed class blocked_item(val key: String, val type: Int) {
    data object intro : blocked_item("intro", 0)
    data object protection : blocked_item("protection", 1)
    data object patterns_header : blocked_item("patterns_header", 2)
    data class pattern(val value: String, val slice: settings_slice) : blocked_item("pattern_$value", 3)
    data class add_pattern(val slice: settings_slice) : blocked_item("add_pattern", 4)
    data object patterns_footnote : blocked_item("patterns_footnote", 0)
    data object blocked_header : blocked_item("blocked_header", 2)
    data class add_number(val slice: settings_slice) : blocked_item("add_number", 4)
    data class entry(val value: BlockedAddress, val slice: settings_slice) : blocked_item("entry_${value.address}", 5)
    data object empty : blocked_item("empty", 6)
    data object loading : blocked_item("loading", 8)
    data object transfer : blocked_item("transfer", 7)
}

@Composable
fun BlockedNumbersScreen(
    graph: SmsGraph,
    on_back: () -> Unit,
) {
    val colors = local_aster_colors.current
    val context = LocalContext.current
    val resources = LocalResources.current
    val scope = rememberCoroutineScope()
    val hide_numbers = local_hide_contact_numbers.current
    val undo = remember_spam_undo_state()
    RoleRefreshOnResume(graph)
    val blocked_flow = remember(graph) { graph.blocks.flow() }
    val blocked_state by blocked_flow.collectAsStateWithLifecycle(initialValue = null)
    val blocked = blocked_state.orEmpty()
    val settings_state by SpamStore.state.collectAsStateWithLifecycle()
    val settings = settings_state ?: spam_settings()
    val role by graph.role.state.collectAsStateWithLifecycle()
    val syncs_with_system by produceState(initialValue = role.is_default, graph, role.is_default) {
        value = withContext(Dispatchers.IO) { graph.blocks.syncs_with_system() }
    }
    val country_iso = remember(context) { device_country_iso(context).ifEmpty { "US" } }
    var contacts_granted by remember { mutableStateOf(has_contacts_permission(context)) }
    var dialog by rememberSaveable { mutableStateOf<blocked_dialog?>(null) }
    var permission_asked_at by remember { mutableStateOf(0L) }
    LifecycleResumeEffect(Unit) {
        contacts_granted = has_contacts_permission(context)
        onPauseOrDispose { }
    }
    val guard = remember_tap_guard()

    val permission_launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        contacts_granted = granted
        if (granted) {
            scope.launch { SpamStore.set_block_unknown(context, true) }
        } else if (SystemClock.elapsedRealtime() - permission_asked_at < permission_silent_denial_ms) {
            runCatching { open_app_settings(context) }
        }
    }

    fun unblock(entry: BlockedAddress) {
        scope.launch {
            if (graph.blocks.unblock(entry.address) == 0) return@launch
            val shown = shown_label(graph.contacts, entry.address, hide_numbers)
            undo.push(resources.getString(R.string.spam_unblocked_notice, shown)) {
                graph.blocks.block(entry.address, entry.reason)
            }
        }
    }

    fun block_number(raw: String) {
        val address = normalize_address(raw)
        if (address.isEmpty()) return
        scope.launch {
            if (!graph.blocks.block(address)) {
                app_toast.show(context, resources.getString(R.string.spam_block_already, format_for_display(address)))
                return@launch
            }
            undo.push(resources.getString(R.string.spam_blocked_notice, format_for_display(address))) {
                graph.blocks.unblock(address)
            }
        }
    }

    fun add_pattern(raw: String) {
        val clean = BlockPatterns.clean(raw) ?: return
        scope.launch {
            val message = when (SpamStore.add_pattern_result(context, clean)) {
                pattern_add_result.added -> {
                    undo.push(resources.getString(R.string.spam_pattern_added)) { SpamStore.remove_pattern(context, clean) }
                    null
                }
                pattern_add_result.duplicate -> resources.getString(R.string.spam_pattern_duplicate, clean)
                pattern_add_result.full -> resources.getString(R.string.spam_pattern_full, SpamStore.max_patterns)
                pattern_add_result.invalid -> resources.getString(R.string.spam_pattern_invalid)
            }
            if (message != null) app_toast.show(context, message)
        }
    }

    fun remove_pattern(pattern: String) {
        scope.launch {
            SpamStore.remove_pattern(context, pattern)
            undo.push(resources.getString(R.string.spam_pattern_removed)) { SpamStore.add_pattern(context, pattern) }
        }
    }

    val export_launcher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(block_list_file.mime_type)) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val saved = withContext(Dispatchers.IO) {
                runCatching {
                    ParityPrefs.load(context)
                    val contents = block_list_contents(
                        numbers = graph.blocks.blocked_addresses(),
                        patterns = SpamStore.snapshot(context).patterns,
                        keywords = ParityPrefs.blocked_keywords.value,
                    )
                    context.contentResolver.openOutputStream(uri, "wt")?.use { out ->
                        out.write(block_list_file.encode(contents).toByteArray(Charsets.UTF_8))
                    } ?: error("no stream")
                }.isSuccess
            }
            app_toast.show(context, resources.getString(if (saved) R.string.polish_blocked_export_done else R.string.polish_blocked_export_failed))
        }
    }

    val import_launcher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val added = withContext(Dispatchers.IO) {
                runCatching {
                    val text = context.contentResolver.openInputStream(uri)?.use { block_list_file.read_capped(it) } ?: error("no stream")
                    val contents = block_list_file.decode(text)
                    var count = 0
                    contents.numbers
                        .map { normalize_address(it) }
                        .filter { is_blockable_number(it, country_iso) }
                        .distinct()
                        .forEach { if (graph.blocks.block(it, "import")) count++ }
                    contents.patterns.forEach { raw ->
                        if (SpamStore.add_pattern_result(context, raw) == pattern_add_result.added) count++
                    }
                    contents.keywords.forEach { if (ParityPrefs.add_keyword(context, it)) count++ }
                    count
                }.getOrNull()
            }
            val text = if (added == null) {
                resources.getString(R.string.polish_blocked_import_failed)
            } else {
                resources.getQuantityString(R.plurals.polish_blocked_import_done, added, added)
            }
            app_toast.show(context, text)
        }
    }

    fun set_block_unknown(enabled: Boolean) {
        if (enabled && !has_contacts_permission(context)) {
            permission_asked_at = SystemClock.elapsedRealtime()
            permission_launcher.launch(Manifest.permission.READ_CONTACTS)
            return
        }
        scope.launch { SpamStore.set_block_unknown(context, enabled) }
    }

    val items = remember(blocked_state, settings.patterns) {
        buildList {
            add(blocked_item.intro)
            add(blocked_item.protection)
            add(blocked_item.patterns_header)
            val pattern_count = settings.patterns.size + 1
            add(blocked_item.add_pattern(settings_slice_for(0, pattern_count)))
            settings.patterns.forEachIndexed { index, value ->
                add(blocked_item.pattern(value, settings_slice_for(index + 1, pattern_count)))
            }
            add(blocked_item.patterns_footnote)
            add(blocked_item.blocked_header)
            val number_count = if (blocked.isEmpty()) 2 else blocked.size + 1
            add(blocked_item.add_number(settings_slice_for(0, number_count)))
            if (blocked_state == null) {
                add(blocked_item.loading)
            } else if (blocked.isEmpty()) {
                add(blocked_item.empty)
            } else {
                blocked.forEachIndexed { index, value ->
                    add(blocked_item.entry(value, settings_slice_for(index + 1, number_count)))
                }
            }
            add(blocked_item.transfer)
        }
    }

    Box(
        Modifier
            .fillMaxSize()
            .background(colors.bg_primary)
            .aster_side_insets()
            .statusBarsPadding(),
    ) {
        Column(Modifier.fillMaxSize()) {
            AsterTopBar(title = resources.getString(R.string.spam_blocked_list), on_back = on_back)
            LazyColumn(
                modifier = Modifier.fillMaxSize().navigationBarsPadding(),
                contentPadding = PaddingValues(top = AsterSpacing.sm, bottom = AsterSpacing.xxxl * 2),
            ) {
                items(items = items, key = { it.key }, contentType = { it.type }) { item ->
                    when (item) {
                        blocked_item.intro -> settings_footnote(
                            text = resources.getString(
                                if (syncs_with_system) R.string.spam_blocked_intro_system else R.string.spam_blocked_intro_local,
                            ),
                        )
                        blocked_item.protection -> Column {
                            settings_section_label(resources.getString(R.string.spam_options_header))
                            settings_panel(
                                rows = listOf<@Composable () -> Unit>(
                                    {
                                        settings_toggle_row(
                                            title = resources.getString(R.string.spam_detect_title),
                                            subtitle = resources.getString(R.string.spam_detect_body),
                                            checked = settings.detect_spam,
                                            on_checked_change = { enabled -> scope.launch { SpamStore.set_detect_spam(context, enabled) } },
                                        )
                                    },
                                    {
                                        settings_toggle_row(
                                            title = resources.getString(R.string.spam_block_unknown_title),
                                            subtitle = resources.getString(
                                                if (contacts_granted) R.string.spam_block_unknown_body else R.string.spam_block_unknown_needs_contacts,
                                            ),
                                            checked = settings.block_unknown && contacts_granted,
                                            on_checked_change = { enabled -> set_block_unknown(enabled) },
                                        )
                                    },
                                ),
                            )
                        }
                        blocked_item.patterns_header -> settings_section_label(resources.getString(R.string.spam_patterns_header))
                        blocked_item.blocked_header -> settings_section_label(
                            if (blocked.isEmpty()) {
                                resources.getString(R.string.spam_blocked_header)
                            } else {
                                resources.getString(R.string.spam_blocked_header_count, resources.getString(R.string.spam_blocked_header), blocked.size)
                            },
                        )
                        is blocked_item.pattern -> settings_card_item(slice = item.slice, modifier = Modifier.animateItem()) {
                            pattern_row(
                                pattern = item.value,
                                on_remove = { remove_pattern(item.value) },
                            )
                        }
                        is blocked_item.add_pattern -> settings_card_item(slice = item.slice) {
                            settings_panel_row(
                                title = resources.getString(R.string.spam_pattern_add),
                                icon = TablerIcons.Plus,
                                show_chevron = false,
                                on_click = { guard { if (dialog == null) dialog = blocked_dialog.pattern } },
                            )
                        }
                        blocked_item.patterns_footnote -> settings_footnote(text = resources.getString(R.string.spam_patterns_footnote))
                        is blocked_item.add_number -> settings_card_item(slice = item.slice) {
                            settings_panel_row(
                                title = resources.getString(R.string.polish_blocked_add_number),
                                icon = TablerIcons.Plus,
                                show_chevron = false,
                                on_click = { guard { if (dialog == null) dialog = blocked_dialog.number } },
                            )
                        }
                        blocked_item.empty -> settings_card_item(slice = settings_slice.last, modifier = Modifier.animateItem()) {
                            blocked_empty_state()
                        }
                        blocked_item.loading -> settings_card_item(slice = settings_slice.last) {
                            blocked_loading_state()
                        }
                        blocked_item.transfer -> Column {
                            settings_section_label(resources.getString(R.string.polish_blocked_transfer_header))
                            settings_panel(
                                rows = listOf<@Composable () -> Unit>(
                                    {
                                        settings_panel_row(
                                            title = resources.getString(R.string.polish_blocked_export),
                                            icon = TablerIcons.Upload,
                                            show_chevron = false,
                                            on_click = {
                                                guard {
                                                    try {
                                                        export_launcher.launch(block_list_file.file_name)
                                                    } catch (e: ActivityNotFoundException) {
                                                        app_toast.show(context, resources.getString(R.string.polish_blocked_export_failed))
                                                    }
                                                }
                                            },
                                        )
                                    },
                                    {
                                        settings_panel_row(
                                            title = resources.getString(R.string.polish_blocked_import),
                                            icon = TablerIcons.Download,
                                            show_chevron = false,
                                            on_click = {
                                                guard {
                                                    try {
                                                        import_launcher.launch(arrayOf(block_list_file.mime_type))
                                                    } catch (e: ActivityNotFoundException) {
                                                        app_toast.show(context, resources.getString(R.string.polish_blocked_import_failed))
                                                    }
                                                }
                                            },
                                        )
                                    },
                                ),
                            )
                            settings_footnote(text = resources.getString(R.string.polish_blocked_transfer_footnote))
                        }
                        is blocked_item.entry -> settings_card_item(
                            slice = item.slice,
                            modifier = Modifier.animateItem(),
                            divider_inset = blocked_divider_inset,
                        ) {
                            blocked_row(
                                graph = graph,
                                entry = item.value,
                                on_unblock = { unblock(item.value) },
                            )
                        }
                    }
                }
            }
        }
    }

    when (dialog) {
        blocked_dialog.number -> block_input_dialog(
            title = resources.getString(R.string.spam_block_number_title),
            placeholder = resources.getString(R.string.spam_block_number_hint),
            error = resources.getString(R.string.spam_block_number_invalid),
            confirm = resources.getString(R.string.spam_block_action),
            validate = { is_blockable_number(it, country_iso) },
            keyboard_type = KeyboardType.Phone,
            max_length = max_number_input,
            on_dismiss = { dialog = null },
            on_confirm = { value ->
                dialog = null
                block_number(value)
            },
        )
        blocked_dialog.pattern -> block_input_dialog(
            title = resources.getString(R.string.spam_pattern_add_title),
            placeholder = resources.getString(R.string.spam_pattern_hint),
            error = resources.getString(R.string.spam_pattern_invalid),
            confirm = resources.getString(R.string.spam_block_action),
            validate = { BlockPatterns.clean(it) != null },
            keyboard_type = KeyboardType.Text,
            max_length = BlockPatterns.max_pattern_length,
            on_dismiss = { dialog = null },
            on_confirm = { value ->
                dialog = null
                add_pattern(value)
            },
        )
        null -> Unit
    }
}

@Composable
private fun block_input_dialog(
    title: String,
    placeholder: String,
    error: String,
    confirm: String,
    validate: (String) -> Boolean,
    keyboard_type: KeyboardType,
    max_length: Int,
    on_dismiss: () -> Unit,
    on_confirm: (String) -> Unit,
) {
    val resources = LocalResources.current
    var value by rememberSaveable { mutableStateOf("") }
    val valid = validate(value)
    val focus = remember { FocusRequester() }
    LaunchedEffect(focus) { runCatching { focus.requestFocus() } }
    AsterAlertDialog(
        on_dismiss = on_dismiss,
        title = title,
        confirm_label = confirm,
        cancel_label = resources.getString(R.string.spam_cancel),
        confirm_style = DialogConfirmStyle.destructive,
        confirm_enabled = valid,
        on_confirm = { if (valid) on_confirm(value) else on_dismiss() },
        extra_content = {
            AsterTextField(
                value = value,
                onValueChange = { value = it.take(max_length) },
                modifier = Modifier.focusRequester(focus),
                placeholder = placeholder,
                error_text = if (value.isNotBlank() && !valid) error else null,
                keyboard_options = KeyboardOptions(keyboardType = keyboard_type, imeAction = ImeAction.Done),
                keyboard_actions = KeyboardActions(onDone = { if (valid) on_confirm(value) }),
            )
        },
    )
}

@Composable
private fun blocked_empty_state() {
    val colors = local_aster_colors.current
    val resources = LocalResources.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = AsterSpacing.lg, vertical = AsterSpacing.xl),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(
            imageVector = TablerIcons.Ban,
            contentDescription = null,
            tint = colors.text_tertiary,
            modifier = Modifier.size(26.dp),
        )
        Spacer(Modifier.height(AsterSpacing.md))
        Text(
            text = resources.getString(R.string.spam_blocked_empty),
            color = colors.text_primary,
            fontSize = 15.sp,
            fontWeight = FontWeight.SemiBold,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(AsterSpacing.xs))
        Text(
            text = resources.getString(R.string.spam_blocked_empty_body),
            color = colors.text_tertiary,
            fontSize = 13.sp,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun blocked_loading_state() {
    val colors = local_aster_colors.current
    val resources = LocalResources.current
    val label = resources.getString(R.string.spam_blocked_loading)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(AsterSpacing.xxl)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        CircularProgressIndicator(color = colors.accent_blue, modifier = Modifier.size(24.dp))
    }
}

@Composable
private fun pattern_row(
    pattern: String,
    on_remove: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = local_aster_colors.current
    val resources = LocalResources.current
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = blocked_row_min_height)
            .padding(horizontal = AsterSpacing.md, vertical = AsterSpacing.sm),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = resources.getString(R.string.spam_pattern_row, pattern),
            color = colors.text_primary,
            fontSize = 14.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .weight(1f)
                .padding(start = AsterSpacing.xs, end = AsterSpacing.sm),
        )
        plain_text_button(
            label = resources.getString(R.string.spam_pattern_remove),
            description = resources.getString(R.string.spam_pattern_remove_for, pattern),
            on_click = on_remove,
        )
    }
}

@Composable
private fun plain_text_button(label: String, description: String, on_click: () -> Unit) {
    val colors = local_aster_colors.current
    Text(
        text = label,
        color = colors.danger,
        fontSize = 13.sp,
        fontWeight = FontWeight.SemiBold,
        maxLines = 1,
        softWrap = false,
        modifier = Modifier
            .clip(text_button_shape)
            .clickable(role = Role.Button, onClick = on_click)
            .semantics { contentDescription = description }
            .padding(horizontal = AsterSpacing.sm, vertical = AsterSpacing.xs),
    )
}

@Composable
private fun blocked_row(
    graph: SmsGraph,
    entry: BlockedAddress,
    on_unblock: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = local_aster_colors.current
    val resources = LocalResources.current
    val contact by produceState<Contact?>(initialValue = null, entry.address) {
        value = withContext(Dispatchers.IO) { graph.contacts.lookup(entry.address) }
    }
    val number = format_for_display(entry.address)
    val name = contact?.display_name?.takeIf { it.isNotBlank() }
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = blocked_row_min_height)
            .padding(horizontal = AsterSpacing.md, vertical = AsterSpacing.sm),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ContactAvatar(
            title = name ?: number,
            key = entry.address,
            size = blocked_avatar_size,
            photo_uri = contact?.photo_uri,
        )
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(start = AsterSpacing.md, end = AsterSpacing.sm),
        ) {
            Text(
                text = name ?: number,
                color = colors.text_primary,
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (name != null && !local_hide_contact_numbers.current) {
                Text(
                    text = number,
                    color = colors.text_tertiary,
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        plain_text_button(
            label = resources.getString(R.string.spam_unblock),
            description = resources.getString(R.string.spam_unblock_for, name ?: number),
            on_click = on_unblock,
        )
    }
}
