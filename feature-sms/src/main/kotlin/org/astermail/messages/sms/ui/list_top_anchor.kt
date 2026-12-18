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

package org.astermail.messages.sms.ui

import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect

class list_top_anchor {
    private var shown: Long? = null

    fun should_jump(next: Long?, at_top: Boolean): Boolean {
        if (next == null) return false
        val previous = shown
        shown = next
        return previous != null && previous != next && at_top
    }
}

@Composable
fun keep_newest_visible(state: LazyListState, top: Long?, anchor: list_top_anchor) {
    SideEffect {
        if (anchor.should_jump(top, !state.canScrollBackward)) state.requestScrollToItem(0)
    }
}
