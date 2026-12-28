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
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import compose.icons.TablerIcons
import compose.icons.tablericons.ArrowLeft
import compose.icons.tablericons.Ban
import compose.icons.tablericons.Bell
import compose.icons.tablericons.BellOff
import compose.icons.tablericons.Copy
import compose.icons.tablericons.Flag
import compose.icons.tablericons.Lock
import compose.icons.tablericons.Phone
import compose.icons.tablericons.Pin
import compose.icons.tablericons.Search
import compose.icons.tablericons.Settings
import compose.icons.tablericons.Share
import compose.icons.tablericons.ShieldCheck
import compose.icons.tablericons.Trash
import compose.icons.tablericons.User
import compose.icons.tablericons.UserPlus
import compose.icons.tablericons.Video
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.astermail.android.design.AsterMaterial
import org.astermail.android.design.AsterSpacing
import org.astermail.android.design.AsterSpring
import org.astermail.android.design.SquircleShape
import org.astermail.android.design.aster_reduce_motion
import org.astermail.android.design.components.AsterAlertDialog
import org.astermail.android.design.components.AsterIconButton
import org.astermail.android.design.components.AsterSwitch
import org.astermail.android.design.components.DialogConfirmStyle
import org.astermail.android.design.components.remember_press_scale
import org.astermail.messages.sms.R
import org.astermail.messages.sms.SmsGraph
import org.astermail.messages.sms.contacts.add_contact_intent
import org.astermail.messages.sms.contacts.can_call
import org.astermail.messages.sms.contacts.can_video_call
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
import org.astermail.messages.sms.contacts.share_address_intent
import org.astermail.messages.sms.contacts.share_contact_intent
import org.astermail.messages.sms.contacts.video_call_intent
import org.astermail.messages.sms.channel.remember_aster_channel_state
import org.astermail.messages.sms.data.delete_thread_now
import org.astermail.messages.sms.model.Conversation
import org.astermail.messages.sms.model.ThreadPrefs
import org.astermail.messages.sms.notify.MuteDuration
import org.astermail.messages.sms.notify.ThreadMute
import org.astermail.messages.sms.send.SendResult
import org.astermail.messages.sms.settings.LocalPrefs
import org.astermail.messages.sms.spam.SpamReporter
import org.astermail.messages.sms.spam.SpamTargets
import org.astermail.messages.sms.ui.components.ContactAvatar
import org.astermail.messages.sms.ui.components.is_business_sender
import org.astermail.messages.sms.ui.components.thread_report_spam_dialog
import org.astermail.android.design.hairline

class conversation_details_view_model(private val graph: SmsGraph, private val thread_id: Long) : ViewModel() {
    private val reporting = AtomicBoolean(false)
    private val deleting = AtomicBoolean(false)

    val conversation: StateFlow<Conversation?> = graph.conversations.conversations
        .map { list -> list.firstOrNull { it.thread_id == thread_id } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(30_000), null)

    val fallback_title: StateFlow<String> = flow {
        emit(if (thread_id > 0) withContext(Dispatchers.IO) { graph.repository.thread_title(thread_id) } else "")
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(30_000), "")

    val recipients: StateFlow<List<String>> = flow {
        emit(if (thread_id > 0) withContext(Dispatchers.IO) { graph.repository.thread_members(thread_id) } else emptyList())
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(30_000), emptyList())

    val prefs: StateFlow<ThreadPrefs?> = graph.thread_prefs.flow(thread_id)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(30_000), null)

    val blocked: StateFlow<Boolean> = combine(graph.blocks.flow(), recipients) { blocked_list, targets ->
        targets.any { target -> blocked_list.any { graph.blocks.matches(it.address, target) } }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(30_000), false)

    fun set_pinned(pinned: Boolean) {
        if (thread_id <= 0) return
        graph.scope.launch { graph.thread_prefs.set_pinned(thread_id, pinned) }
    }

    fun set_muted(muted: Boolean) {
        if (thread_id <= 0) return
        graph.scope.launch {
            if (muted) ThreadMute.set(graph.app_context, thread_id, MuteDuration.always) else ThreadMute.clear(graph.app_context, thread_id)
        }
    }

    fun set_blocked(blocked: Boolean) {
        val targets = recipients.value
        if (targets.isEmpty()) return
        if (blocked) block(targets) else unblock(targets)
    }

    fun block(targets: List<String>) {
        graph.scope.launch {
            targets.forEach { graph.blocks.block(it) }
            graph.conversations.refresh()
        }
    }

    private fun unblock(targets: List<String>) {
        graph.scope.launch {
            targets.forEach { graph.blocks.unblock(it) }
            graph.conversations.refresh()
        }
    }

    fun find_block_targets(on_ready: (List<String>) -> Unit) {
        val members = recipients.value
        if (members.isEmpty()) return
        viewModelScope.launch {
            on_ready(withContext(Dispatchers.IO) { SpamTargets.block_targets(members) { graph.contacts.lookup(it) != null } })
        }
    }

    fun report_spam(send_to_carrier: Boolean, on_result: (Int) -> Unit) {
        if (thread_id <= 0 || !reporting.compareAndSet(false, true)) return
        viewModelScope.launch {
            try {
                val target = graph.conversations.thread_messages(thread_id).first { it.loaded }.messages.lastOrNull { !it.is_outgoing }
                val addresses = SpamTargets.report_targets(recipients.value, target?.address)
                addresses.forEach { graph.blocks.block(it, SpamReporter.reason_reported) }
                val carrier_result = if (addresses.isNotEmpty() && send_to_carrier && target != null) graph.spam.report_7726(target) else null
                graph.conversations.refresh()
                on_result(report_spam_message(addresses, carrier_result))
            } finally {
                reporting.set(false)
            }
        }
    }

    fun delete_thread(on_failed: () -> Unit, on_done: () -> Unit) {
        if (!deleting.compareAndSet(false, true)) return
        viewModelScope.launch {
            val deleted = graph.delete_thread_now(thread_id)
            graph.conversations.refresh()
            if (deleted) {
                on_done()
            } else {
                deleting.set(false)
                on_failed()
            }
        }
    }

    fun refresh_contacts() {
        graph.contacts.invalidate()
    }
}

internal fun report_spam_message(addresses: List<String>, carrier_result: SendResult?): Int = when {
    addresses.isEmpty() -> R.string.report_spam_no_sender
    carrier_result == null -> R.string.report_spam_done
    carrier_result is SendResult.Queued -> R.string.report_spam_done_carrier
    else -> R.string.report_spam_carrier_failed
}

private val details_bar_height = 56.dp
private val details_avatar_size = 96.dp
private val details_row_height = 56.dp
private val details_two_line_height = 72.dp
private val details_member_avatar = 40.dp
private val details_icon_size = 22.dp
private val details_action_icon = 24.dp
private val details_action_shape = SquircleShape(14.dp)
private val details_row_padding = AsterSpacing.xxl
private const val details_action_pressed_scale = 0.92f
private const val details_title_max_names = 4
private const val details_block_max_names = 8
private const val details_launch_debounce_ms = 600L

private class details_member(val address: String, val title: String, val subtitle: String?, val details: contact_details?)

@Composable
fun ConversationDetailsScreen(
    graph: SmsGraph,
    thread_id: Long,
    on_back: () -> Unit,
    on_search: () -> Unit,
    on_deleted: () -> Unit,
    on_open_settings: () -> Unit,
) {
    val colors = AsterMaterial.colors
    val context = LocalContext.current
    val resources = LocalResources.current
    val haptics = LocalHapticFeedback.current
    val reduce_motion = aster_reduce_motion()
    val vm: conversation_details_view_model = viewModel(
        key = "details_$thread_id",
        factory = viewModelFactory { initializer { conversation_details_view_model(graph, thread_id) } },
    )
    val conversation by vm.conversation.collectAsStateWithLifecycle()
    val fallback_title by vm.fallback_title.collectAsStateWithLifecycle()
    val recipients by vm.recipients.collectAsStateWithLifecycle()
    val prefs by vm.prefs.collectAsStateWithLifecycle()
    val blocked by vm.blocked.collectAsStateWithLifecycle()
    val all_conversations by graph.conversations.conversations.collectAsStateWithLifecycle()
    val channel_state = remember_aster_channel_state()
    val other_pinned = remember(all_conversations, channel_state.pinned, thread_id) {
        all_conversations.count { it.pinned && it.thread_id != thread_id } + if (channel_state.pinned) 1 else 0
    }
    fun request_pin(target: Boolean) {
        if (target && other_pinned >= max_pinned) {
            app_toast.show(context, resources.getString(R.string.inbox_pin_limit, max_pinned))
            return
        }
        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        vm.set_pinned(target)
    }
    val role by graph.role.state.collectAsStateWithLifecycle()
    val can_modify = role.is_default
    val is_group = recipients.size > 1 || conversation?.is_group == true
    val address = recipients.firstOrNull().orEmpty()
    val single = recipients.size == 1
    val raw_title = conversation?.title?.takeIf { it.isNotBlank() } ?: fallback_title
    val member_names = conversation?.member_names.orEmpty()
    val avatar_key = address.ifBlank { raw_title }

    var permission_epoch by remember { mutableIntStateOf(0) }
    var permission_pending by rememberSaveable { mutableStateOf(false) }
    val contacts_allowed = remember(permission_epoch) { has_contacts_permission(context) }
    val request_contacts = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        permission_pending = false
        if (granted) {
            permission_epoch++
            vm.refresh_contacts()
        } else {
            toast(context, resources.getString(R.string.details_contacts_denied))
        }
    }
    val lookups by produceState(initialValue = emptyList<contact_details?>(), recipients, contacts_allowed) {
        value = if (contacts_allowed && recipients.isNotEmpty()) {
            withContext(Dispatchers.IO) { recipients.map { lookup_contact(context, it) } }
        } else {
            emptyList()
        }
    }
    val hide_numbers = local_hide_contact_numbers.current
    val members = remember(recipients, member_names, lookups, hide_numbers) {
        recipients.mapIndexed { index, recipient -> details_member_for(context, recipient, member_names.getOrNull(index), lookups.getOrNull(index), hide_numbers) }
    }
    val contact = if (single) lookups.firstOrNull() else null
    val formatted_address = remember(address) { if (address.isBlank()) "" else format_address(context, address) }
    val display_name = when {
        is_group -> members.map { it.title }.filter { it.isNotBlank() }.take(details_title_max_names).joinToString(", ").ifBlank { raw_title }
        contact != null -> contact.display_name
        members.isNotEmpty() -> members.first().title
        else -> raw_title
    }
    val subtitle = when {
        is_group -> resources.getQuantityString(R.plurals.contact_group_members, recipients.size, recipients.size)
        contact != null && !hide_numbers && formatted_address.isNotBlank() && formatted_address != contact.display_name -> formatted_address
        else -> ""
    }
    val business = remember(raw_title, avatar_key) { is_business_sender(raw_title, avatar_key) }
    val can_place_call = remember(address, single) { single && can_call(context, address) }
    val can_place_video = remember(address, single) { single && can_video_call(context, address) }
    val can_share_vcard = remember(contact) { contact?.let { resolves(context, share_contact_intent(it)) } ?: false }
    val can_share_text = remember(address, single) { single && address.isNotBlank() && resolves(context, share_address_intent(null, address)) }
    val can_open_contact = remember(contact) { contact?.let { resolves(context, open_contact_intent(it)) } ?: false }
    val can_add_contact = remember(address, single) { single && address.isNotBlank() && resolves(context, add_contact_intent(address)) }

    var show_delete by rememberSaveable { mutableStateOf(false) }
    var show_report by rememberSaveable { mutableStateOf(false) }
    var block_targets by remember { mutableStateOf(emptyList<String>()) }
    var last_launch by remember { mutableStateOf(0L) }
    val run = { intent: Intent, chooser: Boolean ->
        val now = android.os.SystemClock.elapsedRealtime()
        if (now - last_launch >= details_launch_debounce_ms) {
            last_launch = now
            if (!launch(context, intent, chooser)) toast(context, resources.getString(R.string.contact_open_failed))
        }
    }
    BackHandler { on_back() }

    val scroll = rememberScrollState()
    val density = LocalDensity.current
    val hero_threshold = with(density) { (details_avatar_size + AsterSpacing.xl + 30.dp).roundToPx() }
    val collapsed by remember(hero_threshold) { derivedStateOf { scroll.value > hero_threshold } }
    val scrolled by remember { derivedStateOf { scroll.value > 0 } }
    val title_alpha by animateFloatAsState(
        targetValue = if (collapsed) 1f else 0f,
        animationSpec = if (reduce_motion) snap() else AsterSpring.effects(),
        label = "details_title",
    )
    val divider_alpha by animateFloatAsState(
        targetValue = if (scrolled) 1f else 0f,
        animationSpec = if (reduce_motion) snap() else AsterSpring.effects(),
        label = "details_divider",
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.bg_primary)
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal)),
    ) {
        Box(modifier = Modifier.fillMaxWidth().height(details_bar_height)) {
            Row(
                modifier = Modifier.fillMaxSize().padding(start = AsterSpacing.xs, end = AsterSpacing.lg),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                AsterIconButton(
                    icon = TablerIcons.ArrowLeft,
                    content_description = resources.getString(R.string.action_back),
                    onClick = { on_back() },
                    tint = colors.text_primary,
                    icon_size = 24,
                    auto_mirror = true,
                )
                Text(
                    text = display_name,
                    color = colors.text_primary,
                    fontSize = 17.sp,
                    lineHeight = 22.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .weight(1f)
                        .padding(start = AsterSpacing.xs)
                        .graphicsLayer { alpha = title_alpha },
                )
            }
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .height(1.dp)
                    .graphicsLayer { alpha = divider_alpha }
                    .background(colors.hairline),
            )
        }
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(scroll)
                .padding(bottom = AsterSpacing.xxl),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = details_row_padding)
                    .padding(top = AsterSpacing.sm),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                ContactAvatar(
                    title = display_name,
                    key = avatar_key,
                    size = details_avatar_size,
                    photo_uri = conversation?.photo_uri ?: contact?.photo_uri,
                    is_group = is_group,
                    member_names = member_names,
                )
                Spacer(Modifier.height(AsterSpacing.lg))
                Text(
                    text = display_name,
                    color = colors.text_primary,
                    fontSize = 24.sp,
                    lineHeight = 30.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.semantics { heading() },
                )
                if (subtitle.isNotBlank()) {
                    Spacer(Modifier.height(AsterSpacing.xs))
                    Text(
                        text = subtitle,
                        color = colors.text_tertiary,
                        fontSize = 15.sp,
                        lineHeight = 20.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center,
                    )
                }
            }
            Spacer(Modifier.height(AsterSpacing.xl))
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = AsterSpacing.lg),
                horizontalArrangement = Arrangement.spacedBy(AsterSpacing.xs),
            ) {
                if (can_place_call) {
                    details_action(
                        icon = TablerIcons.Phone,
                        label = resources.getString(R.string.thread_call),
                        content_description = resources.getString(R.string.contact_call_name, display_name),
                        modifier = Modifier.weight(1f),
                    ) { run(dial_intent(address), false) }
                }
                if (can_place_video) {
                    details_action(
                        icon = TablerIcons.Video,
                        label = resources.getString(R.string.contact_video),
                        content_description = resources.getString(R.string.contact_video_call_name, display_name),
                        modifier = Modifier.weight(1f),
                    ) { run(video_call_intent(address), false) }
                }
                if (can_share_vcard || can_share_text) {
                    details_action(
                        icon = TablerIcons.Share,
                        label = resources.getString(R.string.contact_share),
                        content_description = resources.getString(R.string.contact_share_contact),
                        modifier = Modifier.weight(1f),
                    ) {
                        val intent = contact?.takeIf { can_share_vcard }?.let { share_contact_intent(it) } ?: share_address_intent(display_name, address)
                        run(intent, true)
                    }
                }
                details_action(
                    icon = TablerIcons.Search,
                    label = resources.getString(R.string.thread_search),
                    content_description = resources.getString(R.string.details_search_description),
                    modifier = Modifier.weight(1f),
                ) { on_search() }
            }
            Spacer(Modifier.height(AsterSpacing.lg))
            if (is_group && members.isNotEmpty()) {
                details_section_label(resources.getQuantityString(R.plurals.contact_group_members, members.size, members.size))
                members.forEach { member -> details_member_row(member = member, run = run) }
                details_section_break()
            }
            if (!contacts_allowed) {
                details_row(
                    icon = TablerIcons.Lock,
                    label = resources.getString(R.string.contact_allow_access),
                    subtitle = resources.getString(R.string.contact_allow_access_body),
                ) {
                    if (!permission_pending) {
                        permission_pending = true
                        request_contacts.launch(Manifest.permission.READ_CONTACTS)
                    }
                }
            }
            if (single) {
                val saved = contact
                if (can_open_contact && saved != null) {
                    details_row(icon = TablerIcons.User, label = resources.getString(R.string.contact_open)) { run(open_contact_intent(saved), false) }
                } else if (contacts_allowed && contact == null && can_add_contact) {
                    details_row(icon = TablerIcons.UserPlus, label = resources.getString(R.string.contact_add)) { run(add_contact_intent(address), false) }
                }
                if (address.isNotBlank()) {
                    details_row(
                        icon = TablerIcons.Copy,
                        label = resources.getString(if (address.contains('@')) R.string.contact_copy_address else R.string.contact_copy_number),
                    ) {
                        if (copy_to_clipboard(context, address) && Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
                            toast(context, resources.getString(R.string.contact_number_copied))
                        }
                    }
                }
                details_section_break()
            }
            val muted = prefs?.muted ?: conversation?.muted ?: false
            val pinned = prefs?.pinned ?: conversation?.pinned ?: false
            details_row(
                icon = if (muted) TablerIcons.BellOff else TablerIcons.Bell,
                label = resources.getString(R.string.contact_notifications),
                subtitle = resources.getString(if (muted) R.string.contact_notifications_muted else R.string.contact_notifications_on),
                enabled = can_modify,
                trailing = {
                    AsterSwitch(
                        checked = !muted,
                        onCheckedChange = {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            vm.set_muted(!it)
                        },
                        enabled = can_modify,
                    )
                },
            ) {
                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                vm.set_muted(!muted)
            }
            details_row(
                icon = TablerIcons.Pin,
                label = resources.getString(R.string.details_pin),
                enabled = can_modify,
                trailing = {
                    AsterSwitch(
                        checked = pinned,
                        onCheckedChange = { request_pin(it) },
                        enabled = can_modify,
                    )
                },
            ) {
                request_pin(!pinned)
            }
            details_row(icon = TablerIcons.Settings, label = resources.getString(R.string.details_message_settings)) { on_open_settings() }
            details_section_break()
            if (business || (single && contact == null) || is_group) {
                details_row(
                    icon = TablerIcons.Flag,
                    label = resources.getString(R.string.spam_report),
                    enabled = can_modify && recipients.isNotEmpty(),
                    destructive = true,
                ) { show_report = true }
            }
            details_row(
                icon = if (blocked) TablerIcons.ShieldCheck else TablerIcons.Ban,
                label = resources.getString(if (blocked) R.string.spam_unblock else R.string.spam_block),
                enabled = can_modify && recipients.isNotEmpty(),
                destructive = !blocked,
            ) {
                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                if (!blocked && recipients.size > 1) vm.find_block_targets { block_targets = it } else vm.set_blocked(!blocked)
            }
            details_row(
                icon = TablerIcons.Trash,
                label = resources.getString(R.string.details_delete_conversation),
                enabled = can_modify,
                destructive = true,
            ) { show_delete = true }
        }
    }

    if (show_delete) {
        AsterAlertDialog(
            on_dismiss = { show_delete = false },
            title = resources.getString(R.string.thread_delete_confirm_title),
            message = resources.getString(
                if (LocalPrefs.recycle_bin_enabled(context)) R.string.ui_delete_threads_body_recycle else R.string.thread_delete_confirm_body,
            ),
            confirm_label = resources.getString(R.string.action_delete),
            cancel_label = resources.getString(R.string.action_cancel),
            confirm_style = DialogConfirmStyle.destructive,
            on_confirm = {
                show_delete = false
                vm.delete_thread(
                    on_failed = { toast(context, resources.getString(R.string.ui_delete_conversation_failed)) },
                    on_done = on_deleted,
                )
            },
        )
    }
    if (block_targets.isNotEmpty()) {
        val targets = block_targets
        AsterAlertDialog(
            on_dismiss = { block_targets = emptyList() },
            title = resources.getQuantityString(R.plurals.details_block_group_title, targets.size, targets.size),
            message = resources.getString(
                R.string.details_block_group_body,
                targets.joinToString(", ", limit = details_block_max_names) { target ->
                    val shown = if (hide_numbers) members.getOrNull(recipients.indexOf(target))?.title else null
                    shown ?: format_address(context, target).ifBlank { target }
                },
            ),
            confirm_label = resources.getString(R.string.spam_block),
            cancel_label = resources.getString(R.string.action_cancel),
            confirm_style = DialogConfirmStyle.destructive,
            on_confirm = {
                block_targets = emptyList()
                vm.block(targets)
            },
        )
    }
    if (show_report) {
        thread_report_spam_dialog(
            on_dismiss = { show_report = false },
            on_confirm = { send_to_carrier ->
                show_report = false
                vm.report_spam(send_to_carrier) { message ->
                    toast(context, resources.getString(message))
                }
            },
        )
    }
}

private fun toast(context: Context, text: String) {
    app_toast.show(context, text)
}

private fun details_member_for(context: Context, recipient: String, stored_name: String?, details: contact_details?, hide: Boolean): details_member {
    val formatted = format_address(context, recipient).ifBlank { recipient }
    val name = details?.display_name?.takeIf { it.isNotBlank() }
        ?: stored_name?.takeIf { it.isNotBlank() && !looks_like_number(it) && it != recipient }
    return if (name != null && name != formatted) {
        details_member(recipient, name, formatted.takeUnless { hides_number(hide, name) }, details)
    } else {
        details_member(recipient, formatted, null, details)
    }
}

private fun looks_like_number(text: String): Boolean {
    val trimmed = text.trim()
    return trimmed.isNotEmpty() && trimmed.any { it.isDigit() } && trimmed.all { it.isDigit() || it in "+-()./ " }
}

@Composable
private fun details_action(
    icon: ImageVector,
    label: String,
    content_description: String,
    modifier: Modifier = Modifier,
    on_click: () -> Unit,
) {
    val colors = AsterMaterial.colors
    val reduce_motion = aster_reduce_motion()
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by remember_press_scale(interaction, details_action_pressed_scale)
    val press_fill by animateFloatAsState(
        targetValue = if (pressed) 1f else 0f,
        animationSpec = if (reduce_motion) snap() else AsterSpring.fast_effects(),
        label = "details_action_press",
    )
    Column(
        modifier = modifier
            .heightIn(min = 64.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(details_action_shape)
            .background(colors.bg_hover.copy(alpha = colors.bg_hover.alpha * press_fill))
            .clickable(role = Role.Button, onClick = on_click, interactionSource = interaction, indication = null)
            .semantics { this.contentDescription = content_description }
            .padding(vertical = AsterSpacing.sm),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(imageVector = icon, contentDescription = null, tint = colors.text_primary, modifier = Modifier.size(details_action_icon))
        Spacer(Modifier.height(6.dp))
        Text(
            text = label,
            color = colors.text_primary,
            fontSize = 13.sp,
            lineHeight = 18.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun details_section_label(text: String) {
    Text(
        text = text,
        color = AsterMaterial.colors.text_tertiary,
        fontSize = 13.sp,
        lineHeight = 18.sp,
        fontWeight = FontWeight.Medium,
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = details_row_padding, end = details_row_padding, top = AsterSpacing.sm, bottom = AsterSpacing.xs)
            .semantics { heading() },
    )
}

@Composable
private fun details_section_break() {
    Spacer(Modifier.height(AsterSpacing.sm))
    Box(
        modifier = Modifier
            .padding(horizontal = details_row_padding)
            .fillMaxWidth()
            .height(1.dp)
            .background(AsterMaterial.colors.hairline),
    )
    Spacer(Modifier.height(AsterSpacing.sm))
}

@Composable
private fun details_member_row(member: details_member, run: (Intent, Boolean) -> Unit) {
    val colors = AsterMaterial.colors
    val context = LocalContext.current
    val resources = LocalResources.current
    val details = member.details
    val open_intent = remember(details) { details?.let { open_contact_intent(it) }?.takeIf { resolves(context, it) } }
    val add_intent = remember(member.address, details) {
        if (details == null && has_contacts_permission(context)) add_contact_intent(member.address).takeIf { resolves(context, it) } else null
    }
    val callable = remember(member.address) { can_call(context, member.address) }
    val target = open_intent ?: add_intent
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = if (member.subtitle != null) details_two_line_height else details_row_height)
            .then(if (target != null) Modifier.clickable(role = Role.Button, onClick = { run(target, false) }) else Modifier)
            .padding(start = details_row_padding, end = AsterSpacing.sm),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ContactAvatar(title = member.title, key = member.address, size = details_member_avatar, photo_uri = details?.photo_uri)
        Spacer(Modifier.width(AsterSpacing.lg))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = member.title,
                color = colors.text_primary,
                fontSize = 16.sp,
                lineHeight = 22.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (member.subtitle != null) {
                Text(
                    text = member.subtitle,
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
                content_description = resources.getString(R.string.contact_call_name, member.title),
                onClick = { run(dial_intent(member.address), false) },
                tint = colors.text_secondary,
            )
        }
    }
}

@Composable
private fun details_row(
    icon: ImageVector,
    label: String,
    subtitle: String? = null,
    enabled: Boolean = true,
    destructive: Boolean = false,
    trailing: (@Composable () -> Unit)? = null,
    on_click: () -> Unit,
) {
    val colors = AsterMaterial.colors
    val text_color = when {
        !enabled -> colors.text_muted
        destructive -> colors.danger
        else -> colors.text_primary
    }
    val icon_color = when {
        !enabled -> colors.text_muted
        destructive -> colors.danger
        else -> colors.text_secondary
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = if (subtitle != null) details_two_line_height else details_row_height)
            .clickable(enabled = enabled, role = Role.Button, onClick = on_click, indication = ripple(), interactionSource = null)
            .padding(horizontal = details_row_padding, vertical = AsterSpacing.sm),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(imageVector = icon, contentDescription = null, tint = icon_color, modifier = Modifier.size(details_icon_size))
        Spacer(Modifier.width(AsterSpacing.xl))
        Column(modifier = Modifier.weight(1f)) {
            Text(text = label, color = text_color, fontSize = 16.sp, lineHeight = 22.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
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
