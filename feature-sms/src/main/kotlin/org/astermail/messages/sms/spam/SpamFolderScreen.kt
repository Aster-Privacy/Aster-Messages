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

package org.astermail.messages.sms.spam

import android.text.format.DateUtils
import org.astermail.android.design.components.app_toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import compose.icons.TablerIcons
import compose.icons.tablericons.Ban
import compose.icons.tablericons.ShieldCheck
import compose.icons.tablericons.Trash
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.astermail.android.design.AsterDuration
import org.astermail.android.design.AsterEasing
import org.astermail.android.design.AsterSpacing
import org.astermail.android.design.aster_reduce_motion
import org.astermail.android.design.aster_side_insets
import org.astermail.android.design.components.AsterAlertDialog
import org.astermail.android.design.components.AsterBottomSheet
import org.astermail.android.design.components.AsterIconButton
import org.astermail.android.design.components.AsterSheetRow
import org.astermail.android.design.components.AsterTopBar
import org.astermail.android.design.components.DialogConfirmStyle
import org.astermail.android.design.local_aster_colors
import org.astermail.messages.sms.R
import org.astermail.messages.sms.SmsGraph
import org.astermail.messages.sms.contacts.local_hide_contact_numbers
import org.astermail.messages.sms.contacts.shown_label
import org.astermail.messages.sms.model.Conversation
import org.astermail.messages.sms.settings.LocalPrefs
import org.astermail.messages.sms.ui.RoleRefreshOnResume
import org.astermail.messages.sms.ui.components.conversation_card_padding
import org.astermail.messages.sms.ui.components.conversation_row
import org.astermail.messages.sms.ui.components.inbox_avatar_size
import org.astermail.messages.sms.ui.components.inbox_card_color
import org.astermail.messages.sms.ui.components.inbox_card_content_padding
import org.astermail.messages.sms.ui.components.inbox_empty_template
import org.astermail.messages.sms.ui.components.inbox_group_shape
import org.astermail.messages.sms.ui.components.inbox_row_min_height
import org.astermail.messages.sms.ui.components.remember_aster_time_format
import org.astermail.messages.sms.ui.components.select_mode_top_bar
import org.astermail.messages.sms.ui.components.settings_card_item
import org.astermail.messages.sms.ui.components.settings_footnote
import org.astermail.messages.sms.ui.components.settings_panel_row
import org.astermail.messages.sms.ui.components.settings_slice
import org.astermail.messages.sms.ui.components.settings_trailing_text
import org.astermail.messages.sms.ui.components.shift_lightness
import org.astermail.messages.sms.ui.components.swipe_action_row

private const val open_guard_ms = 600L
private const val phase_fade_in_ms = 150
private const val phase_fade_out_ms = 120
private const val motion_enter_ms = 180
private const val motion_exit_ms = 150
private const val item_place_ms = 150
private const val settle_delay_ms = 450L
private const val header_icon_size = 24
private const val skeleton_rows = 5
private val skeleton_title_width = 120.dp
private val skeleton_line_height = 12.dp
private val skeleton_line_gap = 10.dp
private const val skeleton_snippet_fraction = 0.8f
private val list_bottom_clearance = 96.dp
private val bar_height = 56.dp

private val long_set_saver = Saver<Set<Long>, LongArray>(save = { it.toLongArray() }, restore = { it.toSet() })

private enum class spam_phase { loading, empty, ready }

@Composable
fun SpamFolderScreen(
    graph: SmsGraph,
    on_back: () -> Unit,
    on_open_thread: (Long) -> Unit,
    on_open_blocked: () -> Unit,
) {
    val hide_numbers = local_hide_contact_numbers.current
    RoleRefreshOnResume(graph)
    val colors = local_aster_colors.current
    val context = LocalContext.current
    val resources = LocalResources.current
    val app_context = context.applicationContext
    val undo = remember_spam_undo_state(graph.scope)
    val spam_raw by graph.tabs.spam_state.collectAsStateWithLifecycle()
    val role by graph.role.state.collectAsStateWithLifecycle()
    val settings by graph.settings_snapshot.collectAsStateWithLifecycle()
    val blocked_entries by remember(graph) { graph.blocks.flow() }.collectAsStateWithLifecycle(initialValue = null)
    val reduce_motion = aster_reduce_motion()
    val time_format = remember_aster_time_format()
    val list_state = rememberLazyListState()
    var hidden by rememberSaveable(stateSaver = long_set_saver) { mutableStateOf<Set<Long>>(graph.pending_deletes.thread_ids()) }
    var selected by rememberSaveable(stateSaver = long_set_saver) { mutableStateOf(setOf<Long>()) }
    var pending_delete by rememberSaveable(stateSaver = long_set_saver) { mutableStateOf(setOf<Long>()) }
    var show_delete by rememberSaveable { mutableStateOf(false) }
    var sheet_thread by rememberSaveable { mutableStateOf<Long?>(null) }
    var reset_token by remember { mutableIntStateOf(0) }
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var opening by remember { mutableStateOf(false) }
    var settled by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        while (true) {
            val current = System.currentTimeMillis()
            now = current
            delay(DateUtils.MINUTE_IN_MILLIS - (current % DateUtils.MINUTE_IN_MILLIS))
        }
    }

    val visible = remember(spam_raw, hidden) { spam_raw?.filter { it.thread_id !in hidden } }
    val lookup = remember(spam_raw) { spam_raw.orEmpty().associateBy { it.thread_id } }
    val phase = when {
        visible == null -> spam_phase.loading
        visible.isEmpty() -> spam_phase.empty
        else -> spam_phase.ready
    }
    val select_mode = selected.isNotEmpty()

    LaunchedEffect(phase) {
        if (phase == spam_phase.ready && !settled) {
            delay(settle_delay_ms)
            settled = true
        }
    }

    LaunchedEffect(spam_raw) {
        val present = spam_raw?.mapTo(HashSet()) { it.thread_id } ?: return@LaunchedEffect
        if (hidden.isNotEmpty()) {
            val kept = hidden.filterTo(HashSet()) { it in present }
            if (kept.size != hidden.size) hidden = kept
        }
    }

    LaunchedEffect(visible) {
        val rows = visible ?: return@LaunchedEffect
        if (selected.isEmpty()) return@LaunchedEffect
        val present = rows.mapTo(HashSet()) { it.thread_id }
        val kept = selected.filterTo(HashSet()) { it in present }
        if (kept.size != selected.size) selected = kept
    }

    fun exit_select() {
        selected = emptySet()
    }

    BackHandler(enabled = select_mode) { exit_select() }

    fun guarded(action: () -> Unit) {
        if (opening) return
        opening = true
        action()
        graph.scope.launch {
            delay(open_guard_ms)
            opening = false
        }
    }

    fun toggle(id: Long) {
        selected = if (id in selected) selected - id else selected + id
    }

    fun not_spam(ids: Set<Long>) {
        exit_select()
        val targets = ids.mapNotNull { lookup[it] }
        if (targets.isEmpty()) return
        val target_ids = targets.mapTo(HashSet()) { it.thread_id }
        hidden = hidden + target_ids
        val message = resources.getString(R.string.spam_moved_to_inbox)
        graph.scope.launch {
            val current_blocks = graph.blocks.flow().first()
            val addresses = targets
                .flatMap { SpamTargets.release_targets(it.recipients, current_blocks, graph.blocks::matches) }
                .distinct()
            val before = SpamStore.snapshot(app_context)
            val marked = addresses.filter { before.is_marked_spam(it) }.toSet()
            val known = addresses.filter { graph.tabs.is_marked_known(it) }.toSet()
            val blocked_before = graph.blocks.flow().first().filter { entry ->
                addresses.any { graph.blocks.matches(entry.address, it) }
            }
            addresses.forEach {
                graph.blocks.unblock(it)
                graph.tabs.mark_not_spam(app_context, it)
            }
            graph.conversations.refresh_async()
            withContext(Dispatchers.Main) {
                undo.push(message) {
                    addresses.forEach {
                        if (it in marked) SpamStore.mark_spam(app_context, it) else SpamStore.clear_marks(app_context, it)
                        graph.tabs.mark_known(it, it in known)
                    }
                    blocked_before.forEach { graph.blocks.block(it.address, it.reason) }
                    graph.conversations.refresh_async()
                    withContext(Dispatchers.Main) {
                        hidden = hidden - target_ids
                        reset_token++
                    }
                }
            }
        }
    }

    fun unblock(ids: Set<Long>) {
        exit_select()
        val targets = ids.mapNotNull { lookup[it] }.filter { it.blocked }
        if (targets.isEmpty()) return
        val addresses = targets.flatMap { it.recipients }.filter { it.isNotBlank() }.distinct()
        graph.scope.launch {
            val message = if (addresses.size == 1) {
                resources.getString(R.string.spam_unblocked_notice, shown_label(graph.contacts, addresses.first(), hide_numbers))
            } else {
                resources.getQuantityString(R.plurals.spam_unblocked_many, addresses.size, addresses.size)
            }
            val blocked_before = graph.blocks.flow().first().filter { entry ->
                addresses.any { graph.blocks.matches(entry.address, it) }
            }
            addresses.forEach { graph.blocks.unblock(it) }
            graph.conversations.refresh_async()
            withContext(Dispatchers.Main) {
                undo.push(message) {
                    blocked_before.forEach { graph.blocks.block(it.address, it.reason) }
                    graph.conversations.refresh_async()
                }
            }
        }
    }

    fun delete(ids: Set<Long>) {
        if (ids.isEmpty()) return
        exit_select()
        hidden = hidden + ids
        val failed_label = resources.getString(R.string.ui_delete_failed)
        val requested_at = System.currentTimeMillis()
        val staged = graph.stage_thread_deletes(ids, requested_at)
        undo.push(
            message = resources.getQuantityString(R.plurals.spam_deleted_notice, ids.size, ids.size),
            commit = {
                val outcome = graph.commit_deletes(staged)
                withContext(Dispatchers.Main) {
                    if (outcome.kept_threads.isNotEmpty()) hidden = hidden - outcome.kept_threads
                    if (outcome.failed_threads.isNotEmpty()) {
                        hidden = hidden - outcome.failed_threads
                        app_toast.show(app_context, failed_label)
                    }
                }
            },
        ) {
            graph.unstage_deletes(staged)
            hidden = hidden - ids
            reset_token++
        }
    }

    fun request_delete(ids: Set<Long>) {
        if (ids.isEmpty() || !role.is_default) {
            reset_token++
            return
        }
        if (settings?.confirm_delete != false) {
            pending_delete = ids
            show_delete = true
        } else {
            delete(ids)
        }
    }

    val fade_spec_in = tween<Float>(if (reduce_motion) AsterDuration.instant else motion_enter_ms, easing = AsterEasing.emphasized_enter)
    val fade_spec_out = tween<Float>(if (reduce_motion) AsterDuration.instant else motion_exit_ms, easing = AsterEasing.emphasized_exit)
    val blocked_count = blocked_entries?.size ?: 0
    val header: @Composable () -> Unit = {
        spam_header(
            blocked_count = blocked_count,
            is_default = role.is_default,
            on_open_blocked = { guarded(on_open_blocked) },
        )
    }

    Box(Modifier.fillMaxSize().background(colors.bg_primary)) {
        Column(Modifier.fillMaxSize().aster_side_insets().statusBarsPadding()) {
            Box(Modifier.fillMaxWidth().height(bar_height)) {
                androidx.compose.animation.AnimatedVisibility(visible = !select_mode, enter = fadeIn(fade_spec_in), exit = fadeOut(fade_spec_out)) {
                    AsterTopBar(title = resources.getString(R.string.spam_folder_title), on_back = on_back)
                }
                androidx.compose.animation.AnimatedVisibility(visible = select_mode, enter = fadeIn(fade_spec_in), exit = fadeOut(fade_spec_out)) {
                    val selected_items = selected.mapNotNull { lookup[it] }
                    val any_blocked = selected_items.any { it.blocked }
                    select_mode_top_bar(
                        count_label = resources.getString(R.string.ui_selected_count, selected.size),
                        close_label = resources.getString(R.string.ui_select_close),
                        on_close = { exit_select() },
                        inset_status_bar = false,
                        height = bar_height,
                        trailing = {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                AsterIconButton(
                                    icon = TablerIcons.ShieldCheck,
                                    content_description = resources.getString(R.string.spam_mark_known),
                                    onClick = { not_spam(selected) },
                                    enabled = select_mode,
                                    tint = colors.text_primary,
                                    icon_size = header_icon_size,
                                )
                                if (any_blocked) {
                                    AsterIconButton(
                                        icon = TablerIcons.Ban,
                                        content_description = resources.getString(R.string.spam_unblock),
                                        onClick = { unblock(selected) },
                                        enabled = select_mode,
                                        tint = colors.text_primary,
                                        icon_size = header_icon_size,
                                    )
                                }
                                if (role.is_default) {
                                    AsterIconButton(
                                        icon = TablerIcons.Trash,
                                        content_description = resources.getString(R.string.action_delete),
                                        onClick = { request_delete(selected) },
                                        enabled = select_mode,
                                        tint = colors.danger,
                                        icon_size = header_icon_size,
                                    )
                                }
                            }
                        },
                    )
                }
            }
            AnimatedContent(
                targetState = phase,
                transitionSpec = {
                    val fade_in_ms = if (reduce_motion) AsterDuration.instant else phase_fade_in_ms
                    val fade_out_ms = if (reduce_motion) AsterDuration.instant else phase_fade_out_ms
                    fadeIn(tween(fade_in_ms, easing = AsterEasing.emphasized_enter)) togetherWith
                        fadeOut(tween(fade_out_ms, easing = AsterEasing.emphasized_exit)) using null
                },
                label = "spam_phase",
                modifier = Modifier.fillMaxSize(),
            ) { current ->
                when (current) {
                    spam_phase.loading -> Column(Modifier.fillMaxSize()) {
                        header()
                        spam_skeleton(label = resources.getString(R.string.spam_folder_loading))
                    }
                    spam_phase.empty -> Column(Modifier.fillMaxSize().navigationBarsPadding()) {
                        header()
                        inbox_empty_template(
                            glyph = TablerIcons.ShieldCheck,
                            title = resources.getString(R.string.spam_folder_empty_title),
                            body = resources.getString(R.string.spam_folder_empty_body),
                            modifier = Modifier
                                .weight(1f)
                                .padding(horizontal = AsterSpacing.xxl, vertical = AsterSpacing.xxxl),
                        )
                    }
                    spam_phase.ready -> {
                        val rows = visible.orEmpty()
                        val item_motion = settled && !reduce_motion
                        LazyColumn(
                            state = list_state,
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(bottom = list_bottom_clearance),
                        ) {
                            item(key = "spam_header", contentType = "spam_header") { header() }
                            itemsIndexed(rows, key = { _, it -> it.thread_id }, contentType = { _, _ -> "conversation" }) { index, conversation ->
                                spam_row(
                                    conversation = conversation,
                                    is_first = index == 0,
                                    is_last = index == rows.lastIndex,
                                    time_label = remember(conversation.date, now, time_format) {
                                        time_format.list_time_label(conversation.date, now)
                                    },
                                    selected = conversation.thread_id in selected,
                                    select_mode = select_mode,
                                    can_delete = role.is_default,
                                    reset_token = reset_token,
                                    list_scrolling = { list_state.isScrollInProgress },
                                    on_click = {
                                        if (select_mode) toggle(conversation.thread_id) else guarded { on_open_thread(conversation.thread_id) }
                                    },
                                    on_long_click = { if (conversation.thread_id !in selected) selected = selected + conversation.thread_id },
                                    on_avatar_click = { if (!select_mode && sheet_thread == null) sheet_thread = conversation.thread_id },
                                    on_not_spam = { not_spam(setOf(conversation.thread_id)) },
                                    on_delete = { request_delete(setOf(conversation.thread_id)) },
                                    modifier = Modifier.animateItem(
                                        fadeInSpec = if (item_motion) tween(motion_enter_ms, easing = AsterEasing.emphasized_enter) else null,
                                        placementSpec = if (item_motion) tween(item_place_ms, easing = AsterEasing.emphasized_enter) else null,
                                        fadeOutSpec = if (item_motion) tween(motion_exit_ms, easing = AsterEasing.emphasized_exit) else null,
                                    ),
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    val sheet_conversation = sheet_thread?.let { id -> visible?.firstOrNull { it.thread_id == id } }
    LaunchedEffect(sheet_thread, sheet_conversation, visible) {
        if (sheet_thread != null && visible != null && sheet_conversation == null) sheet_thread = null
    }
    if (sheet_conversation != null) {
        AsterBottomSheet(
            on_dismiss = { sheet_thread = null },
            title = sheet_conversation.title,
        ) {
            AsterSheetRow(
                label = resources.getString(R.string.spam_mark_known),
                icon = TablerIcons.ShieldCheck,
                on_click = {
                    sheet_thread = null
                    not_spam(setOf(sheet_conversation.thread_id))
                },
            )
            if (sheet_conversation.blocked) {
                AsterSheetRow(
                    label = resources.getString(R.string.spam_unblock),
                    icon = TablerIcons.Ban,
                    on_click = {
                        sheet_thread = null
                        unblock(setOf(sheet_conversation.thread_id))
                    },
                )
            }
            if (role.is_default) {
                AsterSheetRow(
                    label = resources.getString(R.string.action_delete),
                    icon = TablerIcons.Trash,
                    destructive = true,
                    on_click = {
                        sheet_thread = null
                        request_delete(setOf(sheet_conversation.thread_id))
                    },
                )
            }
        }
    }

    if (show_delete) {
        val count = pending_delete.size
        val recycle_enabled = remember { LocalPrefs.recycle_bin_enabled(context) }
        AsterAlertDialog(
            on_dismiss = {
                show_delete = false
                pending_delete = emptySet()
                reset_token++
            },
            title = if (count > 1) {
                resources.getString(R.string.ui_delete_threads_title_many, count)
            } else {
                resources.getString(R.string.ui_delete_threads_title)
            },
            message = resources.getString(
                if (recycle_enabled) R.string.ui_delete_threads_body_recycle else R.string.ui_delete_threads_body,
            ),
            confirm_label = resources.getString(R.string.action_delete),
            cancel_label = resources.getString(R.string.action_cancel),
            confirm_style = DialogConfirmStyle.destructive,
            on_confirm = {
                show_delete = false
                val ids = pending_delete
                pending_delete = emptySet()
                delete(ids)
            },
        )
    }
}

@Composable
private fun spam_header(
    blocked_count: Int,
    is_default: Boolean,
    on_open_blocked: () -> Unit,
) {
    val resources = LocalResources.current
    Column(Modifier.fillMaxWidth()) {
        settings_footnote(text = resources.getString(R.string.spam_folder_intro))
        settings_card_item(
            slice = settings_slice.single,
            modifier = Modifier.padding(top = AsterSpacing.md, bottom = AsterSpacing.sm),
        ) {
            settings_panel_row(
                title = resources.getString(R.string.spam_folder_blocked_link),
                icon = TablerIcons.Ban,
                on_click = on_open_blocked,
                trailing = if (blocked_count > 0) {
                    { settings_trailing_text(blocked_count.toString()) }
                } else {
                    null
                },
            )
        }
        if (!is_default) {
            settings_footnote(
                text = resources.getString(R.string.spam_folder_not_default),
                modifier = Modifier.padding(bottom = AsterSpacing.sm),
            )
        }
    }
}

@Composable
private fun spam_row(
    conversation: Conversation,
    is_first: Boolean,
    is_last: Boolean,
    time_label: String,
    selected: Boolean,
    select_mode: Boolean,
    can_delete: Boolean,
    reset_token: Int,
    list_scrolling: () -> Boolean,
    on_click: () -> Unit,
    on_long_click: () -> Unit,
    on_avatar_click: () -> Unit,
    on_not_spam: () -> Unit,
    on_delete: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = local_aster_colors.current
    val resources = LocalResources.current
    val row_shape = remember(is_first, is_last) { inbox_group_shape(is_first, is_last) }
    val row_padding = remember(is_last) { conversation_card_padding(is_last) }
    val label = resources.getString(
        if (conversation.blocked) R.string.spam_folder_blocked_label else R.string.spam_folder_spam_label,
    )
    Box(modifier) {
        swipe_action_row(
            start_label = resources.getString(R.string.spam_mark_known),
            end_label = resources.getString(R.string.action_delete),
            start_icon = TablerIcons.ShieldCheck,
            end_icon = TablerIcons.Trash,
            start_color = colors.accent_blue,
            end_color = colors.danger,
            start_content_color = colors.on_accent,
            on_swipe_start = on_not_spam,
            on_swipe_end = on_delete,
            enabled = !select_mode,
            start_enabled = true,
            end_enabled = can_delete,
            list_scrolling = list_scrolling,
            reset_token = reset_token,
            background_shape = row_shape,
            background_padding = row_padding,
        ) {
            conversation_row(
                title = conversation.title,
                snippet = conversation.snippet,
                snippet_label = label,
                time_label = time_label,
                avatar_key = conversation.recipients.firstOrNull().orEmpty(),
                photo_uri = conversation.photo_uri,
                is_group = conversation.is_group,
                member_names = conversation.member_names,
                unread = conversation.is_unread,
                unread_count = conversation.unread_count,
                selected = selected,
                select_mode = select_mode,
                is_first = is_first,
                is_last = is_last,
                on_click = on_click,
                on_long_click = on_long_click,
                on_long_click_label = resources.getString(R.string.inbox_select),
                on_avatar_click = on_avatar_click,
                avatar_description = resources.getString(R.string.contact_options_for, conversation.title),
            )
        }
    }
}

@Composable
private fun spam_skeleton(label: String, modifier: Modifier = Modifier) {
    val colors = local_aster_colors.current
    val card = remember(colors) { inbox_card_color(colors) }
    val muted = remember(colors) { shift_lightness(card, if (colors.is_dark) 0.06f else -0.06f) }
    val bar_shape = remember { RoundedCornerShape(skeleton_line_height / 2) }
    Column(modifier = modifier.fillMaxWidth().semantics { contentDescription = label }) {
        repeat(skeleton_rows) { index ->
            val first = index == 0
            val last = index == skeleton_rows - 1
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(conversation_card_padding(last))
                    .clip(inbox_group_shape(first, last))
                    .background(card)
                    .height(inbox_row_min_height)
                    .padding(horizontal = inbox_card_content_padding),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.size(inbox_avatar_size).background(muted, CircleShape))
                Column(Modifier.weight(1f).padding(start = AsterSpacing.md)) {
                    Box(Modifier.width(skeleton_title_width).height(skeleton_line_height).background(muted, bar_shape))
                    Spacer(Modifier.height(skeleton_line_gap))
                    Box(Modifier.fillMaxWidth(skeleton_snippet_fraction).height(skeleton_line_height).background(muted, bar_shape))
                }
            }
        }
    }
}
