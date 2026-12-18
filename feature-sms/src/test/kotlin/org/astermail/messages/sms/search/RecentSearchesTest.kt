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

import android.content.Context
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class RecentSearchesTest {
    private val context: Context = RuntimeEnvironment.getApplication()

    @Test
    fun a_search_with_control_characters_stays_one_entry() {
        RecentSearches(context).record("ab\u0001ab")
        assertEquals(listOf("ab ab"), RecentSearches(context).entries.value)
    }

    @Test
    fun stored_duplicates_load_once() {
        context.getSharedPreferences("aster_recent_searches", Context.MODE_PRIVATE).edit()
            .putString("entries", "ab\u0001ab\u0001dinner").commit()
        assertEquals(listOf("ab", "dinner"), RecentSearches(context).entries.value)
    }
}
