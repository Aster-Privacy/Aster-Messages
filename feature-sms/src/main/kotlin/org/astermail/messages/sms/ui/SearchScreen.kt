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

import androidx.compose.runtime.Composable
import org.astermail.messages.sms.SmsGraph
import org.astermail.messages.sms.ui.components.search_overlay

@Composable
fun SearchScreen(
    graph: SmsGraph,
    initial_query: String,
    on_back: () -> Unit,
    on_open_thread: (Long) -> Unit,
    on_open_message: ((Long, String) -> Unit)? = null,
    on_open_address: ((String) -> Unit)? = null,
) {
    search_overlay(
        visible = true,
        graph = graph,
        on_close = on_back,
        on_open_thread = on_open_thread,
        initial_query = initial_query,
        on_open_message = on_open_message,
        on_open_address = on_open_address,
    )
}
