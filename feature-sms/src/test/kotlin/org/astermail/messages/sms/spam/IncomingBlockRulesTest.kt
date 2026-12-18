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

package org.astermail.messages.sms.spam

import org.astermail.messages.sms.util.normalize_address
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class IncomingBlockRulesTest {
    private fun blocked(address: String, body_blocked: Boolean, listed: Boolean = false): Boolean =
        IncomingBlockRules.blocked(
            normalized = normalize_address(address),
            listed = { listed },
            not_spam = { false },
            body_blocked = { body_blocked },
            pattern_blocked = { false },
            block_unknown = { false },
            plain_code = { false },
            unknown = { false },
        )

    @Test
    fun symbol_only_sender_is_still_checked_for_blocked_words() {
        assertTrue(blocked("!!!", body_blocked = true))
        assertFalse(blocked("!!!", body_blocked = false))
    }

    @Test
    fun listed_sender_is_blocked() {
        assertTrue(blocked("+15551234567", body_blocked = false, listed = true))
    }

    @Test
    fun sender_name_pattern_with_a_space_matches() {
        assertTrue(BlockPatterns.matches("My Bank", "MY BANK"))
        assertTrue(BlockPatterns.matches("Shop &Co", "Shop & Co"))
        assertFalse(BlockPatterns.matches("My Bank", "Your Bank"))
    }
}
