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

package org.astermail.messages.sms.schedule

import android.content.Context
import org.astermail.messages.sms.ui.composer.incognito_text_input
import org.astermail.messages.sms.settings.ParityPrefs
import android.text.format.DateUtils
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.snap
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import compose.icons.TablerIcons
import compose.icons.tablericons.CalendarTime
import compose.icons.tablericons.Clock
import compose.icons.tablericons.Pencil
import compose.icons.tablericons.Send
import compose.icons.tablericons.Sun
import compose.icons.tablericons.Trash
import org.astermail.android.design.AsterSpacing
import org.astermail.android.design.AsterSpring
import org.astermail.android.design.SquircleShape
import org.astermail.android.design.aster_reduce_motion
import org.astermail.android.design.components.AsterBottomSheet
import org.astermail.android.design.components.AsterDialog
import org.astermail.android.design.components.AsterDialogDestructiveButton
import org.astermail.android.design.components.AsterDialogOutlineButton
import org.astermail.android.design.components.AsterDialogPrimaryButton
import org.astermail.android.design.components.AsterDialogTouchFilter
import org.astermail.android.design.components.AsterSheetRow
import org.astermail.android.design.local_aster_colors
import org.astermail.messages.sms.R
import java.time.DayOfWeek
import java.time.Instant
import java.time.ZoneId
import java.time.format.TextStyle
import java.util.Locale
import org.astermail.android.design.accent_container
import org.astermail.android.design.on_accent_container

object ScheduleFormat {
    @Suppress("DEPRECATION")
    private fun clock_flag(context: Context): Int =
        if (ParityPrefs.is_24_hour(context)) DateUtils.FORMAT_24HOUR else DateUtils.FORMAT_12HOUR

    fun time(context: Context, millis: Long): String =
        DateUtils.formatDateTime(context, millis, DateUtils.FORMAT_SHOW_TIME or clock_flag(context))

    fun day_time(context: Context, millis: Long): String =
        DateUtils.formatDateTime(
            context,
            millis,
            DateUtils.FORMAT_SHOW_WEEKDAY or DateUtils.FORMAT_ABBREV_WEEKDAY or DateUtils.FORMAT_SHOW_TIME or
                clock_flag(context),
        )

    fun full(context: Context, millis: Long): String {
        if (DateUtils.isToday(millis)) return time(context, millis)
        var flags = DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_ABBREV_MONTH or DateUtils.FORMAT_SHOW_TIME or
            DateUtils.FORMAT_SHOW_WEEKDAY or DateUtils.FORMAT_ABBREV_WEEKDAY or clock_flag(context)
        if (millis - System.currentTimeMillis() > DateUtils.YEAR_IN_MILLIS / 2) flags = flags or DateUtils.FORMAT_SHOW_YEAR
        return DateUtils.formatDateTime(context, millis, flags)
    }

    fun preset_label(context: Context, kind: SchedulePresetKind): String = when (kind) {
        SchedulePresetKind.later_today -> context.getString(R.string.send_schedule_later_today)
        SchedulePresetKind.tonight -> context.getString(R.string.send_schedule_tonight)
        SchedulePresetKind.tomorrow -> context.getString(R.string.send_schedule_tomorrow)
        SchedulePresetKind.monday -> DayOfWeek.MONDAY.getDisplayName(TextStyle.FULL, current_locale(context))
            .replaceFirstChar { it.titlecase(current_locale(context)) }
    }

    fun preset_time(context: Context, preset: SchedulePreset): String = when (preset.kind) {
        SchedulePresetKind.monday -> day_time(context, preset.send_at)
        else -> time(context, preset.send_at)
    }

    private fun current_locale(context: Context): Locale {
        val locales = context.resources.configuration.locales
        return if (locales.isEmpty) Locale.getDefault() else locales[0]
    }
}

private enum class PickerStep { date, time, done }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ScheduleDateTimePicker(
    initial_send_at: Long?,
    on_pick: (Long) -> Unit,
    on_dismiss: () -> Unit,
) {
    val context = LocalContext.current
    val resources = LocalResources.current
    val zone = remember { ZoneId.systemDefault() }
    val now = remember { System.currentTimeMillis() }
    val start = remember(initial_send_at) {
        initial_send_at?.takeIf { it > now }?.let { Instant.ofEpochMilli(it).atZone(zone) }
            ?: SchedulePresets.default_pick(now, zone)
    }
    var step by rememberSaveable { mutableStateOf(PickerStep.date) }
    var picked_date by rememberSaveable { mutableLongStateOf(SchedulePresets.date_picker_millis(start.toInstant().toEpochMilli(), zone)) }
    var show_past by rememberSaveable { mutableStateOf(false) }
    val selectable = remember(now, zone) {
        object : SelectableDates {
            override fun isSelectableDate(utcTimeMillis: Long): Boolean = SchedulePresets.is_selectable_date(utcTimeMillis, now, zone)
            override fun isSelectableYear(year: Int): Boolean = year >= start.year - 1
        }
    }
    when (step) {
        PickerStep.date -> {
            val date_state = rememberDatePickerState(initialSelectedDateMillis = picked_date, selectableDates = selectable)
            DatePickerDialog(
                onDismissRequest = on_dismiss,
                confirmButton = {
                    TextButton(
                        enabled = date_state.selectedDateMillis != null,
                        onClick = {
                            val selected = date_state.selectedDateMillis ?: return@TextButton
                            picked_date = selected
                            step = PickerStep.time
                        },
                    ) { Text(resources.getString(R.string.send_schedule_next)) }
                },
                dismissButton = {
                    TextButton(onClick = on_dismiss) { Text(resources.getString(R.string.action_cancel)) }
                },
            ) {
                AsterDialogTouchFilter()
                DatePicker(state = date_state)
            }
        }
        PickerStep.time -> {
            val time_state = rememberTimePickerState(
                initialHour = start.hour,
                initialMinute = start.minute,
                is24Hour = ParityPrefs.is_24_hour(context),
            )
            AsterDialog(
                on_dismiss = on_dismiss,
                title = resources.getString(R.string.sched_pick_time),
                body = {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                        TimePicker(state = time_state)
                        AnimatedVisibility(visible = show_past) {
                            Text(
                                text = resources.getString(R.string.sched_past_time),
                                color = local_aster_colors.current.danger,
                                fontSize = 14.sp,
                                modifier = Modifier.padding(top = AsterSpacing.sm),
                            )
                        }
                    }
                },
                footer = {
                    AsterDialogOutlineButton(label = resources.getString(R.string.send_schedule_back), onClick = { step = PickerStep.date })
                    AsterDialogPrimaryButton(
                        label = resources.getString(R.string.wire_schedule_confirm),
                        onClick = {
                            val send_at = SchedulePresets.combine(picked_date, time_state.hour, time_state.minute, zone)
                            if (!SchedulePresets.is_valid(send_at, System.currentTimeMillis())) {
                                show_past = true
                            } else if (step == PickerStep.time) {
                                step = PickerStep.done
                                on_pick(send_at)
                            }
                        },
                    )
                },
            )
        }
        PickerStep.done -> Unit
    }
}

@Composable
fun ScheduleSendSheet(
    on_schedule: (Long) -> Unit,
    on_dismiss: () -> Unit,
    initial_send_at: Long? = null,
) {
    val context = LocalContext.current
    val resources = LocalResources.current
    val zone = remember { ZoneId.systemDefault() }
    val presets = remember { SchedulePresets.compute(System.currentTimeMillis(), zone) }
    var picking by rememberSaveable { mutableStateOf(false) }
    var consumed by remember { mutableStateOf(false) }
    fun choose(send_at: Long) {
        if (consumed) return
        consumed = true
        on_schedule(send_at)
    }
    if (!picking) {
        AsterBottomSheet(on_dismiss = on_dismiss, title = resources.getString(R.string.send_schedule_title)) {
            presets.forEach { preset ->
                AsterSheetRow(
                    label = ScheduleFormat.preset_label(context, preset.kind),
                    subtitle = ScheduleFormat.preset_time(context, preset),
                    icon = when (preset.kind) {
                        SchedulePresetKind.later_today -> TablerIcons.Sun
                        SchedulePresetKind.tonight -> TablerIcons.Clock
                        SchedulePresetKind.tomorrow, SchedulePresetKind.monday -> TablerIcons.CalendarTime
                    },
                    on_click = { choose(preset.send_at) },
                )
            }
            AsterSheetRow(
                label = resources.getString(R.string.send_schedule_pick),
                icon = TablerIcons.Pencil,
                on_click = { picking = true },
            )
        }
    } else {
        ScheduleDateTimePicker(
            initial_send_at = initial_send_at,
            on_pick = { choose(it) },
            on_dismiss = on_dismiss,
        )
    }
}

@Composable
fun ScheduledMessagesBar(
    items: List<ScheduledMessage>,
    on_open: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val resources = LocalResources.current
    val colors = local_aster_colors.current
    val reduce_motion = aster_reduce_motion()
    val enter: EnterTransition = if (reduce_motion) {
        fadeIn(snap())
    } else {
        expandVertically(AsterSpring.spatial_default()) + fadeIn(AsterSpring.effects_default())
    }
    val exit: ExitTransition = if (reduce_motion) {
        fadeOut(snap())
    } else {
        shrinkVertically(AsterSpring.spatial_fast()) + fadeOut(AsterSpring.effects_fast())
    }
    val next = items.minByOrNull { it.send_at }
    AnimatedVisibility(visible = next != null, enter = enter, exit = exit, modifier = modifier) {
        val shown = next ?: return@AnimatedVisibility
        val count_label = resources.getQuantityString(R.plurals.send_scheduled_count, items.size, items.size)
        val next_label = resources.getString(R.string.send_scheduled_next_at, ScheduleFormat.full(context, shown.send_at))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = AsterSpacing.md, vertical = AsterSpacing.xs)
                .background(colors.accent_container, SquircleShape(18.dp))
                .clickable(role = Role.Button, onClickLabel = resources.getString(R.string.send_scheduled_open), onClick = on_open)
                .heightIn(min = 48.dp)
                .padding(horizontal = AsterSpacing.lg, vertical = AsterSpacing.sm),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(AsterSpacing.sm),
        ) {
            Icon(imageVector = TablerIcons.Clock, contentDescription = null, tint = colors.on_accent_container, modifier = Modifier.size(20.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(text = count_label, color = colors.on_accent_container, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                Text(text = next_label, color = colors.on_accent_container, fontSize = 13.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
fun ScheduledMessagesSheet(
    items: List<ScheduledMessage>,
    on_send_now: (ScheduledMessage) -> Unit,
    on_edit: (ScheduledMessage) -> Unit,
    on_delete: (ScheduledMessage) -> Unit,
    on_dismiss: () -> Unit,
    recipient_label: ((ScheduledMessage) -> String?)? = null,
) {
    val context = LocalContext.current
    val resources = LocalResources.current
    val colors = local_aster_colors.current
    var confirm_delete by remember { mutableStateOf<ScheduledMessage?>(null) }
    var busy by remember { mutableStateOf(setOf<Long>()) }
    LaunchedEffect(items) {
        val live = items.mapTo(HashSet()) { it.id }
        busy = busy.filterTo(HashSet()) { it in live }
    }
    fun once(item: ScheduledMessage, action: (ScheduledMessage) -> Unit) {
        if (item.id in busy) return
        busy = busy + item.id
        action(item)
    }
    AsterBottomSheet(on_dismiss = on_dismiss, title = resources.getString(R.string.send_scheduled_title)) {
        if (items.isEmpty()) {
            Text(
                text = resources.getString(R.string.send_scheduled_empty),
                color = colors.text_tertiary,
                fontSize = 15.sp,
                modifier = Modifier.padding(horizontal = AsterSpacing.xxl, vertical = AsterSpacing.lg),
            )
        } else {
            LazyColumn(modifier = Modifier.fillMaxWidth().heightIn(max = 560.dp)) {
                items(items, key = { it.id }) { item ->
                    Column(modifier = Modifier.fillMaxWidth().animateItem().padding(horizontal = AsterSpacing.xxl, vertical = AsterSpacing.sm)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(AsterSpacing.sm)) {
                            Icon(imageVector = TablerIcons.Clock, contentDescription = null, tint = colors.accent_blue, modifier = Modifier.size(18.dp))
                            Text(
                                text = ScheduleFormat.full(context, item.send_at),
                                color = colors.text_primary,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Medium,
                            )
                        }
                        recipient_label?.invoke(item)?.let { who ->
                            Text(
                                text = who,
                                color = colors.text_secondary,
                                fontSize = 13.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(top = 2.dp),
                            )
                        }
                        Text(
                            text = item.body.ifBlank { resources.getString(R.string.send_scheduled_attachment) },
                            color = colors.text_secondary,
                            fontSize = 14.sp,
                            maxLines = 3,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(top = 4.dp),
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(AsterSpacing.xs), modifier = Modifier.padding(top = AsterSpacing.xs)) {
                            schedule_action(TablerIcons.Send, resources.getString(R.string.sched_send_now)) { once(item, on_send_now) }
                            schedule_action(TablerIcons.Pencil, resources.getString(R.string.send_scheduled_edit)) { on_edit(item) }
                            schedule_action(TablerIcons.Trash, resources.getString(R.string.send_scheduled_delete), destructive = true) { confirm_delete = item }
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(AsterSpacing.sm))
    }
    confirm_delete?.let { target ->
        AsterDialog(
            on_dismiss = { confirm_delete = null },
            title = resources.getString(R.string.send_scheduled_delete_title),
            message = resources.getString(R.string.send_scheduled_delete_body),
            footer = {
                AsterDialogOutlineButton(label = resources.getString(R.string.action_cancel), onClick = { confirm_delete = null })
                AsterDialogDestructiveButton(
                    label = resources.getString(R.string.send_scheduled_delete),
                    onClick = {
                        confirm_delete = null
                        once(target, on_delete)
                    },
                )
            },
        )
    }
}

@Composable
private fun schedule_action(icon: ImageVector, label: String, destructive: Boolean = false, on_click: () -> Unit) {
    val colors = local_aster_colors.current
    val tint = if (destructive) colors.danger else colors.accent_blue
    TextButton(onClick = on_click, modifier = Modifier.heightIn(min = 48.dp)) {
        Icon(imageVector = icon, contentDescription = null, tint = tint, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(6.dp))
        Text(text = label, color = tint, fontSize = 14.sp, fontWeight = FontWeight.Medium)
    }
}

@Composable
fun ScheduledMessageEditSheet(
    item: ScheduledMessage,
    on_save: (body: String, send_at: Long) -> Unit,
    on_dismiss: () -> Unit,
) {
    val context = LocalContext.current
    val resources = LocalResources.current
    val colors = local_aster_colors.current
    var body by rememberSaveable(item.id) { mutableStateOf(item.body) }
    var send_at by rememberSaveable(item.id) { mutableLongStateOf(item.send_at) }
    var picking by rememberSaveable { mutableStateOf(false) }
    var saved by remember { mutableStateOf(false) }
    var show_past by remember { mutableStateOf(false) }
    val can_save = body.isNotBlank() || item.has_attachments
    AsterBottomSheet(on_dismiss = on_dismiss, title = resources.getString(R.string.send_scheduled_edit_title)) {
        incognito_text_input {
            OutlinedTextField(
                value = body,
                onValueChange = { body = it },
                label = { Text(resources.getString(R.string.send_scheduled_message_label)) },
                minLines = 2,
                maxLines = 8,
                modifier = Modifier.fillMaxWidth().padding(horizontal = AsterSpacing.xxl, vertical = AsterSpacing.sm),
            )
        }
        AsterSheetRow(
            label = resources.getString(R.string.send_scheduled_change_time),
            subtitle = ScheduleFormat.full(context, send_at),
            icon = TablerIcons.CalendarTime,
            on_click = { picking = true },
        )
        AnimatedVisibility(visible = show_past) {
            Text(
                text = resources.getString(R.string.sched_past_time),
                color = colors.danger,
                fontSize = 14.sp,
                modifier = Modifier.padding(horizontal = AsterSpacing.xxl),
            )
        }
        Row(
            horizontalArrangement = Arrangement.End,
            modifier = Modifier.fillMaxWidth().padding(horizontal = AsterSpacing.lg, vertical = AsterSpacing.sm),
        ) {
            TextButton(onClick = on_dismiss, modifier = Modifier.heightIn(min = 48.dp)) { Text(resources.getString(R.string.action_cancel)) }
            TextButton(
                enabled = can_save,
                modifier = Modifier.heightIn(min = 48.dp),
                onClick = {
                    if (saved) return@TextButton
                    if (!SchedulePresets.is_valid(send_at, System.currentTimeMillis())) {
                        show_past = true
                        return@TextButton
                    }
                    saved = true
                    on_save(body.trim(), send_at)
                },
            ) { Text(resources.getString(R.string.send_scheduled_save)) }
        }
    }
    if (picking) {
        ScheduleDateTimePicker(
            initial_send_at = send_at,
            on_pick = {
                send_at = it
                show_past = false
                picking = false
            },
            on_dismiss = { picking = false },
        )
    }
}
