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

import org.astermail.messages.sms.util.install_number_matching
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SymbolSenderTest {
    @After
    fun reset_region() {
        install_number_matching({ "US" })
    }

    @Test
    fun a_symbol_only_sender_keeps_its_own_key() {
        assertEquals("***", block_key(" *** "))
        assertEquals("***", spam_key("***"))
        assertEquals("***", block_storage_key("***"))
    }

    @Test
    fun numbers_and_names_keep_their_usual_keys() {
        assertEquals("", block_key("   "))
        assertEquals("", spam_key(""))
        assertEquals("+15551234567", block_storage_key("+1 555 123 4567"))
        assertEquals("", symbol_sender_key("+1 555 123 4567"))
    }

    @Test
    fun a_symbol_only_sender_can_be_marked() {
        val settings = spam_settings(marked_spam = setOf(spam_key("***")))
        assertTrue(settings.is_marked_spam("***"))
        assertFalse(settings.is_marked_spam("###"))
        assertTrue(spam_settings(not_spam = setOf("***")).is_not_spam(" *** "))
    }

    @Test
    fun a_listed_symbol_only_sender_is_blocked() {
        val key = block_key("***")
        val blocked = IncomingBlockRules.blocked(
            normalized = key,
            listed = { block_storage_key(key) == block_storage_key("***") },
            not_spam = { false },
            body_blocked = { false },
            pattern_blocked = { false },
            block_unknown = { false },
            plain_code = { false },
            unknown = { false },
        )
        assertTrue(blocked)
    }

    @Test
    fun a_local_number_is_stored_with_the_sim_country() {
        install_number_matching({ "US" })
        assertEquals("+15551234567", block_storage_key("5551234567"))
        install_number_matching({ "GB" })
        assertEquals("+447911123456", block_storage_key("07911 123456"))
    }
}
