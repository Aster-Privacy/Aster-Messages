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

package org.astermail.messages.account.ui.register

import android.content.ActivityNotFoundException
import org.astermail.android.design.components.app_toast
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import compose.icons.TablerIcons
import compose.icons.tablericons.ArrowLeft
import org.astermail.android.design.AsterMaterial
import org.astermail.android.design.AsterSpacing
import org.astermail.android.design.components.AsterIconButton
import org.astermail.messages.account.AccountRepository
import org.astermail.messages.account.AccountState
import org.astermail.messages.account.R
import org.astermail.messages.account.register.RegistrationRepository
import org.astermail.messages.sms.util.SafeLog

private const val register_terms_url = "https://astermail.org/terms"
private const val register_privacy_url = "https://astermail.org/privacy"
private const val register_view_model_key = "register_flow"
private val register_header_height = 56.dp

@Composable
fun RegisterScreen(
    repo: AccountRepository,
    registration: RegistrationRepository,
    on_done: () -> Unit,
    on_back: () -> Unit,
) {
    val colors = AsterMaterial.colors
    val context = LocalContext.current
    val keyboard_controller = LocalSoftwareKeyboardController.current
    val model: RegisterFlowModel = viewModel(
        key = register_view_model_key,
        factory = remember(registration) { RegisterFlowModel.Factory(registration) },
    )

    var username by rememberSaveable { mutableStateOf("") }
    var display_name by rememberSaveable { mutableStateOf("") }
    var email_domain by rememberSaveable { mutableStateOf("astermail.org") }
    var recovery_email by rememberSaveable { mutableStateOf("") }
    var password by model::password
    var confirm_password by model::confirm_password
    var captcha_token by model::captcha_token
    var finished by remember { mutableStateOf(false) }

    val step = model.step
    val is_loading = model.is_loading
    val can_go_back = step == RegisterStep.email || step == RegisterStep.password
    val error_message = model.error_res?.let { stringResource(it) }
    val recovery_email_error = model.recovery_email_error_res?.let { stringResource(it) }

    val open_url: (String) -> Unit = { url ->
        try {
            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
        } catch (e: ActivityNotFoundException) {
            SafeLog.w("no browser available for account link", e)
            app_toast.show(context, R.string.account_error_no_browser)
        }
    }

    val handle_back: () -> Unit = {
        when (step) {
            RegisterStep.email -> {
                model.clear_error()
                on_back()
            }
            RegisterStep.password -> model.show_email_step()
            else -> Unit
        }
    }

    val finish: () -> Unit = {
        if (!finished) {
            finished = true
            val needs_sign_in = !model.session_adopted || repo.state.value !is AccountState.signed_in
            password = ""
            confirm_password = ""
            model.finish()
            if (needs_sign_in) {
                app_toast.show(context, R.string.register_error_sign_in_required, long = true)
            }
            on_done()
        }
    }

    BackHandler(enabled = can_go_back && !is_loading) { handle_back() }
    BackHandler(enabled = !can_go_back || is_loading) { }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.bg_primary)
            .systemBarsPadding()
            .imePadding(),
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            register_progress_header(
                step = step,
                can_go_back = can_go_back && !is_loading,
                on_back = handle_back,
            )

            Box(modifier = Modifier.weight(1f)) {
                when (step) {
                    RegisterStep.email -> register_username_step(
                        username = username,
                        on_username_change = {
                            username = it
                            model.clear_error()
                        },
                        email_domain = email_domain,
                        on_domain_select = { email_domain = it },
                        display_name = display_name,
                        on_display_name_change = { display_name = it },
                        error_message = error_message,
                        on_next = {
                            if (is_register_username_valid(username)) model.show_password_step()
                        },
                        on_sign_in = on_back,
                    )

                    RegisterStep.password -> register_password_step(
                        password = password,
                        on_password_change = {
                            password = it
                            model.clear_error()
                        },
                        confirm_password = confirm_password,
                        on_confirm_password_change = {
                            confirm_password = it
                            model.clear_error()
                        },
                        captcha_token = captcha_token,
                        on_captcha_token = { captcha_token = it },
                        error_message = error_message,
                        on_next = {
                            val token = captcha_token
                            if (!token.isNullOrEmpty()) {
                                keyboard_controller?.hide()
                                captcha_token = null
                                model.submit(
                                    email = "${username.trim().trim('.')}@$email_domain",
                                    password = password,
                                    captcha_token = token,
                                    display_name = display_name,
                                )
                            }
                        },
                        on_sign_in = on_back,
                        on_terms = { open_url(register_terms_url) },
                        on_privacy = { open_url(register_privacy_url) },
                    )

                    RegisterStep.generating -> register_generating_step()

                    RegisterStep.recovery_key -> register_recovery_step(
                        codes = model.recovery_codes,
                        backup_saved = model.recovery_backup_saved,
                        is_retrying_backup = model.is_retrying_backup,
                        on_retry_backup = model::retry_recovery_backup,
                        on_continue = {
                            password = ""
                            confirm_password = ""
                            model.continue_from_recovery_codes()
                        },
                    )

                    RegisterStep.recovery_email -> register_recovery_email_step(
                        recovery_email = recovery_email,
                        on_recovery_email_change = {
                            recovery_email = it
                            model.clear_recovery_email_error()
                        },
                        is_saving = model.is_saving_recovery_email,
                        error_message = recovery_email_error,
                        can_skip = !model.recovery_email_required || model.recovery_email_save_failed,
                        on_continue = {
                            val entered = recovery_email.trim()
                            if (entered.isNotEmpty()) {
                                keyboard_controller?.hide()
                                if (entered.equals(model.saved_recovery_email, ignoreCase = true)) {
                                    finish()
                                } else {
                                    model.save_recovery_email(entered, on_saved = finish)
                                }
                            }
                        },
                        on_skip = finish,
                    )
                }
            }
        }
    }
}

@Composable
private fun register_progress_header(
    step: RegisterStep,
    can_go_back: Boolean,
    on_back: () -> Unit,
) {
    val colors = AsterMaterial.colors
    val steps = RegisterStep.entries
    val header_alpha by animateFloatAsState(
        targetValue = if (step == RegisterStep.generating) 0f else 1f,
        animationSpec = tween(300),
        label = "register_header_alpha",
    )
    val progress by animateFloatAsState(
        targetValue = (steps.indexOf(step) + 1).toFloat() / steps.size,
        animationSpec = tween(400),
        label = "register_progress",
    )
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(register_header_height)
            .padding(horizontal = AsterSpacing.xl)
            .alpha(header_alpha),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (can_go_back) {
            AsterIconButton(
                icon = TablerIcons.ArrowLeft,
                content_description = stringResource(R.string.register_back),
                onClick = on_back,
                tint = colors.text_primary,
                icon_size = 26,
                auto_mirror = true,
            )
            Spacer(Modifier.width(AsterSpacing.md))
        }
        Box(
            modifier = Modifier
                .weight(1f)
                .height(4.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(colors.border_secondary),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(progress)
                    .fillMaxHeight()
                    .background(colors.accent_blue),
            )
        }
    }
}
