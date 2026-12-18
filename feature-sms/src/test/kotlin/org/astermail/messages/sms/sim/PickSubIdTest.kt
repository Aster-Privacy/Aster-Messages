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

package org.astermail.messages.sms.sim

import org.junit.Assert.assertEquals
import org.junit.Test

class PickSubIdTest {
    @Test
    fun sticky_active_sim_wins() {
        assertEquals(2, pick_sub_id(2, 1, setOf(1, 2), 1))
    }

    @Test
    fun removed_sticky_sim_falls_back_to_preferred() {
        assertEquals(1, pick_sub_id(5, 1, setOf(1, 2), 2))
    }

    @Test
    fun removed_sims_fall_back_to_system_default() {
        assertEquals(3, pick_sub_id(5, 6, setOf(3), 3))
    }

    @Test
    fun unknown_active_list_trusts_stored_ids() {
        assertEquals(5, pick_sub_id(5, 1, emptySet(), 2))
        assertEquals(1, pick_sub_id(-1, 1, emptySet(), 2))
        assertEquals(2, pick_sub_id(-1, -1, emptySet(), 2))
    }
}
