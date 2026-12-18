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

package org.astermail.messages.sms.backup

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.util.Base64

class BackupPartLimitsTest {
    private fun encoded(bytes: Int): String = Base64.getEncoder().encodeToString(ByteArray(bytes))

    private fun media(seq: Int, bytes: Int): BackupMmsPart =
        BackupMmsPart(seq = seq, ct = "image/jpeg", name = null, chset = null, cid = null, cl = null, text = null, data = encoded(bytes))

    @Test
    fun the_decoded_size_comes_from_the_encoded_length() {
        listOf(0, 1, 2, 3, 4, 1000, 1001).forEach { n -> assertEquals(n.toLong(), BackupPartLimits.decoded_size(encoded(n))) }
    }

    @Test
    fun normal_attachments_are_kept() {
        val parts = listOf(media(0, 300_000), media(1, 1_500_000))
        assertEquals(parts, BackupPartLimits.admit(parts))
    }

    @Test
    fun an_oversized_attachment_is_skipped() {
        val big = (BackupPartLimits.max_part_bytes + 1).toInt()
        val kept = BackupPartLimits.admit(listOf(media(0, big), media(1, 10)))
        assertEquals(listOf(1), kept.map { it.seq })
    }

    @Test
    fun attachments_past_the_message_total_are_skipped() {
        val each = BackupPartLimits.max_part_bytes.toInt()
        val parts = (0 until 5).map { media(it, each) }
        assertEquals(listOf(0, 1, 2, 3), BackupPartLimits.admit(parts).map { it.seq })
    }

    @Test
    fun long_text_is_cut_and_kept_without_oversized_data() {
        val text = "a".repeat(BackupPartLimits.max_text_chars + 50)
        val big = (BackupPartLimits.max_part_bytes + 1).toInt()
        val part = media(0, big).copy(ct = "text/plain", text = text)
        val kept = BackupPartLimits.admit(listOf(part)).single()
        assertEquals(BackupPartLimits.max_text_chars, kept.text?.length)
        assertNull(kept.data)
    }
}
