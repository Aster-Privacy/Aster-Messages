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

import org.junit.Assert.assertEquals
import org.junit.Test

class AccountStateReducerTest {
    private val signed_in = AccountState.signed_in("a@astermail.org", "purple", "dark")

    @Test
    fun sign_in_started_moves_signed_out_to_signing_in() {
        assertEquals(AccountState.signing_in, reduce_account(AccountState.signed_out, AccountEvent.sign_in_started))
    }

    @Test
    fun sign_in_started_keeps_existing_session() {
        assertEquals(signed_in, reduce_account(signed_in, AccountEvent.sign_in_started))
    }

    @Test
    fun sign_in_succeeded_produces_signed_in() {
        val next = reduce_account(
            AccountState.signing_in,
            AccountEvent.sign_in_succeeded("a@astermail.org", "purple", "dark"),
        )
        assertEquals(signed_in, next)
    }

    @Test
    fun sign_in_failed_returns_to_signed_out() {
        assertEquals(AccountState.signed_out, reduce_account(AccountState.signing_in, AccountEvent.sign_in_failed))
    }

    @Test
    fun sign_in_failed_keeps_existing_session() {
        assertEquals(signed_in, reduce_account(signed_in, AccountEvent.sign_in_failed))
    }

    @Test
    fun theme_synced_updates_signed_in_theme() {
        val next = reduce_account(signed_in, AccountEvent.theme_synced("teal", "light"))
        assertEquals(AccountState.signed_in("a@astermail.org", "teal", "light"), next)
    }

    @Test
    fun theme_synced_ignored_when_signed_out() {
        assertEquals(AccountState.signed_out, reduce_account(AccountState.signed_out, AccountEvent.theme_synced("teal", "light")))
    }

    @Test
    fun signed_out_clears_any_state() {
        assertEquals(AccountState.signed_out, reduce_account(signed_in, AccountEvent.signed_out))
        assertEquals(AccountState.signed_out, reduce_account(AccountState.signing_in, AccountEvent.signed_out))
    }

    @Test
    fun redact_email_hides_local_part() {
        assertEquals("a…@astermail.org", redact_email("alice@astermail.org"))
    }
}
