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
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LinkPreviewParserTest {
    private val rlo = String(Character.toChars(0x202E))
    private val zwsp = String(Character.toChars(0x200B))

    @Test
    fun reads_open_graph_tags() {
        val html = listOf(
            "<html><head>",
            "<meta property=\"og:title\" content=\"Aster &amp; Friends\">",
            "<meta property='og:description' content='A private inbox'>",
            "<meta property=\"og:image\" content=\"https://cdn.example.com/a.png\">",
            "<meta property=\"og:site_name\" content=\"Aster\">",
            "<title>Fallback</title>",
            "</head></html>",
        ).joinToString("\n")
        val meta = link_preview_parser.parse(html)!!
        assertEquals("Aster & Friends", meta.title)
        assertEquals("A private inbox", meta.description)
        assertEquals("https://cdn.example.com/a.png", meta.image_url)
        assertEquals("Aster", meta.site_name)
    }

    @Test
    fun falls_back_to_twitter_and_title_tag() {
        val html = "<meta name=\"twitter:description\" content=\"Short\"><title>  Page <b>Title</b> </title>"
        val meta = link_preview_parser.parse(html)!!
        assertEquals("Page Title", meta.title)
        assertEquals("Short", meta.description)
        assertNull(meta.image_url)
    }

    @Test
    fun attribute_order_and_case_do_not_matter() {
        val meta = link_preview_parser.parse("<META CONTENT=\"Hello\" PROPERTY=\"OG:TITLE\">")!!
        assertEquals("Hello", meta.title)
    }

    @Test
    fun returns_null_without_title_or_description() {
        assertNull(link_preview_parser.parse("<html><body>No metadata</body></html>"))
        assertNull(link_preview_parser.parse(""))
    }

    @Test
    fun strips_hidden_and_bidi_characters() {
        val meta = link_preview_parser.parse("<meta property=\"og:title\" content=\"pay" + rlo + "lpt.exe" + zwsp + " now\">")!!
        assertEquals("pay lpt.exe now", meta.title)
    }

    @Test
    fun decodes_numeric_entities_and_rejects_invalid_ones() {
        assertEquals("A" + String(Character.toChars(0xE9)) + "B", link_preview_parser.decode_entities("A&#233;B"))
        assertEquals("x" + String(Character.toChars(0x2014)) + "y", link_preview_parser.decode_entities("x&#x2014;y"))
        assertEquals("&#xD800;", link_preview_parser.decode_entities("&#xD800;"))
        assertEquals("&unknown;", link_preview_parser.decode_entities("&unknown;"))
    }

    @Test
    fun caps_long_fields() {
        val long = "a".repeat(1000)
        val title = link_preview_parser.parse("<meta property=\"og:title\" content=\"$long\">")!!.title!!
        assertEquals(link_preview_parser.max_field_chars, title.codePointCount(0, title.length))
        assertTrue(title.endsWith(String(Character.toChars(0x2026))))
    }

    @Test
    fun rejects_image_urls_with_whitespace() {
        val meta = link_preview_parser.parse("<meta property=\"og:title\" content=\"T\"><meta property=\"og:image\" content=\"https://a.com/x y.png\">")!!
        assertNull(meta.image_url)
    }

    @Test
    fun ignores_tags_past_the_html_cap() {
        val padding = " ".repeat(link_preview_parser.max_html_chars)
        assertNull(link_preview_parser.parse(padding + "<meta property=\"og:title\" content=\"Late\">"))
    }
}
