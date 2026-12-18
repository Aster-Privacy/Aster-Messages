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

package org.astermail.messages.sms.recycle

import org.astermail.android.design.components.app_toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import compose.icons.TablerIcons
import compose.icons.tablericons.ArrowBackUp
import compose.icons.tablericons.DotsVertical
import compose.icons.tablericons.ListCheck
import compose.icons.tablericons.Trash
import kotlinx.coroutines.launch
import org.astermail.android.design.AsterSpacing
import org.astermail.android.design.aster_side_insets
import org.astermail.android.design.components.AsterAlertDialog
import org.astermail.android.design.components.AsterBottomSheet
import org.astermail.android.design.components.AsterIconButton
import org.astermail.android.design.components.AsterSheetRow
import org.astermail.android.design.components.AsterTopBar
import org.astermail.android.design.components.DialogConfirmStyle
import org.astermail.android.design.components.aster_menu
import org.astermail.android.design.components.aster_menu_item
import org.astermail.android.design.local_aster_colors
import org.astermail.messages.sms.R
import org.astermail.messages.sms.SmsGraph
import org.astermail.messages.sms.ui.components.conversation_row
import org.astermail.messages.sms.ui.components.remember_tap_guard
import org.astermail.messages.sms.ui.components.settings_footnote
import org.astermail.messages.sms.ui.components.settings_panel
import org.astermail.messages.sms.ui.components.settings_panel_row
import org.astermail.messages.sms.ui.components.settings_trailing_text

private val id_set_saver = listSaver<Set<String>, String>(
    save = { it.toList() },
    restore = { it.toHashSet() },
)

private sealed class recycle_list_item(val key: String, val type: Int) {
    data object intro : recycle_list_item("intro", 0)
    data class row(val item: RecycleItem) : recycle_list_item("entry_${item.id}", 1)
}

@Composable
fun RecycleBinScreen(graph: SmsGraph, on_back: () -> Unit) {
    val colors = local_aster_colors.current
    val context = LocalContext.current
    val resources = LocalResources.current
    val app_context = context.applicationContext
    val scope = graph.scope
    val tap_guard = remember_tap_guard()
    val bin = graph.recycle_bin
    val entries_state by bin.items.collectAsStateWithLifecycle(initialValue = null)
    val entries = entries_state.orEmpty()
    var sheet_id by rememberSaveable { mutableStateOf<String?>(null) }
    var confirm_delete_id by rememberSaveable { mutableStateOf<String?>(null) }
    var confirm_empty_ids by rememberSaveable { mutableStateOf<ArrayList<String>?>(null) }
    var selection by rememberSaveable(stateSaver = id_set_saver) { mutableStateOf(emptySet<String>()) }
    var confirm_delete_selected by rememberSaveable { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) { bin.purge() }

    LaunchedEffect(entries_state) {
        selection = recycle_selection.prune(selection, entries_state?.map { it.id })
    }

    val select_mode = selection.isNotEmpty()
    BackHandler(enabled = select_mode) { selection = emptySet() }

    fun toggle(id: String) {
        selection = if (id in selection) selection - id else selection + id
    }

    fun select_all() {
        selection = recycle_selection.all(entries.map { it.id })
    }

    val can_select_all = recycle_selection.can_select_all(selection, entries.map { it.id })

    val now = remember(entries) { System.currentTimeMillis() }
    val list = remember(entries) {
        buildList {
            if (entries.isNotEmpty()) add(recycle_list_item.intro)
            entries.forEach { add(recycle_list_item.row(it)) }
        }
    }

    fun notice(text: String) {
        app_toast.show(app_context, text)
    }

    fun restore(id: String) {
        if (busy) return
        busy = true
        scope.launch {
            val outcome = bin.restore(id)
            busy = false
            when (outcome) {
                RestoreOutcome.restored -> notice(resources.getString(R.string.local_recycle_restored))
                RestoreOutcome.not_default -> notice(resources.getString(R.string.local_recycle_not_default))
                RestoreOutcome.missing -> notice(resources.getString(R.string.local_recycle_missing))
                RestoreOutcome.failed -> notice(resources.getString(R.string.local_recycle_restore_failed))
            }
        }
    }

    fun restore_many(ids: List<String>) {
        if (busy || ids.isEmpty()) return
        busy = true
        scope.launch {
            var restored = 0
            var failed = 0
            var blocked = false
            for (id in ids) {
                when (bin.restore(id)) {
                    RestoreOutcome.restored -> restored++
                    RestoreOutcome.not_default -> {
                        blocked = true
                        break
                    }
                    RestoreOutcome.missing, RestoreOutcome.failed -> failed++
                }
            }
            busy = false
            when {
                blocked -> notice(resources.getString(R.string.local_recycle_not_default))
                failed > 0 -> notice(resources.getString(R.string.local_recycle_restore_failed))
                restored > 0 -> notice(resources.getString(R.string.local_recycle_restored))
            }
        }
    }

    fun delete_many(ids: List<String>) {
        if (busy || ids.isEmpty()) return
        busy = true
        scope.launch {
            val result = bin.delete_forever_many(ids)
            busy = false
            if (result.failed) {
                notice(resources.getString(R.string.local_recycle_delete_failed))
            } else if (result.gone > 0) {
                notice(resources.getQuantityString(R.plurals.local_recycle_deleted_count, result.gone, result.gone))
            }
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
            if (select_mode) {
                AsterTopBar(
                    title = resources.getString(R.string.ui_selected_count, selection.size),
                    on_back = { selection = emptySet() },
                    trailing = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            AsterIconButton(
                                icon = TablerIcons.ArrowBackUp,
                                content_description = resources.getString(R.string.local_recycle_restore),
                                enabled = !busy,
                                onClick = {
                                    val ids = selection.toList()
                                    selection = emptySet()
                                    restore_many(ids)
                                },
                            )
                            AsterIconButton(
                                icon = TablerIcons.Trash,
                                content_description = resources.getString(R.string.local_recycle_delete_forever),
                                enabled = !busy,
                                onClick = { confirm_delete_selected = true },
                            )
                            recycle_overflow(
                                enabled = !busy,
                                select_label = if (can_select_all) R.string.ui_select_all else R.string.ui_deselect_all,
                                on_select = { if (can_select_all) select_all() else selection = emptySet() },
                                on_empty = null,
                            )
                        }
                    },
                )
            } else {
                AsterTopBar(
                    title = resources.getString(R.string.local_recycle_bin_title),
                    on_back = on_back,
                    trailing = if (entries.isEmpty()) {
                        null
                    } else {
                        {
                            recycle_overflow(
                                enabled = !busy,
                                select_label = R.string.ui_select_all,
                                on_select = { select_all() },
                                on_empty = { confirm_empty_ids = ArrayList(entries.map { it.id }) },
                            )
                        }
                    },
                )
            }
            LazyColumn(
                modifier = Modifier.fillMaxSize().navigationBarsPadding(),
                contentPadding = PaddingValues(bottom = AsterSpacing.xxxl * 2),
            ) {
                items(items = list, key = { it.key }, contentType = { it.type }) { entry ->
                    when (entry) {
                        recycle_list_item.intro -> settings_footnote(text = resources.getString(R.string.local_recycle_intro))
                        is recycle_list_item.row -> {
                            val item = entry.item
                            val days = RecycleRules.days_left(item.deleted_at, now)
                            val title = item.title.ifBlank { resources.getString(R.string.local_recycle_unknown_sender) }
                            val snippet = item.snippet.ifBlank {
                                if (item.has_media) resources.getString(R.string.local_recycle_attachment) else ""
                            }
                            val count_label = resources.getQuantityString(R.plurals.local_recycle_message_count, item.message_count, item.message_count)
                            Box(Modifier.animateItem()) {
                                conversation_row(
                                    title = title,
                                    snippet = snippet,
                                    snippet_prefix = count_label,
                                    snippet_prefix_alert = false,
                                    time_label = resources.getQuantityString(R.plurals.local_recycle_days_left, days, days),
                                    avatar_key = item.avatar_key,
                                    is_group = item.is_group,
                                    unread = false,
                                    selected = item.id in selection,
                                    select_mode = select_mode,
                                    on_click = {
                                        if (select_mode) toggle(item.id)
                                        else tap_guard { if (sheet_id == null) sheet_id = item.id }
                                    },
                                    on_long_click = { toggle(item.id) },
                                    on_avatar_click = {
                                        if (select_mode) toggle(item.id)
                                        else tap_guard { if (sheet_id == null) sheet_id = item.id }
                                    },
                                    avatar_description = resources.getString(R.string.contact_options_for, title),
                                )
                            }
                        }
                    }
                }
                if (entries_state == null) {
                    Unit
                } else if (entries.isEmpty()) {
                    item(key = "empty", contentType = 2) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = AsterSpacing.xxl, vertical = AsterSpacing.xxxl),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(AsterSpacing.sm),
                        ) {
                            Text(
                                text = resources.getString(R.string.local_recycle_none_title),
                                color = colors.text_primary,
                                fontSize = 17.sp,
                                fontWeight = FontWeight.SemiBold,
                                textAlign = TextAlign.Center,
                            )
                            Text(
                                text = resources.getString(R.string.local_recycle_none_body),
                                color = colors.text_secondary,
                                fontSize = 14.sp,
                                lineHeight = 20.sp,
                                textAlign = TextAlign.Center,
                            )
                        }
                    }
                } else if (!select_mode) {
                    item(key = "bin_actions", contentType = 3) {
                        val total = entries.sumOf { it.message_count }
                        settings_panel(
                            modifier = Modifier.padding(top = AsterSpacing.lg),
                            rows = listOf(
                                {
                                    settings_panel_row(
                                        title = resources.getString(R.string.local_recycle_restore_all),
                                        icon = TablerIcons.ArrowBackUp,
                                        show_chevron = false,
                                        enabled = !busy,
                                        on_click = { tap_guard { restore_many(entries.map { it.id }) } },
                                    )
                                },
                                {
                                    settings_panel_row(
                                        title = resources.getString(R.string.local_recycle_empty_action),
                                        icon = TablerIcons.Trash,
                                        destructive = true,
                                        show_chevron = false,
                                        enabled = !busy,
                                        on_click = { tap_guard { confirm_empty_ids = ArrayList(entries.map { it.id }) } },
                                        trailing = { settings_trailing_text(resources.getQuantityString(R.plurals.local_recycle_message_count, total, total)) },
                                    )
                                },
                            ),
                        )
                    }
                }
            }
        }
    }

    val selected = sheet_id?.let { id -> entries.firstOrNull { it.id == id } }
    if (sheet_id != null && selected == null) sheet_id = null
    if (selected != null) {
        AsterBottomSheet(
            on_dismiss = { sheet_id = null },
            title = selected.title.ifBlank { resources.getString(R.string.local_recycle_unknown_sender) },
        ) {
            AsterSheetRow(
                label = resources.getString(R.string.local_recycle_restore),
                icon = TablerIcons.ArrowBackUp,
                on_click = {
                    sheet_id = null
                    restore(selected.id)
                },
            )
            AsterSheetRow(
                label = resources.getString(R.string.local_recycle_delete_forever),
                icon = TablerIcons.Trash,
                destructive = true,
                on_click = {
                    sheet_id = null
                    confirm_delete_id = selected.id
                },
            )
        }
    }

    confirm_delete_id?.let { id ->
        AsterAlertDialog(
            on_dismiss = { confirm_delete_id = null },
            title = resources.getString(R.string.local_recycle_delete_title),
            message = resources.getString(R.string.local_recycle_delete_message),
            confirm_label = resources.getString(R.string.local_recycle_delete_forever),
            cancel_label = resources.getString(R.string.action_cancel),
            on_confirm = {
                confirm_delete_id = null
                delete_many(listOf(id))
            },
            confirm_style = DialogConfirmStyle.destructive,
        )
    }

    if (confirm_delete_selected && entries_state != null && selection.isEmpty()) confirm_delete_selected = false
    if (confirm_delete_selected && selection.isNotEmpty()) {
        AsterAlertDialog(
            on_dismiss = { confirm_delete_selected = false },
            title = resources.getQuantityString(R.plurals.local_recycle_delete_selected_title, selection.size, selection.size),
            message = resources.getString(R.string.local_recycle_delete_message),
            confirm_label = resources.getString(R.string.local_recycle_delete_forever),
            cancel_label = resources.getString(R.string.action_cancel),
            on_confirm = {
                confirm_delete_selected = false
                val ids = selection.toList()
                selection = emptySet()
                delete_many(ids)
            },
            confirm_style = DialogConfirmStyle.destructive,
        )
    }

    confirm_empty_ids?.let { ids ->
        AsterAlertDialog(
            on_dismiss = { confirm_empty_ids = null },
            title = resources.getString(R.string.local_recycle_empty_title),
            message = resources.getQuantityString(R.plurals.local_recycle_empty_message_count, ids.size, ids.size),
            confirm_label = resources.getString(R.string.local_recycle_empty_action),
            cancel_label = resources.getString(R.string.action_cancel),
            on_confirm = {
                confirm_empty_ids = null
                selection = emptySet()
                delete_many(ids)
            },
            confirm_style = DialogConfirmStyle.destructive,
        )
    }
}

@Composable
private fun recycle_overflow(
    enabled: Boolean,
    select_label: Int,
    on_select: () -> Unit,
    on_empty: (() -> Unit)?,
) {
    val resources = LocalResources.current
    var open by remember { mutableStateOf(false) }
    Box {
        AsterIconButton(
            icon = TablerIcons.DotsVertical,
            content_description = resources.getString(R.string.ui_more_options),
            enabled = enabled,
            onClick = { open = true },
        )
        aster_menu(expanded = open, on_dismiss = { open = false }) {
            aster_menu_item(
                label = resources.getString(select_label),
                icon = TablerIcons.ListCheck,
                on_click = {
                    open = false
                    on_select()
                },
            )
            if (on_empty != null) {
                aster_menu_item(
                    label = resources.getString(R.string.local_recycle_empty_action),
                    icon = TablerIcons.Trash,
                    destructive = true,
                    on_click = {
                        open = false
                        on_empty()
                    },
                )
            }
        }
    }
}
