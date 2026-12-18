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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import compose.icons.TablerIcons
import compose.icons.tablericons.Archive
import compose.icons.tablericons.ArrowBackUp
import compose.icons.tablericons.Lock
import compose.icons.tablericons.Photo
import compose.icons.tablericons.Trash
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.astermail.messages.sms.R
import org.astermail.messages.sms.SmsGraph
import org.astermail.messages.sms.notify.LockScreenPrivacy
import org.astermail.messages.sms.recycle.RecycleBinScreen
import org.astermail.messages.sms.settings.LocalPrefs
import org.astermail.messages.sms.settings.LockScreenLevel
import org.astermail.messages.sms.settings.PhotoSendSize
import org.astermail.messages.sms.ui.components.remember_tap_guard
import org.astermail.messages.sms.ui.components.settings_choice_row
import org.astermail.messages.sms.ui.components.settings_panel_row
import org.astermail.messages.sms.ui.components.settings_toggle_row
import org.astermail.android.design.components.AsterEdgeToEdgeDialogWindow
import org.astermail.android.design.components.remember_host_bar_appearance

@Composable
private fun remember_local_prefs(): Context {
    val context = LocalContext.current
    LaunchedEffect(Unit) { withContext(Dispatchers.IO) { LocalPrefs.load(context) } }
    return context
}

private fun local_write(scope: CoroutineScope, block: suspend () -> Unit) {
    scope.launch(Dispatchers.IO) { block() }
}

@Composable
fun local_lock_screen_row(graph: SmsGraph) {
    val context = remember_local_prefs()
    val level by LocalPrefs.lock_screen_level.collectAsStateWithLifecycle()
    val options = listOf(
        LockScreenLevel.sender_and_message to stringResource(R.string.local_lock_sender_and_message),
        LockScreenLevel.sender_only to stringResource(R.string.local_lock_sender_only),
        LockScreenLevel.nothing to stringResource(R.string.local_lock_nothing),
    )
    settings_choice_row(
        title = stringResource(R.string.local_lock_screen_title),
        subtitle = if (LockScreenPrivacy.depends_on_system_setting(level)) {
            stringResource(R.string.local_lock_screen_sub) + " " + stringResource(R.string.local_lock_screen_system_note)
        } else {
            stringResource(R.string.local_lock_screen_sub)
        },
        icon = TablerIcons.Lock,
        options = options,
        selected = level,
        on_select = { value ->
            local_write(graph.scope) {
                LocalPrefs.set_lock_screen_level(context, value)
                graph.notifier.on_privacy_changed()
            }
        },
    )
}

@Composable
fun local_photo_size_row() {
    val context = remember_local_prefs()
    val scope = rememberCoroutineScope()
    val size by LocalPrefs.photo_send_size.collectAsStateWithLifecycle()
    val options = listOf(
        PhotoSendSize.original to stringResource(R.string.local_photo_size_original),
        PhotoSendSize.large to stringResource(R.string.local_photo_size_large),
        PhotoSendSize.medium to stringResource(R.string.local_photo_size_medium),
        PhotoSendSize.small to stringResource(R.string.local_photo_size_small),
    )
    settings_choice_row(
        title = stringResource(R.string.local_photo_size_title),
        subtitle = stringResource(R.string.local_photo_size_sub),
        icon = TablerIcons.Photo,
        options = options,
        selected = size,
        on_select = { value -> local_write(scope) { LocalPrefs.set_photo_send_size(context, value) } },
    )
}

@Composable
fun local_keep_archived_row() {
    val context = remember_local_prefs()
    val scope = rememberCoroutineScope()
    val keep by LocalPrefs.keep_archived.collectAsStateWithLifecycle()
    settings_toggle_row(
        title = stringResource(R.string.local_keep_archived_title),
        subtitle = stringResource(R.string.local_keep_archived_sub),
        icon = TablerIcons.Archive,
        checked = keep,
        on_checked_change = { value -> local_write(scope) { LocalPrefs.set_keep_archived(context, value) } },
    )
}

@Composable
fun local_recycle_toggle_row() {
    val context = remember_local_prefs()
    val scope = rememberCoroutineScope()
    val enabled by LocalPrefs.recycle_bin_enabled.collectAsStateWithLifecycle()
    settings_toggle_row(
        title = stringResource(R.string.local_recycle_toggle_title),
        subtitle = stringResource(R.string.local_recycle_toggle_sub),
        icon = TablerIcons.Trash,
        checked = enabled,
        on_checked_change = { value -> local_write(scope) { LocalPrefs.set_recycle_bin_enabled(context, value) } },
    )
}

@Composable
fun local_recycle_open_row(graph: SmsGraph) {
    val tap_guard = remember_tap_guard()
    var open by rememberSaveable { mutableStateOf(false) }
    settings_panel_row(
        title = stringResource(R.string.local_recycle_bin_title),
        subtitle = stringResource(R.string.local_recycle_open_sub),
        icon = TablerIcons.ArrowBackUp,
        on_click = { tap_guard { open = true } },
    )
    if (open) {
        val dialog_bar_appearance = remember_host_bar_appearance()
        Dialog(
            onDismissRequest = { open = false },
            properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
        ) {
            AsterEdgeToEdgeDialogWindow(dialog_bar_appearance)
            RecycleBinScreen(graph = graph, on_back = { open = false })
        }
    }
}
