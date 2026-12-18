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

package org.astermail.messages.sms.search

import org.astermail.messages.sms.ui.components.add_people_key
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class PersonDedupeKeyTest {
    @Test
    fun numbers_sharing_a_tail_stay_apart_in_search() {
        assertNotEquals(person_dedupe_key("Ann", "+15551234567"), person_dedupe_key("Ann", "+445551234567"))
    }

    @Test
    fun same_number_in_two_formats_dedupes_in_search() {
        assertEquals(person_dedupe_key("Ann", "+1 555 123 4567"), person_dedupe_key("Ann", "+15551234567"))
    }

    @Test
    fun numbers_sharing_a_tail_stay_apart_when_adding_people() {
        assertNotEquals(add_people_key("+15551234567"), add_people_key("+445551234567"))
        assertNotEquals(add_people_key("+15551234567"), add_people_key("+495551234567"))
    }
}
