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

package org.astermail.messages.sms.data

import org.junit.Assert.assertEquals
import org.junit.Test

class OtpCleanupTest {
    private val hour = 60L * 60L * 1000L
    private val is_otp: (String) -> Boolean = { it.startsWith("code") }

    @Test
    fun only_old_unlocked_unstarred_codes_after_opt_in_expire() {
        val now = 100 * hour
        val rows = listOf(
            OtpRow(1, 10 * hour, false, "code 123456"),
            OtpRow(2, 99 * hour, false, "code 654321"),
            OtpRow(3, 10 * hour, true, "code 111111"),
            OtpRow(4, 10 * hour, false, "code 222222"),
            OtpRow(5, 10 * hour, false, "dinner at 8"),
            OtpRow(6, 1 * hour, false, "code 333333"),
        )
        val expired = OtpCleanup.select_expired(rows, now, 2 * hour, setOf("sms:4"), is_otp)
        assertEquals(listOf(1L), expired)
    }

    @Test
    fun codes_from_saved_contacts_are_kept() {
        val now = 100 * hour
        val rows = listOf(
            OtpRow(1, 10 * hour, false, "code 123456", "5551230001"),
            OtpRow(2, 10 * hour, false, "code 654321", "22000"),
        )
        val expired = OtpCleanup.select_expired(rows, now, 2 * hour, emptySet(), is_otp) { it == "5551230001" }
        assertEquals(listOf(2L), expired)
    }

    @Test
    fun nothing_expires_inside_the_lifetime() {
        val now = 30 * hour
        val rows = listOf(OtpRow(1, 7 * hour, false, "code 123456"))
        assertEquals(emptyList<Long>(), OtpCleanup.select_expired(rows, now, 0, emptySet(), is_otp))
    }
}
