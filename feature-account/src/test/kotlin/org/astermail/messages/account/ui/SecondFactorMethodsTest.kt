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
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SecondFactorMethodsTest {
    private fun challenge(vararg methods: String, backup: Boolean? = null) =
        SecondFactorChallenge(methods.toList(), backup)

    @Test
    fun passkey_is_first_when_usable() {
        assertEquals(second_factor_passkey, initial_second_factor(challenge("totp", "webauthn")))
    }

    @Test
    fun totp_follows_when_passkey_not_usable() {
        assertEquals(second_factor_totp, initial_second_factor(challenge("totp", "webauthn"), passkey_usable = false))
    }

    @Test
    fun passkey_only_account_falls_back_to_backup_code() {
        val only_passkey = challenge("webauthn")
        assertEquals(second_factor_passkey, initial_second_factor(only_passkey))
        assertEquals(second_factor_backup, initial_second_factor(only_passkey, passkey_usable = false))
        assertTrue(backup_code_offered(only_passkey))
    }

    @Test
    fun totp_only_and_unknown_challenges_use_totp() {
        assertEquals(second_factor_totp, initial_second_factor(challenge("totp")))
        assertEquals(second_factor_totp, initial_second_factor(challenge()))
        assertEquals(second_factor_totp, initial_second_factor(null))
    }

    @Test
    fun backup_code_is_offered_for_every_known_method() {
        assertTrue(backup_code_offered(challenge("totp")))
        assertTrue(backup_code_offered(challenge("webauthn")))
        assertTrue(backup_code_offered(challenge("other", backup = true)))
        assertFalse(backup_code_offered(challenge("other")))
        assertTrue(backup_code_offered(null))
    }
    @Test
    fun passkey_only_account_without_backup_codes_is_a_dead_end_when_passkey_fails() {
        val only_passkey = challenge("webauthn", backup = false)
        assertFalse(backup_code_offered(only_passkey))
        assertFalse(no_usable_second_factor(only_passkey, passkey_usable = true))
        assertTrue(no_usable_second_factor(only_passkey, passkey_usable = false))
        assertEquals(R.string.account_passkey_only_no_other_method, passkey_unavailable_message(only_passkey, app_verified = false))
        assertEquals(R.string.account_passkey_only_no_other_method, passkey_unavailable_message(only_passkey, app_verified = null))
    }

    @Test
    fun passkey_only_account_with_backup_codes_points_to_backup_code() {
        val with_codes = challenge("webauthn", backup = true)
        assertTrue(backup_code_offered(with_codes))
        assertFalse(no_usable_second_factor(with_codes, passkey_usable = false))
        assertEquals(R.string.account_passkey_only_use_backup_code, passkey_unavailable_message(with_codes, app_verified = false))
    }

    @Test
    fun passkey_only_account_from_older_backend_offers_backup_code_and_web_steps() {
        val unknown_codes = challenge("webauthn")
        assertTrue(backup_code_offered(unknown_codes))
        assertFalse(no_usable_second_factor(unknown_codes, passkey_usable = false))
        assertEquals(R.string.account_passkey_only_backup_code_or_web, passkey_unavailable_message(unknown_codes, app_verified = false))
    }

    @Test
    fun accounts_with_authenticator_keep_the_existing_passkey_messages() {
        val both = challenge("totp", "webauthn", backup = false)
        assertFalse(no_usable_second_factor(both, passkey_usable = false))
        assertEquals(R.string.account_passkey_app_not_verified, passkey_unavailable_message(both, app_verified = false))
        assertEquals(R.string.account_error_passkey_unavailable, passkey_unavailable_message(both, app_verified = true))
        assertEquals(R.string.account_error_passkey_unavailable, passkey_unavailable_message(both, app_verified = null))
    }
}
