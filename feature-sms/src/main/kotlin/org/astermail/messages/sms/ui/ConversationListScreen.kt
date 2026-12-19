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

import android.content.Context
import org.astermail.android.design.components.app_toast
import android.text.format.DateUtils
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent

import androidx.compose.animation.EnterTransition
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.ui.semantics.heading
import org.astermail.messages.sms.ui.components.inbox_header_inset
import org.astermail.messages.sms.ui.components.remember_tap_guard
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import compose.icons.TablerIcons
import compose.icons.tablericons.Archive
import compose.icons.tablericons.Ban
import compose.icons.tablericons.Bell
import compose.icons.tablericons.BellOff
import compose.icons.tablericons.Checks
import compose.icons.tablericons.DotsVertical
import compose.icons.tablericons.ListCheck
import compose.icons.tablericons.Mail
import compose.icons.tablericons.MailOpened
import compose.icons.tablericons.Message
import compose.icons.tablericons.Pencil
import compose.icons.tablericons.Search
import compose.icons.tablericons.Settings
import compose.icons.tablericons.ShieldCheck
import compose.icons.tablericons.Trash
import compose.icons.tablericons.UserCheck
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.math.max
import kotlin.math.min
import org.astermail.android.design.AsterDuration
import org.astermail.android.design.AsterEasing
import org.astermail.android.design.AsterSpacing
import org.astermail.android.design.AsterSemanticColors
import org.astermail.android.design.SquircleShape
import org.astermail.android.design.aster_elevation
import org.astermail.android.design.aster_reduce_motion
import org.astermail.android.design.aster_shadow
import org.astermail.android.design.aster_side_insets
import org.astermail.android.design.components.AsterAlertDialog
import org.astermail.android.design.components.AsterIconButton
import org.astermail.android.design.components.DialogConfirmStyle
import org.astermail.android.design.components.aster_menu_item
import org.astermail.android.design.components.aster_menu
import org.astermail.android.design.components.aster_jump_button
import org.astermail.android.design.components.aster_jump_button_shadow_room
import org.astermail.android.design.components.aster_jump_button_size
import org.astermail.android.design.components.aster_jump_direction
import org.astermail.android.design.components.remember_press_scale
import org.astermail.android.design.local_aster_colors
import org.astermail.messages.sms.R
import org.astermail.messages.sms.SmsGraph
import org.astermail.messages.sms.model.Conversation
import org.astermail.messages.sms.util.strip_bidi
import org.astermail.messages.sms.model.MessageBox
import org.astermail.messages.sms.recycle.recycle_selection
import org.astermail.messages.sms.channel.AsterChannel
import org.astermail.messages.sms.channel.aster_channel_row
import org.astermail.messages.sms.channel.remember_aster_channel_state
import org.astermail.messages.sms.settings.AppSettingsState
import org.astermail.messages.sms.settings.LocalPrefs
import org.astermail.messages.sms.settings.SwipeActionChoice
import org.astermail.messages.sms.ui.components.contact_options_sheet
import org.astermail.messages.sms.ui.components.conversation_card_padding
import org.astermail.messages.sms.ui.components.conversation_row
import org.astermail.messages.sms.ui.components.inbox_card_color
import org.astermail.messages.sms.ui.components.inbox_card_content_padding
import org.astermail.messages.sms.ui.components.inbox_avatar_size
import org.astermail.messages.sms.ui.components.inbox_group_shape
import org.astermail.messages.sms.ui.components.inbox_dock_margin
import org.astermail.messages.sms.ui.components.inbox_empty_template
import org.astermail.messages.sms.ui.components.inbox_filter_chip
import org.astermail.messages.sms.ui.components.inbox_row_min_height
import org.astermail.messages.sms.ui.components.pin_icon_filled
import org.astermail.messages.sms.ui.components.unpin_icon
import org.astermail.messages.sms.ui.components.remember_aster_time_format
import org.astermail.messages.sms.spam.remember_spam_undo_state
import org.astermail.messages.sms.ui.components.row_status
import org.astermail.messages.sms.ui.components.shift_lightness
import org.astermail.messages.sms.ui.components.search_overlay
import org.astermail.messages.sms.ui.components.select_mode_top_bar
import org.astermail.messages.sms.ui.components.swipe_action_row
import org.astermail.android.design.feedback.AsterScrollFeedbackGuard
import org.astermail.android.design.unread_accent
import org.astermail.android.design.on_unread_accent
import org.astermail.android.design.readable_on

private const val jump_to_top_threshold = 8
private val header_height = 64.dp
private val header_wordmark_height = 20.dp
private val header_wordmark_gap = 6.dp
private const val header_wordmark_baseline = 0.96f
private val header_title_size = 22.sp
private val header_title_line = 28.sp
private val header_touch_size = 48.dp
private const val header_icon_size = 24
private val header_end_padding = 4.dp
private const val phase_fade_in_ms = 150
private const val phase_fade_out_ms = 120
private const val motion_enter_ms = 180
private const val motion_exit_ms = 150
private const val item_place_ms = 150
private const val tab_fade_out_ms = 90
private const val tab_fade_in_ms = 150
private const val tab_data_wait_ms = 400L
private const val roomy_select_width_dp = 480
private const val skeleton_rows = 7
private val skeleton_title_width = 120.dp
private val skeleton_line_height = 12.dp
private val skeleton_line_gap = 10.dp
private const val skeleton_snippet_fraction = 0.8f
private const val settle_delay_ms = 450L
private val list_bottom_clearance = 96.dp
private val chip_gap = 8.dp
private val chip_row_bottom = 8.dp
private val fab_size = 64.dp
private val fab_icon_size = 26.dp
private val fab_corner = 20.dp
private val fab_label_end = 22.dp
private val fab_label_size = 16.sp
private const val fab_expand_offset_px = 24
private const val dock_pressed_scale = 0.96f
private const val jump_near_rows = 10
private val long_set_saver = Saver<Set<Long>, LongArray>(save = { it.toLongArray() }, restore = { it.toSet() })
internal const val max_pinned = 5
private const val channel_select_id = Long.MIN_VALUE
private val drag_edge = 72.dp
private val drag_max_step = 22.dp

private enum class inbox_filter { all, unread, unknown, archived }

internal fun delete_needs_confirm(count: Int, confirm_delete: Boolean, from_swipe: Boolean, confirm_swipe: Boolean): Boolean =
    if (from_swipe && count == 1) confirm_swipe else confirm_delete || count > 1

private fun available_filter(index: Int, show_unknown: Boolean, show_archived: Boolean): inbox_filter =
    when (val picked = inbox_filter.entries.getOrElse(index) { inbox_filter.all }) {
        inbox_filter.unknown -> if (show_unknown) picked else inbox_filter.all
        inbox_filter.archived -> if (show_archived) picked else inbox_filter.all
        else -> picked
    }

private class swipe_visual(val label: String, val icon: ImageVector, val color: Color, val content: Color)

private fun swipe_visual_for(
    choice: SwipeActionChoice,
    conversation: Conversation,
    archived_view: Boolean,
    colors: AsterSemanticColors,
    resources: android.content.res.Resources,
): swipe_visual? = when (choice) {
    SwipeActionChoice.none -> null
    SwipeActionChoice.archive -> swipe_visual(
        resources.getString(if (archived_view) R.string.ui_action_unarchive else R.string.ui_action_archive),
        TablerIcons.Archive,
        colors.accent_blue,
        colors.on_accent,
    )
    SwipeActionChoice.delete -> swipe_visual(resources.getString(R.string.ui_action_delete), TablerIcons.Trash, colors.danger, Color.White)
    SwipeActionChoice.read -> swipe_visual(
        resources.getString(if (conversation.is_unread) R.string.inbox_mark_read else R.string.inbox_mark_unread),
        if (conversation.is_unread) TablerIcons.MailOpened else TablerIcons.Mail,
        colors.unread_accent,
        colors.on_unread_accent,
    )
    SwipeActionChoice.pin -> swipe_visual(
        resources.getString(if (conversation.pinned) R.string.ui_action_unpin else R.string.ui_action_pin),
        if (conversation.pinned) unpin_icon else pin_icon_filled,
        colors.warning,
        readable_on(colors.warning),
    )
}

private class drag_select_tracker {
    var anchor = -1L
    var adding = true
    var base: Set<Long> = emptySet()
    var last_key = -1L
    var last_y = 0f
    val armed: Boolean
        get() = anchor >= 0L

    fun reset() {
        anchor = -1L
        last_key = -1L
    }
}

private fun swipe_removes(choice: SwipeActionChoice): Boolean =
    choice == SwipeActionChoice.archive || choice == SwipeActionChoice.delete

private fun is_hidden_in(hidden: Map<Long, hide_scope>, id: Long, archived_list: Boolean): Boolean {
    val where = hidden[id] ?: return false
    return where == hide_scope.everywhere || (where == hide_scope.archived) == archived_list
}

private class frozen_rows {
    var list: List<Conversation> = emptyList()
    var filter: inbox_filter? = null
    var hidden: Map<Long, hide_scope>? = null

    fun pick(live: List<Conversation>, current_filter: inbox_filter, current_hidden: Map<Long, hide_scope>, scrolling: Boolean): List<Conversation> {
        val hold = scrolling && filter == current_filter && hidden === current_hidden && list.isNotEmpty()
        if (hold) return list
        list = live
        filter = current_filter
        hidden = current_hidden
        return live
    }
}

private sealed interface list_entry {
    val id: Long

    data class thread(val conversation: Conversation) : list_entry {
        override val id: Long get() = conversation.thread_id
    }

    data object channel : list_entry {
        override val id: Long get() = channel_select_id
    }
}

private fun merge_channel(rows: List<Conversation>, show: Boolean, pinned: Boolean, time: Long): List<list_entry> {
    val entries: MutableList<list_entry> = rows.mapTo(ArrayList<list_entry>(rows.size + 1)) { list_entry.thread(it) }
    if (!show) return entries
    val at = rows.indexOfFirst { c ->
        when {
            pinned -> !c.pinned || c.date < time
            else -> !c.pinned && c.date < time
        }
    }
    entries.add(if (at < 0) entries.size else at, list_entry.channel)
    return entries
}

private sealed interface list_phase {
    data object loading : list_phase
    data class empty(val filter: inbox_filter) : list_phase
    data object ready : list_phase
}

@Composable
fun ConversationListScreen(
    graph: SmsGraph,
    on_open_thread: (Long) -> Unit,
    on_new_message: () -> Unit,
    on_open_settings: () -> Unit,
    account_slot: (@Composable () -> Unit)? = null,
    on_search: (String) -> Unit = {},
    on_pin: (Long, Boolean) -> Unit = { _, _ -> },
    on_mute: (Long, Boolean) -> Unit = { _, _ -> },
    on_block: (Long, Boolean) -> Unit = { _, _ -> },
    initial_settings: AppSettingsState? = null,
    on_open_channel: () -> Unit = {},
    on_open_spam: () -> Unit = {},
    on_open_recycle: () -> Unit = {},
    on_open_message: ((Long, String) -> Unit)? = null,
    on_open_address: ((String) -> Unit)? = null,
) {
    val colors = local_aster_colors.current
    val context = LocalContext.current
    val resources = LocalResources.current
    val haptics = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val reduce_motion = aster_reduce_motion()
    val role by graph.role.state.collectAsStateWithLifecycle()
    val vm: ConversationListViewModel = viewModel(
        factory = viewModelFactory { initializer { ConversationListViewModel(graph) } },
    )
    val all_conversations by vm.all.collectAsStateWithLifecycle()
    val vm_settings by vm.settings.collectAsStateWithLifecycle()
    val settings = vm_settings ?: initial_settings ?: AppSettingsState.default
    val has_loaded by vm.has_loaded.collectAsStateWithLifecycle()
    val unknown_conversations by vm.unknown.collectAsStateWithLifecycle()
    val spam_ids_state by vm.spam_ids.collectAsStateWithLifecycle()
    val spam_ids = spam_ids_state.orEmpty()
    val spam_count by vm.spam_count.collectAsStateWithLifecycle()
    val tabs_ready by vm.tabs_ready.collectAsStateWithLifecycle()
    val hidden by vm.hidden.collectAsStateWithLifecycle()
    val channel_state = remember_aster_channel_state()
    val channel = remember { AsterChannel.get(context) }
    RoleRefreshOnResume(graph)
    val list_state = vm.list_state
    AsterScrollFeedbackGuard(list_state)
    val nav_bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    var filter_index by vm::filter_index
    val filter_unknown = settings.filter_unknown
    val filter = available_filter(filter_index, filter_unknown, role.is_default)
    var display_index by vm::display_index
    val list_filter = available_filter(display_index, filter_unknown, role.is_default)
    var list_switching by remember { mutableStateOf(false) }
    val archived_raw by vm.archived.collectAsStateWithLifecycle()
    val archived_conversations = archived_raw.orEmpty()
    var selected by rememberSaveable(stateSaver = long_set_saver) { mutableStateOf(setOf<Long>()) }
    var select_requested by rememberSaveable { mutableStateOf(false) }
    var show_delete by rememberSaveable { mutableStateOf(false) }
    var pending_delete by rememberSaveable(stateSaver = long_set_saver) { mutableStateOf(setOf<Long>()) }
    var sheet_thread by rememberSaveable { mutableStateOf<Long?>(null) }
    var reset_token by remember { mutableIntStateOf(0) }
    var search_open by rememberSaveable { mutableStateOf(false) }
    val undo = remember_spam_undo_state()
    var overflow_open by remember { mutableStateOf(false) }
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    val time_format = remember_aster_time_format()
    var jumping by remember { mutableStateOf(false) }
    var settled by remember { mutableStateOf(false) }
    val drag = remember { drag_select_tracker() }
    var drag_scroll by remember { mutableFloatStateOf(0f) }
    val far_down by remember { derivedStateOf { list_state.firstVisibleItemIndex > jump_to_top_threshold } }
    var fab_expanded by remember { mutableStateOf(true) }
    LaunchedEffect(list_state) {
        snapshotFlow { list_state.firstVisibleItemIndex == 0 && list_state.firstVisibleItemScrollOffset < fab_expand_offset_px }
            .collect { if (!list_switching) fab_expanded = it }
    }
    val list_alpha = remember { Animatable(1f) }
    var motion_filter by remember { mutableStateOf(list_filter) }
    val compose_guard = remember_tap_guard()
    LaunchedEffect(Unit) {
        while (true) {
            val current = System.currentTimeMillis()
            now = current
            delay(DateUtils.MINUTE_IN_MILLIS - (current % DateUtils.MINUTE_IN_MILLIS))
        }
    }
    LaunchedEffect(all_conversations, spam_ids_state) {
        val candidates = logo_candidates(all_conversations, spam_ids_state)
        if (candidates.isEmpty()) return@LaunchedEffect
        delay(logo_settle_ms)
        graph.brand_logos.ensure(candidates)
    }
    LaunchedEffect(all_conversations, archived_conversations, hidden) {
        if (hidden.isNotEmpty()) {
            vm.prune_hidden(
                inbox = all_conversations.mapTo(HashSet()) { it.thread_id },
                archived = archived_conversations.mapTo(HashSet()) { it.thread_id },
            )
        }
    }
    val select_mode = selected.isNotEmpty() || select_requested
    val scrolling by remember { derivedStateOf { list_state.isScrollInProgress } }
    val frozen = remember { frozen_rows() }

    val unknown_ids = remember(unknown_conversations) { unknown_conversations.mapTo(HashSet()) { it.thread_id } }
    val known_base = remember(all_conversations, unknown_ids, filter_unknown) {
        if (filter_unknown) all_conversations.filter { it.thread_id !in unknown_ids } else all_conversations
    }
    val fresh_unknown = remember(all_conversations, unknown_ids) {
        all_conversations.filter { it.thread_id in unknown_ids }
    }
    val filtered_live = remember(known_base, all_conversations, fresh_unknown, archived_conversations, list_filter, hidden, spam_ids) {
        val archived_list = list_filter == inbox_filter.archived
        val base = when (list_filter) {
            inbox_filter.all -> known_base
            inbox_filter.unread -> all_conversations.filter { it.is_unread }
            inbox_filter.unknown -> fresh_unknown
            inbox_filter.archived -> archived_conversations
        }
        base.asSequence()
            .filter { !is_hidden_in(hidden, it.thread_id, archived_list) && (archived_list || it.thread_id !in spam_ids) }
            .sortedWith(compareByDescending<Conversation> { it.pinned }.thenByDescending { it.date })
            .toList()
    }
    val filtered = frozen.pick(filtered_live, list_filter, hidden, scrolling)
    val show_channel = channel_state.visible && list_filter == inbox_filter.all
    val channel_time = channel_state.latest?.posted_at ?: 0L
    val entries = remember(filtered, show_channel, channel_state.pinned, channel_time) {
        merge_channel(filtered, show_channel, channel_state.pinned, channel_time)
    }
    keep_newest_visible(list_state, entries.firstOrNull()?.id, vm.top_anchor)
    val unread_total = remember(all_conversations, hidden, spam_ids) {
        all_conversations.count { it.is_unread && !is_hidden_in(hidden, it.thread_id, false) && it.thread_id !in spam_ids }
    }
    val lookup = remember(all_conversations, archived_conversations) {
        (all_conversations + archived_conversations).associateBy { it.thread_id }
    }
    val sheet_conversation = sheet_thread?.let { lookup[it] }
    val pinned_count = remember(all_conversations, channel_state.pinned) {
        all_conversations.count { it.pinned } + if (channel_state.pinned) 1 else 0
    }
    val current_entries by rememberUpdatedState(entries)
    val selectable_ids = remember(entries) { entries.mapNotNull { entry -> entry.id.takeIf { it != channel_select_id } } }

    fun exit_select() {
        selected = emptySet()
        select_requested = false
        overflow_open = false
        drag.reset()
    }

    LaunchedEffect(entries, select_requested) {
        if (selected.isEmpty()) return@LaunchedEffect
        val present = entries.mapTo(HashSet()) { it.id }
        val next = selected.filterTo(HashSet()) { it in present }
        if (next.size == selected.size) return@LaunchedEffect
        if (next.isEmpty() && !select_requested) exit_select() else selected = next
    }

    fun with_selection(block: (Set<Long>) -> Unit) {
        val snapshot = selected
        if (snapshot.isEmpty()) return
        block(snapshot)
    }

    BackHandler(enabled = search_open || select_mode || overflow_open) {
        when {
            search_open -> search_open = false
            overflow_open -> overflow_open = false
            else -> exit_select()
        }
    }

    fun set_archived(ids: Set<Long>, archived: Boolean) {
        exit_select()
        if (ids.isEmpty()) return
        vm.hide(ids, if (archived) hide_scope.inbox else hide_scope.archived)
        val app_context = context.applicationContext
        val failed_label = resources.getString(R.string.ui_archive_failed)
        scope.launch {
            val moved = withContext(Dispatchers.IO) { ids.filter { graph.repository.set_archived(it, archived) }.toSet() }
            val failed = ids - moved
            if (failed.isNotEmpty()) {
                vm.unhide(failed)
                reset_token++
                app_toast.show(app_context, failed_label)
            }
            graph.conversations.refresh_async()
            if (moved.isEmpty()) return@launch
            val message = when {
                moved.size > 1 && archived -> resources.getQuantityString(R.plurals.inbox_archived_many, moved.size, moved.size)
                moved.size > 1 -> resources.getQuantityString(R.plurals.inbox_unarchived_many, moved.size, moved.size)
                archived -> resources.getString(R.string.inbox_archived_one)
                else -> resources.getString(R.string.inbox_unarchived_one)
            }
            undo.push(message) {
                withContext(Dispatchers.IO) { moved.forEach { graph.repository.set_archived(it, !archived) } }
                vm.unhide(moved)
                reset_token++
                graph.conversations.refresh_async()
            }
        }
    }

    fun delete(ids: Set<Long>) {
        if (ids.isEmpty()) return
        exit_select()
        vm.hide(ids, hide_scope.everywhere)
        val app_context = context.applicationContext
        val failed_label = resources.getString(R.string.ui_delete_failed)
        val requested_at = System.currentTimeMillis()
        val staged = graph.stage_thread_deletes(ids, requested_at)
        undo.push(
            message = resources.getQuantityString(R.plurals.spam_deleted_notice, ids.size, ids.size),
            commit = {
                val outcome = graph.commit_deletes(staged)
                withContext(Dispatchers.Main) {
                    if (outcome.kept_threads.isNotEmpty()) {
                        vm.unhide(outcome.kept_threads)
                        reset_token++
                    }
                    if (outcome.failed_threads.isNotEmpty()) {
                        vm.unhide(outcome.failed_threads)
                        reset_token++
                        app_toast.show(app_context, failed_label)
                    }
                }
            },
        ) {
            graph.unstage_deletes(staged)
            vm.unhide(ids)
            reset_token++
        }
    }

    fun request_delete(ids: Set<Long>, from_swipe: Boolean = false) {
        if (ids.isEmpty()) return
        if (delete_needs_confirm(ids.size, settings.confirm_delete, from_swipe, settings.confirm_swipe)) {
            pending_delete = ids
            show_delete = true
        } else {
            delete(ids)
        }
    }

    fun mark_read(ids: Set<Long>) {
        exit_select()
        if (channel_select_id in ids) scope.launch { channel.mark_read() }
        val threads = ids - channel_select_id
        if (threads.isEmpty()) return
        scope.launch {
            withContext(Dispatchers.IO) { threads.forEach { graph.repository.mark_thread_read(it) } }
            graph.conversations.refresh_async()
        }
    }

    fun mark_unread(ids: Set<Long>) {
        exit_select()
        if (channel_select_id in ids) scope.launch { channel.mark_unread() }
        val threads = ids - channel_select_id
        if (threads.isEmpty()) return
        scope.launch {
            withContext(Dispatchers.IO) { threads.forEach { graph.repository.mark_thread_unread(it) } }
            graph.conversations.refresh_async()
        }
    }

    fun set_muted(ids: Set<Long>, muted: Boolean) {
        exit_select()
        if (channel_select_id in ids) scope.launch { channel.try_set_muted(muted) }
        (ids - channel_select_id).forEach { on_mute(it, muted) }
    }

    fun toggle(id: Long) {
        val next = if (id in selected) selected - id else selected + id
        if (next.isEmpty()) exit_select() else selected = next
    }

    fun toggle_all() {
        overflow_open = false
        val next = recycle_selection.toggle_all(selected, selectable_ids)
        if (next.isEmpty()) exit_select() else selected = next
    }

    fun long_select(id: Long, anchor: Boolean) {
        overflow_open = false
        if (anchor) {
            drag.anchor = id
            drag.adding = true
            drag.base = selected
            drag.last_key = id
        }
        if (id !in selected) selected = selected + id
    }

    fun request_pin(ids: Collection<Long>, pin: Boolean) {
        if (pin) {
            val adding = ids.count { id ->
                if (id == channel_select_id) !channel_state.pinned else lookup[id]?.pinned != true
            }
            if (pinned_count + adding > max_pinned) {
                app_toast.show(context, resources.getString(R.string.inbox_pin_limit, max_pinned))
                return
            }
        }
        ids.forEach { id ->
            if (id == channel_select_id) scope.launch { channel.set_pinned(pin) } else on_pin(id, pin)
        }
    }

    fun key_at(y: Float): Long? =
        list_state.layoutInfo.visibleItemsInfo.firstOrNull { y >= it.offset && y < it.offset + it.size }?.key as? Long

    fun drag_update(y: Float) {
        if (!drag.armed) return
        val key = key_at(y) ?: return
        if (key == drag.last_key) return
        drag.last_key = key
        val list = current_entries
        val a = list.indexOfFirst { it.id == drag.anchor }
        val b = list.indexOfFirst { it.id == key }
        if (a < 0 || b < 0) return
        val range = list.subList(min(a, b), max(a, b) + 1).mapTo(HashSet()) { it.id }
        val next = if (drag.adding) drag.base + range else drag.base - range
        if (next != selected) {
            selected = next
            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        }
    }

    fun jump_to_top() {
        if (jumping) return
        jumping = true
        scope.launch {
            try {
                if (list_state.firstVisibleItemIndex > jump_near_rows) list_state.scrollToItem(jump_near_rows)
                if (reduce_motion) list_state.scrollToItem(0) else list_state.animateScrollToItem(0)
            } finally {
                jumping = false
            }
        }
    }

    LaunchedEffect(drag_scroll != 0f) {
        while (drag_scroll != 0f) {
            withFrameNanos { }
            list_state.scrollBy(drag_scroll)
            drag_update(drag.last_y)
        }
    }

    val fade_in = fadeIn(tween(if (reduce_motion) AsterDuration.instant else motion_enter_ms, easing = AsterEasing.emphasized_enter))
    val fade_out = fadeOut(tween(if (reduce_motion) AsterDuration.instant else motion_exit_ms, easing = AsterEasing.emphasized_exit))
    val header_enter = fade_in
    val header_exit = fade_out
    val roomy_select = LocalConfiguration.current.screenWidthDp >= roomy_select_width_dp
    val bar_holder = remember { arrayOf(setOf<Long>()) }
    if (select_mode) bar_holder[0] = selected
    val bar_selection = bar_holder[0]
    val archived_view = list_filter == inbox_filter.archived

    fun run_swipe(choice: SwipeActionChoice, conversation: Conversation) {
        val id = conversation.thread_id
        when (choice) {
            SwipeActionChoice.none -> reset_token++
            SwipeActionChoice.archive -> set_archived(setOf(id), !archived_view)
            SwipeActionChoice.delete -> request_delete(setOf(id), from_swipe = true)
            SwipeActionChoice.read -> {
                reset_token++
                if (conversation.is_unread) mark_read(setOf(id)) else mark_unread(setOf(id))
            }
            SwipeActionChoice.pin -> {
                reset_token++
                request_pin(listOf(id), !conversation.pinned)
            }
        }
    }
    val draft_prefix = resources.getString(R.string.list_draft_prefix)
    val select_long_label = resources.getString(R.string.inbox_select)

    Box(Modifier.fillMaxSize().background(colors.bg_primary)) {
        Column(Modifier.fillMaxSize().aster_side_insets().statusBarsPadding()) {
            Box(Modifier.fillMaxWidth().height(header_height)) {
                androidx.compose.animation.AnimatedVisibility(visible = !select_mode, enter = header_enter, exit = header_exit) {
                    list_header(
                        show_select = lookup.isNotEmpty() || show_channel,
                        on_select = { select_requested = true },
                        on_search = { if (!search_open) search_open = true },
                        on_open_settings = on_open_settings,
                        account_slot = account_slot,
                        show_spam = role.is_default,
                        spam_count = spam_count,
                        on_open_spam = on_open_spam,
                        on_open_recycle = on_open_recycle,
                    )
                }
                androidx.compose.animation.AnimatedVisibility(visible = select_mode, enter = header_enter, exit = header_exit) {
                    val selected_items = bar_selection.mapNotNull { lookup[it] }
                    val channel_selected = channel_select_id in bar_selection
                    val has_selection = bar_selection.isNotEmpty()
                    val all_pinned = has_selection && selected_items.all { it.pinned } && (!channel_selected || channel_state.pinned)
                    val all_muted = has_selection && selected_items.all { it.muted } && (!channel_selected || channel_state.muted)
                    val thread_actions = role.is_default && !channel_selected
                    val count_label = if (has_selection) {
                        resources.getString(R.string.ui_selected_count, bar_selection.size)
                    } else {
                        resources.getString(R.string.inbox_select)
                    }
                    val any_unread = selected_items.any { it.is_unread } || (channel_selected && channel_state.unread_count > 0)
                    select_mode_top_bar(
                        count_label = count_label,
                        close_label = resources.getString(R.string.ui_select_close),
                        on_close = { exit_select() },
                        inset_status_bar = false,
                        height = header_height,
                        trailing = {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                val read_visible = !role.is_default || roomy_select
                                val mute_visible = roomy_select
                                AsterIconButton(
                                    icon = if (all_pinned) unpin_icon else pin_icon_filled,
                                    content_description = resources.getString(
                                        if (all_pinned) R.string.ui_action_unpin else R.string.ui_action_pin,
                                    ),
                                    onClick = {
                                        with_selection { ids ->
                                            request_pin(ids, !all_pinned)
                                            exit_select()
                                        }
                                    },
                                    enabled = has_selection && select_mode,
                                    tint = colors.text_primary,
                                    icon_size = header_icon_size,
                                )
                                if (read_visible) {
                                    AsterIconButton(
                                        icon = if (any_unread) TablerIcons.MailOpened else TablerIcons.Mail,
                                        content_description = resources.getString(
                                            if (any_unread) R.string.inbox_mark_read else R.string.inbox_mark_unread,
                                        ),
                                        onClick = { with_selection { ids -> if (any_unread) mark_read(ids) else mark_unread(ids) } },
                                        enabled = has_selection && select_mode,
                                        tint = colors.text_primary,
                                        icon_size = header_icon_size,
                                    )
                                }
                                if (mute_visible) {
                                    AsterIconButton(
                                        icon = if (all_muted) TablerIcons.Bell else TablerIcons.BellOff,
                                        content_description = resources.getString(
                                            if (all_muted) R.string.ui_action_unmute else R.string.ui_action_mute,
                                        ),
                                        onClick = { with_selection { ids -> set_muted(ids, !all_muted) } },
                                        enabled = has_selection && select_mode,
                                        tint = colors.text_primary,
                                        icon_size = header_icon_size,
                                    )
                                }
                                if (thread_actions) {
                                    AsterIconButton(
                                        icon = TablerIcons.Archive,
                                        content_description = resources.getString(
                                            if (archived_view) R.string.ui_action_unarchive else R.string.ui_action_archive,
                                        ),
                                        onClick = { with_selection { ids -> set_archived(ids, !archived_view) } },
                                        enabled = has_selection && select_mode,
                                        tint = colors.text_primary,
                                        icon_size = header_icon_size,
                                    )
                                    AsterIconButton(
                                        icon = TablerIcons.Trash,
                                        content_description = resources.getString(R.string.ui_action_delete),
                                        onClick = { with_selection { ids -> request_delete(ids) } },
                                        enabled = has_selection && select_mode,
                                        tint = colors.danger,
                                        icon_size = header_icon_size,
                                    )
                                }
                                Box {
                                    AsterIconButton(
                                        icon = TablerIcons.DotsVertical,
                                        content_description = resources.getString(R.string.inbox_more_options),
                                        onClick = { overflow_open = true },
                                        enabled = select_mode,
                                        tint = colors.text_primary,
                                        icon_size = header_icon_size,
                                    )
                                    aster_menu(
                                        expanded = overflow_open && select_mode,
                                        on_dismiss = { overflow_open = false },
                                    ) {
                                        if (selectable_ids.isNotEmpty()) {
                                            aster_menu_item(
                                                label = resources.getString(
                                                    if (recycle_selection.can_select_all(bar_selection, selectable_ids)) {
                                                        R.string.ui_select_all
                                                    } else {
                                                        R.string.ui_deselect_all
                                                    },
                                                ),
                                                icon = TablerIcons.ListCheck,
                                                on_click = { toggle_all() },
                                            )
                                        }
                                        if (has_selection && !read_visible) {
                                            aster_menu_item(
                                                label = resources.getString(
                                                    if (any_unread) R.string.inbox_mark_read else R.string.inbox_mark_unread,
                                                ),
                                                icon = if (any_unread) TablerIcons.MailOpened else TablerIcons.Mail,
                                                on_click = { with_selection { ids -> if (any_unread) mark_read(ids) else mark_unread(ids) } },
                                            )
                                        }
                                        if (has_selection && !mute_visible) {
                                            aster_menu_item(
                                                label = resources.getString(
                                                    if (all_muted) R.string.ui_action_unmute else R.string.ui_action_mute,
                                                ),
                                                icon = if (all_muted) TablerIcons.Bell else TablerIcons.BellOff,
                                                on_click = { with_selection { ids -> set_muted(ids, !all_muted) } },
                                            )
                                        }
                                        if (has_selection && list_filter == inbox_filter.unknown) {
                                            aster_menu_item(
                                                label = resources.getString(R.string.wire_mark_known),
                                                icon = TablerIcons.UserCheck,
                                                on_click = {
                                                    with_selection { ids ->
                                                        vm.mark_known(ids)
                                                        exit_select()
                                                    }
                                                },
                                            )
                                        }
                                        if (has_selection && !channel_selected) {
                                            aster_menu_item(
                                                label = resources.getString(R.string.ui_action_block),
                                                icon = TablerIcons.Ban,
                                                destructive = true,
                                                on_click = {
                                                    with_selection { ids ->
                                                        ids.forEach { on_block(it, true) }
                                                        exit_select()
                                                    }
                                                },
                                            )
                                        }
                                    }
                                }
                            }
                        },
                    )
                }
            }
            filter_chips(
                filter = filter,
                show_unknown = filter_unknown,
                show_archived = role.is_default,
                unread_total = unread_total,
                on_select = {
                    if (it != filter) {
                        filter_index = it.ordinal
                        exit_select()
                    }
                },
            )
            RoleRequestPanel(graph, role)
            val phase: list_phase = when {
                archived_view && archived_raw == null -> list_phase.loading
                role.is_default && !archived_view && !has_loaded -> list_phase.loading
                role.is_default && filtered.isEmpty() && show_channel -> list_phase.ready
                role.is_default && filtered.isEmpty() && list_filter == inbox_filter.unknown && !tabs_ready -> list_phase.loading
                role.is_default && filtered.isEmpty() -> list_phase.empty(list_filter)
                else -> list_phase.ready
            }
            val first_frame_held = graph.first_frame_held
            val ready_now = phase == list_phase.ready
            LaunchedEffect(ready_now, entries) {
                if (ready_now && !settled) {
                    withFrameNanos { }
                    delay(settle_delay_ms)
                    settled = true
                }
            }
            val item_motion = settled && !reduce_motion && motion_filter == list_filter
            LaunchedEffect(list_filter) {
                if (motion_filter != list_filter) {
                    withFrameNanos { }
                    withFrameNanos { }
                    delay(AsterDuration.medium_1.toLong())
                    motion_filter = list_filter
                }
            }
            LaunchedEffect(filter) {
                if (list_filter == filter) {
                    list_switching = false
                    if (list_alpha.value < 1f) list_alpha.snapTo(1f)
                    return@LaunchedEffect
                }
                list_switching = true
                try {
                    if (!reduce_motion) list_alpha.animateTo(0f, tween(tab_fade_out_ms, easing = AsterEasing.emphasized_exit))
                    if (filter == inbox_filter.archived) {
                        withTimeoutOrNull(tab_data_wait_ms) { snapshotFlow { archived_raw }.first { it != null } }
                    }
                    list_state.requestScrollToItem(0)
                    display_index = filter.ordinal
                    withFrameNanos { }
                } finally {
                    list_switching = false
                }
                if (reduce_motion) list_alpha.snapTo(1f) else list_alpha.animateTo(1f, tween(tab_fade_in_ms, easing = AsterEasing.emphasized_enter))
            }
            AnimatedContent(
                targetState = phase,
                transitionSpec = {
                    val fade_in_ms = if (reduce_motion || first_frame_held) AsterDuration.instant else phase_fade_in_ms
                    val fade_out_ms = if (reduce_motion || first_frame_held) AsterDuration.instant else phase_fade_out_ms
                    fadeIn(tween(fade_in_ms, easing = AsterEasing.emphasized_enter)) togetherWith
                        fadeOut(tween(fade_out_ms, easing = AsterEasing.emphasized_exit)) using null
                },
                contentKey = { if (it is list_phase.empty) "empty_${it.filter.name}" else it.toString() },
                label = "inbox_phase",
                modifier = Modifier.fillMaxSize(),
            ) { current ->
                val phase_settled = transition.currentState == transition.targetState
                SideEffect { graph.mark_inbox_composed(phase_settled && current != list_phase.loading) }
                when (current) {
                    list_phase.loading -> inbox_skeleton(
                        label = resources.getString(R.string.inbox_loading),
                        modifier = Modifier.fillMaxSize(),
                    )
                    is list_phase.empty -> inbox_empty_for(
                        filter = current.filter,
                        on_start_chat = on_new_message,
                        modifier = Modifier.padding(start = 32.dp, end = 32.dp, bottom = list_bottom_clearance + nav_bottom),
                    )
                    list_phase.ready -> key(list_filter) { LazyColumn(
                        state = list_state,
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer { alpha = list_alpha.value }
                            .pointerInput(nav_bottom) {
                                val edge = drag_edge.toPx()
                                val step = drag_max_step.toPx()
                                val bottom_edge = nav_bottom.toPx() + edge
                                awaitEachGesture {
                                    val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                                    drag.reset()
                                    drag.last_y = down.position.y
                                    try {
                                        while (true) {
                                            val event = awaitPointerEvent(PointerEventPass.Initial)
                                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                            if (!change.pressed) break
                                            if (!drag.armed) continue
                                            change.consume()
                                            val y = change.position.y
                                            drag.last_y = y
                                            drag_update(y)
                                            val bottom_start = size.height - bottom_edge
                                            drag_scroll = when {
                                                y < edge -> -step * ((edge - y) / edge).coerceIn(0f, 1f)
                                                y > bottom_start -> step * ((y - bottom_start) / edge).coerceIn(0f, 1f)
                                                else -> 0f
                                            }
                                        }
                                    } finally {
                                        drag_scroll = 0f
                                        drag.reset()
                                    }
                                }
                            },
                        contentPadding = PaddingValues(bottom = list_bottom_clearance + nav_bottom),
                    ) {
                        itemsIndexed(
                            entries,
                            key = { _, entry -> entry.id },
                            contentType = { _, entry -> if (entry is list_entry.channel) "aster_channel" else "conversation" },
                        ) { index, entry ->
                            val item_modifier = Modifier.animateItem(
                                fadeInSpec = if (item_motion) tween(motion_enter_ms, easing = AsterEasing.emphasized_enter) else null,
                                placementSpec = if (item_motion) tween(item_place_ms, easing = AsterEasing.emphasized_enter) else null,
                                fadeOutSpec = if (item_motion) tween(motion_exit_ms, easing = AsterEasing.emphasized_exit) else null,
                            )
                            val row_first = index == 0
                            val row_last = index == entries.lastIndex
                            if (entry !is list_entry.thread) {
                                aster_channel_row(
                                    state = channel_state,
                                    on_click = { if (select_mode) toggle(channel_select_id) else on_open_channel() },
                                    on_long_click = { long_select(channel_select_id, anchor = true) },
                                    on_long_click_label = select_long_label,
                                    is_first = row_first,
                                    is_last = row_last,
                                    selected = channel_select_id in selected,
                                    select_mode = select_mode,
                                    modifier = item_modifier,
                                )
                                return@itemsIndexed
                            }
                            val conversation = entry.conversation
                            val row_selected = conversation.thread_id in selected
                            val snippet = remember(conversation) { snippet_for(context, conversation) }
                            val time_label = remember(conversation.date, now, time_format) { time_format.list_time_label(conversation.date, now) }
                            val status = remember(conversation) { status_for(conversation) }
                            val avatar_description = remember(conversation.title) { resources.getString(R.string.contact_options_for, conversation.title) }
                            val row_shape = remember(row_first, row_last) { inbox_group_shape(row_first, row_last) }
                            val row_padding = remember(row_last) { conversation_card_padding(row_last) }
                            Box(item_modifier) {
                                val right = remember(settings.swipe_right_action, conversation, archived_view, colors, resources) {
                                    swipe_visual_for(settings.swipe_right_action, conversation, archived_view, colors, resources)
                                }
                                val left = remember(settings.swipe_left_action, conversation, archived_view, colors, resources) {
                                    swipe_visual_for(settings.swipe_left_action, conversation, archived_view, colors, resources)
                                }
                                swipe_action_row(
                                    start_label = right?.label.orEmpty(),
                                    end_label = left?.label.orEmpty(),
                                    start_icon = right?.icon ?: TablerIcons.Archive,
                                    end_icon = left?.icon ?: TablerIcons.Trash,
                                    start_color = right?.color ?: colors.accent_blue,
                                    end_color = left?.color ?: colors.danger,
                                    start_content_color = right?.content ?: colors.on_accent,
                                    end_content_color = left?.content ?: Color.White,
                                    on_swipe_start = { run_swipe(settings.swipe_right_action, conversation) },
                                    on_swipe_end = { run_swipe(settings.swipe_left_action, conversation) },
                                    start_enabled = right != null,
                                    end_enabled = left != null,
                                    start_removes = swipe_removes(settings.swipe_right_action),
                                    end_removes = swipe_removes(settings.swipe_left_action),
                                    enabled = role.is_default && !select_mode,
                                    list_scrolling = { list_state.isScrollInProgress },
                                    reset_token = reset_token,
                                    background_shape = row_shape,
                                    background_padding = row_padding,
                                ) {
                                    conversation_row(
                                        title = conversation.title,
                                        is_first = row_first,
                                        is_last = row_last,
                                        snippet = if (conversation.has_draft) list_snippet_text(conversation.snippet) else snippet,
                                        snippet_prefix = if (conversation.has_draft) draft_prefix else null,
                                        time_label = time_label,
                                        avatar_key = conversation.recipients.firstOrNull().orEmpty(),
                                        photo_uri = conversation.photo_uri,
                                        is_group = conversation.is_group,
                                        member_names = conversation.member_names,
                                        unread = conversation.is_unread,
                                        unread_count = conversation.unread_count,
                                        status = status,
                                        on_avatar_click = { sheet_thread = conversation.thread_id },
                                        avatar_description = avatar_description,
                                        pinned = conversation.pinned,
                                        muted = conversation.muted,
                                        selected = row_selected,
                                        select_mode = select_mode,
                                        on_click = {
                                            if (select_mode) toggle(conversation.thread_id) else on_open_thread(conversation.thread_id)
                                        },
                                        on_long_click_label = select_long_label,
                                        on_long_click = { long_select(conversation.thread_id, anchor = true) },
                                        on_press = { if (!select_mode) graph.conversations.prewarm_thread(conversation.thread_id) },
                                    )
                                }
                            }
                        }
                    } }
                }
            }
        }
        val dock_visible = role.is_default && !select_mode && !search_open
        val dock_enter = if (reduce_motion || !settled) {
            EnterTransition.None
        } else {
            slideInVertically(tween(motion_enter_ms, easing = AsterEasing.emphasized_enter)) { it } + fade_in
        }
        val dock_exit = if (reduce_motion) {
            ExitTransition.None
        } else {
            slideOutVertically(tween(motion_exit_ms, easing = AsterEasing.emphasized_exit)) { it } + fade_out
        }
        aster_jump_button(
            visible = far_down && dock_visible && !jumping,
            direction = aster_jump_direction.up,
            content_description = resources.getString(R.string.list_jump_to_top),
            on_click = { jump_to_top() },
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .navigationBarsPadding()
                .aster_side_insets()
                .padding(
                    end = inbox_dock_margin + (fab_size - aster_jump_button_size) / 2 - aster_jump_button_shadow_room,
                    bottom = inbox_dock_margin + fab_size + AsterSpacing.md - aster_jump_button_shadow_room,
                ),
        )
        androidx.compose.animation.AnimatedVisibility(
            visible = dock_visible,
            enter = dock_enter,
            exit = dock_exit,
            modifier = Modifier.align(Alignment.BottomCenter),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .aster_side_insets()
                    .padding(start = inbox_dock_margin, end = inbox_dock_margin, bottom = inbox_dock_margin),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Spacer(Modifier.weight(1f))
                compose_pill(
                    label = resources.getString(R.string.ui_start_chat),
                    description = resources.getString(R.string.inbox_new_conversation),
                    on_click = { compose_guard(on_new_message) },
                    expanded = { fab_expanded },
                    reduce_motion = reduce_motion,
                )
            }
        }
        search_overlay(
            visible = search_open,
            graph = graph,
            on_close = { search_open = false },
            on_open_thread = {
                search_open = false
                on_open_thread(it)
            },
            modifier = Modifier.fillMaxSize(),
            on_open_message = on_open_message?.let { open ->
                { thread_id: Long, key: String ->
                    search_open = false
                    open(thread_id, key)
                }
            },
            on_open_address = on_open_address?.let { open ->
                { address: String ->
                    search_open = false
                    open(address)
                }
            },
        )
    }

    val sheet = sheet_conversation
    if (sheet != null) {
        contact_options_sheet(
            title = sheet.title,
            recipients = sheet.recipients,
            avatar_key = sheet.recipients.firstOrNull().orEmpty(),
            is_group = sheet.is_group,
            pinned = sheet.pinned,
            muted = sheet.muted,
            blocked = sheet.blocked,
            can_modify = role.is_default,
            on_dismiss = { sheet_thread = null },
            on_pin = { request_pin(listOf(sheet.thread_id), it) },
            on_mute = { on_mute(sheet.thread_id, it) },
            on_block = { on_block(sheet.thread_id, it) },
            on_message = { on_open_thread(sheet.thread_id) },
            on_contacts_granted = { graph.contacts.invalidate() },
            on_delete = { request_delete(setOf(sheet.thread_id)) },
            on_open_settings = on_open_settings,
            photo_uri = sheet.photo_uri,
            member_names = sheet.member_names,
        )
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
                reset_token++
                delete(pending_delete)
                pending_delete = emptySet()
            },
        )
    }
}

@Composable
private fun list_header(
    show_select: Boolean,
    on_select: () -> Unit,
    on_search: () -> Unit,
    on_open_settings: () -> Unit,
    account_slot: (@Composable () -> Unit)?,
    show_spam: Boolean = false,
    spam_count: Int = 0,
    on_open_spam: () -> Unit = {},
    on_open_recycle: () -> Unit = {},
) {
    val colors = local_aster_colors.current
    val resources = LocalResources.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(header_height)
            .padding(start = inbox_header_inset, end = header_end_padding),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            modifier = Modifier
                .weight(1f)
                .padding(end = AsterSpacing.sm),
        ) {
            Image(
                painter = painterResource(R.drawable.aster_wordmark),
                contentDescription = null,
                modifier = Modifier
                    .height(header_wordmark_height)
                    .alignBy { (it.measuredHeight * header_wordmark_baseline).toInt() },
            )
            Text(
                text = resources.getString(R.string.list_title),
                color = colors.text_primary,
                fontSize = header_title_size,
                lineHeight = header_title_line,
                fontWeight = FontWeight.Normal,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .padding(start = header_wordmark_gap)
                    .alignByBaseline()
                    .semantics { heading() },
            )
        }
        AsterIconButton(
            icon = TablerIcons.Search,
            content_description = resources.getString(R.string.polish_inbox_search_hint),
            onClick = on_search,
            tint = colors.text_primary,
            icon_size = header_icon_size,
        )
        if (show_spam) {
            var menu_open by remember { mutableStateOf(false) }
            Box {
                AsterIconButton(
                    icon = TablerIcons.DotsVertical,
                    content_description = resources.getString(R.string.inbox_more_options),
                    onClick = { menu_open = true },
                    tint = colors.text_primary,
                    icon_size = header_icon_size,
                )
                aster_menu(
                    expanded = menu_open,
                    on_dismiss = { menu_open = false },
                ) {
                    if (show_select) {
                        aster_menu_item(
                            label = resources.getString(R.string.inbox_select),
                            icon = TablerIcons.ListCheck,
                            on_click = {
                                menu_open = false
                                on_select()
                            },
                        )
                    }
                    aster_menu_item(
                        label = resources.getString(R.string.spam_folder_title),
                        icon = TablerIcons.ShieldCheck,
                        count = spam_count,
                        on_click = {
                            menu_open = false
                            on_open_spam()
                        },
                    )
                    aster_menu_item(
                        label = resources.getString(R.string.local_recycle_bin_title),
                        icon = TablerIcons.Trash,
                        on_click = {
                            menu_open = false
                            on_open_recycle()
                        },
                    )
                }
            }
        } else if (show_select) {
            AsterIconButton(
                icon = TablerIcons.ListCheck,
                content_description = resources.getString(R.string.inbox_select),
                onClick = on_select,
                tint = colors.text_primary,
                icon_size = header_icon_size,
            )
        }
        if (account_slot == null) {
            AsterIconButton(
                icon = TablerIcons.Settings,
                content_description = resources.getString(R.string.list_settings),
                onClick = on_open_settings,
                tint = colors.text_primary,
                icon_size = header_icon_size,
            )
        } else {
            Box(
                modifier = Modifier.defaultMinSize(minWidth = header_touch_size, minHeight = header_touch_size),
                contentAlignment = Alignment.Center,
            ) {
                account_slot()
            }
        }
    }
}

@Composable
private fun filter_chips(
    filter: inbox_filter,
    show_unknown: Boolean,
    show_archived: Boolean,
    unread_total: Int,
    on_select: (inbox_filter) -> Unit,
) {
    val colors = local_aster_colors.current
    val resources = LocalResources.current
    val clear_label = resources.getString(R.string.inbox_filter_clear)
    fun pick(target: inbox_filter) = on_select(if (filter == target) inbox_filter.all else target)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(start = inbox_header_inset, end = inbox_header_inset, bottom = chip_row_bottom),
        horizontalArrangement = Arrangement.spacedBy(chip_gap),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        inbox_filter_chip(
            label = resources.getString(R.string.inbox_filter_all),
            active = filter == inbox_filter.all,
            on_click = { on_select(inbox_filter.all) },
        )
        inbox_filter_chip(
            label = resources.getString(R.string.inbox_filter_unread),
            active = filter == inbox_filter.unread,
            on_click = { pick(inbox_filter.unread) },
            clearable = true,
            clear_label = clear_label,
            count = unread_total,
            count_color = colors.unread_accent,
            count_description = if (unread_total > 0) resources.getString(R.string.inbox_filter_unread_count, unread_total) else null,
        )
        if (show_unknown) {
            inbox_filter_chip(
                label = resources.getString(R.string.polish_inbox_filter_unknown_spam),
                active = filter == inbox_filter.unknown,
                on_click = { pick(inbox_filter.unknown) },
                clearable = true,
                clear_label = clear_label,
            )
        }
        if (show_archived) {
            inbox_filter_chip(
                label = resources.getString(R.string.inbox_filter_archived),
                active = filter == inbox_filter.archived,
                on_click = { pick(inbox_filter.archived) },
                clearable = true,
                clear_label = clear_label,
            )
        }
    }
}

@Composable
private fun inbox_skeleton(label: String, modifier: Modifier = Modifier) {
    val colors = local_aster_colors.current
    val card = remember(colors) { inbox_card_color(colors) }
    val muted = remember(colors) { shift_lightness(card, if (colors.is_dark) 0.06f else -0.06f) }
    val bar_shape = remember { RoundedCornerShape(skeleton_line_height / 2) }
    Column(
        modifier = modifier
            .semantics { contentDescription = label },
    ) {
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
                Box(
                    modifier = Modifier
                        .size(inbox_avatar_size)
                        .background(muted, CircleShape),
                )
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(start = AsterSpacing.md),
                ) {
                    Box(
                        modifier = Modifier
                            .width(skeleton_title_width)
                            .height(skeleton_line_height)
                            .background(muted, bar_shape),
                    )
                    Spacer(Modifier.height(skeleton_line_gap))
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(skeleton_snippet_fraction)
                            .height(skeleton_line_height)
                            .background(muted, bar_shape),
                    )
                }
            }
        }
    }
}

@Composable
private fun inbox_empty_for(filter: inbox_filter, on_start_chat: () -> Unit, modifier: Modifier = Modifier) {
    val resources = LocalResources.current
    when (filter) {
        inbox_filter.all -> inbox_empty_template(
            glyph = TablerIcons.Message,
            title = resources.getString(R.string.inbox_empty_all_title),
            body = resources.getString(R.string.inbox_empty_all_body),
            action_label = resources.getString(R.string.inbox_empty_all_action),
            on_action = on_start_chat,
            modifier = modifier,
        )
        inbox_filter.unread -> inbox_empty_template(
            glyph = TablerIcons.Checks,
            title = resources.getString(R.string.inbox_empty_unread_title),
            modifier = modifier,
        )
        inbox_filter.unknown -> inbox_empty_template(
            glyph = TablerIcons.ShieldCheck,
            title = resources.getString(R.string.inbox_empty_unknown_title),
            body = resources.getString(R.string.inbox_empty_unknown_body),
            modifier = modifier,
        )
        inbox_filter.archived -> inbox_empty_template(
            glyph = TablerIcons.Archive,
            title = resources.getString(R.string.inbox_empty_archived_title),
            modifier = modifier,
        )
    }
}

@Composable
private fun compose_pill(
    label: String,
    description: String,
    on_click: () -> Unit,
    expanded: () -> Boolean,
    reduce_motion: Boolean,
    modifier: Modifier = Modifier,
) {
    val colors = local_aster_colors.current
    val interaction = remember { MutableInteractionSource() }
    val press_scale = remember_press_scale(interaction, dock_pressed_scale)
    val shape = remember { SquircleShape(fab_corner) }
    val show_label = expanded()
    Row(
        modifier = modifier
            .graphicsLayer {
                scaleX = press_scale.value
                scaleY = press_scale.value
            }
            .aster_shadow(aster_elevation.raised, shape)
            .height(fab_size)
            .widthIn(min = fab_size)
            .clip(shape)
            .background(colors.accent_blue)
            .clickable(
                interactionSource = interaction,
                indication = null,
                role = Role.Button,
                onClickLabel = description,
                onClick = on_click,
            )
            .semantics { contentDescription = label },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(modifier = Modifier.size(fab_size), contentAlignment = Alignment.Center) {
            Icon(
                imageVector = TablerIcons.Pencil,
                contentDescription = null,
                tint = colors.on_accent,
                modifier = Modifier.size(fab_icon_size),
            )
        }
        androidx.compose.animation.AnimatedVisibility(
            visible = show_label,
            enter = if (reduce_motion) {
                EnterTransition.None
            } else {
                fadeIn(tween(motion_enter_ms, easing = AsterEasing.emphasized_enter)) +
                    expandHorizontally(tween(motion_enter_ms, easing = AsterEasing.emphasized_enter), expandFrom = Alignment.Start, clip = false)
            },
            exit = if (reduce_motion) {
                ExitTransition.None
            } else {
                fadeOut(tween(motion_exit_ms, easing = AsterEasing.emphasized_exit)) +
                    shrinkHorizontally(tween(motion_exit_ms, easing = AsterEasing.emphasized_exit), shrinkTowards = Alignment.Start, clip = false)
            },
        ) {
            Text(
                text = label,
                color = colors.on_accent,
                fontSize = fab_label_size,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                modifier = Modifier.padding(end = fab_label_end),
            )
        }
    }
}

private fun snippet_for(context: Context, conversation: Conversation): String {
    val snippet = list_snippet_text(conversation.snippet)
    val body = snippet.ifBlank { attachment_label(context, conversation.attachment_type) }
    return when {
        conversation.has_draft -> context.getString(R.string.ui_list_draft_snippet, snippet)
        conversation.last_box == MessageBox.failed -> context.getString(R.string.list_not_sent)
        conversation.last_box == MessageBox.sent || conversation.last_box == MessageBox.outbox || conversation.last_box == MessageBox.queued ->
            if (body.isBlank()) body else context.getString(R.string.ui_list_you_snippet, body)
        else -> body
    }
}

private fun status_for(conversation: Conversation): row_status = when {
    conversation.has_draft -> row_status.draft
    conversation.last_box == MessageBox.failed -> row_status.failed
    conversation.last_box == MessageBox.outbox || conversation.last_box == MessageBox.queued -> row_status.sending
    conversation.last_box == MessageBox.sent -> row_status.sent
    else -> row_status.none
}

private fun attachment_label(context: Context, type: String?): String = when {
    type == null -> ""
    type.startsWith("image/") -> context.getString(R.string.list_snippet_photo)
    type.startsWith("video/") -> context.getString(R.string.list_snippet_video)
    type.startsWith("audio/") -> context.getString(R.string.list_snippet_audio)
    else -> context.getString(R.string.list_snippet_attachment)
}

private const val logo_settle_ms = 500L

internal fun logo_candidates(conversations: List<Conversation>, spam_ids: Set<Long>?): List<Conversation> =
    if (spam_ids == null) emptyList() else conversations.filterNot { it.blocked || it.thread_id in spam_ids }

internal const val max_list_snippet_chars = 280
private val snippet_breaks = Regex("\\s+")

internal fun list_snippet_text(text: String): String {
    val raw = text.trimStart()
    var end = minOf(raw.length, max_list_snippet_chars * 2)
    if (end < raw.length && end > 0 && Character.isHighSurrogate(raw[end - 1])) end--
    val flat = strip_bidi(raw.substring(0, end)).replace(snippet_breaks, " ").trim()
    if (flat.length <= max_list_snippet_chars && end >= raw.length) return flat
    var cut = minOf(flat.length, max_list_snippet_chars)
    if (cut > 0 && Character.isHighSurrogate(flat[cut - 1])) cut--
    return flat.substring(0, cut).trimEnd() + "\u2026"
}
