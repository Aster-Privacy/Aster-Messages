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

package org.astermail.messages.sms.ui.components

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ThreadLinkUrlTest {
    @Test
    fun keeps_web_schemes() {
        assertEquals("https://example.com/a", normalize_url("https://example.com/a"))
        assertEquals("http://example.com", normalize_url(" HTTP://example.com "))
    }

    @Test
    fun adds_https_to_bare_hosts() {
        assertEquals("https://example.com/path", normalize_url("example.com/path"))
        assertEquals("https://example.com:8080/x", normalize_url("example.com:8080/x"))
    }

    @Test
    fun rejects_other_schemes() {
        assertNull(normalize_url("javascript:alert(1)"))
        assertNull(normalize_url("intent://scan/#Intent;scheme=zxing;end"))
        assertNull(normalize_url("file:///sdcard/a"))
        assertNull(normalize_url("content://evil/x"))
        assertNull(normalize_url("ftp://example.com"))
        assertNull(normalize_url("https://"))
        assertNull(normalize_url("https://exa mple.com"))
    }

    @Test
    fun tracking_needs_https() {
        assertEquals("https://track.example/1", secure_tracking_url("https://track.example/1"))
        assertNull(secure_tracking_url("http://track.example/1"))
        assertNull(secure_tracking_url(null))
    }

    @Test
    fun reports_real_host() {
        assertEquals("evil.example", link_host("https://bank.example@evil.example/login"))
        assertTrue(has_user_info("https://bank.example@evil.example/login"))
        assertFalse(has_user_info("https://example.com/a@b"))
    }

    @Test
    fun flags_lookalike_hosts() {
        assertTrue(host_needs_review("xn--pple-43d.com"))
        assertTrue(host_needs_review("\u0430pple.com"))
        assertFalse(host_needs_review("apple.com"))
        assertTrue(host_needs_review("\u043f\u0440\u0438\u043c\u0435\u0440.\u0440\u0444"))
        assertTrue(host_needs_review("\u0430\u0440\u0440\u04cf\u0435.com"))
        assertTrue(host_needs_review("l\u0131nk.com"))
    }

    @Test
    fun review_shows_the_ascii_form_of_the_host() {
        assertEquals("xn--mnchen-3ya.de", ascii_host("m\u00fcnchen.de"))
        assertEquals("example.com", ascii_host("example.com"))
        assertEquals("a".repeat(70) + "\u00fc.com", ascii_host("a".repeat(70) + "\u00fc.com"))
    }
}
