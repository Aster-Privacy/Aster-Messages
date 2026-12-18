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

import kotlin.random.Random
import okhttp3.HttpUrl.Companion.toHttpUrl
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LinkPreviewParserSecurityTest {
    private fun page(vararg metas: Pair<String, String>): String =
        "<html><head>" + metas.joinToString("") { (key, value) -> "<meta property=\"$key\" content=\"$value\">" } + "</head></html>"

    private fun has_lone_surrogate(text: String): Boolean {
        var index = 0
        while (index < text.length) {
            val c = text[index]
            if (Character.isHighSurrogate(c)) {
                if (index + 1 >= text.length || !Character.isLowSurrogate(text[index + 1])) return true
                index += 2
                continue
            }
            if (Character.isLowSurrogate(c)) return true
            index++
        }
        return false
    }

    @Test
    fun entities_decode_in_a_single_pass() {
        assertEquals("&lt;", link_preview_parser.decode_entities("&amp;lt;"))
        assertEquals("&#60;", link_preview_parser.decode_entities("&amp;#60;"))
        assertEquals("<script>", link_preview_parser.decode_entities("&lt;script&gt;"))
    }

    @Test
    fun invalid_numeric_entities_are_left_as_text() {
        listOf("&#0;", "&#x0;", "&#xD800;", "&#xDFFF;", "&#55296;", "&#x110000;", "&#1114112;", "&#xZZ;", "&#;", "&#x;")
            .forEach { assertEquals(it, link_preview_parser.decode_entities(it)) }
    }

    @Test
    fun overlong_numeric_entity_does_not_overflow() {
        val text = "&#" + "9".repeat(40) + ";"
        assertEquals(text, link_preview_parser.decode_entities(text))
        val hex = "&#x" + "f".repeat(40) + ";"
        assertEquals(hex, link_preview_parser.decode_entities(hex))
    }

    @Test
    fun valid_numeric_entities_decode_to_whole_code_points() {
        assertEquals("A", link_preview_parser.decode_entities("&#65;"))
        assertEquals("A", link_preview_parser.decode_entities("&#x41;"))
        assertEquals("😀", link_preview_parser.decode_entities("&#128512;"))
        assertEquals("􏿿", link_preview_parser.decode_entities("&#x10FFFF;"))
    }

    @Test
    fun unknown_named_entities_are_left_as_text() {
        assertEquals("&bogus; &x", link_preview_parser.decode_entities("&bogus; &x"))
        assertEquals("&", link_preview_parser.decode_entities("&AMP;"))
    }

    @Test
    fun clean_replaces_bidi_and_zero_width_characters() {
        assertEquals("invoice gpj.exe", link_preview_parser.clean("invoice‮gpj.exe"))
        assertEquals("a b c d", link_preview_parser.clean("a​b⁦c﻿d"))
        assertEquals("pay x", link_preview_parser.clean("pay‎‏‪‫‬‭⁧⁨⁩x"))
    }

    @Test
    fun clean_replaces_bidi_characters_that_arrive_as_entities() {
        assertEquals("evil gnp.exe", link_preview_parser.clean("evil&#x202E;gnp.exe"))
        assertNull(link_preview_parser.clean("&#x200B;&#8203;&#xFEFF;"))
    }

    @Test
    fun clean_replaces_control_and_null_characters() {
        assertEquals("a b", link_preview_parser.clean("a\u0000b"))
        assertEquals("line one line two", link_preview_parser.clean("line one\r\n\u0007line two"))
        assertNull(link_preview_parser.clean("\u0000\u0001\u001F\u007F\u0085"))
    }

    @Test
    fun clean_returns_null_for_blank_and_null_input() {
        assertNull(link_preview_parser.clean(null))
        assertNull(link_preview_parser.clean(""))
        assertNull(link_preview_parser.clean(" \t\n "))
        assertNull(link_preview_parser.clean("&nbsp;&nbsp;"))
    }

    @Test
    fun clean_caps_long_text_without_splitting_surrogates() {
        val emoji = "😀".repeat(1_000)
        val result = link_preview_parser.clean(emoji)!!
        assertEquals(link_preview_parser.max_field_chars, result.codePointCount(0, result.length))
        assertTrue(result.endsWith("…"))
        assertFalse(has_lone_surrogate(result))
    }

    @Test
    fun clean_handles_lone_surrogates_without_throwing() {
        val result = link_preview_parser.clean("a\uD800b\uDC00c")
        assertNotNull(result)
    }

    @Test
    fun cap_respects_limit_for_mixed_scripts() {
        val random = Random(11)
        val alphabet = listOf("a", "א", "ا", "中", "😀", "👍🏽", " ")
        repeat(500) {
            val text = buildString { repeat(random.nextInt(0, 400)) { append(alphabet[random.nextInt(alphabet.size)]) } }
            val limit = random.nextInt(1, 300)
            val capped = link_preview_parser.cap(text, limit)
            assertTrue(capped.codePointCount(0, capped.length) <= limit)
            assertFalse(has_lone_surrogate(capped))
        }
    }

    @Test
    fun meta_values_stay_plain_text_after_decoding() {
        val meta = link_preview_parser.parse(page("og:title" to "&lt;script&gt;alert(1)&lt;/script&gt;"))!!
        assertEquals("<script>alert(1)</script>", meta.title)
    }

    @Test
    fun title_tag_markup_is_stripped() {
        val meta = link_preview_parser.parse("<title>Hello <b>bold</b><img src=x onerror=alert(1)> world</title>")!!
        assertEquals("Hello bold world", meta.title)
    }

    @Test
    fun image_url_rejects_whitespace_controls_and_oversized_values() {
        listOf("https://example.com/a b.png", "https://example.com/a\u0000.png", "https://example.com/\u0007.png", "https://example.com/" + "a".repeat(2_100))
            .forEach { image ->
                val meta = link_preview_parser.parse(page("og:title" to "t", "og:image" to image))!!
                assertNull(image.take(40), meta.image_url)
            }
    }

    @Test
    fun hostile_image_urls_never_resolve_to_a_fetchable_url() {
        val base = "https://example.com/article".toHttpUrl()
        listOf("javascript:alert(1)", "data:image/png;base64,AAAA", "file:///etc/hosts", "content://sms/inbox", "//127.0.0.1/x.png", "//printer.local/x.png", "http://example.com/x.png")
            .forEach { image ->
                val meta = link_preview_parser.parse(page("og:title" to "t", "og:image" to image))!!
                val resolved = meta.image_url?.let { base.resolve(it) }
                assertTrue(image, resolved == null || !link_preview_fetcher.is_allowed(resolved))
            }
    }

    @Test
    fun secure_image_url_has_priority_over_plain_one() {
        val meta = link_preview_parser.parse(page("og:title" to "t", "og:image" to "https://example.com/a.png", "og:image:secure_url" to "https://example.com/b.png"))!!
        assertEquals("https://example.com/b.png", meta.image_url)
    }

    @Test
    fun first_duplicate_meta_wins() {
        val meta = link_preview_parser.parse(page("og:title" to "first", "og:title" to "second"))!!
        assertEquals("first", meta.title)
    }

    @Test
    fun content_past_the_html_cap_is_ignored() {
        val html = "x".repeat(link_preview_parser.max_html_chars) + "<meta property=\"og:title\" content=\"late\">"
        assertNull(link_preview_parser.parse(html))
    }

    @Test
    fun huge_plain_input_is_parsed_quickly() {
        val started = System.nanoTime()
        assertNull(link_preview_parser.parse("a".repeat(2 * link_preview_parser.max_html_chars)))
        assertNull(link_preview_parser.parse("<".repeat(link_preview_parser.max_html_chars)))
        assertNull(link_preview_parser.parse("&".repeat(link_preview_parser.max_html_chars)))
        assertNull(link_preview_parser.parse("<title ".repeat(10_000)))
        assertTrue((System.nanoTime() - started) / 1_000_000 < 5_000)
    }

    @Test(timeout = 5_000)
    fun long_meta_tag_without_attributes_is_parsed_in_linear_time() {
        assertNull(link_preview_parser.parse("<meta " + "a".repeat(200_000) + ">"))
    }

    @Test(timeout = 5_000)
    fun many_unclosed_meta_tags_are_parsed_quickly() {
        val html = "<meta ".repeat(link_preview_parser.max_html_chars / 6)
        assertNull(link_preview_parser.parse(html))
        val tail = "<meta property=\"og:title\" content=\"kept\">"
        val mixed = "<meta " + "a".repeat(5_000) + tail
        assertEquals("kept", link_preview_parser.parse(mixed)?.title)
    }

    @Test(timeout = 5_000)
    fun many_unclosed_title_tags_are_parsed_quickly() {
        assertNull(link_preview_parser.parse("<title>".repeat(link_preview_parser.max_html_chars / 7)))
        assertNull(link_preview_parser.parse("<title>a</title".repeat(link_preview_parser.max_html_chars / 15)))
    }

    @Test
    fun title_tag_rules_are_kept() {
        assertEquals("Home", link_preview_parser.parse("<html><TITLE lang=en>Home</Title >")?.title)
        assertEquals("Second", link_preview_parser.parse("<titles>x</titles><title>Second</title>")?.title)
        assertNull(link_preview_parser.parse("<title>" + "a".repeat(5_000) + "</title>"))
        assertEquals("Late", link_preview_parser.parse("<title>" + "a".repeat(5_000) + "<title>Late</title>")?.title)
        assertEquals("Meta", link_preview_parser.parse("<META NAME=\"og:title\" CONTENT=\"Meta\"/>")?.title)
    }

    @Test
    fun malformed_markup_never_throws() {
        listOf(
            "<meta", "<meta>", "<meta property=>", "<meta property=\"og:title content=x>", "<meta property='og:title' content='unterminated>",
            "<meta property=og:title content=bare>", "<title>", "</title>", "<title><title></title>", "<<<>>>", "&#", "&#x", "&",
            "<meta property=\"og:title\" content=\"\u0000\">", "<meta \u0000property=\"og:title\" content=\"x\">",
        ).forEach { runCatching { link_preview_parser.parse(it) }.exceptionOrNull()?.let { error -> throw AssertionError(it, error) } }
    }

    @Test
    fun unquoted_attribute_values_are_read() {
        val meta = link_preview_parser.parse("<meta property=og:title content=bare>")!!
        assertEquals("bare", meta.title)
    }

    @Test
    fun seeded_random_markup_never_throws() {
        val random = Random(20261003)
        val pieces = listOf("<", ">", "\"", "'", "=", " ", "/", "meta", "title", "property", "content", "og:title", "&", "#", "x", ";", "\u0000", "‮", "\uD83D", "\uDE00", "a", "\n")
        repeat(3_000) {
            val html = buildString { repeat(random.nextInt(0, 120)) { append(pieces[random.nextInt(pieces.size)]) } }
            val result = runCatching { link_preview_parser.parse(html) }
            assertTrue(html, result.isSuccess)
            result.getOrNull()?.let { meta ->
                listOfNotNull(meta.title, meta.description, meta.site_name).forEach { field ->
                    assertTrue(field.codePointCount(0, field.length) <= link_preview_parser.max_field_chars)
                    assertFalse(field.any { it == '\u0000' || it == '‮' })
                }
            }
        }
    }

    @Test
    fun parse_is_consistent_across_threads() {
        val html = page("og:title" to "Title &amp; more", "og:description" to "Body", "og:image" to "https://example.com/i.png")
        val expected = link_preview_parser.parse(html)
        val mismatches = java.util.concurrent.atomic.AtomicInteger()
        val threads = List(6) {
            Thread { repeat(500) { if (link_preview_parser.parse(html) != expected) mismatches.incrementAndGet() } }
        }
        threads.forEach { it.start() }
        threads.forEach { it.join() }
        assertEquals(0, mismatches.get())
        assertEquals("Title & more", expected?.title)
    }
}
