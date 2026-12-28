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

package org.astermail.messages.sms.ui.components

import android.Manifest
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.snap
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.toMutableStateList
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import compose.icons.TablerIcons
import compose.icons.tablericons.ArrowLeft
import compose.icons.tablericons.Check
import compose.icons.tablericons.Lock
import compose.icons.tablericons.UserPlus
import compose.icons.tablericons.X
import java.util.Locale
import org.astermail.android.design.AsterMaterial
import org.astermail.android.design.AsterSpacing
import org.astermail.android.design.AsterSpring
import org.astermail.android.design.SquircleShape
import org.astermail.android.design.aster_reduce_motion
import org.astermail.android.design.components.AsterIconButton
import org.astermail.android.design.components.AsterSpinner
import org.astermail.android.design.components.aster_spinner_size
import org.astermail.messages.sms.R
import org.astermail.messages.sms.contacts.format_address
import org.astermail.messages.sms.contacts.has_contacts_permission
import org.astermail.messages.sms.contacts.hidden_number_label
import org.astermail.messages.sms.contacts.local_hide_contact_numbers
import org.astermail.messages.sms.ui.contact_directory
import org.astermail.messages.sms.ui.is_typed_address
import org.astermail.messages.sms.ui.typed_address_value
import org.astermail.messages.sms.util.comparison_key
import org.astermail.android.design.hairline
import org.astermail.android.design.components.AsterEdgeToEdgeDialogWindow
import org.astermail.android.design.components.remember_host_bar_appearance

@Immutable
data class add_people_candidate(val address: String, val name: String, val detail: String, val photo_uri: String?)

private const val add_people_result_limit = 200

internal fun add_people_key(address: String): String =
    if (address.contains('@')) address.trim().lowercase(Locale.ROOT) else comparison_key(address)

@Composable
fun thread_add_people_screen(
    existing: List<String>,
    existing_names: List<String>,
    busy: Boolean,
    on_dismiss: () -> Unit,
    on_done: (List<String>) -> Unit,
) {
    val dialog_bar_appearance = remember_host_bar_appearance()
    Dialog(
        onDismissRequest = on_dismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        AsterEdgeToEdgeDialogWindow(dialog_bar_appearance)
        add_people_content(existing, existing_names, busy, on_dismiss, on_done)
    }
}

@Composable
private fun add_people_content(
    existing: List<String>,
    existing_names: List<String>,
    busy: Boolean,
    on_dismiss: () -> Unit,
    on_done: (List<String>) -> Unit,
) {
    val colors = AsterMaterial.colors
    val context = LocalContext.current
    val resources = LocalResources.current
    val haptics = LocalHapticFeedback.current
    val reduce_motion = aster_reduce_motion()
    var query by rememberSaveable { mutableStateOf("") }
    val added_addresses = rememberSaveable(saver = listSaver(save = { it.toList() }, restore = { it.toMutableStateList() })) {
        mutableStateListOf<String>()
    }
    val added_names = remember { mutableStateOf(mapOf<String, String>()) }
    var allowed by remember { mutableStateOf(has_contacts_permission(context)) }
    var permission_pending by rememberSaveable { mutableStateOf(false) }
    var submitted by remember { mutableStateOf(false) }
    val request_contacts = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        permission_pending = false
        allowed = granted
    }
    val directory by contact_directory.contacts.collectAsStateWithLifecycle()
    LaunchedEffect(allowed) {
        if (allowed) contact_directory.refresh(context)
    }
    val existing_keys = remember(existing) { existing.map(::add_people_key).toSet() }
    val added_keys = added_addresses.map(::add_people_key).toSet()
    val hide = local_hide_contact_numbers.current
    val candidates = remember(directory, query, allowed, hide) {
        val needle = query.trim().lowercase(Locale.ROOT)
        val digits = query.filter { it.isDigit() }
        val list = directory.orEmpty().asSequence().flatMap { contact ->
            val labels = contact.numbers.map { it.label }
            contact.numbers.asSequence().map { number ->
                val detail = if (hide) hidden_number_label(resources, number.label, number.address, labels) else number.display
                add_people_candidate(number.address, contact.name, detail, contact.photo_uri)
            }
        }
        list.filter { candidate ->
            needle.isEmpty() ||
                candidate.name.lowercase(Locale.ROOT).contains(needle) ||
                (digits.length >= 2 && candidate.address.filter { it.isDigit() }.contains(digits))
        }.distinctBy { it.address to it.name }.take(add_people_result_limit).toList()
    }
    val typed = query.trim().takeIf { is_typed_address(it) }?.let(::typed_address_value)
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }

    fun toggle(address: String, name: String) {
        val key = add_people_key(address)
        if (key.isEmpty() || key in existing_keys) return
        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        val index = added_addresses.indexOfFirst { add_people_key(it) == key }
        if (index >= 0) {
            added_addresses.removeAt(index)
        } else {
            added_addresses.add(address)
            added_names.value = added_names.value + (address to name)
            query = ""
        }
    }

    fun submit() {
        if (submitted || busy || added_addresses.isEmpty()) return
        submitted = true
        on_done(existing + added_addresses.toList())
    }

    BackHandler(onBack = on_dismiss)
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.bg_primary)
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .imePadding(),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().height(56.dp).padding(start = AsterSpacing.xs, end = AsterSpacing.sm),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            AsterIconButton(
                icon = TablerIcons.ArrowLeft,
                content_description = resources.getString(R.string.action_back),
                onClick = on_dismiss,
                tint = colors.text_primary,
                icon_size = 24,
                auto_mirror = true,
            )
            Text(
                text = resources.getString(R.string.thread_add_people),
                color = colors.text_primary,
                fontSize = 18.sp,
                lineHeight = 24.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                modifier = Modifier.weight(1f).padding(start = AsterSpacing.xs),
            )
            val can_submit = added_addresses.isNotEmpty() && !busy && !submitted
            Box(
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .clip(SquircleShape(14.dp))
                    .clickable(enabled = can_submit, role = Role.Button, onClick = ::submit)
                    .padding(horizontal = AsterSpacing.md),
                contentAlignment = Alignment.Center,
            ) {
                if (busy || submitted) {
                    AsterSpinner(size = aster_spinner_size.small, color = colors.accent_blue)
                } else {
                    Text(
                        text = resources.getString(R.string.add_people_done),
                        color = if (can_submit) colors.accent_blue else colors.text_muted,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = AsterSpacing.lg, vertical = AsterSpacing.xs),
            horizontalArrangement = Arrangement.spacedBy(AsterSpacing.sm),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            existing.forEachIndexed { index, address ->
                val label = existing_names.getOrNull(index)?.takeIf { it.isNotBlank() } ?: format_address(context, address)
                people_chip(label = label, removable = false, on_remove = {})
            }
            added_addresses.forEach { address ->
                val label = added_names.value[address]?.takeIf { it.isNotBlank() } ?: format_address(context, address)
                AnimatedVisibility(
                    visible = true,
                    enter = if (reduce_motion) fadeIn(snap()) else fadeIn(AsterSpring.fast_effects()) + scaleIn(AsterSpring.fast_spatial(), initialScale = 0.8f),
                    exit = if (reduce_motion) fadeOut(snap()) else fadeOut(AsterSpring.fast_effects()) + scaleOut(AsterSpring.fast_spatial()),
                ) {
                    people_chip(
                        label = label,
                        removable = true,
                        remove_label = resources.getString(R.string.new_conversation_remove, label),
                        on_remove = { toggle(address, label) },
                    )
                }
            }
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = AsterSpacing.lg, vertical = AsterSpacing.sm)
                .border(1.dp, colors.hairline, SquircleShape(24.dp))
                .padding(horizontal = AsterSpacing.lg, vertical = 14.dp),
        ) {
            val hint = resources.getString(R.string.new_conversation_hint)
            if (query.isEmpty()) {
                Text(hint, color = colors.text_muted, fontSize = 16.sp, modifier = Modifier.clearAndSetSemantics { })
            }
            BasicTextField(
                value = query,
                onValueChange = { query = it },
                singleLine = true,
                textStyle = TextStyle(color = colors.text_primary, fontSize = 16.sp),
                cursorBrush = SolidColor(colors.accent_blue),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text, imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { typed?.let { toggle(it, "") } }),
                modifier = Modifier
                    .fillMaxWidth()
                    .focusRequester(focus)
                    .semantics { contentDescription = hint },
            )
        }
        LazyColumn(modifier = Modifier.fillMaxWidth().weight(1f)) {
            if (typed != null && add_people_key(typed) !in existing_keys && add_people_key(typed) !in added_keys) {
                item(key = "typed") {
                    people_row(
                        title = resources.getString(R.string.add_people_add_typed, format_address(context, typed)),
                        subtitle = null,
                        photo_uri = null,
                        avatar_key = typed,
                        state = people_row_state.add,
                        on_click = { toggle(typed, "") },
                    )
                }
            }
            if (!allowed) {
                item(key = "permission") {
                    people_permission_row(
                        title = resources.getString(R.string.contact_allow_access),
                        body = resources.getString(R.string.new_conversation_permission_body),
                    ) {
                        if (!permission_pending) {
                            permission_pending = true
                            request_contacts.launch(Manifest.permission.READ_CONTACTS)
                        }
                    }
                }
            } else if (directory == null) {
                item(key = "loading") {
                    Box(Modifier.fillMaxWidth().padding(AsterSpacing.xxl), contentAlignment = Alignment.Center) {
                        AsterSpinner(size = aster_spinner_size.medium, color = colors.accent_blue)
                    }
                }
            } else if (candidates.isEmpty() && typed == null) {
                item(key = "empty") {
                    Text(
                        text = resources.getString(R.string.new_conversation_no_matches),
                        color = colors.text_tertiary,
                        fontSize = 14.sp,
                        modifier = Modifier.fillMaxWidth().padding(horizontal = AsterSpacing.xxl, vertical = AsterSpacing.xl),
                    )
                }
            }
            items(candidates, key = { "c_${it.address}_${it.name}" }, contentType = { "candidate" }) { candidate ->
                val key = add_people_key(candidate.address)
                val state = when (key) {
                    in existing_keys -> people_row_state.member
                    in added_keys -> people_row_state.picked
                    else -> people_row_state.add
                }
                people_row(
                    title = candidate.name,
                    subtitle = candidate.detail.takeIf { it.isNotBlank() },
                    photo_uri = candidate.photo_uri,
                    avatar_key = candidate.address,
                    state = state,
                    on_click = { toggle(candidate.address, candidate.name) },
                )
            }
        }
    }
}

private enum class people_row_state { add, picked, member }

@Composable
private fun people_chip(label: String, removable: Boolean, remove_label: String = "", on_remove: () -> Unit) {
    val colors = AsterMaterial.colors
    Row(
        modifier = Modifier
            .heightIn(min = 36.dp)
            .border(1.dp, colors.hairline, SquircleShape(18.dp))
            .padding(start = AsterSpacing.md, end = if (removable) 0.dp else AsterSpacing.md),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            color = if (removable) colors.text_primary else colors.text_secondary,
            fontSize = 14.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(vertical = AsterSpacing.xs),
        )
        if (removable) {
            AsterIconButton(
                icon = TablerIcons.X,
                content_description = remove_label,
                onClick = on_remove,
                tint = colors.text_tertiary,
                icon_size = 16,
            )
        }
    }
}

@Composable
private fun people_row(
    title: String,
    subtitle: String?,
    photo_uri: String?,
    avatar_key: String,
    state: people_row_state,
    on_click: () -> Unit,
) {
    val colors = AsterMaterial.colors
    val resources = LocalResources.current
    val state_label = when (state) {
        people_row_state.add -> ""
        people_row_state.picked -> resources.getString(R.string.add_people_selected)
        people_row_state.member -> resources.getString(R.string.add_people_already_member)
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = if (subtitle != null) 72.dp else 56.dp)
            .clickable(enabled = state != people_row_state.member, role = Role.Checkbox, onClick = on_click)
            .semantics { if (state_label.isNotEmpty()) stateDescription = state_label }
            .padding(horizontal = AsterSpacing.xxl, vertical = AsterSpacing.sm),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ContactAvatar(title = title, key = avatar_key, size = 40.dp, photo_uri = photo_uri)
        Spacer(Modifier.width(AsterSpacing.lg))
        Column(Modifier.weight(1f)) {
            Text(
                text = title,
                color = if (state == people_row_state.member) colors.text_muted else colors.text_primary,
                fontSize = 16.sp,
                lineHeight = 22.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            val second = if (state == people_row_state.member) resources.getString(R.string.add_people_already_member) else subtitle
            if (second != null) {
                Text(text = second, color = colors.text_tertiary, fontSize = 13.sp, lineHeight = 18.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        when (state) {
            people_row_state.picked -> Icon(TablerIcons.Check, contentDescription = null, tint = colors.accent_blue, modifier = Modifier.size(22.dp))
            people_row_state.add -> Icon(TablerIcons.UserPlus, contentDescription = null, tint = colors.text_tertiary, modifier = Modifier.size(22.dp))
            people_row_state.member -> Unit
        }
    }
}

@Composable
private fun people_permission_row(title: String, body: String, on_click: () -> Unit) {
    val colors = AsterMaterial.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(role = Role.Button, onClick = on_click)
            .padding(horizontal = AsterSpacing.xxl, vertical = AsterSpacing.md),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(TablerIcons.Lock, contentDescription = null, tint = colors.text_secondary, modifier = Modifier.size(22.dp))
        Spacer(Modifier.width(AsterSpacing.xl))
        Column(Modifier.weight(1f)) {
            Text(text = title, color = colors.accent_blue, fontSize = 16.sp, lineHeight = 22.sp)
            Text(text = body, color = colors.text_tertiary, fontSize = 13.sp, lineHeight = 18.sp)
        }
    }
}
