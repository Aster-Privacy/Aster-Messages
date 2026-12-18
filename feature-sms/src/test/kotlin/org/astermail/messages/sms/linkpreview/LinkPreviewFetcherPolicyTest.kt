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

import java.io.ByteArrayInputStream
import java.io.InputStream
import okhttp3.HttpUrl.Companion.toHttpUrl
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LinkPreviewFetcherPolicyTest {
    private fun parse(raw: String) = link_preview_fetcher.parse_allowed(raw)

    private class trickle_stream(private val data: ByteArray) : InputStream() {
        private var index = 0

        override fun read(): Int = if (index < data.size) data[index++].toInt() and 0xFF else -1

        override fun read(b: ByteArray, off: Int, len: Int): Int {
            if (len == 0) return 0
            if (index >= data.size) return -1
            b[off] = data[index++]
            return 1
        }
    }

    @Test
    fun allows_plain_public_https_urls() {
        listOf(
            "https://example.com/",
            "https://www.example.com/article?id=5#top",
            "HTTPS://EXAMPLE.COM/path",
            "https://example.com:443/",
            "https://8.8.8.8/",
            "https://sub.domain.example.org/a/b/c",
        ).forEach { assertNotNull(it, parse(it)) }
    }

    @Test
    fun rejects_every_non_https_scheme() {
        listOf(
            "http://example.com/",
            "ftp://example.com/",
            "file:///etc/hosts",
            "file://example.com/etc/hosts",
            "content://sms/inbox",
            "content://com.android.contacts/contacts",
            "javascript:alert(1)",
            "data:text/html,<script>alert(1)</script>",
            "intent://example.com#Intent;scheme=https;end",
            "ws://example.com/",
            "wss://example.com/",
            "//example.com/",
            "example.com",
            " https://example.com/",
            "",
        ).forEach { assertNull(it, parse(it)) }
    }

    @Test
    fun rejects_non_default_ports() {
        listOf("https://example.com:8443/", "https://example.com:80/", "https://example.com:22/", "https://example.com:1/")
            .forEach { assertNull(it, parse(it)) }
    }

    @Test
    fun rejects_credentials_in_the_authority() {
        listOf(
            "https://user@example.com/",
            "https://user:secret@example.com/",
            "https://:secret@example.com/",
            "https://example.com@127.0.0.1/",
            "https://example.com:443@10.0.0.1/",
        ).forEach { assertNull(it, parse(it)) }
    }

    @Test
    fun rejects_loopback_private_and_metadata_hosts() {
        listOf(
            "https://localhost/",
            "https://LOCALHOST./",
            "https://127.0.0.1/",
            "https://127.255.255.254/",
            "https://0.0.0.0/",
            "https://10.0.0.1/",
            "https://172.16.0.1/",
            "https://192.168.0.1/",
            "https://169.254.169.254/latest/meta-data/",
            "https://100.64.0.1/",
            "https://[::1]/",
            "https://[::]/",
            "https://[fe80::1]/",
            "https://[fd00::1]/",
            "https://[::ffff:127.0.0.1]/",
            "https://[::ffff:169.254.169.254]/",
            "https://[64:ff9b::7f00:1]/",
            "https://[2002:7f00:1::]/",
            "https://router/",
            "https://printer.local/",
            "https://admin.internal/",
            "https://nas.lan/",
            "https://intranet.corp/",
            "https://host.home.arpa/",
            "https://foo.localhost/",
        ).forEach { assertNull(it, parse(it)) }
    }

    @Test
    fun fragment_and_query_cannot_smuggle_a_different_host() {
        assertEquals("example.com", parse("https://example.com#@127.0.0.1/")?.host)
        assertEquals("example.com", parse("https://example.com/?next=https://127.0.0.1/")?.host)
        assertNull(parse("https://127.0.0.1#@example.com/"))
        assertNull(parse("https://127.0.0.1/?@example.com"))
    }

    @Test
    fun rejects_hosts_with_control_characters() {
        listOf("https://example.com\u0000.evil.com/", "https://exa mple.com/", "https://exa%00mple.com/")
            .forEach { assertNull(it, parse(it)) }
    }

    @Test
    fun public_ipv6_literal_is_allowed() {
        assertNotNull(parse("https://[2606:4700::1111]/"))
    }

    @Test
    fun is_allowed_checks_the_parsed_url_directly() {
        assertTrue(link_preview_fetcher.is_allowed("https://example.com/".toHttpUrl()))
        assertFalse(link_preview_fetcher.is_allowed("http://example.com/".toHttpUrl()))
        assertFalse(link_preview_fetcher.is_allowed("https://example.com:444/".toHttpUrl()))
        assertFalse(link_preview_fetcher.is_allowed("https://u:p@example.com/".toHttpUrl()))
        assertFalse(link_preview_fetcher.is_allowed("https://10.1.2.3/".toHttpUrl()))
    }

    @Test
    fun redirect_targets_are_checked_with_the_same_policy() {
        val start = "https://example.com/a".toHttpUrl()
        listOf(
            "http://example.com/b",
            "https://127.0.0.1/",
            "https://169.254.169.254/",
            "//localhost/x",
            "https://example.com:8080/",
        ).forEach { location ->
            val next = start.resolve(location)
            assertTrue(location, next == null || !link_preview_fetcher.is_allowed(next))
        }
        assertTrue(link_preview_fetcher.is_allowed(start.resolve("/other")!!))
    }

    @Test
    fun read_limited_returns_small_bodies_whole() {
        val data = ByteArray(100) { it.toByte() }
        assertArrayEquals(data, link_preview_fetcher.read_limited(ByteArrayInputStream(data), 1_000, truncate = false))
    }

    @Test
    fun read_limited_accepts_a_body_of_exactly_the_limit() {
        val data = ByteArray(64) { 1 }
        assertArrayEquals(data, link_preview_fetcher.read_limited(ByteArrayInputStream(data), 64, truncate = false))
    }

    @Test
    fun read_limited_rejects_oversized_body_when_not_truncating() {
        assertNull(link_preview_fetcher.read_limited(ByteArrayInputStream(ByteArray(65)), 64, truncate = false))
    }

    @Test
    fun read_limited_truncates_oversized_body_when_asked() {
        val data = ByteArray(200) { it.toByte() }
        assertArrayEquals(data.copyOf(64), link_preview_fetcher.read_limited(ByteArrayInputStream(data), 64, truncate = true))
    }

    @Test
    fun read_limited_handles_empty_and_trickled_streams() {
        assertEquals(0, link_preview_fetcher.read_limited(ByteArrayInputStream(ByteArray(0)), 16, truncate = false)?.size)
        val data = ByteArray(50) { (it * 3).toByte() }
        assertArrayEquals(data, link_preview_fetcher.read_limited(trickle_stream(data), 64, truncate = false))
        assertNull(link_preview_fetcher.read_limited(trickle_stream(ByteArray(65)), 64, truncate = false))
    }

    @Test
    fun read_limited_never_reads_more_than_one_byte_past_the_limit() {
        val source = ByteArrayInputStream(ByteArray(10_000))
        link_preview_fetcher.read_limited(source, 128, truncate = false)
        assertEquals(10_000 - 129, source.available())
    }

    @Test
    fun sniff_charset_reads_the_meta_declaration() {
        val sniff = { html: String -> link_preview_fetcher.sniff_charset(html.toByteArray(Charsets.ISO_8859_1)) }
        assertEquals(Charsets.ISO_8859_1, sniff("<html><head><meta charset=\"ISO-8859-1\"></head>"))
        assertEquals(Charsets.ISO_8859_1, sniff("<meta http-equiv='Content-Type' content='text/html; CHARSET=iso-8859-1'>"))
        assertEquals(Charsets.UTF_16BE, sniff("<meta charset=utf-16be>"))
    }

    @Test
    fun sniff_charset_falls_back_to_utf8() {
        val sniff = { html: String -> link_preview_fetcher.sniff_charset(html.toByteArray(Charsets.ISO_8859_1)) }
        assertEquals(Charsets.UTF_8, sniff(""))
        assertEquals(Charsets.UTF_8, sniff("<html><head><title>x</title></head>"))
        assertEquals(Charsets.UTF_8, sniff("<meta charset=\"no-such-charset\">"))
        assertEquals(Charsets.UTF_8, sniff("<meta charset=\"-bad\">"))
        assertEquals(Charsets.UTF_8, sniff(" ".repeat(4096) + "<meta charset=\"ISO-8859-1\">"))
    }

    @Test
    fun limits_stay_within_safe_bounds() {
        assertTrue(link_preview_fetcher.max_redirects in 0..5)
        assertTrue(link_preview_fetcher.timeout_ms in 1L..15_000L)
        assertTrue(link_preview_fetcher.max_html_bytes <= 1024 * 1024)
        assertTrue(link_preview_fetcher.max_image_bytes <= 5 * 1024 * 1024)
    }
}
