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

package org.astermail.messages.account

import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext

suspend fun <T> finish_even_if_cancelled(block: suspend () -> T): T = withContext(NonCancellable) { block() }

suspend fun sign_out_every_session(
    active_id: () -> String?,
    parked_ids: suspend () -> List<String>,
    logout_active: suspend () -> Unit,
    logout_parked: suspend (String) -> Unit,
) {
    val done = mutableSetOf<String>()
    val rounds = parked_ids().size + 2
    repeat(rounds) {
        val id = active_id() ?: return@repeat
        if (!done.add(id)) return@repeat
        logout_active()
    }
    parked_ids().filterNot { it in done }.forEach { id ->
        done.add(id)
        logout_parked(id)
    }
}
