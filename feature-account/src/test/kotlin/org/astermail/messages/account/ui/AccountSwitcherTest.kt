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

import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AccountSwitcherTest {
    @Test
    fun add_account_goes_straight_to_sign_in_below_the_limit() {
        assertEquals(add_account_action.sign_in, add_account_action_for(1, 5))
        assertEquals(add_account_action.sign_in, add_account_action_for(4, 5))
    }

    @Test
    fun add_account_shows_the_limit_notice_at_the_limit() {
        assertEquals(add_account_action.limit, add_account_action_for(5, 5))
        assertEquals(add_account_action.limit, add_account_action_for(6, 5))
    }

    @Test
    fun switcher_name_prefers_the_display_name() {
        assertEquals("Maya Chen", account_switcher_name("  Maya Chen ", "maya@astermail.org"))
    }

    @Test
    fun switcher_name_falls_back_to_the_local_part_not_the_full_address() {
        assertEquals("maya", account_switcher_name(null, "maya@astermail.org"))
        assertEquals("maya", account_switcher_name("   ", "maya@astermail.org"))
    }

    @Test
    fun header_avatar_lines_up_with_the_toolbar_icons() {
        assertTrue(account_header_end_inset(false) >= 0.dp)
        assertTrue(account_header_end_inset(true) >= account_header_end_inset(false))
    }
}
