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

package org.astermail.messages.account.lock

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import compose.icons.TablerIcons
import compose.icons.tablericons.Lock
import org.astermail.android.design.AsterMaterial
import org.astermail.android.design.AsterSpacing
import org.astermail.android.design.components.AsterButton
import org.astermail.messages.account.R

@Composable
fun LockGate(lock: AppLock, content: @Composable () -> Unit) {
    val enabled by lock.enabled.collectAsStateWithLifecycle()
    val locked by lock.locked.collectAsStateWithLifecycle()
    val gated = enabled && locked
    var prompt_open by rememberSaveable { mutableStateOf(false) }
    var attempt by remember { mutableStateOf(0) }
    val show_lock = gated && remember(gated, attempt) { lock.device_has_lock() }
    val launcher = rememberLauncherForActivityResult(LockPromptActivity.Contract()) { unlocked ->
        prompt_open = false
        if (unlocked) lock.on_unlocked()
    }
    LaunchedEffect(gated, show_lock, attempt) {
        if (gated && !show_lock) {
            lock.on_unlocked()
        } else if (show_lock && !prompt_open) {
            prompt_open = true
            launcher.launch(Unit)
        }
    }
    val focus_manager = LocalFocusManager.current
    LaunchedEffect(show_lock) {
        if (show_lock) focus_manager.clearFocus(force = true)
    }
    val context = LocalContext.current
    val state_holder = rememberSaveableStateHolder()
    Box(modifier = Modifier.fillMaxSize()) {
        if (show_lock) {
            LockScreen(prompt_open = prompt_open, on_unlock = { attempt++ })
            BackHandler { find_activity(context)?.moveTaskToBack(true) }
        } else {
            state_holder.SaveableStateProvider(content_state_key) { content() }
        }
    }
}

private const val content_state_key = "lock_gate_content"

private fun find_activity(context: Context): Activity? {
    var current: Context? = context
    while (current is ContextWrapper) {
        if (current is Activity) return current
        current = current.baseContext
    }
    return null
}

@Composable
private fun LockScreen(prompt_open: Boolean, on_unlock: () -> Unit) {
    val colors = AsterMaterial.colors
    val focus_requester = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus_requester.requestFocus() }
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.bg_primary)
            .pointerInput(Unit) {
                awaitEachGesture {
                    while (true) {
                        val event = awaitPointerEvent()
                        event.changes.forEach { it.consume() }
                        if (event.changes.none { it.pressed }) break
                    }
                }
            }
            .focusRequester(focus_requester)
            .focusGroup(),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier.padding(AsterSpacing.xxl),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Icon(
                imageVector = TablerIcons.Lock,
                contentDescription = null,
                tint = colors.text_secondary,
                modifier = Modifier.size(48.dp),
            )
            Spacer(modifier = Modifier.height(AsterSpacing.lg))
            Text(
                text = stringResource(R.string.account_lock_screen_title),
                style = MaterialTheme.typography.titleLarge,
                color = colors.text_primary,
                textAlign = TextAlign.Center,
            )
            Spacer(modifier = Modifier.height(AsterSpacing.sm))
            Text(
                text = stringResource(R.string.account_lock_screen_body),
                style = MaterialTheme.typography.bodyMedium,
                color = colors.text_secondary,
                textAlign = TextAlign.Center,
            )
            Spacer(modifier = Modifier.height(AsterSpacing.xl))
            AsterButton(
                label = stringResource(R.string.account_lock_unlock),
                onClick = on_unlock,
                enabled = !prompt_open,
            )
        }
    }
}
