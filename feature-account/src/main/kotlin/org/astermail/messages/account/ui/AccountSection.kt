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

package org.astermail.messages.account.ui

import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import compose.icons.TablerIcons
import compose.icons.tablericons.EyeOff
import compose.icons.tablericons.Lock
import compose.icons.tablericons.Login
import compose.icons.tablericons.Logout
import compose.icons.tablericons.Palette
import compose.icons.tablericons.User
import kotlinx.coroutines.launch
import org.astermail.android.design.AsterMaterial
import org.astermail.android.design.AsterSpacing
import org.astermail.android.design.aster_reduce_motion
import org.astermail.android.design.components.AsterAlertDialog
import org.astermail.android.design.components.AsterButton
import org.astermail.android.design.components.AsterPlanTag
import org.astermail.android.design.components.aster_plan_kind_of
import org.astermail.android.design.components.DialogConfirmStyle
import org.astermail.messages.account.AccountSnapshot
import org.astermail.messages.account.AccountRepository
import org.astermail.messages.account.AccountState
import org.astermail.messages.account.R
import org.astermail.messages.account.lock.AppLock
import org.astermail.messages.account.lock.LockPromptActivity
import org.astermail.messages.sms.R as SmsR
import org.astermail.messages.sms.ui.components.local_settings_account_slot
import org.astermail.messages.sms.ui.components.remember_tap_guard
import org.astermail.messages.sms.ui.components.settings_account_slot
import org.astermail.messages.sms.ui.components.settings_card_divider
import org.astermail.messages.sms.ui.components.settings_card_gap
import org.astermail.messages.sms.ui.components.settings_expander_icon
import org.astermail.messages.sms.ui.components.settings_panel
import org.astermail.messages.sms.ui.components.settings_panel_row
import org.astermail.messages.sms.ui.components.settings_section_label
import org.astermail.messages.sms.ui.components.settings_toggle_row

private val account_header_avatar = 88.dp
private val account_header_avatar_gap = 14.dp
private val account_header_wordmark_height = 40.dp
private val account_header_text_max_width = 300.dp
private const val account_expand_enter_ms = 200
private const val account_expand_exit_ms = 150

@Composable
fun AccountSection(
    repo: AccountRepository,
    lock: AppLock,
    on_sign_in: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val state by repo.state.collectAsStateWithLifecycle()
    val signed_in = state as? AccountState.signed_in
    val snapshot by repo.snapshot.collectAsStateWithLifecycle()
    when (local_settings_account_slot.current) {
        settings_account_slot.header -> account_header(signed_in, snapshot, on_sign_in, modifier)
        settings_account_slot.security -> security_part(lock, signed_out = signed_in == null, modifier = modifier)
        settings_account_slot.account -> if (signed_in != null) account_part(repo, modifier)
        settings_account_slot.full -> if (signed_in != null) {
            SignedInSection(repo, lock, signed_in, modifier)
        } else {
            SignedOutSection(lock, on_sign_in, modifier)
        }
    }
}

@Composable
private fun account_header(
    account: AccountState.signed_in?,
    snapshot: AccountSnapshot,
    on_sign_in: () -> Unit,
    modifier: Modifier,
) {
    if (account == null) {
        signed_out_header(on_sign_in, modifier)
        return
    }
    val colors = AsterMaterial.colors
    val profile = snapshot.profile
    val plan_label = if (snapshot.is_paid) account_plan_label(snapshot.plan_code) else null
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = AsterSpacing.lg, vertical = AsterSpacing.sm),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        plan_ring(size = account_header_avatar, enabled = snapshot.is_paid) {
            AccountProfileAvatar(
                profile = profile,
                email = account.email_display,
                size = account_header_avatar,
                loading = !snapshot.loaded,
            )
        }
        Spacer(Modifier.height(account_header_avatar_gap))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = account_display_name(profile, account.email_display),
                color = colors.text_primary,
                fontSize = 20.sp,
                fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false),
            )
            if (plan_label != null) {
                Spacer(Modifier.width(8.dp))
                AsterPlanTag(text = plan_label, plan = aster_plan_kind_of(snapshot.plan_code))
            }
        }
        Spacer(Modifier.height(2.dp))
        Text(
            text = if (profile?.display_name.isNullOrBlank()) {
                stringResource(SmsR.string.polish_account_header_subtitle)
            } else {
                account.email_display
            },
            color = colors.text_tertiary,
            fontSize = 13.sp,
            textAlign = TextAlign.Center,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun signed_out_header(on_sign_in: () -> Unit, modifier: Modifier) {
    val colors = AsterMaterial.colors
    val guard = remember_tap_guard()
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = AsterSpacing.lg)
            .padding(top = AsterSpacing.lg, bottom = AsterSpacing.sm),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Image(
            painter = painterResource(SmsR.drawable.aster_wordmark),
            contentDescription = null,
            modifier = Modifier.height(account_header_wordmark_height),
        )
        Spacer(Modifier.height(AsterSpacing.lg))
        Text(
            text = stringResource(R.string.account_sign_in_row_hint),
            color = colors.text_tertiary,
            fontSize = 13.sp,
            textAlign = TextAlign.Center,
            modifier = Modifier.widthIn(max = account_header_text_max_width),
        )
        Spacer(Modifier.height(AsterSpacing.lg))
        AsterButton(
            label = stringResource(R.string.account_action_sign_in),
            onClick = { guard(on_sign_in) },
        )
    }
}

@Composable
private fun security_part(lock: AppLock, signed_out: Boolean, modifier: Modifier) {
    val lock_enabled by lock.enabled.collectAsStateWithLifecycle()
    if (signed_out && !lock_enabled) return
    Column(modifier = modifier.fillMaxWidth()) {
        Spacer(Modifier.height(settings_card_gap))
        settings_panel(rows = listOf<@Composable () -> Unit>({ lock_rows(lock, signed_out) }))
    }
}

@Composable
private fun account_part(repo: AccountRepository, modifier: Modifier) {
    val scope = rememberCoroutineScope()
    val theme_sync by repo.theme_sync_enabled.collectAsStateWithLifecycle(initialValue = true)
    var confirm_sign_out by rememberSaveable { mutableStateOf(false) }
    var signing_out by remember { mutableStateOf(false) }
    Column(modifier = modifier.fillMaxWidth()) {
        settings_section_label(stringResource(SmsR.string.ui_settings_section_account))
        settings_panel(
            rows = listOf<@Composable () -> Unit>(
                {
                    settings_toggle_row(
                        title = stringResource(R.string.account_theme_sync_title),
                        subtitle = stringResource(R.string.account_theme_sync_hint),
                        icon = TablerIcons.Palette,
                        checked = theme_sync,
                        on_checked_change = { enabled -> scope.launch { repo.set_theme_sync_enabled(enabled) } },
                    )
                },
                {
                    settings_panel_row(
                        title = stringResource(R.string.account_action_sign_out),
                        subtitle = stringResource(R.string.account_sign_out_hint),
                        icon = TablerIcons.Logout,
                        destructive = true,
                        enabled = !signing_out,
                        show_chevron = false,
                        on_click = { if (!confirm_sign_out) confirm_sign_out = true },
                    )
                },
            ),
        )
    }
    if (confirm_sign_out) {
        sign_out_dialog(
            signing_out = signing_out,
            on_dismiss = { if (!signing_out) confirm_sign_out = false },
            on_confirm = {
                signing_out = true
                scope.launch {
                    try {
                        repo.sign_out()
                    } finally {
                        signing_out = false
                        confirm_sign_out = false
                    }
                }
            },
        )
    }
}

@Composable
private fun sign_out_dialog(signing_out: Boolean, on_dismiss: () -> Unit, on_confirm: () -> Unit) {
    AsterAlertDialog(
        on_dismiss = on_dismiss,
        title = stringResource(R.string.account_sign_out_confirm_title),
        message = stringResource(R.string.account_sign_out_confirm_body),
        confirm_label = stringResource(R.string.account_action_sign_out),
        cancel_label = stringResource(R.string.account_action_cancel),
        on_confirm = on_confirm,
        confirm_style = DialogConfirmStyle.destructive,
        confirm_enabled = !signing_out,
        is_busy = signing_out,
    )
}

@Composable
private fun SignedOutSection(lock: AppLock, on_sign_in: () -> Unit, modifier: Modifier) {
    val lock_enabled by lock.enabled.collectAsStateWithLifecycle()
    Column(modifier = modifier.fillMaxWidth()) {
        settings_panel_row(
            title = stringResource(R.string.account_sign_in_row),
            subtitle = stringResource(R.string.account_sign_in_row_hint),
            icon = TablerIcons.Login,
            on_click = on_sign_in,
        )
        if (lock_enabled) {
            settings_card_divider()
            lock_rows(lock, signed_out = true)
        }
    }
}

@Composable
private fun lock_rows(lock: AppLock, signed_out: Boolean) {
    val scope = rememberCoroutineScope()
    val lock_enabled by lock.enabled.collectAsStateWithLifecycle()
    val secure_screen by lock.secure_screen.collectAsStateWithLifecycle()
    var lock_unavailable by remember { mutableStateOf(false) }
    var prompting by remember { mutableStateOf(false) }
    val disable_launcher = rememberLauncherForActivityResult(LockPromptActivity.Contract()) { confirmed ->
        prompting = false
        if (confirmed) scope.launch { lock.set_enabled(false) }
    }
    settings_toggle_row(
        title = stringResource(R.string.account_lockdown_title),
        subtitle = stringResource(
            when {
                lock_unavailable -> R.string.account_lockdown_unavailable
                signed_out -> R.string.account_lockdown_signed_out_hint
                else -> R.string.account_lockdown_hint
            },
        ),
        icon = TablerIcons.Lock,
        checked = lock_enabled,
        on_checked_change = { enabled ->
            when {
                prompting -> Unit
                enabled && !lock.can_authenticate() -> lock_unavailable = true
                enabled -> {
                    lock_unavailable = false
                    scope.launch { lock.set_enabled(true) }
                }
                lock.can_authenticate() -> {
                    prompting = true
                    disable_launcher.launch(Unit)
                }
                else -> {
                    lock_unavailable = false
                    scope.launch { lock.set_enabled(false) }
                }
            }
        },
    )
    if (lock_enabled && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        settings_card_divider()
        settings_toggle_row(
            title = stringResource(R.string.account_secure_screen_title),
            subtitle = stringResource(R.string.account_secure_screen_hint),
            icon = TablerIcons.EyeOff,
            checked = secure_screen,
            on_checked_change = { enabled -> lock.set_secure_screen(enabled) },
        )
    }
}

@Composable
private fun SignedInSection(
    repo: AccountRepository,
    lock: AppLock,
    account: AccountState.signed_in,
    modifier: Modifier,
) {
    val scope = rememberCoroutineScope()
    val reduce_motion = aster_reduce_motion()
    val theme_sync by repo.theme_sync_enabled.collectAsStateWithLifecycle(initialValue = true)
    var expanded by remember { mutableStateOf(false) }
    var confirm_sign_out by rememberSaveable { mutableStateOf(false) }
    var signing_out by remember { mutableStateOf(false) }

    Column(modifier = modifier.fillMaxWidth()) {
        settings_panel_row(
            title = account.email_display,
            subtitle = stringResource(R.string.account_card_hint),
            on_click = { expanded = !expanded },
            show_chevron = false,
            icon = TablerIcons.User,
            trailing = {
                settings_expander_icon(
                    expanded = expanded,
                    content_description = stringResource(
                        if (expanded) R.string.account_card_collapse else R.string.account_card_expand,
                    ),
                )
            },
        )
        AnimatedVisibility(
            visible = expanded,
            enter = if (reduce_motion) {
                EnterTransition.None
            } else {
                expandVertically(tween(account_expand_enter_ms)) + fadeIn(tween(account_expand_enter_ms))
            },
            exit = if (reduce_motion) {
                ExitTransition.None
            } else {
                shrinkVertically(tween(account_expand_exit_ms)) + fadeOut(tween(account_expand_exit_ms))
            },
        ) {
            Column {
                settings_card_divider()
                settings_toggle_row(
                    title = stringResource(R.string.account_theme_sync_title),
                    subtitle = stringResource(R.string.account_theme_sync_hint),
                    icon = TablerIcons.Palette,
                    checked = theme_sync,
                    on_checked_change = { enabled -> scope.launch { repo.set_theme_sync_enabled(enabled) } },
                )
                settings_card_divider()
                lock_rows(lock, signed_out = false)
                settings_card_divider()
                settings_panel_row(
                    title = stringResource(R.string.account_action_sign_out),
                    subtitle = stringResource(R.string.account_sign_out_hint),
                    icon = TablerIcons.Logout,
                    destructive = true,
                    enabled = !signing_out,
                    show_chevron = false,
                    on_click = { if (!confirm_sign_out) confirm_sign_out = true },
                )
            }
        }
    }

    if (confirm_sign_out) {
        sign_out_dialog(
            signing_out = signing_out,
            on_dismiss = { if (!signing_out) confirm_sign_out = false },
            on_confirm = {
                signing_out = true
                scope.launch {
                    try {
                        repo.sign_out()
                    } finally {
                        signing_out = false
                        confirm_sign_out = false
                    }
                }
            },
        )
    }
}
