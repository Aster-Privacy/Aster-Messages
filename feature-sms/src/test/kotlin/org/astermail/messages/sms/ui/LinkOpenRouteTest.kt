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
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LinkOpenRouteTest {
    private fun url(value: String) = thread_link(0, value.length, thread_link_kind.url, value)

    @Test
    fun links_with_hidden_targets_go_through_the_review_sheet() {
        assertFalse(link_opens_directly(url("https://bank.example@evil.example/login")))
        assertFalse(link_opens_directly(url("https://xn--bnk-sna.example/login")))
        assertFalse(link_opens_directly(url("https://b\u0430nk.example/login")))
        assertFalse(link_opens_directly(url("https://\u0430\u0440\u0440\u04cf\u0435.com/login")))
        assertFalse(link_opens_directly(url("https://m\u00fcnchen.de")))
    }

    @Test
    fun plain_links_open_directly() {
        assertTrue(link_opens_directly(url("https://bank.example/login")))
    }

    @Test
    fun phone_numbers_always_show_the_sheet() {
        assertFalse(link_opens_directly(thread_link(0, 12, thread_link_kind.phone, "+15555550100")))
    }
}
