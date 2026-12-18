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

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.autofill.ContentType
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.error
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import compose.icons.TablerIcons
import compose.icons.tablericons.Eye
import compose.icons.tablericons.EyeOff
import compose.icons.tablericons.Fingerprint
import compose.icons.tablericons.Lock
import compose.icons.tablericons.User
import kotlinx.coroutines.launch
import org.astermail.android.crypto.NativeCryptoUnavailable
import org.astermail.android.design.AsterMaterial
import org.astermail.android.design.AsterSpacing
import org.astermail.android.design.readable_on
import org.astermail.android.design.SquircleShape
import org.astermail.android.design.components.AsterButton
import org.astermail.android.design.components.AsterGhostButton
import org.astermail.android.design.components.AsterIconButton
import org.astermail.android.design.components.AsterTextField
import org.astermail.android.design.components.AsterTopBar
import org.astermail.messages.account.AccountRepository
import org.astermail.messages.account.AccountState
import org.astermail.messages.account.SecondFactorChallenge
import org.astermail.messages.account.R
import org.astermail.messages.account.api.AccountApiError
import org.astermail.messages.account.api.AuthSaltCollisionException
import org.astermail.messages.account.api.LoginUpgradeRequiredException
import org.astermail.messages.account.api.TotpRequiredException
import org.astermail.messages.account.guard.GuardWaitState
import org.astermail.messages.account.passkey.PasskeyCancelledException
import org.astermail.messages.account.passkey.PasskeyFailedException
import org.astermail.messages.account.passkey.PasskeyUnavailableException
import org.astermail.messages.account.passkey.is_passkey_challenge_expired
import org.astermail.messages.account.passkey.passkeys_verified_for_app
import org.astermail.messages.account.passkey.request_passkey_assertion
import org.astermail.messages.account.storage.SecretStoreUnavailable
import org.astermail.messages.account.ui.register.TurnstileWidget
import org.astermail.messages.account.ui.register.captcha_status_row
import java.security.GeneralSecurityException
import org.astermail.messages.sms.util.SafeLog
import org.astermail.messages.sms.R as SmsR

private const val forgot_password_url = "https://app.astermail.org/forgot-password"
private const val privacy_url = "https://astermail.org/privacy"
private val sign_in_wordmark_height = 40.dp
private const val sign_in_error_enter_ms = 180
private const val sign_in_error_exit_ms = 150

fun sign_in_error_res(error: Throwable): Int = when (error) {
    is LoginUpgradeRequiredException -> R.string.account_error_login_upgrade_required
    is AuthSaltCollisionException -> R.string.account_error_auth_salt_collision
    is AccountApiError.Network -> R.string.account_error_network
    is AccountApiError.InvalidCredentials -> R.string.account_error_invalid_credentials
    is AccountApiError.Unauthorized -> R.string.account_error_invalid_credentials
    is AccountApiError.Suspended -> R.string.account_error_suspended
    is AccountApiError.Blocked -> R.string.account_error_blocked
    is AccountApiError.CaptchaRequired -> R.string.register_error_captcha_failed
    is AccountApiError.RateLimited -> R.string.account_error_rate_limited
    is AccountApiError.Validation -> R.string.account_error_invalid_input
    is AccountApiError.Server -> R.string.account_error_server
    is AccountApiError.AccountLocked -> R.string.account_error_locked
    is AccountApiError.PendingVerification -> R.string.account_error_pending_verification
    is AccountApiError.PlanLimit -> R.string.account_error_plan_limit
    is AccountApiError.AlreadySignedIn -> R.string.account_error_already_signed_in
    is AccountApiError.NetworkNotAllowed -> R.string.account_error_network_not_allowed
    is AccountApiError.UpgradeRequired -> R.string.account_error_upgrade_required
    is AccountApiError.SignInApprovalRequired -> R.string.account_error_sign_in_approval_required
    is AccountApiError.InvalidTwoFactorCode -> R.string.account_error_invalid_code
    is AccountApiError.InvalidBackupCode -> R.string.account_error_invalid_backup_code
    is AccountApiError.TwoFactorCodeReused -> R.string.account_error_code_reused
    is AccountApiError.PendingLoginExpired -> R.string.account_error_login_expired
    is AccountApiError.Unreadable -> R.string.account_error_unreadable
    is AccountApiError.Unknown -> R.string.account_error_unexpected
    is NativeCryptoUnavailable -> R.string.account_error_crypto
    is SecretStoreUnavailable -> R.string.account_error_storage
    is GeneralSecurityException -> R.string.account_error_crypto
    else -> R.string.account_error_generic
}

fun is_backup_code_length(code: String): Boolean {
    val count = code.count { it.isLetterOrDigit() }
    return count == 8 || count == 12
}

private fun ascii_digits(value: String): String = buildString {
    for (ch in value) {
        val digit = Character.digit(ch, 10)
        if (digit >= 0) append('0' + digit)
    }
}

@Composable
fun SignInScreen(
    repo: AccountRepository,
    on_done: () -> Unit,
    on_back: () -> Unit,
    on_register: () -> Unit,
) {
    secure_screen()
    val colors = AsterMaterial.colors
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val state by repo.state.collectAsStateWithLifecycle()
    val second_factor by repo.second_factor.collectAsStateWithLifecycle()

    var email by rememberSaveable { mutableStateOf("") }
    var email_domain by rememberSaveable { mutableStateOf("astermail.org") }
    val step: SignInStepModel = viewModel(factory = viewModelFactory { initializer { SignInStepModel() } })
    val password = step.password
    var password_visible by remember { mutableStateOf(false) }
    val email_focus = remember { FocusRequester() }
    val password_focus = remember { FocusRequester() }
    val keyboard_controller = LocalSoftwareKeyboardController.current

    val totp_pending = step.totp_pending
    LaunchedEffect(step) {
        if (step.totp_pending && repo.second_factor.value == null) step.end_second_factor()
    }
    var suspended by remember { mutableStateOf(false) }
    var error_res by remember { mutableStateOf<Int?>(null) }
    var signed_in_fired by remember { mutableStateOf(false) }
    var submitting by remember { mutableStateOf(false) }
    var captcha_required by remember { mutableStateOf(false) }
    var captcha_token by remember { mutableStateOf<String?>(null) }
    var captcha_failed by remember { mutableStateOf(false) }
    var captcha_reset_trigger by remember { mutableIntStateOf(0) }

    val sign_in_busy by repo.sign_in_busy.collectAsStateWithLifecycle()
    val is_loading = sign_in_busy || state is AccountState.signing_in
    val error_message = error_res?.let { stringResource(it) }
    val captcha_ready = !captcha_required || !captcha_token.isNullOrEmpty()
    val can_submit = email.isNotBlank() && password.isNotBlank() && !is_loading && captcha_ready

    val full_email: () -> String = {
        val trimmed = email.trim()
        if (trimmed.contains("@")) trimmed else "$trimmed@$email_domain"
    }

    val app_context = context.applicationContext
    val guard: GuardSignInModel = viewModel(
        factory = viewModelFactory { initializer { GuardSignInModel(repo, app_context) { step.password } } },
    )
    val guard_state by guard.state.collectAsStateWithLifecycle()

    val handle_failure: (Throwable) -> Unit = { failure ->
        when (failure) {
            is TotpRequiredException -> step.begin_second_factor()
            is AccountApiError.GuardRequired -> {
                step.end_second_factor()
                guard.start(full_email(), failure.challenge)
            }
            is AccountApiError.Suspended -> suspended = true
            is AccountApiError.CaptchaRequired -> {
                if (captcha_required) error_res = sign_in_error_res(failure)
                captcha_required = true
            }
            is AccountApiError.PendingLoginExpired -> {
                repo.cancel_pending_totp()
                step.end_second_factor()
                error_res = sign_in_error_res(failure)
            }
            else -> error_res = sign_in_error_res(failure)
        }
    }

    val handle_success: () -> Unit = {
        step.password = ""
        if (!signed_in_fired) {
            signed_in_fired = true
            on_done()
        }
    }

    val submit: () -> Unit = {
        if (can_submit && !submitting) {
            submitting = true
            keyboard_controller?.hide()
            error_res = null
            val token = captcha_token
            captcha_token = null
            scope.launch {
                try {
                    repo.sign_in(full_email(), step.password, null, captcha_token = token).fold(
                        onSuccess = { handle_success() },
                        onFailure = { failure ->
                            if (captcha_required) captcha_reset_trigger += 1
                            handle_failure(failure)
                        },
                    )
                } finally {
                    submitting = false
                }
            }
        }
    }

    val open_url: (String) -> Unit = { url ->
        try {
            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
        } catch (e: ActivityNotFoundException) {
            SafeLog.w("no browser available for account link", e)
            error_res = R.string.account_error_no_browser
        }
    }

    if (suspended) {
        account_suspended_screen(on_back = { suspended = false })
        return
    }

    LaunchedEffect(guard_state) {
        if (guard_state == GuardWaitState.done) handle_success()
    }
    val guard_active = guard_state != GuardWaitState.idle
    val leave_guard: () -> Unit = {
        if (guard_state != GuardWaitState.approved && guard_state != GuardWaitState.done) {
            guard.cancel()
            error_res = null
        }
    }

    val cancel_totp: () -> Boolean = {
        if (is_loading) {
            false
        } else {
            repo.cancel_pending_totp()
            error_res = null
            true
        }
    }
    BackHandler {
        if (guard_active) {
            leave_guard()
        } else if (totp_pending) {
            if (cancel_totp()) step.end_second_factor()
        } else {
            on_back()
        }
    }
    var passkey_unavailable by remember { mutableStateOf(false) }
    val submit_passkey: (Boolean) -> Unit = { trust_device ->
        error_res = null
        scope.launch {
            var rp_id: String? = null
            repo.sign_in_with_passkey(full_email(), step.password, trust_device) { options ->
                rp_id = options.rpId
                request_passkey_assertion(context, options)
            }.fold(
                onSuccess = { handle_success() },
                onFailure = { failure ->
                    when {
                        failure is PasskeyCancelledException -> Unit
                        failure is PasskeyUnavailableException -> {
                            passkey_unavailable = true
                            val verified = rp_id?.let { passkeys_verified_for_app(context, it) }
                            error_res = passkey_unavailable_message(second_factor, verified)
                        }
                        failure is PasskeyFailedException -> error_res = R.string.account_error_passkey_failed
                        is_passkey_challenge_expired(failure) -> error_res = R.string.account_error_passkey_timed_out
                        else -> handle_failure(failure)
                    }
                },
            )
        }
    }
    if (guard_active) {
        guard_approval_screen(
            state = guard_state,
            on_submit_code = guard::submit_code,
            on_retry = guard::retry,
            on_open_rescue = guard::open_rescue,
            on_close_rescue = guard::close_rescue,
            on_submit_rescue = guard::submit_rescue,
            on_back_to_sign_in = leave_guard,
        )
        return
    }
    if (totp_pending) {
        TotpVerifyScreen(
            challenge = second_factor,
            is_loading = is_loading,
            error_message = error_message,
            on_clear_error = { error_res = null },
            code = step.code,
            on_code_change = { step.code = it },
            trust_device = step.trust_device,
            on_trust_device_change = { step.trust_device = it },
            on_submit = { code, trust_device, use_backup ->
                if (!submitting) {
                    submitting = true
                    error_res = null
                    scope.launch {
                        try {
                            repo.sign_in(full_email(), step.password, code, trust_device, use_backup).fold(
                                onSuccess = { handle_success() },
                                onFailure = handle_failure,
                            )
                        } finally {
                            submitting = false
                        }
                    }
                }
            },
            on_passkey = submit_passkey,
            passkey_unavailable = passkey_unavailable,
            on_back = {
                if (cancel_totp()) step.end_second_factor()
            },
        )
        return
    }

    val fields = SignInFieldState(
        email = email,
        password = password,
        password_visible = password_visible,
        email_domain = email_domain,
        error_message = error_message,
        is_loading = is_loading,
        can_submit = can_submit,
        captcha_required = captcha_required,
        captcha_failed = captcha_failed,
        captcha_pending = captcha_required && !captcha_failed && captcha_token.isNullOrEmpty(),
        captcha_reset_trigger = captcha_reset_trigger,
    )
    val callbacks = SignInCallbacks(
        on_email_change = { raw ->
            val at_index = raw.indexOf('@')
            val matched = if (at_index != -1) {
                val domain_part = raw.substring(at_index + 1).lowercase()
                when {
                    domain_part == "astermail.org" || domain_part.endsWith(".astermail.org") -> "astermail.org"
                    domain_part == "aster.cx" || domain_part.endsWith(".aster.cx") -> "aster.cx"
                    else -> null
                }
            } else {
                null
            }
            if (matched != null) {
                email_domain = matched
                email = raw.substring(0, at_index)
            } else {
                email = raw
            }
            error_res = null
        },
        on_password_change = {
            step.password = it
            error_res = null
        },
        on_toggle_password_visible = { password_visible = !password_visible },
        on_domain_select = { email_domain = it },
        on_submit = submit,
        on_forgot_password = { open_url(forgot_password_url) },
        on_register = on_register,
        on_privacy = { open_url(privacy_url) },
        on_captcha_token = { token ->
            captcha_failed = false
            captcha_token = token
        },
        on_captcha_error = {
            captcha_token = null
            captcha_failed = true
        },
        on_captcha_expired = {
            captcha_token = null
            captcha_reset_trigger += 1
        },
        on_captcha_retry = {
            captcha_failed = false
            captcha_reset_trigger += 1
        },
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.bg_primary)
            .systemBarsPadding()
            .imePadding(),
    ) {
        auth_centered_column(horizontal_padding = 0.dp) {
            Image(
                painter = painterResource(SmsR.drawable.aster_wordmark),
                contentDescription = null,
                modifier = Modifier.height(sign_in_wordmark_height),
            )

            Spacer(Modifier.height(AsterSpacing.xl))

            aster_variant_body(fields, callbacks, email_focus, password_focus)
        }

        AsterTopBar(
            title = "",
            on_back = on_back,
        )
    }
}

private data class SignInFieldState(
    val email: String,
    val password: String,
    val password_visible: Boolean,
    val email_domain: String,
    val error_message: String?,
    val is_loading: Boolean,
    val can_submit: Boolean,
    val captcha_required: Boolean,
    val captcha_failed: Boolean,
    val captcha_pending: Boolean,
    val captcha_reset_trigger: Int,
)

private class SignInCallbacks(
    val on_email_change: (String) -> Unit,
    val on_password_change: (String) -> Unit,
    val on_toggle_password_visible: () -> Unit,
    val on_domain_select: (String) -> Unit,
    val on_submit: () -> Unit,
    val on_forgot_password: () -> Unit,
    val on_register: () -> Unit,
    val on_privacy: () -> Unit,
    val on_captcha_token: (String) -> Unit,
    val on_captcha_error: () -> Unit,
    val on_captcha_expired: () -> Unit,
    val on_captcha_retry: () -> Unit,
)

@Composable
private fun aster_variant_body(
    fields: SignInFieldState,
    cb: SignInCallbacks,
    email_focus: FocusRequester,
    password_focus: FocusRequester,
) {
    val colors = AsterMaterial.colors
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = AsterSpacing.xxl),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Spacer(Modifier.height(AsterSpacing.xl))

        Text(
            text = stringResource(R.string.account_sign_in_title),
            color = colors.text_primary,
            fontSize = 30.sp,
            fontWeight = FontWeight.ExtraBold,
            letterSpacing = (-0.3).sp,
            textAlign = TextAlign.Center,
            modifier = Modifier.semantics { heading() },
        )

        Spacer(Modifier.height(AsterSpacing.xl))

        AnimatedVisibility(
            visible = fields.error_message != null,
            enter = expandVertically(tween(sign_in_error_enter_ms)) + fadeIn(tween(sign_in_error_enter_ms)),
            exit = shrinkVertically(tween(sign_in_error_exit_ms)) + fadeOut(tween(sign_in_error_exit_ms)),
        ) {
            var last_error by remember { mutableStateOf("") }
            fields.error_message?.let { last_error = it }
            Column(
                modifier = Modifier.semantics {
                    error(last_error)
                    liveRegion = LiveRegionMode.Polite
                },
            ) {
                error_banner(message = last_error)
                Spacer(Modifier.height(AsterSpacing.lg))
            }
        }

        AsterTextField(
            value = fields.email,
            onValueChange = cb.on_email_change,
            label = stringResource(R.string.account_field_username),
            placeholder = stringResource(R.string.account_field_username_placeholder),
            enabled = !fields.is_loading,
            keyboard_options = KeyboardOptions(
                keyboardType = KeyboardType.Email,
                imeAction = ImeAction.Next,
            ),
            keyboard_actions = KeyboardActions(
                onNext = { password_focus.requestFocus() },
            ),
            leading_icon = {
                Icon(
                    imageVector = TablerIcons.User,
                    contentDescription = null,
                    tint = colors.text_muted,
                )
            },
            content_type = ContentType.Username,
            modifier = Modifier.focusRequester(email_focus),
        )

        Spacer(Modifier.height(AsterSpacing.md))

        domain_toggle(
            selected = fields.email_domain,
            on_select = cb.on_domain_select,
        )

        Spacer(Modifier.height(AsterSpacing.lg))

        AsterTextField(
            value = fields.password,
            onValueChange = cb.on_password_change,
            label = stringResource(R.string.account_field_password),
            placeholder = stringResource(R.string.account_field_password_placeholder),
            enabled = !fields.is_loading,
            visual_transformation = if (fields.password_visible) {
                VisualTransformation.None
            } else {
                PasswordVisualTransformation()
            },
            keyboard_options = KeyboardOptions(
                keyboardType = KeyboardType.Password,
                imeAction = ImeAction.Done,
            ),
            keyboard_actions = KeyboardActions(
                onDone = { cb.on_submit() },
            ),
            leading_icon = {
                Icon(
                    imageVector = TablerIcons.Lock,
                    contentDescription = null,
                    tint = colors.text_muted,
                )
            },
            trailing_icon = {
                AsterIconButton(
                    icon = if (fields.password_visible) TablerIcons.EyeOff else TablerIcons.Eye,
                    content_description = stringResource(
                        if (fields.password_visible) R.string.account_hide_password else R.string.account_show_password,
                    ),
                    onClick = cb.on_toggle_password_visible,
                    tint = colors.text_muted,
                )
            },
            content_type = ContentType.Password,
            modifier = Modifier.focusRequester(password_focus),
        )

        Spacer(Modifier.height(AsterSpacing.xs))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End,
        ) {
            AsterGhostButton(
                label = stringResource(R.string.account_forgot_password),
                onClick = cb.on_forgot_password,
                enabled = !fields.is_loading,
            )
        }

        Spacer(Modifier.height(AsterSpacing.md))

        if (fields.captcha_required) {
            TurnstileWidget(
                on_token = cb.on_captcha_token,
                on_error = { cb.on_captcha_error() },
                on_expired = cb.on_captcha_expired,
                reset_trigger = fields.captcha_reset_trigger,
            )
            captcha_status_row(
                failed = fields.captcha_failed,
                pending = fields.captcha_pending,
                on_retry = cb.on_captcha_retry,
            )
            Spacer(Modifier.height(AsterSpacing.md))
        }

        AsterButton(
            label = stringResource(R.string.account_action_sign_in),
            onClick = cb.on_submit,
            enabled = fields.can_submit,
            is_loading = fields.is_loading,
        )

        Spacer(Modifier.height(AsterSpacing.lg))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
        ) {
            Text(
                text = stringResource(R.string.account_no_account_prompt),
                color = colors.text_tertiary,
                fontSize = 14.sp,
            )
            Text(
                text = stringResource(R.string.account_sign_up),
                color = colors.accent_blue,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.clickable(enabled = !fields.is_loading, onClick = cb.on_register),
            )
        }

        Spacer(Modifier.height(AsterSpacing.xl))

        Text(
            text = stringResource(R.string.account_sign_in_privacy_footnote),
            color = colors.text_tertiary,
            fontSize = 12.sp,
            lineHeight = 17.sp,
            textAlign = TextAlign.Center,
        )
        Text(
            text = stringResource(R.string.account_sign_in_privacy_link),
            color = colors.accent_blue,
            fontSize = 12.sp,
            lineHeight = 17.sp,
            fontWeight = FontWeight.Medium,
            modifier = Modifier
                .clickable(enabled = !fields.is_loading, role = Role.Button, onClick = cb.on_privacy)
                .padding(vertical = AsterSpacing.xs),
        )

        Spacer(Modifier.height(AsterSpacing.xxl))
    }
}

@Composable
private fun TotpVerifyScreen(
    challenge: SecondFactorChallenge?,
    is_loading: Boolean,
    error_message: String?,
    on_clear_error: () -> Unit,
    code: String,
    on_code_change: (String) -> Unit,
    trust_device: Boolean,
    on_trust_device_change: (Boolean) -> Unit,
    on_submit: (code: String, trust_device: Boolean, use_backup: Boolean) -> Unit,
    on_passkey: (trust_device: Boolean) -> Unit,
    on_back: () -> Unit,
    passkey_unavailable: Boolean = false,
) {
    val colors = AsterMaterial.colors
    val passkey_available = challenge?.passkey_available == true
    val totp_available = challenge?.totp_available ?: true
    val backup_available = backup_code_offered(challenge)
    val no_method_left = no_usable_second_factor(challenge, !passkey_unavailable)
    var method by rememberSaveable(challenge) { mutableStateOf(initial_second_factor(challenge, !passkey_unavailable)) }
    val use_backup = method == second_factor_backup
    val use_passkey = method == second_factor_passkey
    val code_focus = remember { FocusRequester() }
    val code_ready = if (use_backup) is_backup_code_length(code) else code.length == 6
    val submit_code: () -> Unit = {
        if (code_ready && !is_loading) on_submit(code, trust_device, use_backup)
    }
    val switch_method: (String) -> Unit = { next ->
        if (error_message != null) on_clear_error()
        if (next != method) on_code_change("")
        method = next
    }

    LaunchedEffect(passkey_unavailable) {
        if (passkey_unavailable && method == second_factor_passkey) {
            method = initial_second_factor(challenge, passkey_usable = false)
        }
    }

    LaunchedEffect(method, no_method_left) {
        if (method != second_factor_passkey && !no_method_left) code_focus.requestFocus()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.bg_primary)
            .systemBarsPadding()
            .imePadding(),
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            AsterTopBar(title = "", on_back = on_back)

            auth_centered_column(horizontal_alignment = Alignment.Start) {
                Text(
                    text = stringResource(R.string.account_totp_verify_title),
                    color = colors.text_primary,
                    fontSize = 28.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.semantics { heading() },
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = when {
                        use_passkey || no_method_left -> stringResource(R.string.account_totp_passkey_subtitle)
                        use_backup -> stringResource(R.string.account_totp_backup_code_subtitle)
                        else -> stringResource(R.string.account_totp_verify_subtitle)
                    },
                    color = colors.text_tertiary,
                    fontSize = 14.sp,
                )

                Spacer(Modifier.height(AsterSpacing.xl))

                if (error_message != null) {
                    error_banner(error_message)
                    Spacer(Modifier.height(AsterSpacing.md))
                }

                if (no_method_left) {
                    AsterButton(
                        label = stringResource(R.string.account_guard_back_to_sign_in),
                        onClick = on_back,
                        enabled = !is_loading,
                    )
                } else {
                    if (use_passkey) {
                        Icon(
                            imageVector = TablerIcons.Fingerprint,
                            contentDescription = null,
                            tint = colors.accent_blue,
                            modifier = Modifier
                                .align(Alignment.CenterHorizontally)
                                .size(56.dp),
                        )
                    } else {
                        AsterTextField(
                            value = code,
                            onValueChange = { v ->
                                on_code_change(
                                    if (use_backup) {
                                        v.filter { it.isLetterOrDigit() || it == '-' }.take(20)
                                    } else {
                                        ascii_digits(v).take(6)
                                    },
                                )
                                if (error_message != null) on_clear_error()
                            },
                            label = if (use_backup) {
                                stringResource(R.string.account_totp_backup_code_label)
                            } else {
                                stringResource(R.string.account_field_totp)
                            },
                            keyboard_options = secret_code_keyboard_options(numeric = !use_backup),
                            keyboard_actions = KeyboardActions(onDone = { submit_code() }),
                            leading_icon = {
                                Icon(
                                    imageVector = TablerIcons.Lock,
                                    contentDescription = null,
                                    tint = colors.text_muted,
                                )
                            },
                            modifier = Modifier.focusRequester(code_focus),
                        )
                    }

                    Spacer(Modifier.height(AsterSpacing.md))

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(enabled = !is_loading) { on_trust_device_change(!trust_device) },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Checkbox(
                            checked = trust_device,
                            onCheckedChange = on_trust_device_change,
                            enabled = !is_loading,
                            colors = CheckboxDefaults.colors(
                                checkedColor = colors.accent_blue,
                                uncheckedColor = colors.text_muted,
                            ),
                        )
                        Text(
                            text = stringResource(R.string.account_totp_trust_device),
                            color = colors.text_secondary,
                            fontSize = 14.sp,
                        )
                    }

                    Spacer(Modifier.height(AsterSpacing.md))

                    if (use_passkey) {
                        AsterButton(
                            label = stringResource(R.string.account_totp_passkey_button),
                            onClick = { if (!is_loading) on_passkey(trust_device) },
                            enabled = !is_loading,
                            is_loading = is_loading,
                        )
                    } else {
                        AsterButton(
                            label = stringResource(R.string.account_action_verify),
                            onClick = submit_code,
                            enabled = code_ready && !is_loading,
                            is_loading = is_loading,
                        )
                    }

                    second_factor_method_switch(
                        label = stringResource(R.string.account_totp_use_passkey),
                        visible = passkey_available && !use_passkey,
                        enabled = !is_loading,
                        on_click = { switch_method(second_factor_passkey) },
                    )
                    second_factor_method_switch(
                        label = stringResource(R.string.account_totp_use_authenticator),
                        visible = totp_available && method != second_factor_totp,
                        enabled = !is_loading,
                        on_click = { switch_method(second_factor_totp) },
                    )
                    second_factor_method_switch(
                        label = stringResource(R.string.account_totp_use_backup_code),
                        visible = backup_available && !use_backup,
                        enabled = !is_loading,
                        on_click = { switch_method(second_factor_backup) },
                    )
                }
            }
        }
    }
}

@Composable
private fun second_factor_method_switch(
    label: String,
    visible: Boolean,
    enabled: Boolean,
    on_click: () -> Unit,
) {
    if (!visible) return
    Spacer(Modifier.height(AsterSpacing.xs))
    AsterGhostButton(
        label = label,
        onClick = on_click,
        enabled = enabled,
        modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
internal fun error_banner(message: String) {
    val colors = AsterMaterial.colors
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .background(
                color = colors.danger,
                shape = SquircleShape(18.dp),
            )
            .padding(horizontal = AsterSpacing.lg, vertical = AsterSpacing.md),
    ) {
        Text(
            text = message,
            color = readable_on(colors.danger),
            fontSize = 14.sp,
            fontWeight = FontWeight.Medium,
        )
    }
}
