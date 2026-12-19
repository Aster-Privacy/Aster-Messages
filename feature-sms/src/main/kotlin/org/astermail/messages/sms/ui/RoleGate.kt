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
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.core.tween
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.LifecycleResumeEffect
import compose.icons.TablerIcons
import compose.icons.tablericons.ChevronRight
import org.astermail.android.design.AsterEasing
import org.astermail.android.design.AsterSpacing
import org.astermail.android.design.AsterSpring
import org.astermail.android.design.SquircleShape
import org.astermail.android.design.aster_reduce_motion
import org.astermail.android.design.aster_side_insets
import org.astermail.android.design.components.AsterButton
import org.astermail.android.design.components.AsterSecondaryButton
import org.astermail.android.design.local_aster_colors
import org.astermail.android.design.mirror_in_rtl
import org.astermail.messages.sms.R
import org.astermail.messages.sms.SmsGraph
import org.astermail.messages.sms.role.RoleState
import org.astermail.messages.sms.ui.components.inbox_card_color
import org.astermail.messages.sms.ui.components.inbox_card_horizontal_margin
import org.astermail.android.design.components.AsterEdgeToEdgeDialogWindow
import org.astermail.android.design.components.remember_host_bar_appearance

private val role_card_shape = SquircleShape(18.dp)
private val role_page_wordmark_height = 56.dp
private val role_page_wordmark_gap = 28.dp
private val role_page_title_gap = 12.dp
private val role_page_body_max_width = 300.dp
private val role_page_horizontal_padding = 32.dp
private val role_page_button_gap = 12.dp
private const val role_stagger_ms = 260

private val role_page_auto_shown = mutableStateOf(false)
private val permissions_auto_requested = mutableStateOf(false)

@Composable
fun rememberRoleRequester(graph: SmsGraph): () -> Unit {
    val role_launcher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        graph.on_role_changed()
    }
    return {
        val intent = graph.role.request_role_intent()
        if (intent == null) {
            graph.on_role_changed()
        } else {
            try {
                role_launcher.launch(intent)
            } catch (e: android.content.ActivityNotFoundException) {
                graph.on_role_changed()
            }
        }
    }
}

@Composable
fun rememberPermissionRequester(graph: SmsGraph): () -> Unit {
    val context = LocalContext.current
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        graph.on_role_changed()
    }
    return {
        val missing = graph.role.missing_permissions()
        if (missing.isNotEmpty()) {
            val phone_numbers = Manifest.permission.READ_PHONE_NUMBERS
            val wants_phone_numbers = phone_numbers !in missing &&
                context.checkSelfPermission(phone_numbers) != PackageManager.PERMISSION_GRANTED
            val request = if (wants_phone_numbers) missing + phone_numbers else missing
            launcher.launch(request.toTypedArray())
        } else {
            graph.on_role_changed()
        }
    }
}

@Composable
fun RoleRefreshOnResume(graph: SmsGraph) {
    LifecycleResumeEffect(Unit) {
        graph.on_resume()
        onPauseOrDispose { }
    }
}

internal fun open_app_settings(context: android.content.Context) {
    val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null))
    context.startActivity(intent)
}

@Composable
fun RoleRequestScreen(
    graph: SmsGraph,
    state: RoleState,
    on_dismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = local_aster_colors.current
    val context = LocalContext.current
    val resources = LocalResources.current
    val reduce_motion = aster_reduce_motion()
    val request_role = rememberRoleRequester(graph)
    val request_permissions = rememberPermissionRequester(graph)
    val needs_role = !state.is_default
    val title = if (needs_role) R.string.role_title else R.string.role_permissions_title
    val body = if (needs_role) R.string.role_body else R.string.role_permissions_body
    var visible by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { visible = true }
    val base = if (colors.is_dark) colors.bg_primary else Color.White
    Column(
        modifier = modifier
            .fillMaxSize()
            .background(base)
            .aster_side_insets()
            .systemBarsPadding()
            .padding(horizontal = role_page_horizontal_padding),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Spacer(Modifier.weight(1f))
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            role_stagger_item(visible, reduce_motion, delay_ms = 0) {
                Image(
                    painter = painterResource(if (colors.is_dark) R.drawable.aster_wordmark_white else R.drawable.aster_wordmark),
                    contentDescription = resources.getString(R.string.channel_name),
                    modifier = Modifier.height(role_page_wordmark_height),
                )
            }
            Spacer(Modifier.height(role_page_wordmark_gap))
            role_stagger_item(visible, reduce_motion, delay_ms = 80) {
                Text(
                    text = resources.getString(title),
                    color = colors.text_primary,
                    fontSize = 28.sp,
                    lineHeight = 34.sp,
                    fontWeight = FontWeight.SemiBold,
                    textAlign = TextAlign.Center,
                )
            }
            Spacer(Modifier.height(role_page_title_gap))
            role_stagger_item(visible, reduce_motion, delay_ms = 140) {
                Text(
                    text = resources.getString(body),
                    color = colors.text_tertiary,
                    fontSize = 15.sp,
                    lineHeight = 22.sp,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.widthIn(max = role_page_body_max_width),
                )
            }
        }
        Spacer(Modifier.weight(1f))
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = role_page_horizontal_padding),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(role_page_button_gap),
        ) {
            role_stagger_item(visible, reduce_motion, delay_ms = 200) {
                AsterButton(
                    label = resources.getString(if (needs_role) R.string.role_button else R.string.role_permissions_button),
                    onClick = { if (needs_role) request_role() else request_permissions() },
                )
            }
            role_stagger_item(visible, reduce_motion, delay_ms = 260) {
                AsterSecondaryButton(
                    label = resources.getString(if (needs_role) R.string.ui_role_dismiss else R.string.role_permissions_settings),
                    onClick = { if (needs_role) on_dismiss() else open_app_settings(context) },
                )
            }
        }
    }
}

@Composable
private fun role_stagger_item(
    visible: Boolean,
    reduce_motion: Boolean,
    delay_ms: Int,
    content: @Composable () -> Unit,
) {
    if (reduce_motion) {
        content()
        return
    }
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(tween(durationMillis = role_stagger_ms, delayMillis = delay_ms, easing = AsterEasing.emphasized_decelerate)) +
            slideInVertically(
                animationSpec = tween(durationMillis = role_stagger_ms, delayMillis = delay_ms, easing = AsterEasing.emphasized_decelerate),
                initialOffsetY = { it / 6 },
            ),
        exit = ExitTransition.None,
    ) {
        content()
    }
}

@Composable
fun RoleRequestPanel(graph: SmsGraph, state: RoleState, modifier: Modifier = Modifier) {
    val colors = local_aster_colors.current
    val resources = LocalResources.current
    val request_permissions = rememberPermissionRequester(graph)
    val reduce_motion = aster_reduce_motion()
    var show_page by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(state.is_default, state.missing_permissions.size) {
        if (state.is_default && state.missing_permissions.isNotEmpty() && !permissions_auto_requested.value) {
            permissions_auto_requested.value = true
            request_permissions()
        }
    }
    LaunchedEffect(state.is_default) {
        if (!state.is_default && !role_page_auto_shown.value) {
            role_page_auto_shown.value = true
            show_page = true
        }
    }
    LaunchedEffect(state.ready) {
        if (state.ready) show_page = false
    }
    AnimatedVisibility(
        visible = !state.ready,
        enter = if (reduce_motion) EnterTransition.None else fadeIn(AsterSpring.effects()) + expandVertically(AsterSpring.spatial()),
        exit = if (reduce_motion) ExitTransition.None else fadeOut(AsterSpring.fast_effects()) + shrinkVertically(AsterSpring.fast_spatial()),
        modifier = modifier,
    ) {
        val title = if (!state.is_default) R.string.role_card_title else R.string.role_permissions_title
        val body = if (!state.is_default) R.string.role_card_body else R.string.role_permissions_body
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = inbox_card_horizontal_margin, vertical = AsterSpacing.sm)
                .clip(role_card_shape)
                .background(inbox_card_color(colors))
                .clickable(role = Role.Button) {
                    show_page = true
                    if (state.is_default) request_permissions()
                }
                .padding(horizontal = AsterSpacing.lg, vertical = AsterSpacing.md),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = resources.getString(title),
                    fontSize = 15.sp,
                    lineHeight = 20.sp,
                    fontWeight = FontWeight.Medium,
                    color = colors.text_primary,
                )
                Text(
                    text = resources.getString(body),
                    fontSize = 13.sp,
                    lineHeight = 18.sp,
                    color = colors.text_secondary,
                )
            }
            Spacer(Modifier.width(AsterSpacing.sm))
            Icon(
                imageVector = TablerIcons.ChevronRight,
                contentDescription = null,
                tint = colors.text_muted,
                modifier = Modifier.size(18.dp).mirror_in_rtl(),
            )
        }
    }
    if (show_page && !state.ready) {
        val dialog_bar_appearance = remember_host_bar_appearance()
        Dialog(
            onDismissRequest = { show_page = false },
            properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
        ) {
            AsterEdgeToEdgeDialogWindow(dialog_bar_appearance)
            RoleRequestScreen(
                graph = graph,
                state = state,
                on_dismiss = { show_page = false },
            )
        }
    }
}
