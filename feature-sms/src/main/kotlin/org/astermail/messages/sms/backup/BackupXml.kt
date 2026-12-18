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

import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlSerializer

object BackupXml {
    private const val replacement = '�'
    private const val text_plain = "text/plain"

    fun write(archive: BackupArchive, serializer: XmlSerializer) {
        begin(serializer, archive.count)
        archive.sms.forEach { write_sms(it, serializer) }
        archive.mms.forEach { write_mms(it, serializer) }
        end(serializer)
    }

    fun begin(serializer: XmlSerializer, count: Int) {
        serializer.startDocument("UTF-8", true)
        serializer.startTag(null, "smses")
        serializer.attribute(null, "count", count.toString())
    }

    fun end(serializer: XmlSerializer) {
        serializer.endTag(null, "smses")
        serializer.endDocument()
        serializer.flush()
    }

    fun xml_safe(value: String): String {
        if (first_illegal_index(value) < 0) return value
        val sb = StringBuilder(value.length)
        var i = 0
        while (i < value.length) {
            val c = value[i]
            if (is_surrogate_pair(value, i)) {
                sb.append(c).append(value[i + 1])
                i += 2
                continue
            }
            sb.append(if (is_legal_xml_char(c)) c else replacement)
            i++
        }
        return sb.toString()
    }

    private fun first_illegal_index(value: String): Int {
        var i = 0
        while (i < value.length) {
            if (is_surrogate_pair(value, i)) {
                i += 2
                continue
            }
            if (!is_legal_xml_char(value[i])) return i
            i++
        }
        return -1
    }

    private fun is_surrogate_pair(value: String, i: Int): Boolean =
        Character.isHighSurrogate(value[i]) && i + 1 < value.length && Character.isLowSurrogate(value[i + 1])

    private fun is_legal_xml_char(c: Char): Boolean = when {
        c == '\t' || c == '\n' || c == '\r' -> true
        c < ' ' -> false
        Character.isSurrogate(c) -> false
        c == '￾' || c == '￿' -> false
        else -> true
    }

    private fun XmlSerializer.attr(name: String, value: String?) {
        if (value == null) return
        attribute(null, name, xml_safe(value))
    }

    fun write_sms(sms: BackupSms, s: XmlSerializer) {
        s.startTag(null, "sms")
        s.attr("protocol", sms.protocol.toString())
        s.attr("address", sms.address)
        s.attr("date", sms.date.toString())
        s.attr("type", sms.type.toString())
        s.attr("subject", sms.subject)
        s.attr("body", sms.body)
        s.attr("toa", sms.toa)
        s.attr("sc_toa", sms.sc_toa)
        s.attr("service_center", sms.service_center)
        s.attr("read", sms.read.toString())
        s.attr("status", sms.status.toString())
        s.attr("locked", sms.locked.toString())
        s.attr("date_sent", sms.date_sent.toString())
        s.attr("sub_id", sms.sub_id.toString())
        s.attr("readable_date", sms.readable_date)
        s.attr("contact_name", sms.contact_name)
        s.endTag(null, "sms")
    }

    fun write_mms(mms: BackupMms, s: XmlSerializer) {
        s.startTag(null, "mms")
        s.attr("date", mms.date.toString())
        s.attr("date_sent", mms.date_sent.toString())
        s.attr("msg_box", mms.msg_box.toString())
        s.attr("address", mms.address)
        s.attr("m_type", mms.m_type.toString())
        s.attr("m_id", mms.m_id)
        s.attr("sub", mms.sub)
        s.attr("ct_t", mms.ct_t)
        s.attr("read", mms.read.toString())
        s.attr("sub_id", mms.sub_id.toString())
        s.attr("tr_id", mms.tr_id)
        s.attr("text_only", mms.text_only.toString())
        s.attr("readable_date", mms.readable_date)
        s.attr("contact_name", mms.contact_name)
        s.startTag(null, "parts")
        mms.parts.forEach { part ->
            s.startTag(null, "part")
            s.attr("seq", part.seq.toString())
            s.attr("ct", part.ct)
            s.attr("name", part.name)
            s.attr("chset", part.chset)
            s.attr("cid", part.cid)
            s.attr("cl", part.cl)
            s.attr("text", part.text)
            s.attr("data", part.data)
            s.endTag(null, "part")
        }
        s.endTag(null, "parts")
        s.startTag(null, "addrs")
        mms.addrs.forEach { addr ->
            s.startTag(null, "addr")
            s.attr("address", addr.address)
            s.attr("type", addr.type.toString())
            s.attr("charset", addr.charset.toString())
            s.endTag(null, "addr")
        }
        s.endTag(null, "addrs")
        s.endTag(null, "mms")
    }

    fun read(parser: XmlPullParser): BackupArchive {
        val sms = ArrayList<BackupSms>()
        val mms = ArrayList<BackupMms>()
        read(parser, { sms.add(it) }, { mms.add(it) })
        return BackupArchive(sms, mms)
    }

    fun read(parser: XmlPullParser, on_sms: (BackupSms) -> Unit, on_mms: (BackupMms) -> Unit) {
        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            if (event == XmlPullParser.START_TAG) {
                when (parser.name) {
                    "sms" -> read_sms(parser)?.let(on_sms)
                    "mms" -> read_mms(parser)?.let(on_mms)
                }
            }
            event = parser.next()
        }
    }

    private fun XmlPullParser.raw(name: String): String? = getAttributeValue(null, name)

    private fun XmlPullParser.str(name: String): String? {
        val value = raw(name) ?: return null
        return if (value == "null") null else value
    }

    private fun XmlPullParser.int(name: String, default: Int): Int = str(name)?.toIntOrNull() ?: default

    private fun XmlPullParser.long(name: String, default: Long): Long = str(name)?.toLongOrNull() ?: default

    private fun read_sms(p: XmlPullParser): BackupSms? {
        val address = p.str("address") ?: return null
        return BackupSms(
            protocol = p.int("protocol", 0),
            address = address,
            date = p.long("date", 0L),
            type = p.int("type", 1),
            subject = p.str("subject"),
            body = p.raw("body").orEmpty(),
            toa = p.str("toa"),
            sc_toa = p.str("sc_toa"),
            service_center = p.str("service_center"),
            read = p.int("read", 1),
            status = p.int("status", -1),
            locked = p.int("locked", 0),
            date_sent = p.long("date_sent", 0L),
            sub_id = p.int("sub_id", -1),
            readable_date = p.str("readable_date").orEmpty(),
            contact_name = p.str("contact_name").orEmpty(),
        )
    }

    private fun read_part(p: XmlPullParser): BackupMmsPart {
        val ct = p.str("ct") ?: "application/octet-stream"
        return BackupMmsPart(
            seq = p.int("seq", 0),
            ct = ct,
            name = p.str("name"),
            chset = p.str("chset"),
            cid = p.str("cid"),
            cl = p.str("cl"),
            text = if (ct == text_plain) p.raw("text") else p.str("text"),
            data = p.str("data"),
        )
    }

    private fun read_mms(p: XmlPullParser): BackupMms? {
        val date = p.long("date", 0L)
        val date_sent = p.long("date_sent", 0L)
        val msg_box = p.int("msg_box", 1)
        val address = p.str("address").orEmpty()
        val m_type = p.int("m_type", 0)
        val m_id = p.str("m_id")
        val sub = p.str("sub")
        val ct_t = p.str("ct_t")
        val read = p.int("read", 1)
        val sub_id = p.int("sub_id", -1)
        val tr_id = p.str("tr_id")
        val text_only = p.int("text_only", 0)
        val readable_date = p.str("readable_date").orEmpty()
        val contact_name = p.str("contact_name").orEmpty()
        val parts = ArrayList<BackupMmsPart>()
        val addrs = ArrayList<BackupMmsAddr>()
        var depth = 1
        var event = p.next()
        while (event != XmlPullParser.END_DOCUMENT && depth > 0) {
            when (event) {
                XmlPullParser.START_TAG -> {
                    depth++
                    when (p.name) {
                        "part" -> parts.add(read_part(p))
                        "addr" -> p.str("address")?.let { addrs.add(BackupMmsAddr(it, p.int("type", 151), p.int("charset", 106))) }
                    }
                }
                XmlPullParser.END_TAG -> depth--
            }
            if (depth > 0) event = p.next()
        }
        if (address.isEmpty() && addrs.isEmpty()) return null
        return BackupMms(
            date = date,
            date_sent = date_sent,
            msg_box = msg_box,
            address = address,
            m_type = m_type,
            m_id = m_id,
            sub = sub,
            ct_t = ct_t,
            read = read,
            sub_id = sub_id,
            tr_id = tr_id,
            text_only = text_only,
            readable_date = readable_date,
            contact_name = contact_name,
            parts = parts,
            addrs = addrs,
        )
    }
}
