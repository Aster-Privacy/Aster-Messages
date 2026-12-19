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

internal class nav_tap_gate(private val min_gap_ms: Long = nav_tap_min_gap_ms) {
    private var last_ms = Long.MIN_VALUE

    fun try_pass(now_ms: Long): Boolean {
        if (last_ms != Long.MIN_VALUE && now_ms - last_ms in 0 until min_gap_ms) return false
        last_ms = now_ms
        return true
    }
}

internal const val nav_tap_min_gap_ms = 350L
