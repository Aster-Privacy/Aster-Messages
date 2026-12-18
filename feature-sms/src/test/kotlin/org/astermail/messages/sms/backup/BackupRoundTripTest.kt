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

package org.astermail.messages.sms.backup

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.kxml2.io.KXmlParser
import org.kxml2.io.KXmlSerializer
import java.io.StringReader
import java.io.StringWriter

class BackupRoundTripTest {
    private val sample = BackupArchive(
        sms = listOf(
            BackupSms(
                address = "+15551234567",
                date = 1_700_000_000_000L,
                type = 1,
                body = "Hello <world> & \"friends\" 'quoted'\nsecond line",
                read = 1,
                status = -1,
                locked = 0,
                date_sent = 1_699_999_999_000L,
                sub_id = 1,
                readable_date = "Nov 14, 2023 10:13:20 PM",
                contact_name = "Alice",
            ),
            BackupSms(
                address = "12345",
                date = 1_700_000_001_000L,
                type = 2,
                body = "Your code is 482193",
                subject = "subj",
                service_center = "+15550000000",
                sub_id = -1,
                contact_name = "(Unknown)",
            ),
        ),
        mms = listOf(
            BackupMms(
                date = 1_700_000_002_000L,
                date_sent = 0L,
                msg_box = 1,
                address = "+15557654321",
                m_type = 132,
                m_id = "mid-1",
                sub = "pic",
                ct_t = "application/vnd.wap.multipart.related",
                read = 0,
                sub_id = 2,
                tr_id = "tr-1",
                text_only = 0,
                readable_date = "Nov 14, 2023 10:13:22 PM",
                contact_name = "Bob",
                parts = listOf(
                    BackupMmsPart(seq = -1, ct = "application/smil", name = "smil.xml", cid = "<smil>", cl = "smil.xml", text = "<smil/>"),
                    BackupMmsPart(seq = 0, ct = "text/plain", chset = "106", cid = "<text>", cl = "text_0.txt", text = "caption"),
                    BackupMmsPart(seq = 1, ct = "image/jpeg", name = "photo.jpg", cid = "<img>", cl = "photo.jpg", data = "/9j/4AAQSkZJRg=="),
                ),
                addrs = listOf(
                    BackupMmsAddr("+15557654321", 137),
                    BackupMmsAddr("+15551112222", 151),
                ),
            ),
        ),
    )

    private fun to_xml(archive: BackupArchive): String {
        val writer = StringWriter()
        val serializer = KXmlSerializer()
        serializer.setOutput(writer)
        BackupXml.write(archive, serializer)
        return writer.toString()
    }

    private fun from_xml(xml: String): BackupArchive {
        val parser = KXmlParser()
        parser.setInput(StringReader(xml))
        return BackupXml.read(parser)
    }

    @Test
    fun xml_round_trip_preserves_every_field() {
        val xml = to_xml(sample)
        assertTrue(xml.contains("<smses count=\"3\""))
        assertTrue(xml.contains("protocol=\"0\""))
        assertTrue(xml.contains("<parts>"))
        assertTrue(xml.contains("<addrs>"))
        val parsed = from_xml(xml)
        assertEquals(sample, parsed)
    }

    @Test
    fun xml_null_attributes_are_omitted_and_read_back_as_null() {
        val xml = to_xml(sample)
        assertFalse(xml.contains("toa="))
        assertFalse(xml.contains("\"null\""))
        val parsed = from_xml(xml)
        assertEquals(null, parsed.sms[0].toa)
        assertEquals(null, parsed.sms[0].subject)
        assertEquals("subj", parsed.sms[1].subject)
    }

    @Test
    fun xml_literal_null_text_survives_round_trip() {
        val archive = BackupArchive(
            sms = listOf(BackupSms(address = "5550001", date = 1L, type = 1, body = "null", subject = null)),
            mms = listOf(
                BackupMms(
                    date = 2L,
                    msg_box = 1,
                    address = "5550002",
                    parts = listOf(BackupMmsPart(seq = 0, ct = "text/plain", text = "null")),
                ),
            ),
        )
        val parsed = from_xml(to_xml(archive))
        assertEquals("null", parsed.sms[0].body)
        assertNull(parsed.sms[0].subject)
        assertEquals("null", parsed.mms[0].parts[0].text)
        assertEquals(archive, parsed)
    }

    @Test
    fun xml_reader_maps_foreign_null_literals_on_optional_fields() {
        val xml = """<?xml version="1.0"?>
            <smses count="1">
              <sms address="5550001" date="10" type="1" body="hi" subject="null" toa="null" service_center="null" />
            </smses>"""
        val parsed = from_xml(xml)
        assertNull(parsed.sms[0].subject)
        assertNull(parsed.sms[0].toa)
        assertNull(parsed.sms[0].service_center)
    }

    @Test
    fun xml_safe_replaces_illegal_characters() {
        assertEquals("plain text", BackupXml.xml_safe("plain text"))
        assertEquals("tab\tnew\nline\r", BackupXml.xml_safe("tab\tnew\nline\r"))
        assertEquals("a�b�c", BackupXml.xml_safe("a\u0000b\u0001c"))
        assertEquals("��", BackupXml.xml_safe("\u000B\u000C"))
        assertEquals("x�y", BackupXml.xml_safe("x￾y"))
        assertEquals("emoji 😀", BackupXml.xml_safe("emoji 😀"))
        assertEquals("lone � end", BackupXml.xml_safe("lone \uD83D end"))
        assertEquals("�low", BackupXml.xml_safe("\uDE00low"))
    }

    @Test
    fun xml_export_with_control_characters_parses_back() {
        val archive = BackupArchive(sms = listOf(BackupSms(address = "5550001", date = 1L, type = 1, body = "code\u0001 123")))
        val parsed = from_xml(to_xml(archive))
        assertEquals("code� 123", parsed.sms[0].body)
    }

    @Test
    fun xml_streaming_reader_emits_each_message() {
        val parser = KXmlParser()
        parser.setInput(StringReader(to_xml(sample)))
        val sms = ArrayList<BackupSms>()
        val mms = ArrayList<BackupMms>()
        BackupXml.read(parser, { sms.add(it) }, { mms.add(it) })
        assertEquals(sample.sms, sms)
        assertEquals(sample.mms, mms)
    }

    private fun stream_json(archive: BackupArchive): String {
        val writer = StringWriter()
        val stream = BackupJson.StreamWriter(writer)
        archive.sms.forEach { stream.sms(it) }
        archive.mms.forEach { stream.mms(it) }
        stream.finish()
        return writer.toString()
    }

    @Test
    fun json_stream_writer_matches_archive_decoder() {
        assertEquals(sample, BackupJson.decode(stream_json(sample)))
        assertEquals(BackupArchive(), BackupJson.decode(stream_json(BackupArchive())))
        val only_mms = BackupArchive(mms = sample.mms)
        assertEquals(only_mms, BackupJson.decode(stream_json(only_mms)))
        val only_sms = BackupArchive(sms = sample.sms)
        assertEquals(only_sms, BackupJson.decode(stream_json(only_sms)))
    }

    @Test
    fun json_round_trip_keeps_null_distinct_from_literal_null() {
        val archive = BackupArchive(sms = listOf(BackupSms(address = "5550001", date = 1L, type = 1, body = "null", subject = null)))
        val parsed = BackupJson.decode(stream_json(archive))
        assertEquals("null", parsed.sms[0].body)
        assertNull(parsed.sms[0].subject)
    }

    @Test
    fun xml_parser_tolerates_foreign_attributes_and_missing_optional_ones() {
        val xml = """<?xml version="1.0"?>
            <smses count="1" backup_set="x">
              <sms address="5550001" date="10" type="1" body="hi" extra="ignored" />
              <mms date="20" msg_box="2" address="5550002" rr="129">
                <parts><part seq="0" ct="text/plain" text="t" /></parts>
                <addrs><addr address="5550002" type="151" charset="106" /></addrs>
              </mms>
            </smses>"""
        val parsed = from_xml(xml)
        assertEquals(1, parsed.sms.size)
        assertEquals("hi", parsed.sms[0].body)
        assertEquals(-1, parsed.sms[0].sub_id)
        assertEquals(1, parsed.mms.size)
        assertEquals("t", parsed.mms[0].text)
        assertEquals(151, parsed.mms[0].addrs[0].type)
    }

    @Test
    fun json_round_trip_preserves_every_field() {
        val json = BackupJson.encode(sample)
        assertEquals(sample, BackupJson.decode(json))
    }

    @Test
    fun duplicate_keys_match_regardless_of_address_formatting() {
        val a = BackupKeys.sms_key("+1 (555) 123-4567", 5L, "x")
        val b = BackupKeys.sms_key("+15551234567", 5L, "x")
        assertEquals(a, b)
    }

    @Test
    fun duplicate_keys_match_with_and_without_country_code() {
        assertEquals(BackupKeys.sms_key("+15551234567", 5L, "x"), BackupKeys.sms_key("5551234567", 5L, "x"))
        assertEquals(BackupKeys.sms_key("+15551234567", 5L, "x"), BackupKeys.sms_key("(555) 123-4567", 5L, "x"))
        assertNotEquals(BackupKeys.sms_key("+15551234567", 5L, "x"), BackupKeys.sms_key("+15551234568", 5L, "x"))
        assertEquals(BackupKeys.sms_key("AMAZON", 5L, "x"), BackupKeys.sms_key("amazon", 5L, "x"))
    }

    @Test
    fun mms_keys_ignore_recipient_order_and_format() {
        assertEquals(
            BackupKeys.mms_key("+15551234567~5559876543", 5L, "t"),
            BackupKeys.mms_key("+15559876543~5551234567", 5L, "t"),
        )
        assertNotEquals(BackupKeys.mms_key("5551234567", 5L, "t"), BackupKeys.sms_key("5551234567", 5L, "t"))
    }

    @Test
    fun keys_match_bodies_sanitized_by_xml_export() {
        val raw = "code\u000B1234"
        val exported = BackupXml.xml_safe(raw)
        assertEquals(BackupKeys.sms_key("5551234567", 5L, raw), BackupKeys.sms_key("5551234567", 5L, exported))
        assertEquals(BackupKeys.mms_key("5551234567", 5L, raw), BackupKeys.mms_key("5551234567", 5L, exported))
    }
}
