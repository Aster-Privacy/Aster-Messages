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

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SendPartsTest {
    private val text = MmsPartRow(1, 9, 0, "text/plain", "<text_0>", "text_0.txt", "hello")
    private val image = MmsPartRow(2, 9, 1, "image/jpeg", "<image_0>", "photo.jpg", null)

    @Test
    fun an_unreadable_attachment_fails_the_send() {
        assertNull(MmsSendWorker.build_send_parts(listOf(text, image)) { null })
    }

    @Test
    fun a_message_without_parts_fails_the_send() {
        assertNull(MmsSendWorker.build_send_parts(emptyList()) { ByteArray(1) })
    }

    @Test
    fun readable_parts_are_all_sent() {
        val parts = MmsSendWorker.build_send_parts(listOf(text, image)) { byteArrayOf(1, 2, 3) }!!
        assertEquals(listOf("text/plain", "image/jpeg"), parts.map { it.mime })
        assertEquals("text_0", parts[0].content_id)
        assertEquals(3, parts[1].data.size)
    }
}
