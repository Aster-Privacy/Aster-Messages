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

package org.astermail.messages.sms.linkpreview

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LinkPreviewDomainTest {
    @Test
    fun redirect_to_another_site_is_not_previewed() {
        assertFalse(link_preview_repository.is_same_site("evil.example", "www.bank.example"))
        assertFalse(link_preview_repository.is_same_site("parcel-info.example", "accounts.mail.example"))
        assertFalse(link_preview_repository.is_same_site("bank.example", "bank.example.evil.test"))
        assertFalse(link_preview_repository.is_same_site("sub.example.com", "example.com"))
        assertFalse(link_preview_repository.is_same_site("evilexample.com", "example.com"))
    }

    @Test
    fun redirect_within_the_same_site_is_previewed() {
        assertTrue(link_preview_repository.is_same_site("example.com", "example.com"))
        assertTrue(link_preview_repository.is_same_site("example.com", "www.example.com"))
        assertTrue(link_preview_repository.is_same_site("Example.com", "m.example.com"))
        assertTrue(link_preview_repository.is_same_site("example.com", "blog.example.com"))
    }

    @Test
    fun long_host_keeps_its_registrable_end() {
        val shown = link_preview_repository.card_domain("paypal.com.account-security-verification.evil.example")
        assertTrue(shown, shown.endsWith("evil.example"))
        assertTrue(shown, shown.startsWith("\u2026"))
        assertFalse(shown, shown.contains("paypal"))
        assertTrue(shown.length <= 32)
    }

    @Test
    fun short_host_is_shown_whole() {
        assertEquals("example.com", link_preview_repository.card_domain("www.example.com"))
    }

    @Test
    fun huge_label_is_dropped_before_the_suffix() {
        val shown = link_preview_repository.card_domain("a".repeat(60) + "b.example")
        assertEquals("\u2026example", shown)
        assertTrue(shown.length <= 32)
    }

    @Test
    fun short_site_names_are_kept_whole() {
        assertEquals("m.me", link_preview_repository.display_domain("m.me"))
        assertEquals("m.me", link_preview_repository.display_domain("www.m.me"))
        assertEquals("www.com", link_preview_repository.display_domain("www.com"))
        assertEquals("m.github.io", link_preview_repository.card_domain("m.github.io"))
    }

    @Test
    fun short_site_name_does_not_match_its_suffix() {
        assertFalse(link_preview_repository.is_same_site("m.com", "evil.com"))
        assertFalse(link_preview_repository.is_same_site("www.com", "evil.com"))
        assertFalse(link_preview_repository.is_same_site("m.me.", "evil.me"))
        assertTrue(link_preview_repository.is_same_site("m.me", "www.m.me"))
        assertTrue(link_preview_repository.is_same_site("m.example.com", "www.example.com"))
    }
}
