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
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import org.astermail.android.design.components.AsterSpinner
import org.astermail.android.design.components.aster_spinner_size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ripple
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import compose.icons.TablerIcons
import compose.icons.tablericons.ArrowRight
import compose.icons.tablericons.Check
import compose.icons.tablericons.GridDots
import compose.icons.tablericons.Keyboard
import compose.icons.tablericons.Phone
import compose.icons.tablericons.Users
import compose.icons.tablericons.X
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.CancellationException
import org.astermail.android.design.AsterDuration
import org.astermail.android.design.AsterEasing
import org.astermail.android.design.AsterMaterial
import org.astermail.android.design.AsterSpacing
import org.astermail.android.design.SquircleShape
import org.astermail.android.design.aster_reduce_motion
import org.astermail.android.design.aster_side_insets
import org.astermail.android.design.components.AsterBottomSheet
import org.astermail.android.design.components.AsterSheetRow
import org.astermail.android.design.components.AsterTopBar
import org.astermail.android.design.components.remember_press_scale
import org.astermail.android.design.mirror_in_rtl
import org.astermail.messages.sms.R
import org.astermail.messages.sms.contacts.hidden_number_label
import org.astermail.messages.sms.contacts.local_hide_contact_numbers
import org.astermail.messages.sms.contacts.remember_number_hidden
import org.astermail.messages.sms.util.SafeLog
import org.astermail.messages.sms.SmsGraph
import org.astermail.messages.sms.contacts.format_address
import org.astermail.messages.sms.model.Conversation
import org.astermail.messages.sms.ui.components.ContactAvatar
import org.astermail.messages.sms.ui.components.conversation_card_padding
import org.astermail.messages.sms.ui.components.inbox_avatar_size
import org.astermail.messages.sms.ui.components.inbox_avatar_text_gap
import org.astermail.messages.sms.ui.components.inbox_card_color
import org.astermail.messages.sms.ui.components.inbox_card_content_padding
import org.astermail.messages.sms.ui.components.inbox_card_horizontal_margin
import org.astermail.messages.sms.ui.components.inbox_card_pressed_color
import org.astermail.messages.sms.ui.components.inbox_chip_height
import org.astermail.messages.sms.ui.components.inbox_group_shape
import org.astermail.messages.sms.ui.components.inbox_header_inset
import org.astermail.messages.sms.ui.components.inbox_line_gap
import org.astermail.messages.sms.ui.components.inbox_row_min_height
import org.astermail.messages.sms.ui.components.inbox_row_vertical_padding
import org.astermail.messages.sms.ui.composer.incognito_text_input
import org.astermail.messages.sms.util.comparison_key
import kotlin.math.roundToInt

private val new_hit = 48.dp
private val new_chip_avatar = 20.dp
private val new_chip_remove = 22.dp
private val new_chip_text_max = 220.dp
private val new_field_min_width = 140.dp
private val new_to_row_min = 52.dp
private val new_to_label_width = AsterSpacing.lg + 56.dp
private val new_header_inset = inbox_card_horizontal_margin + inbox_header_inset
private const val new_reveal_timeout_ms = 400L
private const val new_hidden_scale = 0.8f
private const val new_exit_ms = 150
private val new_bubble_size = 56.dp
private val new_scroller_width = 28.dp
private val new_scroller_letter = 20.dp
private const val new_autofocus_delay_ms = 280L
private const val new_press_scale = 0.92f
private const val new_scroller_min_contacts = 30
private const val new_open_guard_ms = 800L
private val new_recent_avatar = 56.dp
private val new_recent_width = 72.dp

private sealed class new_row(val key: String, val content_type: String) {
    class permission : new_row("permission", "card")
    class create_group : new_row("create_group", "action")
    class recent(val items: List<Conversation>) : new_row("recent_strip", "recent")
    class header(val text: Int) : new_row("header_$text", "header")
    class send_to(val address: String) : new_row("send_to", "person")
    class thread(val item: Conversation, val first: Boolean, val last: Boolean) : new_row("thread_${item.thread_id}", "person")
    class letter(val letter: String) : new_row("letter_$letter", "letter")
    class contact(val item: directory_contact, val first: Boolean, val last: Boolean) : new_row("contact_${item.id}", "person")
    class empty : new_row("empty", "empty")
}

@OptIn(ExperimentalLayoutApi::class, ExperimentalFoundationApi::class)
@Composable
fun NewConversationScreen(
    graph: SmsGraph,
    on_back: () -> Unit,
    on_start: (thread_id: Long?, recipients: List<String>) -> Unit,
) {
    val colors = AsterMaterial.colors
    val context = LocalContext.current
    val resources = LocalResources.current
    val reduce_motion = aster_reduce_motion()
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current
    val keyboard = LocalSoftwareKeyboardController.current
    val vm: NewConversationViewModel = viewModel(
        factory = viewModelFactory { initializer { NewConversationViewModel(graph, createSavedStateHandle()) } },
    )
    val query by vm.query.collectAsStateWithLifecycle()
    val group_mode by vm.group_mode.collectAsStateWithLifecycle()
    val dial_pad by vm.dial_pad.collectAsStateWithLifecycle()
    val recipients by vm.recipients.collectAsStateWithLifecycle()
    val has_permission by vm.has_permission.collectAsStateWithLifecycle()
    val directory by vm.directory.collectAsStateWithLifecycle()
    val top_contacts by vm.top_contacts.collectAsStateWithLifecycle()
    val conversation_matches by vm.conversation_matches.collectAsStateWithLifecycle()

    var field by remember { mutableStateOf(TextFieldValue(query, TextRange(query.length))) }
    var consumed_entry by remember { mutableStateOf("") }
    var starting by remember { mutableStateOf(false) }
    var picker_contact by remember { mutableStateOf<directory_contact?>(null) }
    var asked_once by rememberSaveable { mutableStateOf(false) }
    var requesting_permission by remember { mutableStateOf(false) }
    var dial_epoch by remember { mutableIntStateOf(0) }
    val focus_requester = remember { FocusRequester() }
    val list_state = rememberLazyListState()
    val dragging_list by list_state.interactionSource.collectIsDraggedAsState()
    val recipient_keys = remember(recipients) { recipients.map { comparison_key(it.address) }.toSet() }

    LifecycleResumeEffect(Unit) {
        vm.refresh_permission()
        onPauseOrDispose { }
    }
    LaunchedEffect(query) {
        if (query != field.text && query == vm.query.value) field = TextFieldValue(query, TextRange(query.length))
    }
    LaunchedEffect(Unit) {
        delay(new_autofocus_delay_ms)
        val focused = try {
            focus_requester.requestFocus()
            true
        } catch (e: IllegalStateException) {
            false
        }
        if (focused) keyboard?.show()
    }
    LaunchedEffect(dial_epoch) {
        if (dial_epoch == 0) return@LaunchedEffect
        withFrameNanos { }
        val focused = try {
            focus_requester.requestFocus()
            true
        } catch (e: IllegalStateException) {
            false
        }
        if (focused) keyboard?.show()
    }
    LaunchedEffect(dragging_list) {
        if (dragging_list) keyboard?.hide()
    }
    BackHandler(enabled = group_mode && recipients.isEmpty()) {
        vm.set_group_mode(false)
    }

    val request_contacts = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        requesting_permission = false
        vm.refresh_permission()
        if (!granted) asked_once = true
    }

    fun sync_field() {
        val current = vm.query.value
        if (current != field.text) field = TextFieldValue(current, TextRange(current.length))
    }

    fun start_with(addresses: List<String>) {
        if (addresses.isEmpty() || starting) return
        starting = true
        scope.launch {
            try {
                val id = try {
                    vm.resolve_thread(addresses)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    SafeLog.w("thread lookup failed", e)
                    null
                }
                on_start(id, addresses)
            } finally {
                starting = false
            }
        }
    }

    fun pick(recipient: picked_recipient) {
        if (!group_mode && recipients.isEmpty()) {
            start_with(listOf(recipient.address))
        } else {
            vm.toggle(recipient)
            sync_field()
        }
    }

    fun open_contact(contact: directory_contact) {
        val picked_number = contact.numbers.firstOrNull { comparison_key(it.address) in recipient_keys }
        when {
            picked_number != null -> vm.remove(picked_number.address)
            contact.numbers.size == 1 -> pick(picked_recipient(contact.numbers[0].address, contact.name, contact.photo_uri))
            contact.numbers.isNotEmpty() -> picker_contact = contact
        }
    }

    fun open_thread(conversation: Conversation) {
        val address = conversation.recipients.firstOrNull() ?: return
        if (!group_mode && recipients.isEmpty()) {
            if (starting) return
            starting = true
            on_start(conversation.thread_id, conversation.recipients)
            scope.launch {
                delay(new_open_guard_ms)
                starting = false
            }
        } else {
            vm.toggle(picked_recipient(address, conversation.title, conversation.photo_uri))
            sync_field()
        }
    }

    fun submit() {
        val text = field.text
        val match_count = directory.sections.sumOf { it.contacts.size }
        when {
            is_typed_address(text) -> {
                val value = typed_address_value(text)
                pick(picked_recipient(value, format_address(context, value), null))
            }
            text.isBlank() && recipients.isNotEmpty() -> start_with(recipients.map { it.address })
            text.isNotBlank() && match_count == 1 -> open_contact(directory.sections.first().contacts.first())
        }
    }

    fun request_permission() {
        if (requesting_permission) return
        val activity = context.find_activity()
        val blocked = asked_once && activity != null && !activity.shouldShowRequestPermissionRationale(Manifest.permission.READ_CONTACTS)
        if (blocked) {
            val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null))
            org.astermail.messages.sms.contacts.launch(context, intent)
        } else {
            requesting_permission = true
            request_contacts.launch(Manifest.permission.READ_CONTACTS)
        }
    }

    val blank = query.isBlank()
    val rows = remember(blank, query, has_permission, group_mode, top_contacts, conversation_matches, directory) {
        buildList {
            if (!has_permission) add(new_row.permission())
            if (is_typed_address(query)) add(new_row.send_to(typed_address_value(query)))
            if (blank) {
                if (!group_mode) add(new_row.create_group())
                if (top_contacts.isNotEmpty()) {
                    add(new_row.header(R.string.new_conversation_recent_contacts))
                    add(new_row.recent(top_contacts))
                }
            } else {
                val threads = conversation_matches.filter { !has_permission || !it.is_known_contact }
                if (threads.isNotEmpty()) {
                    add(new_row.header(R.string.new_conversation_recent))
                    threads.forEachIndexed { index, item ->
                        add(new_row.thread(item, index == 0, index == threads.lastIndex))
                    }
                }
            }
            if (directory.sections.isNotEmpty()) {
                if (blank) add(new_row.header(R.string.new_conversation_all_contacts))
                directory.sections.forEach { section ->
                    add(new_row.letter(section.letter))
                    section.contacts.forEachIndexed { index, item ->
                        add(new_row.contact(item, index == 0, index == section.contacts.lastIndex))
                    }
                }
            }
            if (!blank && directory.ready && none { it is new_row.contact || it is new_row.thread || it is new_row.send_to }) {
                add(new_row.empty())
            }
        }
    }
    val letter_indices = remember(rows) {
        rows.mapIndexedNotNull { index, row -> (row as? new_row.letter)?.let { it.letter to index } }
    }
    val ime_visible = WindowInsets.isImeVisible
    val show_scroller = blank && !ime_visible && directory.total > new_scroller_min_contacts && letter_indices.size > 1
    var list_revealed by remember { mutableStateOf(false) }
    LaunchedEffect(directory.ready) {
        if (directory.ready && !list_revealed) {
            withFrameNanos { }
            list_revealed = true
        }
    }
    LaunchedEffect(Unit) {
        delay(new_reveal_timeout_ms)
        list_revealed = true
    }
    val list_alpha = animateFloatAsState(
        targetValue = if (list_revealed) 1f else 0f,
        animationSpec = if (reduce_motion) snap() else tween(AsterDuration.short_4, easing = AsterEasing.emphasized_enter),
        label = "new_list_reveal",
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.bg_primary)
            .aster_side_insets()
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Bottom)),
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            AsterTopBar(
                title = stringResource(if (group_mode) R.string.new_conversation_group_title else R.string.thread_new_title),
                on_back = {
                    if (group_mode && recipients.isEmpty()) vm.set_group_mode(false) else on_back()
                },
                trailing = if (group_mode) {
                    {
                        Text(
                            text = stringResource(R.string.ui_selected_count, recipients.size),
                            color = colors.text_tertiary,
                            style = MaterialTheme.typography.labelLarge,
                            maxLines = 1,
                            modifier = Modifier.padding(end = AsterSpacing.md),
                        )
                    }
                } else {
                    null
                },
            )
            new_to_field(
                field = field,
                on_field_change = { value ->
                    val entry = parse_recipient_entry(value.text, field.text, consumed_entry)
                    consumed_entry = entry.consumed
                    if (entry.addresses.isNotEmpty()) {
                        vm.add_all(entry.addresses.map { picked_recipient(it, format_address(context, it), null) })
                    }
                    field = if (entry.remainder == value.text) value else TextFieldValue(entry.remainder, TextRange(entry.remainder.length))
                    if (entry.remainder != vm.query.value) vm.set_query(entry.remainder)
                },
                recipients = recipients,
                dial_pad = dial_pad,
                focus_requester = focus_requester,
                on_remove = { vm.remove(it) },
                on_toggle_dial_pad = {
                    vm.toggle_dial_pad()
                    dial_epoch++
                },
                on_submit = { submit() },
                on_focus_field = {
                    val focused = try {
                        focus_requester.requestFocus()
                        true
                    } catch (e: IllegalStateException) {
                        false
                    }
                    if (focused) keyboard?.show()
                },
            )
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
            ) {
                if (list_revealed) {
                    LazyColumn(
                        state = list_state,
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer { alpha = list_alpha.value },
                        contentPadding = PaddingValues(
                            top = AsterSpacing.sm,
                            bottom = if (recipients.isNotEmpty()) 104.dp else AsterSpacing.lg,
                            end = if (show_scroller) new_scroller_width else 0.dp,
                        ),
                    ) {
                        rows.forEach { row ->
                            if (row is new_row.letter) {
                                stickyHeader(key = row.key, contentType = row.content_type) {
                                    new_letter_header(row.letter)
                                }
                            } else {
                                item(key = row.key, contentType = row.content_type) {
                                    val animated = if (reduce_motion) {
                                        Modifier
                                    } else {
                                        Modifier.animateItem(fadeInSpec = tween(AsterDuration.short_4), placementSpec = null, fadeOutSpec = tween(AsterDuration.short_2))
                                    }
                                    when (row) {
                                        is new_row.permission -> new_permission_card(
                                            on_allow = { request_permission() },
                                            modifier = animated,
                                        )
                                        is new_row.create_group -> new_action_row(
                                            icon = TablerIcons.Users,
                                            label = stringResource(R.string.new_conversation_create_group),
                                            on_click = { if (!group_mode) vm.set_group_mode(true) },
                                            modifier = animated,
                                        )
                                        is new_row.header -> new_section_header(stringResource(row.text), animated)
                                        is new_row.recent -> new_recent_strip(
                                            items = row.items,
                                            selected_keys = if (group_mode || recipients.isNotEmpty()) recipient_keys else null,
                                            on_click = { open_thread(it) },
                                            modifier = animated,
                                        )
                                        is new_row.send_to -> {
                                            val formatted = remember(row.address) { format_address(context, row.address) }
                                            new_person_row(
                                                title = stringResource(R.string.new_conversation_send_to, formatted),
                                                subtitle = null,
                                                avatar_title = formatted,
                                                avatar_key = row.address,
                                                photo_uri = null,
                                                selected = if (group_mode || recipients.isNotEmpty()) comparison_key(row.address) in recipient_keys else null,
                                                first = true,
                                                last = true,
                                                on_click = { pick(picked_recipient(row.address, formatted, null)) },
                                            )
                                        }
                                        is new_row.thread -> {
                                            val address = row.item.recipients.firstOrNull().orEmpty()
                                            val formatted = remember(address) { format_address(context, address) }
                                            val number_hidden = remember_number_hidden(graph.contacts, address)
                                            new_person_row(
                                                title = row.item.title,
                                                subtitle = formatted.takeIf { !number_hidden && it.isNotBlank() && it != row.item.title && address != row.item.title },
                                                avatar_title = row.item.title,
                                                avatar_key = address,
                                                photo_uri = row.item.photo_uri,
                                                selected = if (group_mode || recipients.isNotEmpty()) comparison_key(address) in recipient_keys else null,
                                                first = row.first,
                                                last = row.last,
                                                on_click = { open_thread(row.item) },
                                            )
                                        }
                                        is new_row.contact -> {
                                            val item = row.item
                                            val subtitle = if (item.numbers.size == 1) {
                                                item.numbers[0].let { number ->
                                                    when {
                                                        local_hide_contact_numbers.current -> number.label.takeIf { it.isNotBlank() }
                                                        number.label.isBlank() -> number.display
                                                        else -> stringResource(R.string.new_conversation_number_label, number.label, number.display)
                                                    }
                                                }
                                            } else {
                                                resources.getQuantityString(R.plurals.new_conversation_numbers, item.numbers.size, item.numbers.size)
                                            }
                                            new_person_row(
                                                title = item.name,
                                                subtitle = subtitle,
                                                avatar_title = item.name,
                                                avatar_key = item.avatar_key,
                                                photo_uri = item.photo_uri,
                                                selected = if (group_mode || recipients.isNotEmpty()) item.numbers.any { comparison_key(it.address) in recipient_keys } else null,
                                                first = row.first,
                                                last = row.last,
                                                on_click = { open_contact(item) },
                                            )
                                        }
                                        is new_row.empty -> Text(
                                            text = stringResource(R.string.new_conversation_no_matches),
                                            color = colors.text_secondary,
                                            fontSize = 15.sp,
                                            lineHeight = 20.sp,
                                            textAlign = TextAlign.Center,
                                            modifier = animated
                                                .fillMaxWidth()
                                                .padding(horizontal = 24.dp, vertical = 40.dp),
                                        )
                                        is new_row.letter -> Unit
                                    }
                                }
                            }
                        }
                    }
                }
                if (show_scroller && list_revealed) {
                    new_letter_scroller(
                        letters = letter_indices.map { it.first },
                        on_letter = { index ->
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            val target = letter_indices.getOrNull(index)?.second ?: return@new_letter_scroller
                            scope.launch { list_state.scrollToItem(target) }
                        },
                    )
                }
            }
        }
        AnimatedVisibility(
            visible = recipients.isNotEmpty(),
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(AsterSpacing.lg),
            enter = if (reduce_motion) {
                EnterTransition.None
            } else {
                scaleIn(initialScale = new_hidden_scale, animationSpec = tween(AsterDuration.short_4, easing = AsterEasing.emphasized_enter)) +
                    fadeIn(tween(AsterDuration.short_4, easing = AsterEasing.emphasized_enter))
            },
            exit = if (reduce_motion) {
                ExitTransition.None
            } else {
                scaleOut(targetScale = new_hidden_scale, animationSpec = tween(new_exit_ms, easing = AsterEasing.emphasized_exit)) +
                    fadeOut(tween(new_exit_ms, easing = AsterEasing.emphasized_exit))
            },
        ) {
            new_start_button(
                starting = starting,
                group_mode = group_mode,
                on_click = { start_with(recipients.map { it.address }) },
            )
        }
    }

    picker_contact?.let { contact ->
        AsterBottomSheet(
            on_dismiss = { picker_contact = null },
            title = contact.name,
            subtitle = stringResource(R.string.new_conversation_choose_number),
        ) {
            val hide = local_hide_contact_numbers.current
            val labels = contact.numbers.map { it.label }
            contact.numbers.forEach { number ->
                AsterSheetRow(
                    label = if (hide) hidden_number_label(resources, number.label, number.address, labels) else number.display,
                    icon = TablerIcons.Phone,
                    subtitle = number.label.takeUnless { hide },
                    on_click = {
                        if (picker_contact === contact) {
                            picker_contact = null
                            pick(picked_recipient(number.address, contact.name, contact.photo_uri))
                        }
                    },
                )
            }
        }
    }
}

private tailrec fun Context.find_activity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.find_activity()
    else -> null
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun new_to_field(
    field: TextFieldValue,
    on_field_change: (TextFieldValue) -> Unit,
    recipients: List<picked_recipient>,
    dial_pad: Boolean,
    focus_requester: FocusRequester,
    on_remove: (String) -> Unit,
    on_toggle_dial_pad: () -> Unit,
    on_submit: () -> Unit,
    on_focus_field: () -> Unit,
) {
    val colors = AsterMaterial.colors
    val reduce_motion = aster_reduce_motion()
    val chips = remember { mutableStateListOf<picked_recipient>().apply { addAll(recipients) } }
    val initial_keys = remember { recipients.map { it.address }.toMutableSet() }
    LaunchedEffect(recipients) {
        recipients.forEach { recipient ->
            if (chips.none { it.address == recipient.address }) chips.add(recipient)
        }
    }
    val field_interaction = remember { MutableInteractionSource() }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = new_to_row_min)
            .clickable(interactionSource = field_interaction, indication = null, onClick = on_focus_field)
            .padding(end = AsterSpacing.xs),
        verticalAlignment = Alignment.Top,
    ) {
        Box(
            modifier = Modifier
                .width(new_to_label_width)
                .heightIn(min = new_to_row_min)
                .padding(start = AsterSpacing.lg),
            contentAlignment = Alignment.CenterStart,
        ) {
            Text(
                text = stringResource(R.string.new_conversation_to),
                color = colors.text_tertiary,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
            )
        }
        FlowRow(
            modifier = Modifier
                .weight(1f)
                .padding(vertical = (new_to_row_min - inbox_chip_height) / 2)
                .let { if (reduce_motion) it else it.animateContentSize(tween(AsterDuration.short_4, easing = AsterEasing.standard_in_out)) },
            horizontalArrangement = Arrangement.spacedBy(AsterSpacing.xs),
            verticalArrangement = Arrangement.spacedBy(AsterSpacing.xs),
        ) {
            chips.toList().forEach { chip ->
                key(chip.address) {
                    val present = recipients.any { it.address == chip.address }
                    val state = remember { MutableTransitionState(initial_keys.remove(chip.address)) }
                    state.targetState = present
                    LaunchedEffect(state.isIdle, state.currentState, present) {
                        if (!present && state.isIdle && !state.currentState) {
                            chips.removeAll { it.address == chip.address }
                        }
                    }
                    AnimatedVisibility(
                        visibleState = state,
                        enter = if (reduce_motion) {
                            EnterTransition.None
                        } else {
                            scaleIn(initialScale = new_hidden_scale, animationSpec = tween(AsterDuration.short_4, easing = AsterEasing.emphasized_enter)) +
                                fadeIn(tween(AsterDuration.short_4, easing = AsterEasing.emphasized_enter))
                        },
                        exit = if (reduce_motion) {
                            ExitTransition.None
                        } else {
                            shrinkHorizontally(shrinkTowards = Alignment.Start, animationSpec = tween(AsterDuration.short_4, easing = AsterEasing.standard_in_out)) +
                                scaleOut(targetScale = new_hidden_scale, animationSpec = tween(new_exit_ms, easing = AsterEasing.emphasized_exit)) +
                                fadeOut(tween(new_exit_ms, easing = AsterEasing.emphasized_exit))
                        },
                    ) {
                        new_recipient_chip(recipient = chip, on_remove = { on_remove(chip.address) })
                    }
                }
            }
            Box(
                modifier = Modifier
                    .weight(1f)
                    .widthIn(min = new_field_min_width)
                    .heightIn(min = inbox_chip_height),
                contentAlignment = Alignment.CenterStart,
            ) {
                if (field.text.isEmpty() && recipients.isEmpty()) {
                    Text(
                        text = stringResource(R.string.new_conversation_hint),
                        color = colors.text_muted,
                        style = MaterialTheme.typography.bodyLarge,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                key(dial_pad) {
                    incognito_text_input {
                        BasicTextField(
                            value = field,
                            onValueChange = on_field_change,
                            singleLine = true,
                            textStyle = MaterialTheme.typography.bodyLarge.copy(color = colors.text_primary),
                            cursorBrush = SolidColor(colors.accent_blue),
                            keyboardOptions = KeyboardOptions(
                                capitalization = KeyboardCapitalization.None,
                                keyboardType = if (dial_pad) KeyboardType.Phone else KeyboardType.Text,
                                imeAction = ImeAction.Done,
                            ),
                            keyboardActions = KeyboardActions(onDone = { on_submit() }),
                            modifier = Modifier
                                .fillMaxWidth()
                                .focusRequester(focus_requester)
                                .onPreviewKeyEvent { event ->
                                    if (event.type == KeyEventType.KeyDown && event.key == Key.Backspace && field.text.isEmpty() && recipients.isNotEmpty()) {
                                        on_remove(recipients.last().address)
                                        true
                                    } else {
                                        false
                                    }
                                },
                        )
                    }
                }
            }
        }
        Box(
            modifier = Modifier.heightIn(min = new_to_row_min),
            contentAlignment = Alignment.Center,
        ) {
            new_dial_pad_toggle(dial_pad = dial_pad, on_click = on_toggle_dial_pad)
        }
    }
}

@Composable
private fun new_dial_pad_toggle(dial_pad: Boolean, on_click: () -> Unit) {
    val colors = AsterMaterial.colors
    val reduce_motion = aster_reduce_motion()
    val interaction = remember { MutableInteractionSource() }
    val press = remember_press_scale(interaction, 0.88f)
    val progress = animateFloatAsState(
        targetValue = if (dial_pad) 1f else 0f,
        animationSpec = if (reduce_motion) snap() else tween(AsterDuration.short_4, easing = AsterEasing.standard_in_out),
        label = "new_dial_pad",
    )
    val description = stringResource(if (dial_pad) R.string.new_conversation_show_keyboard else R.string.new_conversation_show_dial_pad)
    Box(
        modifier = Modifier
            .size(new_hit)
            .clickable(
                interactionSource = interaction,
                indication = null,
                role = Role.Button,
                onClick = on_click,
            )
            .semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = TablerIcons.GridDots,
            contentDescription = null,
            tint = colors.text_secondary,
            modifier = Modifier
                .size(22.dp)
                .graphicsLayer {
                    val t = 1f - progress.value
                    val s = (0.6f + 0.4f * t) * press.value
                    scaleX = s
                    scaleY = s
                    alpha = t
                    rotationZ = -90f * progress.value
                },
        )
        Icon(
            imageVector = TablerIcons.Keyboard,
            contentDescription = null,
            tint = colors.text_secondary,
            modifier = Modifier
                .size(22.dp)
                .graphicsLayer {
                    val t = progress.value
                    val s = (0.6f + 0.4f * t) * press.value
                    scaleX = s
                    scaleY = s
                    alpha = t
                    rotationZ = 90f * (1f - t)
                },
        )
    }
}

@Composable
private fun new_recipient_chip(recipient: picked_recipient, on_remove: () -> Unit) {
    val colors = AsterMaterial.colors
    val interaction = remember { MutableInteractionSource() }
    val press = remember_press_scale(interaction, new_press_scale)
    val remove_label = stringResource(R.string.new_conversation_remove, recipient.name)
    Row(
        modifier = Modifier
            .graphicsLayer {
                scaleX = press.value
                scaleY = press.value
            }
            .height(inbox_chip_height)
            .clip(CircleShape)
            .background(colors.bg_card)
            .border(1.dp, colors.border_secondary, CircleShape)
            .clickable(
                interactionSource = interaction,
                indication = ripple(),
                role = Role.Button,
                onClickLabel = remove_label,
                onClick = on_remove,
            )
            .padding(start = 6.dp, end = 2.dp, top = 2.dp, bottom = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ContactAvatar(
            title = recipient.name,
            key = recipient.address,
            size = new_chip_avatar,
            photo_uri = recipient.photo_uri,
        )
        Spacer(Modifier.width(6.dp))
        Text(
            text = recipient.name,
            color = colors.text_primary,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.widthIn(max = new_chip_text_max),
        )
        Spacer(Modifier.width(2.dp))
        Box(
            modifier = Modifier.size(new_chip_remove),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = TablerIcons.X,
                contentDescription = null,
                tint = colors.text_tertiary,
                modifier = Modifier.size(14.dp),
            )
        }
    }
}

@Composable
private fun new_recent_strip(
    items: List<Conversation>,
    selected_keys: Set<String>?,
    on_click: (Conversation) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = AsterMaterial.colors
    LazyRow(
        modifier = modifier.fillMaxWidth(),
        contentPadding = PaddingValues(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        items(items = items, key = { it.thread_id }, contentType = { "recent_contact" }) { item ->
            val address = item.recipients.firstOrNull().orEmpty()
            val first_name = remember(item.title) { recent_first_name(item.title) }
            val selected = selected_keys?.contains(comparison_key(address))
            val description = stringResource(R.string.contact_message_name, item.title)
            Column(
                modifier = Modifier
                    .width(new_recent_width)
                    .clip(SquircleShape(16.dp))
                    .clickable(role = Role.Button, onClick = { on_click(item) })
                    .semantics {
                        contentDescription = description
                        if (selected != null) this.selected = selected
                    }
                    .padding(vertical = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box(contentAlignment = Alignment.BottomEnd) {
                    ContactAvatar(
                        title = item.title,
                        key = address,
                        size = new_recent_avatar,
                        photo_uri = item.photo_uri,
                    )
                    if (selected == true) {
                        Box(
                            modifier = Modifier
                                .size(22.dp)
                                .clip(CircleShape)
                                .background(colors.bg_primary)
                                .padding(2.dp)
                                .clip(CircleShape)
                                .background(colors.accent_blue),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = TablerIcons.Check,
                                contentDescription = null,
                                tint = colors.on_accent,
                                modifier = Modifier.size(14.dp),
                            )
                        }
                    }
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    text = first_name,
                    color = colors.text_primary,
                    fontSize = 13.sp,
                    lineHeight = 18.sp,
                    maxLines = if (first_name.none { it.isLetter() }) 2 else 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 2.dp),
                )
            }
        }
    }
}

private fun recent_first_name(title: String): String {
    val trimmed = title.trim()
    if (trimmed.isEmpty() || trimmed.none { it.isLetter() }) return trimmed
    return trimmed.substringBefore(' ').ifEmpty { trimmed }
}

@Composable
private fun new_section_header(text: String, modifier: Modifier = Modifier) {
    val colors = AsterMaterial.colors
    Text(
        text = text.uppercase(),
        color = colors.text_tertiary,
        fontSize = 11.sp,
        lineHeight = 16.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = 0.8.sp,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = modifier
            .fillMaxWidth()
            .semantics { heading() }
            .padding(start = new_header_inset, end = new_header_inset, top = AsterSpacing.xl, bottom = AsterSpacing.sm),
    )
}

@Composable
private fun new_letter_header(letter: String) {
    val colors = AsterMaterial.colors
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .background(colors.bg_primary)
            .semantics { heading() }
            .padding(start = new_header_inset, end = new_header_inset, top = AsterSpacing.lg, bottom = AsterSpacing.sm),
    ) {
        Text(
            text = letter,
            color = colors.text_tertiary,
            fontSize = 11.sp,
            lineHeight = 16.sp,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = 0.8.sp,
        )
    }
}

@Composable
private fun new_card_row(
    first: Boolean,
    last: Boolean,
    on_click: () -> Unit,
    modifier: Modifier = Modifier,
    selected: Boolean? = null,
    content: @Composable RowScope.() -> Unit,
) {
    val colors = AsterMaterial.colors
    val reduce_motion = aster_reduce_motion()
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val card_color = remember(colors) { inbox_card_color(colors) }
    val pressed_color = remember(colors) { inbox_card_pressed_color(colors) }
    val shape = remember(first, last) { inbox_group_shape(first, last) }
    val target = when {
        selected == true -> colors.bg_selected
        pressed -> pressed_color
        else -> card_color
    }
    val bg = animateColorAsState(
        targetValue = target,
        animationSpec = tween(
            when {
                reduce_motion -> AsterDuration.instant
                pressed -> AsterDuration.tap_down
                else -> AsterDuration.tap_up
            },
        ),
        label = "new_card_row_bg",
    )
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(conversation_card_padding(last))
            .clip(shape)
            .drawBehind { drawRect(bg.value) }
            .clickable(
                interactionSource = interaction,
                indication = null,
                role = Role.Button,
                onClick = on_click,
            )
            .let { base -> if (selected != null) base.semantics { this.selected = selected } else base }
            .defaultMinSize(minHeight = inbox_row_min_height)
            .padding(horizontal = inbox_card_content_padding, vertical = inbox_row_vertical_padding),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        content()
    }
}

@Composable
private fun new_person_row(
    title: String,
    subtitle: String?,
    avatar_title: String,
    avatar_key: String,
    photo_uri: String?,
    selected: Boolean?,
    first: Boolean,
    last: Boolean,
    on_click: () -> Unit,
) {
    val colors = AsterMaterial.colors
    new_card_row(first = first, last = last, on_click = on_click, selected = selected) {
        ContactAvatar(
            title = avatar_title,
            key = avatar_key,
            size = inbox_avatar_size,
            photo_uri = photo_uri,
            initial_weight = FontWeight.SemiBold,
        )
        Spacer(Modifier.width(inbox_avatar_text_gap))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                color = colors.text_primary,
                fontSize = 16.sp,
                lineHeight = 22.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (!subtitle.isNullOrBlank()) {
                Spacer(Modifier.height(inbox_line_gap))
                Text(
                    text = subtitle,
                    color = colors.text_tertiary,
                    fontSize = 14.sp,
                    lineHeight = 20.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (selected != null) {
            Spacer(Modifier.width(AsterSpacing.md))
            new_selection_check(selected)
        }
    }
}

@Composable
private fun new_action_row(
    icon: ImageVector,
    label: String,
    on_click: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = AsterMaterial.colors
    new_card_row(first = true, last = true, on_click = on_click, modifier = modifier) {
        Box(
            modifier = Modifier.size(inbox_avatar_size),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = colors.text_secondary,
                modifier = Modifier.size(24.dp),
            )
        }
        Spacer(Modifier.width(inbox_avatar_text_gap))
        Text(
            text = label,
            color = colors.text_primary,
            fontSize = 16.sp,
            lineHeight = 22.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
private fun new_selection_check(selected: Boolean) {
    val colors = AsterMaterial.colors
    val reduce_motion = aster_reduce_motion()
    val progress = animateFloatAsState(
        targetValue = if (selected) 1f else 0f,
        animationSpec = if (reduce_motion) snap() else tween(AsterDuration.short_4, easing = AsterEasing.emphasized_enter),
        label = "new_check",
    )
    val ring = colors.text_muted
    val fill = colors.accent_blue
    Box(
        modifier = Modifier
            .size(24.dp)
            .drawBehind {
                val t = progress.value.coerceIn(0f, 1f)
                val radius = size.minDimension / 2f
                if (t < 1f) {
                    drawCircle(
                        color = ring,
                        radius = radius - 1.dp.toPx(),
                        style = Stroke(width = 2.dp.toPx()),
                        alpha = 1f - t,
                    )
                }
                if (t > 0f) drawCircle(color = fill, radius = radius * t)
            },
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = TablerIcons.Check,
            contentDescription = null,
            tint = colors.on_accent,
            modifier = Modifier
                .size(16.dp)
                .graphicsLayer {
                    val t = progress.value.coerceIn(0f, 1f)
                    scaleX = t
                    scaleY = t
                    alpha = t
                },
        )
    }
}

@Composable
private fun new_permission_card(on_allow: () -> Unit, modifier: Modifier = Modifier) {
    val colors = AsterMaterial.colors
    val interaction = remember { MutableInteractionSource() }
    val press = remember_press_scale(interaction, new_press_scale)
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(conversation_card_padding(true))
            .padding(top = AsterSpacing.sm)
            .clip(inbox_group_shape(true, true))
            .background(inbox_card_color(colors))
            .padding(horizontal = inbox_card_content_padding, vertical = inbox_row_vertical_padding),
    ) {
        Row(verticalAlignment = Alignment.Top) {
            Box(
                modifier = Modifier.size(inbox_avatar_size),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = TablerIcons.Users,
                    contentDescription = null,
                    tint = colors.text_secondary,
                    modifier = Modifier.size(24.dp),
                )
            }
            Spacer(Modifier.width(inbox_avatar_text_gap))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.contact_allow_access),
                    color = colors.text_primary,
                    fontSize = 16.sp,
                    lineHeight = 22.sp,
                    fontWeight = FontWeight.SemiBold,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = stringResource(R.string.new_conversation_permission_body),
                    color = colors.text_secondary,
                    fontSize = 14.sp,
                    lineHeight = 20.sp,
                )
            }
        }
        Box(
            modifier = Modifier
                .align(Alignment.End)
                .heightIn(min = new_hit)
                .clickable(
                    interactionSource = interaction,
                    indication = null,
                    role = Role.Button,
                    onClick = on_allow,
                ),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = stringResource(R.string.new_conversation_permission_allow),
                color = colors.on_accent,
                fontSize = 14.sp,
                lineHeight = 20.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier
                    .graphicsLayer {
                        scaleX = press.value
                        scaleY = press.value
                    }
                    .clip(CircleShape)
                    .background(colors.accent_blue)
                    .padding(horizontal = 20.dp, vertical = 10.dp),
            )
        }
    }
}

@Composable
private fun new_start_button(starting: Boolean, group_mode: Boolean, on_click: () -> Unit) {
    val colors = AsterMaterial.colors
    val interaction = remember { MutableInteractionSource() }
    val press = remember_press_scale(interaction, new_press_scale)
    Row(
        modifier = Modifier
            .graphicsLayer {
                scaleX = press.value
                scaleY = press.value
            }
            .heightIn(min = 56.dp)
            .clip(CircleShape)
            .background(colors.accent_blue)
            .clickable(
                interactionSource = interaction,
                indication = null,
                enabled = !starting,
                role = Role.Button,
                onClick = on_click,
            )
            .padding(start = 20.dp, end = 24.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(modifier = Modifier.size(22.dp), contentAlignment = Alignment.Center) {
            if (starting) {
                AsterSpinner(
                    size = aster_spinner_size.medium,
                    color = colors.on_accent,
                    show_track = false,
                )
            } else {
                Icon(
                    imageVector = TablerIcons.ArrowRight,
                    contentDescription = null,
                    tint = colors.on_accent,
                    modifier = Modifier
                        .size(22.dp)
                        .mirror_in_rtl(),
                )
            }
        }
        Spacer(Modifier.width(10.dp))
        Text(
            text = stringResource(if (group_mode) R.string.new_conversation_next else R.string.ui_start_chat),
            color = colors.on_accent,
            fontSize = 16.sp,
            lineHeight = 22.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
        )
    }
}

@Composable
private fun BoxScope.new_letter_scroller(
    letters: List<String>,
    on_letter: (Int) -> Unit,
) {
    val colors = AsterMaterial.colors
    val reduce_motion = aster_reduce_motion()
    var active by remember { mutableStateOf<Int?>(null) }
    var finger_y by remember { mutableFloatStateOf(0f) }
    var strip_top by remember { mutableFloatStateOf(0f) }
    val bubble = animateFloatAsState(
        targetValue = if (active != null) 1f else 0f,
        animationSpec = if (reduce_motion) snap() else tween(AsterDuration.short_4, easing = AsterEasing.emphasized_enter),
        label = "new_scroller_bubble",
    )
    Column(
        modifier = Modifier
            .align(Alignment.CenterEnd)
            .padding(vertical = 12.dp)
            .heightIn(max = new_scroller_letter * letters.size)
            .fillMaxHeight()
            .width(new_scroller_width)
            .onPlaced { strip_top = it.positionInParent().y }
            .pointerInput(letters) {
                awaitEachGesture {
                    val down = awaitFirstDown()
                    fun update(y: Float) {
                        finger_y = y.coerceIn(0f, size.height.toFloat())
                        val index = ((y / size.height.coerceAtLeast(1)) * letters.size).toInt().coerceIn(0, letters.lastIndex)
                        if (index != active) {
                            active = index
                            on_letter(index)
                        }
                    }
                    update(down.position.y)
                    down.consume()
                    while (true) {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull() ?: break
                        if (!change.pressed) break
                        update(change.position.y)
                        change.consume()
                    }
                    active = null
                }
            },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        letters.forEachIndexed { index, letter ->
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = letter,
                    color = if (active == index) colors.accent_blue else colors.text_tertiary,
                    fontSize = 11.sp,
                    lineHeight = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }
    }
    val shown = active ?: return
    Box(
        modifier = Modifier
            .align(Alignment.TopEnd)
            .offset {
                IntOffset(
                    x = -(new_scroller_width + 16.dp).roundToPx(),
                    y = (strip_top + finger_y - (new_bubble_size / 2).toPx()).roundToInt(),
                )
            }
            .graphicsLayer {
                val t = bubble.value
                scaleX = 0.6f + 0.4f * t
                scaleY = 0.6f + 0.4f * t
                alpha = t
            }
            .size(new_bubble_size)
            .clip(CircleShape)
            .background(colors.accent_blue),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = letters.getOrElse(shown) { "" },
            color = colors.on_accent,
            fontSize = 24.sp,
            lineHeight = 28.sp,
            fontWeight = FontWeight.SemiBold,
        )
    }
}
