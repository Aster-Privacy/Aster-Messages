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

package org.astermail.messages.sms.ui.components

data class select_all_step(
    val keys: Set<String>,
    val following: Boolean,
    val load_history: Boolean,
)

fun select_all_enabled(selected_count: Int, loaded_count: Int, history_complete: Boolean): Boolean =
    selected_count < loaded_count || !history_complete

fun select_all_start(loaded_keys: Collection<String>, history_complete: Boolean): select_all_step =
    select_all_step(
        keys = loaded_keys.toHashSet(),
        following = !history_complete,
        load_history = !history_complete,
    )

fun select_all_follow(
    selected: Set<String>,
    loaded_keys: Collection<String>,
    history_complete: Boolean,
): select_all_step =
    select_all_step(
        keys = selected + loaded_keys,
        following = !history_complete,
        load_history = false,
    )
