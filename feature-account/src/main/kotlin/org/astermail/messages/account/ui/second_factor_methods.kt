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

import org.astermail.messages.account.R
import org.astermail.messages.account.SecondFactorChallenge

internal const val second_factor_passkey = "passkey"
internal const val second_factor_totp = "totp"
internal const val second_factor_backup = "backup"

internal fun initial_second_factor(challenge: SecondFactorChallenge?, passkey_usable: Boolean = true): String = when {
    challenge == null -> second_factor_totp
    challenge.passkey_available && passkey_usable -> second_factor_passkey
    challenge.totp_available -> second_factor_totp
    else -> second_factor_backup
}

internal fun backup_code_offered(challenge: SecondFactorChallenge?): Boolean {
    if (challenge == null) return true
    return challenge.backup_code_available ?: (challenge.totp_available || challenge.passkey_available)
}

internal fun no_usable_second_factor(challenge: SecondFactorChallenge?, passkey_usable: Boolean): Boolean {
    if (challenge == null) return false
    if (challenge.totp_available) return false
    if (challenge.passkey_available && passkey_usable) return false
    return !backup_code_offered(challenge)
}

internal fun passkey_unavailable_message(challenge: SecondFactorChallenge?, app_verified: Boolean?): Int = when {
    challenge == null || challenge.totp_available -> if (app_verified == false) {
        R.string.account_passkey_app_not_verified
    } else {
        R.string.account_error_passkey_unavailable
    }
    !backup_code_offered(challenge) -> R.string.account_passkey_only_no_other_method
    challenge.backup_code_available == true -> R.string.account_passkey_only_use_backup_code
    else -> R.string.account_passkey_only_backup_code_or_web
}
