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

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class AccountSignOutTest {
    @Test
    fun cancelling_the_caller_does_not_stop_the_local_wipe() = runTest {
        val server = CompletableDeferred<Unit>()
        var wiped = false
        val job = launch {
            finish_even_if_cancelled {
                server.await()
                wiped = true
            }
        }
        runCurrent()
        job.cancel()
        server.complete(Unit)
        job.join()
        assertTrue(wiped)
    }

    @Test
    fun every_account_that_becomes_active_during_the_run_is_signed_out_on_the_server() = runTest {
        var active: String? = "a"
        val parked = mutableListOf("b", "c")
        val logged_out = mutableListOf<String>()
        sign_out_every_session(
            active_id = { active },
            parked_ids = { parked.toList() },
            logout_active = {
                logged_out.add(active!!)
                active = parked.removeFirstOrNull()
            },
            logout_parked = { logged_out.add(it) },
        )
        assertEquals(listOf("a", "b", "c"), logged_out)
    }

    @Test
    fun parked_accounts_are_each_signed_out_once() = runTest {
        val logged_out = mutableListOf<String>()
        sign_out_every_session(
            active_id = { "a" },
            parked_ids = { listOf("b", "c") },
            logout_active = { logged_out.add("a") },
            logout_parked = { logged_out.add(it) },
        )
        assertEquals(listOf("a", "b", "c"), logged_out)
    }
}
