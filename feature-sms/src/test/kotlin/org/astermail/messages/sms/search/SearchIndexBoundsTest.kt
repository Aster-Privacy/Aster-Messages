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

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class SearchIndexBoundsTest {
    @Test(timeout = 5_000)
    fun repeated_map_host_text_is_checked_quickly() {
        val body = "google.".repeat(60_000)
        assertEquals(0, SearchIndex.text_bits(body) and SearchIndex.bit_place)
    }

    @Test(timeout = 5_000)
    fun long_dotted_text_is_checked_quickly() {
        repeat(20) { SearchIndex.text_bits("a.-".repeat(100_000)) }
        val linked = "https://example.com/" + "a.".repeat(200_000)
        assertEquals(SearchIndex.bit_link, SearchIndex.text_bits(linked) and SearchIndex.bit_link)
    }

    @Test
    fun normal_messages_keep_their_bits() {
        assertEquals(SearchIndex.bit_place, SearchIndex.text_bits("see https://www.google.com/maps/place/x") and SearchIndex.bit_place)
        assertEquals(SearchIndex.bit_place, SearchIndex.text_bits("meet at 12 Main Street") and SearchIndex.bit_place)
        assertEquals(SearchIndex.bit_link, SearchIndex.text_bits("read example.org/news") and SearchIndex.bit_link)
    }

    @Test
    fun indexed_text_is_capped() {
        assertTrue(SearchIndex.index_text("a".repeat(1_000_000)).length <= SearchIndex.max_index_chars)
    }

    @Test
    fun mms_parts_are_capped() {
        val builder = StringBuilder()
        repeat(100) { SearchIndex.append_part(builder, "b".repeat(10_000)) }
        assertTrue(builder.length <= SearchIndex.max_index_chars + 100)
    }

    @Test
    fun long_link_is_found_on_a_small_stack() {
        val linked = "https://example.com/" + "a.".repeat(1_000)
        val bits = on_small_stack { SearchIndex.text_bits(linked) }
        assertEquals(SearchIndex.bit_link, bits and SearchIndex.bit_link)
    }

    private fun <T> on_small_stack(block: () -> T): T {
        var result: Result<T>? = null
        val worker = Thread(null, { result = runCatching(block) }, "small_stack", 256L * 1024)
        worker.start()
        worker.join()
        return result!!.getOrThrow()
    }
}
