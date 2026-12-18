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

package org.astermail.messages.sms.mms

import java.nio.charset.Charset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MmsTextTest {

    @Test
    fun mib_codes_map_to_charsets() {
        assertEquals(Charsets.UTF_8, MmsText.charset_for_mib(106))
        assertEquals(Charsets.ISO_8859_1, MmsText.charset_for_mib(4))
        assertEquals(Charsets.US_ASCII, MmsText.charset_for_mib(3))
        assertEquals(Charsets.UTF_16, MmsText.charset_for_mib(1015))
        assertEquals("Shift_JIS", MmsText.charset_for_mib(17)?.name())
        assertEquals("Big5", MmsText.charset_for_mib(2026)?.name())
        assertNull(MmsText.charset_for_mib(0))
        assertNull(MmsText.charset_for_mib(99_999))
    }

    @Test
    fun pdu_charset_uses_mib_table() {
        assertEquals("windows-1252", MmsPduConstants.charset_for(2252).name())
        assertEquals(Charsets.UTF_8, MmsPduConstants.charset_for(99_999))
    }

    @Test
    fun decode_uses_part_charset_when_type_has_none() {
        val latin = "café"
        assertEquals(latin, MmsText.decode(latin.toByteArray(Charsets.ISO_8859_1), "text/plain", 4))
        val japanese = "日本"
        assertEquals(japanese, MmsText.decode(japanese.toByteArray(Charset.forName("Shift_JIS")), "text/plain", 17))
    }

    @Test
    fun declared_charset_beats_part_charset() {
        val text = "été"
        assertEquals(text, MmsText.decode(text.toByteArray(Charsets.UTF_8), "text/plain; charset=utf-8", 4))
    }

    @Test
    fun decode_without_charset_detects_utf16_bom() {
        val text = "hi"
        assertEquals(text, MmsText.decode(text.toByteArray(Charsets.UTF_16), "text/plain", 0))
    }

    @Test
    fun text_from_part_passes_charset_code() {
        val latin = "naïve"
        val decoded = MmsProviderReader.text_from_part(null, "text/plain", 4) { latin.toByteArray(Charsets.ISO_8859_1) }
        assertEquals(latin, decoded)
    }

    @Test
    fun sanitize_strips_control_and_replacement_characters() {
        assertEquals("abcd", MmsText.sanitize("a\u0000b\u0007c\uFFFDd"))
        assertEquals("xy", MmsText.sanitize("x\u0085\u200By"))
        assertEquals("xy", MmsText.sanitize("x\uD83Dy"))
        assertEquals("a\nb", MmsText.sanitize("a\r\nb"))
        assertEquals("a\nb", MmsText.sanitize("a\rb"))
        assertEquals("a\n\nb", MmsText.sanitize("a\n\n\n\n\nb"))
    }

    @Test
    fun sanitize_keeps_emoji_zwj_and_rtl_text() {
        val family = "👨\u200D👩\u200D👧"
        val flag = "🇺🇸"
        val heart = "❤\uFE0F"
        val hebrew = "\u200Fשלום"
        val arabic = "مرحبا"
        val input = "$family $flag $heart $hebrew $arabic"
        assertEquals(input, MmsText.sanitize(input))
        assertEquals(input, MmsText.clean_text(input))
    }

    @Test
    fun invisible_only_text_is_blank() {
        assertEquals("", MmsText.clean_text("\u200B\uFEFF \u200D "))
        assertEquals("", MmsText.clean_text("\uFFFC"))
        assertFalse(MmsText.is_visually_blank("😀"))
    }

    @Test
    fun mojibake_is_repaired() {
        assertEquals("café", MmsText.clean_text("cafÃ©"))
        assertEquals("😀", MmsText.clean_text("ðŸ˜€"))
    }

    @Test
    fun legitimate_accents_are_untouched() {
        val words = "Ångström naïve École"
        assertEquals(words, MmsText.clean_text(words))
    }

    @Test
    fun rich_card_json_becomes_title_and_description() {
        val json = """{"message":{"generalPurposeCard":{"content":{"title":"Order shipped","description":"Arrives Tuesday","suggestions":[{"reply":{"displayText":"Track"}}]}}}}"""
        assertEquals("Order shipped\nArrives Tuesday", MmsText.plain_text(json))
        assertEquals("Order shipped\nArrives Tuesday", MmsText.rich_text("application/vnd.gsma.botmessage.v1.0+json", json))
    }

    @Test
    fun rich_json_falls_back_to_text_fields() {
        assertEquals("Hello there", MmsText.plain_text("""{"contentMessage":{"text":"Hello there"}}"""))
    }

    @Test
    fun rich_json_without_text_is_not_readable() {
        assertNull(MmsText.plain_text("""{"suggestions":[]}"""))
    }

    @Test
    fun ordinary_braces_are_plain_text() {
        assertEquals("{see you}", MmsText.plain_text("{see you}"))
    }

    @Test
    fun push_location_becomes_geo_uri() {
        val xml = "<rcsenvelope><rcspushlocation><geopriv><location-info><gml:location><gml:Point><gml:pos>37.42 -122.08</gml:pos></gml:Point></gml:location></location-info></geopriv></rcspushlocation></rcsenvelope>"
        assertEquals("geo:37.42,-122.08", MmsText.rich_text("application/vnd.gsma.rcspushlocation+xml", xml))
        assertNull(MmsText.location_text("<gml:pos>123 456</gml:pos>"))
    }

    @Test
    fun html_is_flattened() {
        assertEquals("Hi there\n\nBye & thanks", MmsText.html_text("<p>Hi&nbsp;there</p><br/>Bye &amp; thanks"))
    }

    @Test
    fun part_kinds_are_classified() {
        assertEquals(MmsPartKind.text, MmsText.kind_of("TEXT/PLAIN; charset=utf-8"))
        assertEquals(MmsPartKind.smil, MmsText.kind_of("application/smil"))
        assertEquals(MmsPartKind.media, MmsText.kind_of("image/jpeg"))
        assertEquals(MmsPartKind.hidden, MmsText.kind_of("message/imdn+xml"))
        assertEquals(MmsPartKind.hidden, MmsText.kind_of(null))
        assertEquals(MmsPartKind.rich, MmsText.kind_of("application/vnd.gsma.rcspushlocation+xml"))
        assertEquals(MmsPartKind.unsupported, MmsText.kind_of("application/vnd.gsma.rcs-ft-http+xml"))
        assertTrue(MmsText.needs_payload("text/plain"))
        assertFalse(MmsText.needs_payload("image/png"))
    }

    @Test
    fun summary_drops_smil_and_keeps_text_and_media() {
        val summary = MmsText.summarize(
            null,
            listOf(
                MmsPartContent("application/smil", "<smil><body><par><text src=\"text_0.txt\"/></par></body></smil>"),
                MmsPartContent("text/plain", "Hello"),
                MmsPartContent("image/jpeg", null),
            ),
        )
        assertEquals("Hello", summary.text)
        assertEquals(listOf("image/jpeg"), summary.attachment_types)
        assertEquals("image/jpeg", summary.attachment_type)
        assertFalse(summary.unsupported)
        assertTrue(summary.renderable)
    }

    @Test
    fun empty_rcs_rows_are_not_renderable() {
        assertFalse(MmsText.summarize(null, emptyList()).renderable)
        assertFalse(MmsText.summarize("  ", listOf(MmsPartContent("application/smil", "<smil/>"))).renderable)
        assertFalse(MmsText.summarize(null, listOf(MmsPartContent("message/imdn+xml", null))).renderable)
        assertFalse(MmsText.summarize(null, listOf(MmsPartContent("text/plain", "\u200B\uFFFD"))).renderable)
    }

    @Test
    fun unreadable_content_is_flagged_unsupported() {
        val file_transfer = MmsText.summarize(null, listOf(MmsPartContent("application/vnd.gsma.rcs-ft-http+xml", null)))
        assertEquals("", file_transfer.text)
        assertTrue(file_transfer.unsupported)
        assertTrue(file_transfer.renderable)
        val empty_card = MmsText.summarize(null, listOf(MmsPartContent("text/plain", """{"suggestions":[]}""")))
        assertTrue(empty_card.unsupported)
    }

    @Test
    fun unsupported_flag_is_cleared_when_other_content_exists() {
        val summary = MmsText.summarize(
            null,
            listOf(
                MmsPartContent("application/vnd.gsma.rcs-ft-http+xml", null),
                MmsPartContent("text/plain", "Caption"),
            ),
        )
        assertEquals("Caption", summary.text)
        assertFalse(summary.unsupported)
    }

    @Test
    fun subject_is_joined_and_cleaned() {
        val summary = MmsText.summarize(" Hi\u0000 ", listOf(MmsPartContent("text/plain", "there")))
        assertEquals("Hi\nthere", summary.text)
    }

    @Test(timeout = 10_000)
    fun html_full_of_open_brackets_is_stripped_in_linear_time() {
        val text = MmsText.html_text("<".repeat(300_000))
        assertEquals(MmsText.max_text_chars, text?.length)
    }

    @Test(timeout = 10_000)
    fun html_with_many_short_tags_keeps_breaks() {
        val html = "<b>x</b><br>".repeat(50_000)
        val text = MmsText.html_text(html).orEmpty()
        assertTrue(text.length <= MmsText.max_text_chars)
        assertTrue(text.startsWith("x\nx\nx"))
    }

    @Test
    fun html_without_closing_bracket_keeps_text() {
        assertEquals("a < b", MmsText.html_text("<p>a < b"))
        assertEquals("one\ntwo", MmsText.html_text("one<BR />two"))
    }

    @Test
    fun rich_json_text_is_bounded() {
        val json = "{\"contentMessage\":{\"text\":\"" + "a".repeat(200_000) + "\"}}"
        val text = MmsText.plain_text(json)
        assertTrue((text?.length ?: 0) <= MmsText.max_text_chars)
        val small = MmsText.rich_text("application/json", "{\"richCard\":{\"title\":\"" + "b".repeat(200_000) + "\"}}")
        assertTrue((small?.length ?: 0) <= MmsText.max_text_chars)
    }

    @Test(timeout = 10_000)
    fun long_escaped_json_string_is_read_without_deep_recursion() {
        val json = "{\"contentMessage\":{\"text\":\"" + "\\n".repeat(20_000) + "end\"}}"
        var failure: Throwable? = null
        var result: String? = null
        val worker = Thread(null, {
            try {
                result = MmsText.plain_text(json)
            } catch (t: Throwable) {
                failure = t
            }
        }, "json_scan", 128L * 1024)
        worker.start()
        worker.join()
        assertNull(failure)
        assertEquals("end", result)
    }

    @Test(timeout = 10_000)
    fun json_with_many_tiny_fields_is_capped() {
        val json = "{\"richCard\":0," + "\"a\":\"\",".repeat(100_000) + "\"title\":\"late\"}"
        assertTrue(MmsText.json_string_fields(json).size <= MmsText.max_json_fields)
        assertEquals("Hi", MmsText.rich_json_text("{\"title\" : \"Hi\", \"x1\":\"no\", \"text\":\"t\"}"))
        assertEquals("q\"uote", MmsText.rich_json_text("{\"text\":\"q\\\"uote\"}"))
    }

    @Test
    fun bidi_overrides_are_removed() {
        assertEquals("abcgpj.exe", MmsText.sanitize("abc\u202Egpj.exe"))
        assertEquals("ab", MmsText.sanitize("a\u2066b\u2069"))
    }
}
