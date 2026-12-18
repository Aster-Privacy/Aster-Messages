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

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.astermail.messages.account.R
import org.astermail.messages.account.api.AccountApiError
import org.astermail.messages.account.register.RegistrationError
import org.astermail.messages.account.register.RegistrationRepository

internal enum class RegisterStep { email, password, generating, recovery_key, recovery_email }

private const val http_conflict = 409

private fun is_conflict(error: Throwable): Boolean =
    error is AccountApiError.Unknown && error.code == http_conflict

internal fun map_register_error(error: Throwable): Int = when (error) {
    is AccountApiError.CaptchaRequired -> R.string.register_error_captcha_failed
    is AccountApiError.Blocked -> R.string.register_error_access_denied
    is AccountApiError.Network -> R.string.register_error_no_connection
    is AccountApiError.Server -> R.string.register_error_server
    is AccountApiError.Validation -> R.string.register_error_invalid_request
    is AccountApiError.RateLimited -> R.string.register_error_too_many_attempts
    is RegistrationError.UnsupportedDomain -> R.string.register_error_unsupported_email_domain
    else -> if (is_conflict(error)) R.string.register_error_username_taken else R.string.register_error_generic
}

internal fun map_recovery_email_error(error: Throwable): Int = when (error) {
    is AccountApiError.Blocked -> R.string.register_recovery_step_up_description
    is AccountApiError.Validation -> R.string.register_error_invalid_email
    is AccountApiError.RateLimited -> R.string.register_recovery_email_resend_cooldown
    is AccountApiError.Server -> R.string.register_error_send_recovery
    is AccountApiError.Network -> R.string.register_error_no_connection
    else -> if (is_conflict(error)) R.string.register_recovery_email_already_in_use else R.string.register_error_generic
}

internal class RegisterFlowModel(
    private val registration: RegistrationRepository,
) : ViewModel() {
    var step by mutableStateOf(RegisterStep.email)
        private set
    var password by mutableStateOf("")
    var confirm_password by mutableStateOf("")
    var captcha_token by mutableStateOf<String?>(null)
    var error_res by mutableStateOf<Int?>(null)
        private set
    var recovery_codes by mutableStateOf<List<String>>(emptyList())
        private set
    var recovery_backup_saved by mutableStateOf(true)
        private set
    var recovery_email_required by mutableStateOf(false)
        private set
    var session_adopted by mutableStateOf(true)
        private set
    var is_retrying_backup by mutableStateOf(false)
        private set
    var is_saving_recovery_email by mutableStateOf(false)
        private set
    var recovery_email_error_res by mutableStateOf<Int?>(null)
        private set
    var recovery_email_save_failed by mutableStateOf(false)
        private set
    var saved_recovery_email by mutableStateOf<String?>(null)
        private set

    val is_loading: Boolean
        get() = step == RegisterStep.generating

    fun clear_error() {
        error_res = null
    }

    fun show_email_step() {
        if (is_loading) return
        error_res = null
        step = RegisterStep.email
    }

    fun show_password_step() {
        if (is_loading) return
        error_res = null
        step = RegisterStep.password
    }

    fun submit(
        email: String,
        password: String,
        captcha_token: String?,
        display_name: String?,
    ) {
        if (is_loading) return
        error_res = null
        step = RegisterStep.generating
        viewModelScope.launch {
            val result = withContext(NonCancellable) {
                registration.register(email, password, captcha_token, display_name)
            }
            if (!isActive) {
                registration.clear()
                return@launch
            }
            result.fold(
                onSuccess = { registered ->
                    recovery_codes = registered.recovery_codes
                    recovery_backup_saved = registered.recovery_backup_saved
                    recovery_email_required = registered.recovery_email_required
                    session_adopted = registered.session_adopted
                    step = RegisterStep.recovery_key
                },
                onFailure = { failure ->
                    error_res = map_register_error(failure)
                    step = if (is_conflict(failure)) RegisterStep.email else RegisterStep.password
                },
            )
        }
    }

    fun retry_recovery_backup() {
        if (is_retrying_backup || recovery_backup_saved) return
        is_retrying_backup = true
        viewModelScope.launch {
            try {
                recovery_backup_saved = registration.retry_recovery_backup()
            } finally {
                is_retrying_backup = false
            }
        }
    }

    fun continue_from_recovery_codes() {
        clear_credentials()
        recovery_codes = emptyList()
        step = RegisterStep.recovery_email
    }

    fun clear_recovery_email_error() {
        recovery_email_error_res = null
    }

    fun save_recovery_email(email: String, on_saved: () -> Unit) {
        if (is_saving_recovery_email) return
        recovery_email_error_res = null
        is_saving_recovery_email = true
        viewModelScope.launch {
            try {
                registration.save_recovery_email(email).fold(
                    onSuccess = { normalized ->
                        saved_recovery_email = normalized
                        on_saved()
                    },
                    onFailure = { failure ->
                        recovery_email_save_failed = true
                        recovery_email_error_res = map_recovery_email_error(failure)
                    },
                )
            } finally {
                is_saving_recovery_email = false
            }
        }
    }

    private fun clear_credentials() {
        password = ""
        confirm_password = ""
        captcha_token = null
    }

    fun finish() {
        clear_credentials()
        registration.clear()
        step = RegisterStep.email
        error_res = null
        recovery_codes = emptyList()
        recovery_backup_saved = true
        recovery_email_required = false
        session_adopted = true
        recovery_email_error_res = null
        recovery_email_save_failed = false
        saved_recovery_email = null
    }

    override fun onCleared() {
        clear_credentials()
        registration.clear()
    }

    class Factory(private val registration: RegistrationRepository) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T =
            RegisterFlowModel(registration) as T
    }
}
