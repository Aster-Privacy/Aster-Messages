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

package org.astermail.messages.account

sealed interface AccountState {
    data object signed_out : AccountState

    data object signing_in : AccountState

    data class signed_in(
        val email_display: String,
        val theme_key: String?,
        val theme_mode: String?,
    ) : AccountState
}

sealed interface AccountEvent {
    data object sign_in_started : AccountEvent

    data class sign_in_succeeded(
        val email_display: String,
        val theme_key: String?,
        val theme_mode: String?,
    ) : AccountEvent

    data object sign_in_failed : AccountEvent

    data class theme_synced(val theme_key: String?, val theme_mode: String?) : AccountEvent

    data object signed_out : AccountEvent
}

fun reduce_account(state: AccountState, event: AccountEvent): AccountState = when (event) {
    AccountEvent.sign_in_started -> if (state is AccountState.signed_in) state else AccountState.signing_in
    is AccountEvent.sign_in_succeeded -> AccountState.signed_in(
        email_display = event.email_display,
        theme_key = event.theme_key,
        theme_mode = event.theme_mode,
    )
    AccountEvent.sign_in_failed -> if (state is AccountState.signed_in) state else AccountState.signed_out
    is AccountEvent.theme_synced -> when (state) {
        is AccountState.signed_in -> state.copy(theme_key = event.theme_key, theme_mode = event.theme_mode)
        else -> state
    }
    AccountEvent.signed_out -> AccountState.signed_out
}

fun redact_email(email: String): String {
    val at = email.indexOf('@')
    if (at <= 0) return "<redacted>"
    return email.substring(0, Character.charCount(email.codePointAt(0))) + "…" + email.substring(at)
}
