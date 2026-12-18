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

package org.astermail.messages.sms.mms

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class GroupSenderTest {
    private val self = setOf("+15551230000")

    @Test
    fun picks_from_row_over_to_and_cc() {
        val rows = listOf(
            MmsAddress("+15551230000", MmsStore.type_to),
            MmsAddress("+15559870001", MmsStore.type_cc),
            MmsAddress("+15554440002", MmsStore.type_from),
        )
        assertEquals("+15554440002", group_sender.pick(rows, self))
    }

    @Test
    fun skips_own_number_in_other_format() {
        val rows = listOf(
            MmsAddress("5551230000", MmsStore.type_from),
            MmsAddress("+15554440002", MmsStore.type_from),
        )
        assertEquals("+15554440002", group_sender.pick(rows, self))
    }

    @Test
    fun ignores_insert_address_token() {
        val rows = listOf(
            MmsAddress("insert-address-token", MmsStore.type_from),
            MmsAddress("+15559870001", MmsStore.type_to),
        )
        assertNull(group_sender.pick(rows, self))
    }

    @Test
    fun unknown_sender_when_only_recipients_listed() {
        val rows = listOf(
            MmsAddress("+15551230000", MmsStore.type_to),
            MmsAddress("+15559870001", MmsStore.type_cc),
        )
        assertNull(group_sender.pick(rows, self))
    }

    @Test
    fun only_own_number_as_from_is_unknown() {
        assertNull(group_sender.pick(listOf(MmsAddress("+1 (555) 123-0000", MmsStore.type_from)), self))
    }
}
