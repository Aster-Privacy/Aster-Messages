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

import android.os.SystemClock
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import compose.icons.TablerIcons
import compose.icons.tablericons.ArrowLeft
import compose.icons.tablericons.Check
import compose.icons.tablericons.Checks
import compose.icons.tablericons.History
import compose.icons.tablericons.Photo
import compose.icons.tablericons.Search
import compose.icons.tablericons.Trash
import compose.icons.tablericons.Video
import compose.icons.tablericons.X
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.astermail.android.design.AsterDuration
import org.astermail.android.design.AsterMaterial
import org.astermail.android.design.AsterSpacing
import org.astermail.android.design.AsterEasing
import org.astermail.android.design.SquircleShape
import org.astermail.android.design.aster_reduce_motion
import org.astermail.android.design.components.AsterAlertDialog
import org.astermail.android.design.components.AsterIconButton
import org.astermail.android.design.components.AsterSpinner
import org.astermail.android.design.components.DialogConfirmStyle
import org.astermail.android.design.components.aster_spinner_size
import org.astermail.android.design.components.remember_press_scale
import org.astermail.messages.sms.R
import org.astermail.messages.sms.SmsGraph
import org.astermail.messages.sms.search.ConversationHit
import org.astermail.messages.sms.search.MessageHit
import org.astermail.messages.sms.search.MessagePage
import org.astermail.messages.sms.search.PersonHit
import org.astermail.messages.sms.search.PhoneMatch
import org.astermail.messages.sms.search.SearchQuery
import org.astermail.messages.sms.search.SearchText
import org.astermail.messages.sms.search.media_kind
import org.astermail.messages.sms.search.search_delete_flow
import org.astermail.messages.sms.search.search_filter
import org.astermail.messages.sms.search.search_selection
import org.astermail.messages.sms.settings.LocalPrefs
import org.astermail.messages.sms.ui.list_snippet_text
import org.astermail.messages.sms.util.format_for_display
import org.astermail.android.design.hairline
import org.astermail.android.design.search_highlight

private const val overlay_exit_ms = 150
private const val overlay_enter_ms = 200
private val overlay_enter_easing = CubicBezierEasing(0.05f, 0.7f, 0.1f, 1f)
private const val search_debounce_ms = 150L
private const val chip_pressed_scale = 0.94f
private const val row_pressed_scale = 0.99f
private const val recent_conversation_limit = 8
private const val conversation_cap = 5
private const val message_cap = 20
private const val tap_guard_ms = 600L
private const val focus_attempts = 12
private const val min_number_digits = 3
private val field_height = 52.dp
private val field_margin = 16.dp
private val field_font_size = 16.sp
private val field_line_height = 22.sp
private val result_hairline_inset = 70.dp
private val result_avatar_size = 40.dp
private val person_avatar_size = 56.dp
private val person_cell_width = 76.dp
private val recent_row_height = 48.dp
private val contact_row_height = 60.dp
private val select_bar_height = 56.dp
private val selection_key_saver = listSaver<Set<String>, String>(save = { it.toList() }, restore = { it.toHashSet() })

@Immutable
internal data class search_results(
    val key: String = "",
    val recent: List<ConversationHit> = emptyList(),
    val conversations: List<ConversationHit> = emptyList(),
    val people: List<PersonHit> = emptyList(),
    val messages: MessagePage? = null,
    val conversations_done: Boolean = false,
) {
    val messages_done: Boolean
        get() = messages != null

    val has_results: Boolean
        get() = conversations.isNotEmpty() || people.isNotEmpty() || !messages?.hits.isNullOrEmpty()
}

@Composable
fun search_overlay(
    visible: Boolean,
    graph: SmsGraph,
    on_close: () -> Unit,
    on_open_thread: (Long) -> Unit,
    modifier: Modifier = Modifier,
    initial_query: String = "",
    on_open_message: ((Long, String) -> Unit)? = null,
    on_open_address: ((String) -> Unit)? = null,
) {
    val colors = AsterMaterial.colors
    val reduce_motion = aster_reduce_motion()
    var query by rememberSaveable { mutableStateOf(initial_query) }
    var filter by rememberSaveable { mutableStateOf<search_filter?>(null) }
    var results by remember { mutableStateOf(search_results()) }
    var generation by remember { mutableIntStateOf(0) }
    var conversations_expanded by rememberSaveable { mutableStateOf(false) }
    var messages_expanded by rememberSaveable { mutableStateOf(false) }
    var expand_key by rememberSaveable { mutableStateOf<String?>(null) }
    var selecting by rememberSaveable { mutableStateOf(false) }
    var selection by rememberSaveable(stateSaver = selection_key_saver) { mutableStateOf(emptySet<String>()) }
    var confirm_delete by rememberSaveable { mutableStateOf(false) }
    var field_autofocus by rememberSaveable { mutableStateOf(true) }
    val keyboard = LocalSoftwareKeyboardController.current
    var hidden by remember { mutableStateOf(emptySet<String>()) }
    var journal_hidden by remember { mutableStateOf(emptySet<String>()) }
    var last_tap by remember { mutableLongStateOf(0L) }
    val index_version by graph.search.index_version.collectAsState()
    val recent_searches by graph.recent_searches.entries.collectAsState()
    val role by graph.role.state.collectAsState()
    val current_close by rememberUpdatedState(on_close)
    val context = LocalContext.current
    val resources = LocalResources.current
    val scope = rememberCoroutineScope()
    val shown_messages = remember(results.messages, hidden, journal_hidden) {
        search_selection.visible(results.messages, hidden + journal_hidden)
    }
    val can_select = role.is_default && !shown_messages?.hits.isNullOrEmpty()

    fun exit_select() {
        selecting = false
        selection = emptySet()
        confirm_delete = false
    }

    BackHandler(enabled = visible, onBack = on_close)
    BackHandler(enabled = visible && selecting, onBack = ::exit_select)

    LaunchedEffect(visible) {
        if (visible) {
            graph.search.warm()
            graph.conversations.change_events.drop(1).collectLatest {
                graph.search.on_messages_changed()
                generation++
            }
        } else {
            delay(overlay_exit_ms.toLong())
            query = initial_query
            filter = null
            results = search_results()
            exit_select()
            hidden = emptySet()
            journal_hidden = emptySet()
            field_autofocus = true
        }
    }

    LaunchedEffect(query, filter) {
        val key = "$query|${filter?.name.orEmpty()}"
        if (expand_key != null && expand_key != key) {
            conversations_expanded = false
            messages_expanded = false
        }
        expand_key = key
    }

    LaunchedEffect(results.messages) {
        val page = results.messages ?: return@LaunchedEffect
        journal_hidden = withContext(Dispatchers.IO) { search_selection.pending_keys(graph.pending_deletes.entries()) }
        selection = search_selection.prune(selection, search_selection.visible(page, hidden + journal_hidden))
        if (selection.isEmpty()) confirm_delete = false
    }

    LaunchedEffect(selecting) {
        if (selecting) {
            field_autofocus = false
            keyboard?.hide()
        }
    }

    LaunchedEffect(role.is_default) {
        if (!role.is_default) exit_select()
    }

    LaunchedEffect(visible, query, filter, generation, index_version) {
        if (!visible) return@LaunchedEffect
        val parsed = SearchQuery(query)
        val active = filter
        val key = "${parsed.terms.joinToString(" ")}|${active?.name.orEmpty()}"
        if (parsed.is_empty && active == null) {
            results = search_results(key = key, recent = graph.search.recent_conversations(recent_conversation_limit))
            return@LaunchedEffect
        }
        val same = results.key == key
        val conversations = graph.search.conversations(parsed, active)
        results = search_results(
            key = key,
            conversations = conversations,
            people = if (same) results.people else emptyList(),
            messages = if (same) results.messages else null,
            conversations_done = true,
        )
        if (!same) delay(search_debounce_ms)
        val people = if (active == null && on_open_address != null) graph.search.people(parsed) else emptyList()
        val messages = graph.search.messages(parsed, active)
        results = results.copy(people = people, messages = messages)
    }

    fun guarded(action: () -> Unit) {
        val now = SystemClock.elapsedRealtime()
        if (now - last_tap < tap_guard_ms) return
        last_tap = now
        action()
    }

    val record_query: () -> Unit = {
        if (query.isNotBlank()) graph.recent_searches.record(query.trim())
    }

    val open_conversation: (Long) -> Unit = { thread_id ->
        guarded {
            record_query()
            on_open_thread(thread_id)
            current_close()
        }
    }

    val open_message: (MessageHit) -> Unit = { hit ->
        guarded {
            record_query()
            val handler = on_open_message
            if (handler != null) handler(hit.thread_id, hit.key) else on_open_thread(hit.thread_id)
            current_close()
        }
    }

    val open_address: ((String) -> Unit)? = on_open_address?.let { handler ->
        { address: String ->
            guarded {
                record_query()
                handler(address)
                current_close()
            }
        }
    }

    val toggle_message: (MessageHit) -> Unit = { hit -> selection = search_selection.toggle(selection, hit.key) }

    val start_select: (MessageHit?) -> Unit = { hit ->
        if (can_select) {
            selecting = true
            if (hit != null && hit.key !in selection) selection = selection + hit.key
        }
    }

    val toggle_all: () -> Unit = {
        val hits = shown_messages?.hits.orEmpty()
        if (search_selection.can_select_all(selection, hits)) messages_expanded = true
        selection = search_selection.toggle_all(selection, hits)
    }

    val run_delete: () -> Unit = run@{
        confirm_delete = false
        val hits = shown_messages?.hits.orEmpty()
        val targets = search_selection.targets(selection, hits, System.currentTimeMillis())
        if (targets.isEmpty() || !role.is_default) return@run
        val keys = hits.filter { it.key in selection }.mapTo(HashSet()) { it.key }
        hidden = hidden + keys
        exit_select()
        scope.launch {
            val flow = search_delete_flow(
                stage = { items -> graph.stage_pending_message_deletes(items) },
                commit = { items -> graph.commit_deletes(items) },
                forget = { done -> graph.search.forget_messages(done) },
            )
            val outcome = flow.run(targets)
            if (outcome.failed) {
                hidden = hidden - outcome.restored
                Toast.makeText(context, R.string.search_delete_failed, Toast.LENGTH_SHORT).show()
            } else if (outcome.deleted.isNotEmpty()) {
                Toast.makeText(
                    context,
                    resources.getQuantityString(R.plurals.integ_messages_deleted, outcome.deleted.size, outcome.deleted.size),
                    Toast.LENGTH_SHORT,
                ).show()
            }
            generation++
        }
    }

    AnimatedVisibility(
        visible = visible,
        enter = if (reduce_motion) {
            fadeIn(tween(AsterDuration.instant))
        } else {
            fadeIn(tween(overlay_enter_ms, easing = overlay_enter_easing))
        },
        exit = if (reduce_motion) {
            fadeOut(tween(AsterDuration.instant))
        } else {
            fadeOut(tween(overlay_exit_ms, easing = AsterEasing.emphasized_exit))
        },
        modifier = modifier,
    ) {
        Column(
            Modifier
                .fillMaxSize()
                .background(colors.bg_primary)
                .statusBarsPadding(),
        ) {
            if (selecting) {
                search_select_bar(
                    count = selection.size,
                    all_selected = !search_selection.can_select_all(selection, shown_messages?.hits.orEmpty()),
                    on_close = ::exit_select,
                    on_toggle_all = toggle_all,
                    on_delete = { if (selection.isNotEmpty()) confirm_delete = true },
                )
            } else {
                search_field(
                    query = query,
                    on_query_change = { query = it },
                    on_submit = record_query,
                    on_back = on_close,
                    autofocus = field_autofocus,
                )
                filter_chips(
                    active = filter,
                    on_toggle = { chosen -> filter = if (filter == chosen) null else chosen },
                )
            }
            results_list(
                results = results.copy(messages = shown_messages),
                query = query,
                filter = filter,
                recent_searches = if (query.isBlank() && filter == null) recent_searches else emptyList(),
                conversations_expanded = conversations_expanded,
                messages_expanded = messages_expanded,
                on_toggle_conversations = { conversations_expanded = !conversations_expanded },
                on_toggle_messages = { messages_expanded = !messages_expanded },
                on_pick_recent = { query = it },
                on_remove_recent = graph.recent_searches::remove,
                on_clear_recent = graph.recent_searches::clear,
                on_open_conversation = { thread_id -> if (!selecting) open_conversation(thread_id) },
                on_open_message = { hit -> if (selecting) toggle_message(hit) else open_message(hit) },
                on_open_address = open_address?.let { handler -> { address: String -> if (!selecting) handler(address) } },
                selection = search_row_selection(
                    active = selecting,
                    keys = selection,
                    enabled = can_select,
                    all_selected = !search_selection.can_select_all(selection, shown_messages?.hits.orEmpty()),
                    on_start = { start_select(null) },
                    on_long_press = { hit -> if (selecting) toggle_message(hit) else start_select(hit) },
                    on_toggle_all = toggle_all,
                ),
            )
        }
    }

    if (visible && confirm_delete && selection.isNotEmpty()) {
        val count = selection.size
        search_delete_dialog(
            count = count,
            recycle = remember(count) { LocalPrefs.recycle_bin_enabled(context) },
            on_dismiss = { confirm_delete = false },
            on_confirm = run_delete,
        )
    }
}

@Immutable
internal data class search_row_selection(
    val active: Boolean = false,
    val keys: Set<String> = emptySet(),
    val enabled: Boolean = false,
    val all_selected: Boolean = false,
    val on_start: () -> Unit = {},
    val on_long_press: (MessageHit) -> Unit = {},
    val on_toggle_all: () -> Unit = {},
)

@Composable
internal fun search_select_bar(
    count: Int,
    all_selected: Boolean,
    on_close: () -> Unit,
    on_toggle_all: () -> Unit,
    on_delete: () -> Unit,
) {
    val colors = AsterMaterial.colors
    val resources = LocalResources.current
    select_mode_top_bar(
        count_label = resources.getString(R.string.ui_selected_count, count),
        close_label = resources.getString(R.string.ui_select_close),
        on_close = on_close,
        inset_status_bar = false,
        height = select_bar_height,
        modifier = Modifier.padding(top = AsterSpacing.sm),
        trailing = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                AsterIconButton(
                    icon = TablerIcons.Checks,
                    content_description = resources.getString(
                        if (all_selected) R.string.ui_deselect_all else R.string.search_select_all_results,
                    ),
                    onClick = on_toggle_all,
                    tint = colors.text_primary,
                )
                AsterIconButton(
                    icon = TablerIcons.Trash,
                    content_description = resources.getString(R.string.action_delete),
                    onClick = on_delete,
                    enabled = count > 0,
                    tint = if (count > 0) colors.danger else colors.text_muted,
                )
            }
        },
    )
}

@Composable
internal fun search_delete_dialog(
    count: Int,
    recycle: Boolean,
    on_dismiss: () -> Unit,
    on_confirm: () -> Unit,
) {
    val resources = LocalResources.current
    AsterAlertDialog(
        on_dismiss = on_dismiss,
        title = resources.getQuantityString(R.plurals.thread_select_delete_title, count, count),
        message = resources.getQuantityString(
            if (recycle) R.plurals.thread_select_delete_body_recycle else R.plurals.thread_select_delete_body,
            count,
            count,
        ),
        confirm_label = resources.getString(R.string.action_delete),
        cancel_label = resources.getString(R.string.action_cancel),
        confirm_style = DialogConfirmStyle.destructive,
        on_confirm = on_confirm,
    )
}

@Composable
private fun search_field(
    query: String,
    on_query_change: (String) -> Unit,
    on_submit: () -> Unit,
    on_back: () -> Unit,
    autofocus: Boolean = true,
) {
    val colors = AsterMaterial.colors
    val resources = LocalResources.current
    val keyboard = LocalSoftwareKeyboardController.current
    val focus = remember { FocusRequester() }
    val field_style = remember(colors.text_primary) {
        TextStyle(
            color = colors.text_primary,
            fontSize = field_font_size,
            lineHeight = field_line_height,
            platformStyle = PlatformTextStyle(includeFontPadding = false),
            lineHeightStyle = LineHeightStyle(
                alignment = LineHeightStyle.Alignment.Center,
                trim = LineHeightStyle.Trim.None,
            ),
        )
    }

    LaunchedEffect(Unit) {
        if (!autofocus) return@LaunchedEffect
        repeat(focus_attempts) {
            withFrameNanos { }
            if (runCatching { focus.requestFocus() }.isSuccess) {
                keyboard?.show()
                return@LaunchedEffect
            }
        }
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = field_margin, end = field_margin, top = AsterSpacing.sm)
            .height(field_height)
            .clip(CircleShape)
            .background(search_field_bg_color(colors))
            .padding(start = AsterSpacing.xs, end = AsterSpacing.sm),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        field_icon_button(
            icon = TablerIcons.ArrowLeft,
            description = resources.getString(R.string.action_back),
            tint = colors.text_secondary,
            on_click = on_back,
        )
        Spacer(Modifier.width(AsterSpacing.xs))
        Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
            if (query.isEmpty()) {
                Text(
                    text = resources.getString(R.string.search_field_hint),
                    style = field_style.copy(color = colors.text_muted),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.clearAndSetSemantics { },
                )
            }
            BasicTextField(
                value = query,
                onValueChange = on_query_change,
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(
                    onSearch = {
                        on_submit()
                        keyboard?.hide()
                    },
                ),
                textStyle = field_style,
                cursorBrush = SolidColor(colors.accent_blue),
                modifier = Modifier
                    .fillMaxWidth()
                    .focusRequester(focus)
                    .semantics { contentDescription = resources.getString(R.string.search_field_hint) },
            )
        }
        if (query.isNotEmpty()) {
            Spacer(Modifier.width(AsterSpacing.xs))
            field_icon_button(
                icon = TablerIcons.X,
                description = resources.getString(R.string.ui_search_clear),
                tint = colors.text_secondary,
                on_click = {
                    on_query_change("")
                    runCatching { focus.requestFocus() }
                    keyboard?.show()
                },
            )
        } else {
            Icon(
                imageVector = TablerIcons.Search,
                contentDescription = null,
                tint = colors.text_muted,
                modifier = Modifier.padding(end = AsterSpacing.xs).size(20.dp),
            )
        }
    }
}

private enum class icon_button_size(val box: androidx.compose.ui.unit.Dp, val icon: androidx.compose.ui.unit.Dp) {
    regular(44.dp, 22.dp),
    compact(40.dp, 18.dp),
}

@Composable
private fun field_icon_button(
    icon: ImageVector,
    description: String,
    tint: Color,
    size: icon_button_size = icon_button_size.regular,
    on_click: () -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val press_scale = remember_press_scale(interaction, chip_pressed_scale)
    Box(
        modifier = Modifier
            .size(size.box)
            .graphicsLayer {
                scaleX = press_scale.value
                scaleY = press_scale.value
            }
            .clickable(
                interactionSource = interaction,
                indication = null,
                role = Role.Button,
                onClick = on_click,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = description,
            tint = tint,
            modifier = Modifier.size(size.icon),
        )
    }
}

private fun filter_label(filter: search_filter): Int = when (filter) {
    search_filter.unread -> R.string.search_filter_unread
    search_filter.unknown -> R.string.search_filter_unknown
    search_filter.photos -> R.string.search_filter_photos
    search_filter.videos -> R.string.search_filter_videos
    search_filter.links -> R.string.search_filter_links
    search_filter.places -> R.string.search_filter_places
    search_filter.codes -> R.string.search_filter_codes
}

@Composable
private fun filter_chips(
    active: search_filter?,
    on_toggle: (search_filter) -> Unit,
) {
    val resources = LocalResources.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(start = inbox_side_padding, end = inbox_side_padding, top = AsterSpacing.md, bottom = AsterSpacing.sm),
        horizontalArrangement = Arrangement.spacedBy(AsterSpacing.sm),
    ) {
        search_filter.entries.forEach { filter ->
            inbox_filter_chip(
                label = resources.getString(filter_label(filter)),
                active = active == filter,
                on_click = { on_toggle(filter) },
            )
        }
    }
}

@Composable
internal fun results_list(
    results: search_results,
    query: String,
    filter: search_filter?,
    recent_searches: List<String>,
    conversations_expanded: Boolean,
    messages_expanded: Boolean,
    on_toggle_conversations: () -> Unit,
    on_toggle_messages: () -> Unit,
    on_pick_recent: (String) -> Unit,
    on_remove_recent: (String) -> Unit,
    on_clear_recent: () -> Unit,
    on_open_conversation: (Long) -> Unit,
    on_open_message: (MessageHit) -> Unit,
    on_open_address: ((String) -> Unit)?,
    selection: search_row_selection = search_row_selection(),
) {
    val resources = LocalResources.current
    val keyboard = LocalSoftwareKeyboardController.current
    val list_state = rememberLazyListState()
    var scrolled_key by rememberSaveable { mutableStateOf<String?>(null) }
    val parsed = remember(query) { SearchQuery(query) }
    val idle = parsed.is_empty && filter == null
    val time_format = remember_aster_time_format()
    val now = remember(results) { System.currentTimeMillis() }

    LaunchedEffect(list_state.isScrollInProgress) {
        if (list_state.isScrollInProgress) keyboard?.hide()
    }

    LaunchedEffect(results.key) {
        if (results.key.isEmpty()) return@LaunchedEffect
        val moved = scrolled_key != null && scrolled_key != results.key
        scrolled_key = results.key
        if (moved && (list_state.firstVisibleItemIndex > 0 || list_state.firstVisibleItemScrollOffset > 0)) list_state.scrollToItem(0)
    }

    val digits = parsed.digits
    val number_row = on_open_address != null && digits != null && digits.length >= min_number_digits && filter == null &&
        results.conversations.none { hit -> hit.subtitle_is_number && PhoneMatch.score(hit.subtitle, digits) >= PhoneMatch.local }

    if (!idle && results.messages_done && !results.has_results && !number_row) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .imePadding()
                .padding(horizontal = AsterSpacing.xxl),
            contentAlignment = Alignment.Center,
        ) {
            inbox_empty_template(
                glyph = TablerIcons.Search,
                title = if (parsed.is_empty) {
                    resources.getString(R.string.search_no_filter_results)
                } else {
                    resources.getString(R.string.inbox_search_no_results_title, parsed.text)
                },
                body = if (parsed.is_empty) null else resources.getString(R.string.inbox_search_no_results_body),
            )
        }
        return
    }
    if (!idle && !results.conversations_done) {
        loading_box()
        return
    }
    if (idle && results.recent.isEmpty() && recent_searches.isEmpty()) {
        status_line(resources.getString(R.string.search_empty_hint))
        return
    }

    LazyColumn(
        state = list_state,
        modifier = Modifier
            .fillMaxSize()
            .imePadding(),
        contentPadding = PaddingValues(top = AsterSpacing.xs, bottom = 48.dp),
    ) {
        if (idle) {
            if (recent_searches.isNotEmpty()) {
                section_label(
                    key = "recent_searches",
                    label = resources.getString(R.string.search_section_recent_searches),
                    action = resources.getString(R.string.search_recent_clear),
                    on_action = on_clear_recent,
                )
                recent_search_rows(recent_searches, on_pick_recent, on_remove_recent)
            }
            if (results.recent.isNotEmpty()) {
                section_label("recent", resources.getString(R.string.search_section_recent))
                conversation_rows("recent", results.recent, emptyList(), time_format, now, on_open_conversation)
            }
            return@LazyColumn
        }

        if (number_row && digits != null && on_open_address != null) {
            item(key = "message_number", contentType = "number") {
                number_row(parsed.text, on_click = { on_open_address(parsed.text) })
            }
        }

        if (results.people.isNotEmpty() && on_open_address != null) {
            section_label("people", resources.getString(R.string.search_section_people))
            item(key = "people_strip", contentType = "people") {
                people_strip(results.people, parsed.terms, on_open_address)
            }
        }

        if (results.conversations.isNotEmpty()) {
            val shown = if (conversations_expanded) results.conversations else results.conversations.take(conversation_cap)
            section_label("conversations", resources.getString(R.string.search_section_conversations))
            conversation_rows("conversation", shown, parsed.terms, time_format, now, on_open_conversation)
            if (results.conversations.size > conversation_cap) {
                show_more_row("conversations_more", results.conversations.size, conversations_expanded, on_toggle_conversations)
            }
        }

        val page = results.messages
        if (page == null) {
            item(key = "messages_loading", contentType = "loading") { loading_row() }
        } else if (page.hits.isNotEmpty()) {
            val shown = if (messages_expanded) page.hits else page.hits.take(message_cap)
            val select_action = when {
                selection.active -> resources.getString(
                    if (selection.all_selected) R.string.ui_deselect_all else R.string.search_select_all_results,
                )
                selection.enabled -> resources.getString(R.string.search_select_messages)
                else -> null
            }
            section_label(
                key = "messages",
                label = resources.getString(R.string.search_section_messages),
                action = select_action,
                on_action = if (selection.active) selection.on_toggle_all else selection.on_start,
            )
            message_rows(shown, parsed.terms, time_format, now, on_open_message, selection)
            if (page.hits.size > message_cap) {
                show_more_row("messages_more", page.hits.size, messages_expanded, on_toggle_messages)
            }
        }
    }
}

@Composable
private fun loading_box() {
    val label = LocalResources.current.getString(R.string.inbox_search_searching)
    Box(
        modifier = Modifier
            .fillMaxSize()
            .imePadding()
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        AsterSpinner(size = aster_spinner_size.medium)
    }
}

@Composable
private fun loading_row() {
    val label = LocalResources.current.getString(R.string.search_searching_messages)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = AsterSpacing.lg)
            .semantics {
                contentDescription = label
                liveRegion = LiveRegionMode.Polite
            },
        contentAlignment = Alignment.Center,
    ) {
        AsterSpinner(size = aster_spinner_size.medium)
    }
}

@Composable
private fun status_line(text: String) {
    val colors = AsterMaterial.colors
    Box(
        modifier = Modifier
            .fillMaxSize()
            .imePadding()
            .padding(horizontal = AsterSpacing.xxl),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            color = colors.text_secondary,
            fontSize = 15.sp,
            textAlign = TextAlign.Center,
        )
    }
}

private fun LazyListScope.section_label(
    key: String,
    label: String,
    action: String? = null,
    on_action: (() -> Unit)? = null,
) {
    item(key = "label_$key", contentType = "label") {
        val colors = AsterMaterial.colors
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .animateItem()
                .padding(
                    start = inbox_side_padding,
                    end = inbox_side_padding - AsterSpacing.xs,
                    top = AsterSpacing.md,
                    bottom = AsterSpacing.xs,
                ),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = label,
                color = colors.text_tertiary,
                fontSize = 13.sp,
                lineHeight = 16.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier
                    .weight(1f)
                    .semantics { heading() },
            )
            if (action != null && on_action != null) {
                Text(
                    text = action,
                    color = colors.accent_blue,
                    fontSize = 13.sp,
                    lineHeight = 16.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier
                        .clip(SquircleShape(8.dp))
                        .clickable(role = Role.Button, onClick = on_action)
                        .heightIn(min = 32.dp)
                        .padding(horizontal = AsterSpacing.xs, vertical = AsterSpacing.xs),
                )
            }
        }
    }
}

private fun LazyListScope.show_more_row(key: String, total: Int, expanded: Boolean, on_toggle: () -> Unit) {
    item(key = key, contentType = "more") {
        val colors = AsterMaterial.colors
        val resources = LocalResources.current
        val interaction = remember { MutableInteractionSource() }
        Box(
            modifier = Modifier
                .animateItem()
                .fillMaxWidth()
                .flat_press(interaction, colors.bg_hover)
                .clickable(interactionSource = interaction, indication = null, role = Role.Button, onClick = on_toggle)
                .heightIn(min = recent_row_height)
                .padding(horizontal = inbox_side_padding),
            contentAlignment = Alignment.CenterStart,
        ) {
            Text(
                text = if (expanded) {
                    resources.getString(R.string.search_see_less)
                } else {
                    resources.getQuantityString(R.plurals.search_see_all, total, total)
                },
                color = colors.accent_blue,
                fontSize = 15.sp,
                lineHeight = 20.sp,
                fontWeight = FontWeight.SemiBold,
            )
        }
    }
}

private fun LazyListScope.recent_search_rows(
    entries: List<String>,
    on_pick: (String) -> Unit,
    on_remove: (String) -> Unit,
) {
    items(entries, key = { entry -> "recent_search_$entry" }, contentType = { "recent_search" }) { entry ->
        val colors = AsterMaterial.colors
        val resources = LocalResources.current
        val interaction = remember { MutableInteractionSource() }
        Row(
            modifier = Modifier
                .animateItem()
                .fillMaxWidth()
                .flat_press(interaction, colors.bg_hover)
                .clickable(
                    interactionSource = interaction,
                    indication = null,
                    role = Role.Button,
                    onClick = { on_pick(entry) },
                )
                .heightIn(min = recent_row_height)
                .padding(start = inbox_side_padding, end = AsterSpacing.xs),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = TablerIcons.History,
                contentDescription = null,
                tint = colors.text_tertiary,
                modifier = Modifier.size(20.dp),
            )
            Spacer(Modifier.width(14.dp))
            Text(
                text = entry,
                color = colors.text_primary,
                fontSize = 15.sp,
                lineHeight = 20.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            field_icon_button(
                icon = TablerIcons.X,
                description = resources.getString(R.string.search_recent_remove, entry),
                tint = colors.text_tertiary,
                size = icon_button_size.compact,
                on_click = { on_remove(entry) },
            )
        }
    }
}

@Composable
private fun number_row(text: String, on_click: () -> Unit) {
    val colors = AsterMaterial.colors
    val resources = LocalResources.current
    val display = remember(text) { format_for_display(text) }
    val interaction = remember { MutableInteractionSource() }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = contact_row_height)
            .flat_press(interaction, colors.bg_hover)
            .clickable(interactionSource = interaction, indication = null, role = Role.Button, onClick = on_click)
            .padding(horizontal = inbox_side_padding, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ContactAvatar(title = display, key = display, size = result_avatar_size)
        Spacer(Modifier.width(14.dp))
        Text(
            text = resources.getString(R.string.search_message_number, display),
            color = colors.accent_blue,
            fontSize = 15.sp,
            lineHeight = 20.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
private fun people_strip(people: List<PersonHit>, terms: List<String>, on_open: (String) -> Unit) {
    LazyRow(
        contentPadding = PaddingValues(horizontal = inbox_side_padding - AsterSpacing.xs),
        horizontalArrangement = Arrangement.spacedBy(AsterSpacing.xs),
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = AsterSpacing.xs),
    ) {
        items(people, key = { "${it.name}|${it.address}" }, contentType = { "person" }) { person ->
            person_cell(person, terms, on_click = { on_open(person.address) })
        }
    }
}

@Composable
private fun person_cell(person: PersonHit, terms: List<String>, on_click: () -> Unit) {
    val colors = AsterMaterial.colors
    val interaction = remember { MutableInteractionSource() }
    val name = remember(person.name, terms, colors) { highlight(person.name, terms, colors.search_highlight) }
    val description = "${person.name}, ${person.display_number}"
    Column(
        modifier = Modifier
            .width(person_cell_width)
            .clip(SquircleShape(14.dp))
            .flat_press(interaction, colors.bg_hover)
            .clickable(interactionSource = interaction, indication = null, role = Role.Button, onClick = on_click)
            .semantics(mergeDescendants = true) { contentDescription = description }
            .padding(vertical = AsterSpacing.sm, horizontal = AsterSpacing.xs),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        ContactAvatar(
            title = person.name,
            key = person.address,
            size = person_avatar_size,
            photo_uri = person.photo_uri,
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = name,
            color = colors.text_primary,
            fontSize = 13.sp,
            lineHeight = 16.sp,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
            modifier = Modifier.widthIn(max = person_cell_width),
        )
    }
}

private fun LazyListScope.conversation_rows(
    prefix: String,
    hits: List<ConversationHit>,
    terms: List<String>,
    time_format: aster_time_format,
    now: Long,
    on_open: (Long) -> Unit,
) {
    itemsIndexed(hits, key = { _, hit -> "${prefix}_${hit.thread_id}" }, contentType = { _, _ -> "conversation" }) { index, hit ->
        Box(Modifier.animateItem()) {
            conversation_row(
                hit = hit,
                terms = terms,
                time_label = remember(hit.date, now, time_format) { time_format.list_time_label(hit.date, now) },
                is_last = index == hits.lastIndex,
                on_click = { on_open(hit.thread_id) },
            )
        }
    }
}

@Composable
private fun conversation_row(
    hit: ConversationHit,
    terms: List<String>,
    time_label: String,
    is_last: Boolean,
    on_click: () -> Unit,
) {
    val colors = AsterMaterial.colors
    val resources = LocalResources.current
    val title = remember(hit.title, terms, colors) { highlight(hit.title, terms, colors.search_highlight) }
    val subtitle = remember(hit.subtitle, hit.subtitle_is_number, terms, colors) {
        if (hit.subtitle_is_number) {
            AnnotatedString(hit.subtitle, listOf(AnnotatedString.Range(SpanStyle(background = colors.search_highlight, fontWeight = FontWeight.SemiBold), 0, hit.subtitle.length)))
        } else {
            highlight(list_snippet_text(hit.subtitle), terms, colors.search_highlight)
        }
    }
    val flag = if (hit.flagged) resources.getString(R.string.search_flagged_label) else null
    val unread = if (hit.unread_count > 0) resources.getString(R.string.search_unread_count, hit.unread_count) else null
    result_row_frame(
        is_last = is_last,
        min_height = contact_row_height,
        description = listOfNotNull(hit.title, flag, hit.subtitle.takeIf { it.isNotEmpty() }, unread, time_label).joinToString(", "),
        on_click = on_click,
        avatar = {
            ContactAvatar(
                title = hit.title,
                key = hit.avatar_key,
                size = result_avatar_size,
                photo_uri = hit.photo_uri,
                is_group = hit.is_group,
                member_names = hit.member_names,
            )
        },
        title = title,
        bold_title = hit.unread_count > 0,
        time_label = time_label,
        body = with_flag(flag, subtitle),
        body_lines = 1,
    )
}

private fun LazyListScope.message_rows(
    hits: List<MessageHit>,
    terms: List<String>,
    time_format: aster_time_format,
    now: Long,
    on_open: (MessageHit) -> Unit,
    selection: search_row_selection,
) {
    itemsIndexed(hits, key = { _, hit -> "message_${hit.key}" }, contentType = { _, _ -> "message" }) { index, hit ->
        Box(Modifier.animateItem()) {
            message_row(
                hit = hit,
                terms = terms,
                time_label = remember(hit.date, now, time_format) { time_format.list_time_label(hit.date, now) },
                is_last = index == hits.lastIndex,
                on_click = { on_open(hit) },
                selecting = selection.active,
                selected = hit.key in selection.keys,
                on_long_click = if (selection.enabled || selection.active) ({ selection.on_long_press(hit) }) else null,
            )
        }
    }
}

@Composable
internal fun message_row(
    hit: MessageHit,
    terms: List<String>,
    time_label: String,
    is_last: Boolean,
    on_click: () -> Unit,
    selecting: Boolean = false,
    selected: Boolean = false,
    on_long_click: (() -> Unit)? = null,
) {
    val colors = AsterMaterial.colors
    val resources = LocalResources.current
    val content = remember(hit.snippet, hit.media) {
        hit.snippet.ifEmpty {
            when (hit.media) {
                media_kind.photo -> resources.getString(R.string.search_media_photo)
                media_kind.video -> resources.getString(R.string.search_media_video)
                media_kind.none -> ""
            }
        }
    }
    val line = remember(content, hit.outgoing, hit.sender) {
        when {
            hit.outgoing -> resources.getString(R.string.search_you_prefix, content)
            hit.sender != null -> resources.getString(R.string.search_sender_prefix, hit.sender, content)
            else -> content
        }
    }
    val skip = line.length - content.length
    val flag = if (hit.flagged) resources.getString(R.string.search_flagged_label) else null
    val body = remember(line, skip, terms, colors) { highlight(line, terms, colors.search_highlight, skip, colors.text_primary) }
    val title = remember(hit.title, terms, colors) { highlight(hit.title, terms, colors.search_highlight) }
    result_row_frame(
        is_last = is_last,
        min_height = inbox_row_min_height,
        description = listOfNotNull(hit.title, flag, line, time_label).joinToString(", "),
        on_click = on_click,
        on_long_click = on_long_click,
        state = when {
            !selecting -> null
            selected -> resources.getString(R.string.search_result_selected)
            else -> resources.getString(R.string.search_result_not_selected)
        },
        avatar = {
            if (selecting) {
                result_check(selected)
            } else {
                ContactAvatar(
                    title = hit.title,
                    key = hit.avatar_key,
                    size = result_avatar_size,
                    photo_uri = hit.photo_uri,
                    is_group = hit.is_group,
                    member_names = hit.member_names,
                )
            }
        },
        title = title,
        bold_title = false,
        time_label = time_label,
        body = with_flag(flag, body),
        body_lines = 2,
        media = hit.media,
    )
}

@Composable
private fun result_row_frame(
    is_last: Boolean,
    min_height: androidx.compose.ui.unit.Dp,
    description: String,
    on_click: () -> Unit,
    avatar: @Composable () -> Unit,
    on_long_click: (() -> Unit)? = null,
    state: String? = null,
    title: AnnotatedString,
    bold_title: Boolean,
    time_label: String,
    body: AnnotatedString,
    body_lines: Int,
    media: media_kind = media_kind.none,
) {
    val colors = AsterMaterial.colors
    val interaction = remember { MutableInteractionSource() }
    val hairline = colors.hairline
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = min_height)
            .flat_press(interaction, colors.bg_hover)
            .drawWithContent {
                drawContent()
                if (!is_last) {
                    val inset = result_hairline_inset.toPx()
                    val stroke = inbox_hairline_thickness.toPx()
                    val start_x = if (layoutDirection == LayoutDirection.Ltr) inset else 0f
                    val end_x = if (layoutDirection == LayoutDirection.Ltr) size.width else size.width - inset
                    drawRect(hairline, topLeft = Offset(start_x, size.height - stroke), size = Size(end_x - start_x, stroke))
                }
            }
            .combinedClickable(
                interactionSource = interaction,
                indication = null,
                role = Role.Button,
                onClick = on_click,
                onLongClick = on_long_click,
            )
            .clearAndSetSemantics {
                contentDescription = description
                if (state != null) stateDescription = state
            }
            .padding(horizontal = inbox_side_padding, vertical = 12.dp),
        verticalAlignment = if (body_lines > 1) Alignment.Top else Alignment.CenterVertically,
    ) {
        avatar()
        Spacer(Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = title,
                    color = colors.text_primary,
                    fontSize = 15.sp,
                    lineHeight = 20.sp,
                    fontWeight = if (bold_title) FontWeight.Bold else FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Spacer(Modifier.width(AsterSpacing.sm))
                Text(
                    text = time_label,
                    color = colors.text_tertiary,
                    fontSize = 13.sp,
                    lineHeight = 18.sp,
                    maxLines = 1,
                )
            }
            if (body.isNotEmpty()) {
                Spacer(Modifier.height(inbox_line_gap))
                Row(verticalAlignment = Alignment.Top) {
                    if (media != media_kind.none) {
                        Icon(
                            imageVector = if (media == media_kind.video) TablerIcons.Video else TablerIcons.Photo,
                            contentDescription = null,
                            tint = colors.text_tertiary,
                            modifier = Modifier
                                .padding(top = 2.dp, end = AsterSpacing.xs)
                                .size(16.dp),
                        )
                    }
                    Text(
                        text = body,
                        color = colors.text_secondary,
                        fontSize = 14.sp,
                        lineHeight = 20.sp,
                        maxLines = body_lines,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
    }
}

@Composable
private fun result_check(selected: Boolean) {
    val colors = AsterMaterial.colors
    val ring = colors.text_tertiary
    val accent = colors.accent_blue
    Box(
        modifier = Modifier
            .size(result_avatar_size)
            .drawBehind {
                val stroke = 2.dp.toPx()
                val radius = 12.dp.toPx()
                if (selected) {
                    drawCircle(color = accent, radius = radius)
                } else {
                    drawCircle(color = ring, radius = radius - stroke / 2f, style = Stroke(width = stroke))
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        if (selected) {
            Icon(imageVector = TablerIcons.Check, contentDescription = null, tint = colors.on_accent, modifier = Modifier.size(16.dp))
        }
    }
}

internal fun with_flag(flag: String?, body: AnnotatedString): AnnotatedString = when {
    flag == null -> body
    body.text.isEmpty() -> AnnotatedString(flag)
    else -> buildAnnotatedString {
        append(flag)
        append(" \u00b7 ")
        append(body)
    }
}

private fun highlight(
    text: String,
    terms: List<String>,
    color: Color,
    skip: Int = 0,
    prefix_color: Color? = null,
): AnnotatedString {
    if (text.isEmpty()) return AnnotatedString(text)
    val ranges = if (terms.isEmpty()) emptyList() else SearchText.match_ranges(text, terms).filter { it.first >= skip }
    if (ranges.isEmpty() && (skip == 0 || prefix_color == null)) return AnnotatedString(text)
    return buildAnnotatedString {
        var cursor = 0
        if (skip > 0 && prefix_color != null) {
            withStyle(SpanStyle(color = prefix_color)) { append(text.substring(0, skip)) }
            cursor = skip
        }
        ranges.forEach { range ->
            if (range.first < cursor) return@forEach
            append(text.substring(cursor, range.first))
            withStyle(SpanStyle(background = color, fontWeight = FontWeight.SemiBold)) {
                append(text.substring(range.first, range.last + 1))
            }
            cursor = range.last + 1
        }
        if (cursor < text.length) append(text.substring(cursor))
    }
}

@Composable
private fun Modifier.flat_press(interaction: MutableInteractionSource, pressed_color: Color): Modifier {
    val reduce_motion = aster_reduce_motion()
    val pressed by interaction.collectIsPressedAsState()
    val press_scale = remember_press_scale(interaction, row_pressed_scale)
    val tint by animateColorAsState(
        targetValue = if (pressed) pressed_color else pressed_color.copy(alpha = 0f),
        animationSpec = tween(if (reduce_motion) AsterDuration.instant else if (pressed) AsterDuration.tap_down else AsterDuration.tap_up),
        label = "search_row_press",
    )
    return this
        .graphicsLayer {
            scaleX = press_scale.value
            scaleY = press_scale.value
        }
        .drawBehind { drawRect(tint) }
}
