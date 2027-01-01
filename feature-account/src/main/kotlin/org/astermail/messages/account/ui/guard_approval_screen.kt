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

import android.app.KeyguardManager
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Build
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import compose.icons.TablerIcons
import compose.icons.tablericons.Clock
import java.security.SecureRandom
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import kotlinx.coroutines.flow.StateFlow
import org.astermail.android.design.AsterMaterial
import org.astermail.android.design.AsterSpacing
import org.astermail.android.design.SquircleShape
import org.astermail.android.design.components.AsterButton
import org.astermail.android.design.components.AsterGhostButton
import org.astermail.android.design.components.AsterTextField
import org.astermail.android.design.components.AsterTopBar
import org.astermail.android.design.components.aster_spinner
import org.astermail.android.design.field_surface_color
import org.astermail.messages.account.AccountRepository
import org.astermail.messages.account.R
import org.astermail.messages.account.api.AsterHttp
import org.astermail.messages.account.api.GuardChallenge
import org.astermail.messages.account.api.GuardSignInComplete
import org.astermail.messages.account.guard.GuardActionKey
import org.astermail.messages.account.guard.GuardBoxKeys
import org.astermail.messages.account.guard.GuardProblem
import org.astermail.messages.account.guard.GuardRescueNotice
import org.astermail.messages.account.guard.GuardSignInDeps
import org.astermail.messages.account.guard.GuardSignInFlow
import org.astermail.messages.account.guard.GuardWaitNotice
import org.astermail.messages.account.guard.GuardWaitState
import org.astermail.messages.account.guard.generate_guard_box_keys
import org.astermail.messages.account.guard.guard_pick_number

private const val EXPIRY_WARNING_SECONDS = 60L

internal class GuardSignInModel(
    private val repo: AccountRepository,
    private val app_context: Context,
    private val password_source: () -> String,
) : ViewModel() {
    private var email: String = ""
    private val random = SecureRandom()

    private val deps = object : GuardSignInDeps {
        override fun new_box_keys(): GuardBoxKeys = generate_guard_box_keys(random)
        override fun new_action_alias(): String = GuardActionKey.new_alias()
        override fun create_action_key(alias: String): ByteArray = GuardActionKey.create(alias)
        override fun delete_action_key(alias: String) = GuardActionKey.delete(alias)
        override fun device_name(): String = AsterHttp.device_label()
        override fun now_ms(): Long = System.currentTimeMillis()
        override fun pick_number(): Int = guard_pick_number(random)
        override fun device_secure(): Boolean =
            app_context.getSystemService(KeyguardManager::class.java)?.isDeviceSecure == true
        override suspend fun complete(complete: GuardSignInComplete): Result<Unit> =
            repo.complete_guard_sign_in(email, password_source(), complete)
    }

    private val flow = GuardSignInFlow(repo.guard_api, deps, viewModelScope)
    val state: StateFlow<GuardWaitState> = flow.state

    fun start(email: String, challenge: GuardChallenge) {
        this.email = email
        flow.start(challenge)
    }

    fun retry() = flow.retry()
    fun submit_code(code: String) = flow.submit_code(code)
    fun open_rescue() = flow.open_rescue()
    fun close_rescue() = flow.close_rescue()
    fun submit_rescue(input: String) = flow.submit_rescue(input)

    fun cancel() {
        flow.cancel()
        repo.cancel_pending_guard()
    }

    override fun onCleared() {
        flow.cancel()
        repo.cancel_pending_guard()
    }
}

internal fun guard_format_time(value: String): String? = runCatching {
    DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM, FormatStyle.SHORT)
        .withZone(ZoneId.systemDefault())
        .format(Instant.parse(value))
}.getOrNull()

internal fun guard_problem_res(problem: GuardProblem): Int = when (problem) {
    GuardProblem.network -> R.string.account_guard_error_network
    GuardProblem.unavailable -> R.string.account_guard_error_unavailable
    GuardProblem.generic -> R.string.account_guard_error_generic
    GuardProblem.no_lock_screen -> R.string.account_guard_error_no_lock_screen
}

@Composable
internal fun guard_approval_screen(
    state: GuardWaitState,
    on_submit_code: (String) -> Unit,
    on_retry: () -> Unit,
    on_open_rescue: () -> Unit,
    on_close_rescue: () -> Unit,
    on_submit_rescue: (String) -> Unit,
    on_back_to_sign_in: () -> Unit,
) {
    val colors = AsterMaterial.colors
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.bg_primary)
            .systemBarsPadding()
            .imePadding(),
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            AsterTopBar(title = "", on_back = on_back_to_sign_in)
            auth_centered_column {
                when (state) {
                    GuardWaitState.idle, GuardWaitState.starting ->
                        guard_progress(stringResource(R.string.account_guard_starting))
                    is GuardWaitState.waiting -> guard_waiting(state, on_submit_code, on_open_rescue)
                    GuardWaitState.approved, GuardWaitState.done ->
                        guard_progress(stringResource(R.string.account_guard_approved))
                    is GuardWaitState.retry -> {
                        guard_message(
                            stringResource(R.string.account_guard_title),
                            stringResource(R.string.account_guard_retry_after, state.retry_after_secs.toInt()),
                        )
                        guard_actions(on_retry, on_back_to_sign_in)
                    }
                    is GuardWaitState.paused -> {
                        guard_message(
                            stringResource(R.string.account_guard_title),
                            stringResource(R.string.account_guard_paused, state.retry_after_secs.toInt()),
                        )
                        guard_actions(on_retry, on_back_to_sign_in)
                    }
                    is GuardWaitState.error -> {
                        guard_message(stringResource(R.string.account_guard_title), stringResource(guard_problem_res(state.problem)))
                        guard_actions(on_retry, on_back_to_sign_in)
                    }
                    GuardWaitState.denied -> guard_terminal(
                        stringResource(R.string.account_guard_denied_title),
                        stringResource(R.string.account_guard_denied_body),
                        on_back_to_sign_in,
                    )
                    GuardWaitState.expired -> guard_terminal(
                        stringResource(R.string.account_guard_expired_title),
                        stringResource(R.string.account_guard_expired_body),
                        on_back_to_sign_in,
                    )
                    is GuardWaitState.held -> {
                        val at = guard_format_time(state.apply_after)
                        guard_terminal(
                            stringResource(R.string.account_guard_held_title),
                            if (at != null) {
                                stringResource(R.string.account_guard_held_body, at)
                            } else {
                                stringResource(R.string.account_guard_held_body_unknown)
                            },
                            on_back_to_sign_in,
                        )
                    }
                    GuardWaitState.failed -> guard_terminal(
                        stringResource(R.string.account_guard_failed_title),
                        stringResource(R.string.account_guard_failed_body),
                        on_back_to_sign_in,
                    )
                    is GuardWaitState.rescue_entry -> guard_rescue_entry(state, on_submit_rescue, on_close_rescue)
                    is GuardWaitState.rescue_waiting -> {
                        val at = guard_format_time(state.apply_after)
                        guard_terminal(
                            stringResource(R.string.account_guard_rescue_waiting_title),
                            if (at != null) {
                                stringResource(R.string.account_guard_rescue_waiting_body, at)
                            } else {
                                stringResource(R.string.account_guard_rescue_waiting_body_unknown)
                            },
                            on_back_to_sign_in,
                        )
                    }
                    GuardWaitState.rescue_applied -> guard_terminal(
                        stringResource(R.string.account_guard_rescue_applied_title),
                        stringResource(R.string.account_guard_rescue_applied_body),
                        on_back_to_sign_in,
                    )
                    GuardWaitState.rescue_stopped -> guard_terminal(
                        stringResource(R.string.account_guard_rescue_stopped_title),
                        stringResource(R.string.account_guard_rescue_stopped_body),
                        on_back_to_sign_in,
                    )
                }
            }
        }
    }
}

@Composable
private fun guard_message(title: String, body: String) {
    Column(modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }) {
        auth_title(title = title, subtitle = body)
    }
}

@Composable
private fun guard_progress(body: String) {
    guard_message(stringResource(R.string.account_guard_title), body)
    aster_spinner(color = AsterMaterial.colors.text_secondary, modifier = Modifier.size(28.dp))
}

@Composable
private fun guard_actions(on_retry: () -> Unit, on_back_to_sign_in: () -> Unit) {
    AsterButton(
        label = stringResource(R.string.account_guard_retry),
        onClick = on_retry,
        modifier = Modifier.fillMaxWidth(),
    )
    Spacer(Modifier.height(AsterSpacing.sm))
    AsterGhostButton(
        label = stringResource(R.string.account_guard_back_to_sign_in),
        onClick = on_back_to_sign_in,
        modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
private fun guard_terminal(title: String, body: String, on_back_to_sign_in: () -> Unit) {
    guard_message(title, body)
    AsterButton(
        label = stringResource(R.string.account_guard_back_to_sign_in),
        onClick = on_back_to_sign_in,
        modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
private fun guard_number_tiles(number: Int) {
    val colors = AsterMaterial.colors
    val shape = SquircleShape(18.dp)
    val description = stringResource(R.string.account_guard_number_label, number)
    Row(
        modifier = Modifier.clearAndSetSemantics { contentDescription = description },
        horizontalArrangement = Arrangement.spacedBy(AsterSpacing.md),
    ) {
        number.toString().padStart(2, '0').forEach { digit ->
            Box(
                modifier = Modifier
                    .size(width = 72.dp, height = 84.dp)
                    .background(field_surface_color(colors), shape)
                    .border(2.dp, colors.accent_blue, shape),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = digit.toString(),
                    color = colors.text_primary,
                    fontSize = 40.sp,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold,
                )
            }
        }
    }
}

@Composable
private fun guard_device_fingerprint(value: String) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val colors = AsterMaterial.colors
    Text(
        text = stringResource(R.string.account_guard_device_fingerprint),
        color = colors.text_secondary,
        fontSize = 14.sp,
        textAlign = TextAlign.Center,
        modifier = Modifier.fillMaxWidth(),
    )
    Spacer(Modifier.height(AsterSpacing.xs))
    Text(
        text = value,
        color = colors.text_primary,
        fontSize = 16.sp,
        fontFamily = FontFamily.Monospace,
        textAlign = TextAlign.Center,
        style = TextStyle(textDirection = TextDirection.Ltr),
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .combinedClickable(
                onClick = {},
                onLongClickLabel = stringResource(R.string.account_guard_copy_fingerprint),
                onLongClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    copy_device_fingerprint(context, value)
                },
            )
            .padding(horizontal = AsterSpacing.sm, vertical = AsterSpacing.xs)
            .testTag("guard_device_fingerprint"),
    )
}

private fun copy_device_fingerprint(context: Context, value: String) {
    val clipboard = context.getSystemService(ClipboardManager::class.java) ?: return
    val label = context.getString(R.string.account_guard_device_fingerprint)
    if (runCatching { clipboard.setPrimaryClip(ClipData.newPlainText(label, value)) }.isFailure) return
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
        Toast.makeText(context, R.string.register_copied_to_clipboard, Toast.LENGTH_SHORT).show()
    }
}

@Composable
private fun guard_expiry(seconds_left: Long) {
    val colors = AsterMaterial.colors
    val tone = when {
        seconds_left <= 0 -> colors.danger
        seconds_left < EXPIRY_WARNING_SECONDS -> colors.warning
        else -> colors.text_tertiary
    }
    Row(
        horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(imageVector = TablerIcons.Clock, contentDescription = null, tint = tone, modifier = Modifier.size(16.dp))
        Text(
            text = stringResource(
                R.string.account_guard_seconds_left,
                (seconds_left / 60).toInt(),
                (seconds_left % 60).toInt(),
            ),
            color = tone,
            fontSize = 13.sp,
        )
    }
}

@Composable
private fun guard_waiting(
    state: GuardWaitState.waiting,
    on_submit_code: (String) -> Unit,
    on_open_rescue: () -> Unit,
) {
    var code by remember { mutableStateOf("") }
    var show_code by remember { mutableStateOf(false) }
    guard_message(stringResource(R.string.account_guard_title), stringResource(R.string.account_guard_waiting_subtitle))
    guard_number_tiles(state.number)
    Spacer(Modifier.height(AsterSpacing.xl))
    guard_device_fingerprint(state.device_fingerprint)
    Spacer(Modifier.height(AsterSpacing.lg))
    guard_expiry(state.seconds_left)
    val notice = when (val n = state.notice) {
        GuardWaitNotice.wrong_code -> stringResource(R.string.account_guard_wrong_code)
        is GuardWaitNotice.retry -> stringResource(R.string.account_guard_retry_after, n.retry_after_secs.toInt())
        GuardWaitNotice.network -> stringResource(R.string.account_guard_network)
        null -> null
    }
    if (notice != null) {
        Spacer(Modifier.height(AsterSpacing.lg))
        error_banner(notice)
    }
    Spacer(Modifier.height(AsterSpacing.xxl))
    val submit = {
        if (code.isNotBlank()) {
            on_submit_code(code)
            code = ""
        }
    }
    if (show_code) {
        AsterTextField(
            value = code,
            onValueChange = { code = it.take(32) },
            modifier = Modifier.fillMaxWidth(),
            label = stringResource(R.string.account_guard_code_label),
            helper_text = stringResource(R.string.account_guard_code_helper),
            singleLine = true,
            keyboard_options = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
            keyboard_actions = KeyboardActions(onDone = { submit() }),
        )
        Spacer(Modifier.height(AsterSpacing.lg))
        AsterButton(
            label = stringResource(R.string.account_guard_code_submit),
            onClick = submit,
            enabled = code.isNotBlank(),
            modifier = Modifier.fillMaxWidth(),
        )
    } else {
        AsterGhostButton(
            label = stringResource(R.string.account_guard_code_action),
            onClick = { show_code = true },
            modifier = Modifier.fillMaxWidth(),
        )
    }
    Spacer(Modifier.height(AsterSpacing.sm))
    AsterGhostButton(
        label = stringResource(R.string.account_guard_lost_device),
        onClick = on_open_rescue,
        modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
private fun guard_rescue_entry(
    state: GuardWaitState.rescue_entry,
    on_submit_rescue: (String) -> Unit,
    on_close_rescue: () -> Unit,
) {
    var input by remember { mutableStateOf("") }
    guard_message(stringResource(R.string.account_guard_rescue_title), stringResource(R.string.account_guard_rescue_body))
    val notice = when (val n = state.notice) {
        GuardRescueNotice.invalid -> stringResource(R.string.account_guard_rescue_invalid)
        is GuardRescueNotice.retry -> stringResource(R.string.account_guard_retry_after, n.retry_after_secs.toInt())
        GuardRescueNotice.network -> stringResource(R.string.account_guard_error_network)
        null -> null
    }
    if (notice != null) {
        error_banner(notice)
        Spacer(Modifier.height(AsterSpacing.lg))
    }
    AsterTextField(
        value = input,
        onValueChange = { input = it.take(64) },
        modifier = Modifier.fillMaxWidth(),
        label = stringResource(R.string.account_guard_rescue_label),
        enabled = !state.busy,
        singleLine = true,
        keyboard_options = secret_code_keyboard_options(numeric = false),
        keyboard_actions = KeyboardActions(onDone = { if (input.isNotBlank()) on_submit_rescue(input) }),
    )
    Spacer(Modifier.height(AsterSpacing.lg))
    AsterButton(
        label = stringResource(R.string.account_guard_rescue_submit),
        onClick = { on_submit_rescue(input) },
        enabled = input.isNotBlank() && !state.busy,
        is_loading = state.busy,
        modifier = Modifier.fillMaxWidth(),
    )
    Spacer(Modifier.height(AsterSpacing.sm))
    AsterGhostButton(
        label = stringResource(R.string.account_guard_rescue_cancel),
        onClick = on_close_rescue,
        enabled = !state.busy,
        modifier = Modifier.fillMaxWidth(),
    )
}
