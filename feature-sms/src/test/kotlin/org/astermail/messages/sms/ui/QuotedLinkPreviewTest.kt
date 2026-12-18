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

package org.astermail.messages.sms.ui

import org.astermail.messages.sms.ui.components.thread_link
import org.astermail.messages.sms.ui.components.thread_link_kind
import org.astermail.messages.sms.ui.components.thread_preview_url
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class QuotedLinkPreviewTest {
    private fun links_in(body: String): List<thread_link> =
        Regex("https://\\S+").findAll(body).map { thread_link(it.range.first, it.range.last + 1, thread_link_kind.url, it.value) }.toList()

    @Test
    fun a_reply_does_not_preview_the_link_it_quotes() {
        val body = "\"Check https://stranger.example/x\"\nwhat is this?"
        assertNull(thread_preview_url(preview_candidate_links(links_in(body), body, outgoing = true)))
    }

    @Test
    fun a_link_typed_under_the_quote_still_previews() {
        val body = "\"Check https://stranger.example/x\"\nsee https://mine.example/y"
        assertEquals("https://mine.example/y", thread_preview_url(preview_candidate_links(links_in(body), body, outgoing = true)))
    }

    @Test
    fun plain_sent_links_still_preview() {
        val body = "https://mine.example/y"
        assertEquals("https://mine.example/y", thread_preview_url(preview_candidate_links(links_in(body), body, outgoing = true)))
    }
}
