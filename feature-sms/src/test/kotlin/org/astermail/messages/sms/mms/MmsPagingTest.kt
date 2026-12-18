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

import android.database.Cursor
import io.mockk.every
import io.mockk.mockk
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MmsPagingTest {
    private fun row(id: Long, type: Int = MmsPduConstants.message_type_retrieve_conf): MmsRow = MmsRow(
        id = id,
        thread_id = 1L,
        date_ms = id * 1000L,
        date_sent_ms = 0L,
        box = 1,
        message_type = type,
        read = true,
        sub_id = -1,
        subject = null,
        transaction_id = null,
        content_location = null,
        response_status = 0,
        locked = false,
        expiry_seconds = 0L,
    )

    private fun cursor_of(count: Int): Cursor {
        val cursor = mockk<Cursor>(relaxed = true)
        var position = -1
        every { cursor.moveToNext() } answers {
            position++
            position < count
        }
        every { cursor.getLong(0) } answers { position.toLong() }
        every { cursor.getLong(1) } returns 9L
        every { cursor.getInt(2) } answers { position }
        every { cursor.getString(3) } returns "text/plain"
        every { cursor.getString(8) } answers {
            if (position == 1) throw IllegalStateException("row too big") else "text$position"
        }
        every { cursor.isNull(9) } returns true
        return cursor
    }

    @Test
    fun hidden_run_that_fills_every_round_gets_an_anchor() {
        val rows = (1L..50L).map { row(it, type = 0) }
        val anchor = MmsProviderReader.page_anchor(rows, 50, 0, null)
        assertEquals(1L, anchor?.id)
    }

    @Test
    fun anchor_is_not_added_when_the_page_is_full_or_history_ended() {
        val rows = (1L..50L).map { row(it) }
        assertNull(MmsProviderReader.page_anchor(rows, 50, 50, 1L))
        assertNull(MmsProviderReader.page_anchor(rows.take(10), 50, 0, null))
        assertNull(MmsProviderReader.page_anchor(rows, 50, 3, 1L))
    }

    @Test
    fun unreadable_row_is_skipped_and_reading_continues() {
        val ids = read_each(cursor_of(4), Int.MAX_VALUE) { cursor ->
            if (cursor.getString(8) == null) null else cursor.getLong(0)
        }
        assertEquals(listOf(0L, 2L, 3L), ids)
    }

    @Test
    fun unreadable_row_still_counts_toward_the_limit() {
        val ids = read_each(cursor_of(10), 3) { cursor -> cursor.getString(8); cursor.getLong(0) }
        assertEquals(listOf(0L, 2L), ids)
    }

    @Test
    fun part_with_unreadable_text_is_kept_without_text() {
        val parts = read_each(cursor_of(3), Int.MAX_VALUE) { part_from(it) }
        assertEquals(listOf(0L, 1L, 2L), parts.map { it.id })
        assertNull(parts[1].text)
        assertEquals("text2", parts[2].text)
    }
}
