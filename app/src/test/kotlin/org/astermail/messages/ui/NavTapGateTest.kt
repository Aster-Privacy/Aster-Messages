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

package org.astermail.messages.ui

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NavTapGateTest {
    @Test
    fun a_second_tap_inside_the_gap_is_dropped() {
        val gate = nav_tap_gate(350L)
        assertTrue(gate.try_pass(1_000L))
        assertFalse(gate.try_pass(1_100L))
        assertFalse(gate.try_pass(1_349L))
    }

    @Test
    fun a_tap_after_the_gap_passes() {
        val gate = nav_tap_gate(350L)
        assertTrue(gate.try_pass(1_000L))
        assertTrue(gate.try_pass(1_350L))
    }

    @Test
    fun a_clock_that_moves_backwards_does_not_lock_the_gate() {
        val gate = nav_tap_gate(350L)
        assertTrue(gate.try_pass(5_000L))
        assertTrue(gate.try_pass(1_000L))
    }
}
