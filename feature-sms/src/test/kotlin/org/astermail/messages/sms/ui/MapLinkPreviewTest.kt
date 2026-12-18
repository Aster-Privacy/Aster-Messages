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

class MapLinkPreviewTest {
    private fun preview_for(url: String): String? = thread_preview_url(listOf(thread_link(0, url.length, thread_link_kind.url, url)))

    @Test
    fun map_links_get_no_preview() {
        assertNull(preview_for("https://maps.google.com/?q=cafe"))
        assertNull(preview_for("https://www.google.com/maps/place/Somewhere"))
        assertNull(preview_for("https://www.google.co.uk/maps/@51.5072,-0.1276,15z"))
        assertNull(preview_for("https://maps.app.goo.gl/abc123"))
        assertNull(preview_for("https://goo.gl/maps/abc123"))
        assertNull(preview_for("https://maps.apple.com/?ll=37.3349,-122.0090"))
        assertNull(preview_for("https://www.openstreetmap.org/#map=15/51.5/-0.12"))
        assertNull(preview_for("https://www.bing.com/maps?cp=47.6~-122.3"))
        assertNull(preview_for("https://waze.com/ul?ll=40.7580,-73.9855"))
    }

    @Test
    fun links_that_carry_coordinates_get_no_preview() {
        assertNull(preview_for("https://share.example/pin?at=40.7580,-73.9855"))
        assertNull(preview_for("https://share.example/at/40.7580,-73.9855"))
    }

    @Test
    fun ordinary_links_still_preview() {
        assertEquals("https://news.example/story", preview_for("https://news.example/story"))
        assertEquals("https://www.google.com/search?q=maps", preview_for("https://www.google.com/search?q=maps"))
        assertEquals("https://shop.example/item?price=12.50", preview_for("https://shop.example/item?price=12.50"))
    }
}
