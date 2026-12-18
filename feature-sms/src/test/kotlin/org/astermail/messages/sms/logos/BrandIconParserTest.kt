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

package org.astermail.messages.sms.logos

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BrandIconParserTest {
    @Test
    fun largest_icon_comes_first() {
        val html = """
            <head>
            <link rel="icon" href="/favicon-32.png" sizes="32x32">
            <link rel="apple-touch-icon" href="/touch.png" sizes="180x180">
            <link rel='icon' type='image/png' href='/icon-512.png' sizes='512x512'>
            </head>
        """
        assertEquals(listOf("/icon-512.png", "/touch.png", "/favicon-32.png"), parse_icon_candidates(html).map { it.href })
    }

    @Test
    fun touch_icon_without_sizes_defaults_large() {
        val candidates = parse_icon_candidates("""<link href="/a.png" rel="apple-touch-icon-precomposed">""")
        assertEquals(180, candidates.single().size)
        assertTrue(candidates.single().touch_icon)
    }

    @Test
    fun svg_data_and_unrelated_links_are_skipped() {
        val html = """
            <link rel="stylesheet" href="/site.css">
            <link rel="icon" type="image/svg+xml" href="/icon.svg">
            <link rel="icon" href="data:image/png;base64,AAAA">
            <link rel="shortcut icon" href="/favicon.ico">
        """
        assertEquals(listOf("/favicon.ico"), parse_icon_candidates(html).map { it.href })
    }

    @Test(timeout = 5_000)
    fun many_unclosed_link_tags_are_parsed_quickly() {
        assertTrue(parse_icon_candidates("<link".repeat(40_000)).isEmpty())
        val tail = "<link rel=\"icon\" href=\"/kept.png\">"
        assertEquals(listOf("/kept.png"), parse_icon_candidates("<link " + "a".repeat(10_000) + " " + tail).map { it.href })
    }

    @Test(timeout = 5_000)
    fun long_link_tags_are_parsed_quickly() {
        val tag = "<link " + "a".repeat(4_000) + ">"
        assertTrue(parse_icon_candidates(tag.repeat(49)).isEmpty())
        assertTrue(parse_icon_candidates("<link " + "a".repeat(199_990) + ">").isEmpty())
    }

    @Test
    fun icon_candidates_are_capped() {
        val html = (1..500).joinToString("") { "<link rel=\"icon\" href=\"/i$it.png\">" }
        assertEquals(32, parse_icon_candidates(html).size)
    }

    @Test
    fun uppercase_tags_and_attributes_are_read() {
        assertEquals(listOf("/up.png"), parse_icon_candidates("<LINK REL=\"ICON\" HREF=\"/up.png\">").map { it.href })
        assertTrue(parse_icon_candidates("<linker rel=\"icon\" href=\"/no.png\">").isEmpty())
    }

    @Test
    fun icon_sizes_are_parsed() {
        assertEquals(192, parse_icon_size("16x16 192x192 48x48"))
        assertEquals(256, parse_icon_size("any"))
        assertNull(parse_icon_size(""))
    }
}
