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

package org.astermail.messages.sms.mms

import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BlockCheckFallbackTest {
    @Test
    fun a_failed_check_still_applies_blocked_words() = runTest {
        assertTrue(MmsInboundFilter.checked_block({ throw IllegalStateException("db") }) { true })
        assertFalse(MmsInboundFilter.checked_block({ throw IllegalStateException("db") }) { false })
    }

    @Test
    fun a_timed_out_check_still_applies_blocked_words() = runTest {
        assertTrue(MmsInboundFilter.checked_block({ null }) { true })
    }

    @Test
    fun a_finished_check_decides_on_its_own() = runTest {
        assertFalse(MmsInboundFilter.checked_block({ false }) { true })
        assertTrue(MmsInboundFilter.checked_block({ true }) { false })
    }

    @Test
    fun a_failing_word_check_does_not_block() = runTest {
        assertFalse(MmsInboundFilter.checked_block({ null }) { throw IllegalStateException("prefs") })
    }
}
