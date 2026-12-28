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
import org.astermail.android.design.components.app_toast
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import compose.icons.TablerIcons
import compose.icons.tablericons.Ban
import compose.icons.tablericons.Copy
import compose.icons.tablericons.InfoCircle
import compose.icons.tablericons.Lock
import compose.icons.tablericons.MessageCircle
import compose.icons.tablericons.Phone
import compose.icons.tablericons.ShieldCheck
import compose.icons.tablericons.User
import compose.icons.tablericons.UserPlus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.astermail.android.design.AsterMaterial
import org.astermail.android.design.AsterSpacing
import org.astermail.android.design.components.AsterBottomSheet
import org.astermail.android.design.components.AsterIconButton
import org.astermail.messages.sms.R
import org.astermail.messages.sms.contacts.add_contact_intent
import org.astermail.messages.sms.contacts.can_call
import org.astermail.messages.sms.contacts.contact_details
import org.astermail.messages.sms.contacts.copy_to_clipboard
import org.astermail.messages.sms.contacts.dial_intent
import org.astermail.messages.sms.contacts.format_address
import org.astermail.messages.sms.contacts.has_contacts_permission
import org.astermail.messages.sms.contacts.hides_number
import org.astermail.messages.sms.contacts.launch
import org.astermail.messages.sms.contacts.local_hide_contact_numbers
import org.astermail.messages.sms.contacts.lookup_contact
import org.astermail.messages.sms.contacts.open_contact_intent
import org.astermail.messages.sms.contacts.resolves

private val sheet_avatar_size = 72.dp
private val member_avatar_size = 40.dp
private val option_row_height = 52.dp
private val member_row_two_line_height = 64.dp
private val option_icon_size = 20.dp
private val sheet_row_padding = AsterSpacing.xl
private const val group_title_max_names = 4

internal fun looks_like_phone_number(text: String): Boolean {
    val trimmed = text.trim()
    return trimmed.isNotEmpty() && trimmed.any { it.isDigit() } && trimmed.all { it.isDigit() || it in "+-()./ " }
}

@Composable
fun contact_options_sheet(
    title: String,
    recipients: List<String>,
    avatar_key: String,
    is_group: Boolean,
    pinned: Boolean,
    muted: Boolean,
    blocked: Boolean,
    can_modify: Boolean,
    on_dismiss: () -> Unit,
    on_pin: (Boolean) -> Unit,
    on_mute: (Boolean) -> Unit,
    on_block: (Boolean) -> Unit,
    on_delete: () -> Unit,
    on_open_settings: () -> Unit,
    photo_uri: String? = null,
    member_names: List<String> = emptyList(),
    on_message: (() -> Unit)? = null,
    on_search: (() -> Unit)? = null,
    on_report_spam: (() -> Unit)? = null,
    on_contacts_granted: (() -> Unit)? = null,
    on_notice: ((String) -> Unit)? = null,
    on_not_spam: (() -> Unit)? = null,
    on_open_details: (() -> Unit)? = null,
) {
    val colors = AsterMaterial.colors
    val context = LocalContext.current
    val resources = LocalResources.current
    val single = recipients.size == 1 && !is_group
    val address = recipients.firstOrNull().orEmpty()
    var permission_epoch by remember { mutableIntStateOf(0) }
    var acted by remember { mutableStateOf(false) }
    val once = { action: () -> Unit ->
        if (!acted) {
            acted = true
            action()
        }
    }
    val contacts_allowed = remember(permission_epoch) { has_contacts_permission(context) }
    val request_contacts = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) {
            permission_epoch++
            on_contacts_granted?.invoke()
        }
    }
    var contact_resolved by remember(address, contacts_allowed) { mutableStateOf(false) }
    val contact by produceState<contact_details?>(initialValue = null, address, contacts_allowed) {
        value = if (single && contacts_allowed) withContext(Dispatchers.IO) { lookup_contact(context, address) } else null
        contact_resolved = true
    }
    val members by produceState(initialValue = emptyList<contact_details?>(), recipients, contacts_allowed) {
        value = if (!single && contacts_allowed) {
            withContext(Dispatchers.IO) { recipients.map { lookup_contact(context, it) } }
        } else {
            emptyList()
        }
    }
    val can_dial = remember(address, single) { single && can_call(context, address) }
    val can_open = remember(contact) { contact?.let { resolves(context, open_contact_intent(it)) } ?: false }
    val can_add = remember(address, single) { single && address.isNotBlank() && resolves(context, add_contact_intent(address)) }
    val formatted_address = remember(address) { format_address(context, address) }
    val hide_numbers = local_hide_contact_numbers.current
    val member_labels = remember(recipients, member_names, members, hide_numbers) {
        recipients.mapIndexed { index, recipient -> member_label(context, recipient, member_names.getOrNull(index), members.getOrNull(index), hide_numbers) }
    }
    val display_name = when {
        !single && recipients.isNotEmpty() -> group_title(member_labels.map { it.title }, title)
        contact != null -> contact?.display_name.orEmpty()
        looks_like_phone_number(title) && formatted_address.isNotBlank() -> formatted_address
        else -> title
    }
    val display_photo = photo_uri ?: contact?.photo_uri
    val subtitle = when {
        !single -> resources.getQuantityString(R.plurals.contact_group_members, recipients.size, recipients.size)
        hide_numbers && (!contact_resolved || contact != null) -> ""
        formatted_address.isNotBlank() && display_name != address && display_name != formatted_address -> formatted_address
        else -> ""
    }
    val run = { intent: Intent ->
        once {
            on_dismiss()
            if (!launch(context, intent, false)) on_notice?.invoke(resources.getString(R.string.contact_open_failed))
        }
    }

    AsterBottomSheet(on_dismiss = on_dismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(bottom = AsterSpacing.sm),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = sheet_row_padding),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                ContactAvatar(
                    title = display_name,
                    key = avatar_key,
                    size = sheet_avatar_size,
                    photo_uri = display_photo,
                    is_group = is_group,
                    member_names = member_names,
                )
                Spacer(Modifier.height(AsterSpacing.md))
                Text(
                    text = display_name,
                    color = colors.text_primary,
                    fontSize = 18.sp,
                    lineHeight = 24.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center,
                )
                if (subtitle.isNotBlank()) {
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = subtitle,
                        color = colors.text_tertiary,
                        fontSize = 14.sp,
                        lineHeight = 20.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center,
                    )
                }
            }
            Spacer(Modifier.height(AsterSpacing.lg))
            if (!single && recipients.isNotEmpty()) {
                member_list(
                    recipients = recipients,
                    labels = member_labels,
                    members = members,
                    run = run,
                )
                Spacer(Modifier.height(AsterSpacing.sm))
            }
            if (can_dial) {
                option_row(icon = TablerIcons.Phone, label = resources.getString(R.string.thread_call)) {
                    run(dial_intent(address))
                }
            }
            if (on_message != null) {
                option_row(icon = TablerIcons.MessageCircle, label = resources.getString(R.string.contact_message)) {
                    once {
                        on_dismiss()
                        on_message()
                    }
                }
            }
            if (on_open_details != null && on_message == null) {
                option_row(icon = TablerIcons.InfoCircle, label = resources.getString(R.string.thread_details)) {
                    once {
                        on_dismiss()
                        on_open_details()
                    }
                }
            }
            val saved = contact
            when {
                single && !contacts_allowed -> option_row(icon = TablerIcons.Lock, label = resources.getString(R.string.contact_allow_access)) {
                    request_contacts.launch(Manifest.permission.READ_CONTACTS)
                }
                can_open && saved != null -> option_row(icon = TablerIcons.User, label = resources.getString(R.string.contact_open)) {
                    run(open_contact_intent(saved))
                }
                saved == null && can_add -> option_row(icon = TablerIcons.UserPlus, label = resources.getString(R.string.contact_add)) {
                    run(add_contact_intent(address))
                }
            }
            if (single && address.isNotBlank()) {
                option_row(
                    icon = TablerIcons.Copy,
                    label = resources.getString(if (address.contains('@')) R.string.contact_copy_address else R.string.contact_copy_number),
                ) {
                    once {
                        on_dismiss()
                        if (copy_to_clipboard(context, address)) confirm_copy(context, on_notice)
                    }
                }
            }
            option_row(
                icon = if (blocked) TablerIcons.ShieldCheck else TablerIcons.Ban,
                label = resources.getString(if (blocked) R.string.spam_unblock else R.string.spam_block),
                enabled = can_modify && recipients.isNotEmpty(),
                destructive = !blocked,
            ) {
                once {
                    on_dismiss()
                    on_block(!blocked)
                }
            }
        }
    }
}

private class member_text(val title: String, val subtitle: String?)

private fun member_label(context: Context, recipient: String, stored_name: String?, details: contact_details?, hide: Boolean): member_text {
    val formatted = format_address(context, recipient).ifBlank { recipient }
    val name = details?.display_name?.takeIf { it.isNotBlank() }
        ?: stored_name?.takeIf { it.isNotBlank() && !looks_like_phone_number(it) && it != recipient }
    return if (name != null && name != formatted) member_text(name, formatted.takeUnless { hides_number(hide, name) }) else member_text(formatted, null)
}

private fun group_title(labels: List<String>, fallback: String): String {
    val names = labels.filter { it.isNotBlank() }
    if (names.isEmpty()) return fallback
    return names.take(group_title_max_names).joinToString(", ")
}

@Composable
private fun member_list(
    recipients: List<String>,
    labels: List<member_text>,
    members: List<contact_details?>,
    run: (Intent) -> Unit,
) {
    val colors = AsterMaterial.colors
    val context = LocalContext.current
    val resources = LocalResources.current
    recipients.forEachIndexed { index, recipient ->
        val details = members.getOrNull(index)
        val label = labels.getOrNull(index) ?: member_text(recipient, null)
        val openable = details != null && resolves(context, open_contact_intent(details))
        val addable = details == null && has_contacts_permission(context) && resolves(context, add_contact_intent(recipient))
        val callable = can_call(context, recipient)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = if (label.subtitle != null) member_row_two_line_height else option_row_height)
                .let {
                    when {
                        openable && details != null -> it.clickable(role = Role.Button, onClick = { run(open_contact_intent(details)) })
                        addable -> it.clickable(role = Role.Button, onClick = { run(add_contact_intent(recipient)) })
                        else -> it
                    }
                }
                .padding(start = sheet_row_padding, end = AsterSpacing.sm, top = AsterSpacing.xs, bottom = AsterSpacing.xs),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ContactAvatar(title = label.title, key = recipient, size = member_avatar_size, photo_uri = details?.photo_uri)
            Spacer(Modifier.width(AsterSpacing.lg))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = label.title,
                    color = colors.text_primary,
                    fontSize = 16.sp,
                    lineHeight = 22.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (label.subtitle != null) {
                    Text(
                        text = label.subtitle,
                        color = colors.text_tertiary,
                        fontSize = 13.sp,
                        lineHeight = 18.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            if (callable) {
                AsterIconButton(
                    icon = TablerIcons.Phone,
                    content_description = resources.getString(R.string.contact_call_name, label.title),
                    onClick = { run(dial_intent(recipient)) },
                    tint = colors.text_secondary,
                )
            }
        }
    }
}

@Composable
private fun option_row(
    icon: ImageVector,
    label: String,
    subtitle: String? = null,
    enabled: Boolean = true,
    destructive: Boolean = false,
    trailing: (@Composable () -> Unit)? = null,
    on_click: () -> Unit,
) {
    val colors = AsterMaterial.colors
    val tint = when {
        !enabled -> colors.text_muted
        destructive -> colors.danger
        else -> colors.text_primary
    }
    val icon_tint = when {
        !enabled -> colors.text_muted
        destructive -> colors.danger
        else -> colors.text_secondary
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = option_row_height)
            .clickable(enabled = enabled, role = Role.Button, onClick = on_click, indication = ripple(), interactionSource = null)
            .padding(horizontal = sheet_row_padding, vertical = AsterSpacing.xs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(imageVector = icon, contentDescription = null, tint = icon_tint, modifier = Modifier.size(option_icon_size))
        Spacer(Modifier.width(AsterSpacing.lg))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = label,
                color = tint,
                fontSize = 16.sp,
                lineHeight = 22.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (subtitle != null) {
                Text(
                    text = subtitle,
                    color = colors.text_tertiary,
                    fontSize = 13.sp,
                    lineHeight = 18.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (trailing != null) {
            Spacer(Modifier.width(AsterSpacing.md))
            trailing()
        }
    }
}

private fun confirm_copy(context: Context, on_notice: ((String) -> Unit)?) {
    if (!copy_needs_notice(Build.VERSION.SDK_INT)) return
    val text = context.getString(R.string.contact_number_copied)
    if (on_notice != null) on_notice(text) else app_toast.show(context, text)
}
