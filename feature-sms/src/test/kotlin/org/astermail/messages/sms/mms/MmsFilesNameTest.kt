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

import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MmsFilesNameTest {
    @Test
    fun send_files_match_only_their_own_message() {
        val name = MmsSentReceiver.pdu_file_name(12L, 1_700_000_000_000L)
        assertTrue(MmsFiles.is_send_file_for(name, 12L))
        assertFalse(MmsFiles.is_send_file_for(name, 1L))
        assertFalse(MmsFiles.is_send_file_for(name, 123L))
        assertFalse(MmsFiles.is_send_file_for("recv_12_1.pdu", 12L))
    }

    @Test
    fun a_leftover_send_waits_then_expires() {
        assertEquals(MmsFiles.send_state.none, MmsFiles.send_state_for(null))
        assertEquals(MmsFiles.send_state.waiting, MmsFiles.send_state_for(0L))
        assertEquals(MmsFiles.send_state.waiting, MmsFiles.send_state_for(MmsFiles.send_timeout_ms - 1))
        assertEquals(MmsFiles.send_state.expired, MmsFiles.send_state_for(MmsFiles.send_timeout_ms))
    }

    @Test
    fun only_a_send_handed_to_the_phone_counts_as_in_flight() {
        val now = 1_000_000L
        val cut_short = mapOf("send_7_1.pdu" to now - 1_000L)
        assertEquals(null, MmsFiles.newest_handed_age(cut_short, 7L, now))
        val handed = mapOf("send_7_1.pdu" to now - 1_000L, "send_7_1.pdu.handed" to now - 900L, "send_8_2.pdu" to now)
        assertEquals(1_000L, MmsFiles.newest_handed_age(handed, 7L, now))
        assertEquals(null, MmsFiles.newest_handed_age(handed, 8L, now))
    }

    @Test
    fun file_name_of_takes_the_last_segment() {
        assertEquals("12", MmsFiles.file_name_of("content://org.astermail.messages.mms/mms/12"))
        assertEquals("send_5.pdu", MmsFiles.file_name_of("content://org.astermail.messages.mms/mms/send_5.pdu?x=1#frag"))
        assertEquals("b", MmsFiles.file_name_of("file:///a/b/"))
        assertEquals("b", MmsFiles.file_name_of("file:///a/b///"))
        assertEquals("name", MmsFiles.file_name_of("name"))
    }

    @Test
    fun file_name_of_returns_null_without_a_segment() {
        listOf("", "/", "///", "?a=b", "#frag", "/?x=/y", "#/x").forEach {
            assertNull(it, MmsFiles.file_name_of(it))
        }
    }

    @Test
    fun query_and_fragment_cannot_inject_a_name() {
        assertEquals("real.pdu", MmsFiles.file_name_of("content://a/real.pdu?next=/evil.pdu"))
        assertEquals("real.pdu", MmsFiles.file_name_of("content://a/real.pdu#/evil.pdu"))
    }

    @Test
    fun file_name_of_never_contains_separators_or_query_marks() {
        val random = Random(20261003)
        val pieces = listOf("/", "?", "#", "a", "b", ".", "..", "%2F", "content://", "file://", "\u0000", "\u202E")
        repeat(5_000) {
            val raw = buildString { repeat(random.nextInt(0, 20)) { append(pieces[random.nextInt(pieces.size)]) } }
            val name = MmsFiles.file_name_of(raw) ?: return@repeat
            assertTrue(raw, name.isNotEmpty())
            assertFalse(raw, name.contains('/') || name.contains('?') || name.contains('#'))
        }
    }

    @Test
    fun referenced_names_skip_unusable_entries() {
        val names = MmsFiles.referenced_names(listOf("content://a/x.pdu", "", "/", "content://a/x.pdu?dup", "file:///b/y.jpg"))
        assertEquals(setOf("x.pdu", "y.jpg"), names)
    }

    @Test
    fun should_purge_respects_the_cutoff_boundary() {
        assertFalse(MmsFiles.should_purge("a", 1_000L, 1_000L, emptySet()))
        assertTrue(MmsFiles.should_purge("a", 999L, 1_000L, emptySet()))
        assertFalse(MmsFiles.should_purge("a", 1_001L, 1_000L, emptySet()))
        assertFalse(MmsFiles.should_purge("a", Long.MIN_VALUE, 1_000L, setOf("a")))
        assertTrue(MmsFiles.should_purge("a", 0L, 1_000L, setOf("b", "A")))
    }

    @Test
    fun referenced_files_are_never_purged_for_random_ages() {
        val random = Random(7)
        val referenced = setOf("keep_1.pdu", "keep_2.jpg")
        repeat(2_000) {
            val name = if (random.nextBoolean()) referenced.random(random) else "drop_${random.nextInt(100)}"
            val modified = random.nextLong(-1_000_000L, 1_000_000L)
            val cutoff = random.nextLong(-1_000_000L, 1_000_000L)
            val purge = MmsFiles.should_purge(name, modified, cutoff, referenced)
            if (name in referenced) assertFalse(purge)
            if (modified >= cutoff) assertFalse(purge)
        }
    }
}
