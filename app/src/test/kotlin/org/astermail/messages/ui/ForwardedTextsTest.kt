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

package org.astermail.messages.ui

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ForwardedTextsTest {
    @Test
    fun long_text_stays_out_of_the_route_and_comes_back_whole() {
        val texts = forwarded_texts()
        val message = "\u6f22".repeat(65_536)
        val forward = texts.offer(message)
        assertNull(forward.body)
        assertTrue(forward.key!!.length < 32)
        assertEquals(message, texts.text(forward.key))
        assertEquals(message, texts.text(forward.key))
    }

    @Test
    fun short_text_travels_in_the_route() {
        assertEquals(forwarded_text("hello", null), forwarded_texts().offer("hello"))
    }

    @Test
    fun only_the_latest_texts_are_kept() {
        val texts = forwarded_texts(kept = 2)
        val keys = listOf("a", "b", "c").map { texts.offer(it.repeat(5_000)).key }
        assertNull(texts.text(keys[0]))
        assertEquals("b".repeat(5_000), texts.text(keys[1]))
        assertEquals("c".repeat(5_000), texts.text(keys[2]))
        assertNull(texts.text(null))
    }

    @Test
    fun forwarding_uses_the_holder() {
        val root = File("src/main/kotlin/org/astermail/messages/ui/AsterMessagesRoot.kt").readText()
        assertTrue(root.contains("forwarded.offer(text)"))
        assertTrue(root.contains("initial_body = body ?: forwarded.text(forward_key)"))
    }
}
