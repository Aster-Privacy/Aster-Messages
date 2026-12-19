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

import org.astermail.messages.sms.util.plain_mms_address
import java.io.ByteArrayOutputStream
import java.nio.charset.Charset

object MmsPduConstants {
    const val message_type_send_req = 128
    const val message_type_send_conf = 129
    const val message_type_notification_ind = 130
    const val message_type_notifyresp_ind = 131
    const val message_type_retrieve_conf = 132
    const val message_type_acknowledge_ind = 133
    const val message_type_delivery_ind = 134

    const val header_bcc = 0x81
    const val header_cc = 0x82
    const val header_content_location = 0x83
    const val header_content_type = 0x84
    const val header_date = 0x85
    const val header_delivery_report = 0x86
    const val header_delivery_time = 0x87
    const val header_expiry = 0x88
    const val header_from = 0x89
    const val header_message_class = 0x8A
    const val header_message_id = 0x8B
    const val header_message_type = 0x8C
    const val header_mms_version = 0x8D
    const val header_message_size = 0x8E
    const val header_priority = 0x8F
    const val header_read_report = 0x90
    const val header_report_allowed = 0x91
    const val header_response_status = 0x92
    const val header_response_text = 0x93
    const val header_sender_visibility = 0x94
    const val header_status = 0x95
    const val header_subject = 0x96
    const val header_to = 0x97
    const val header_transaction_id = 0x98
    const val header_retrieve_status = 0x99
    const val header_retrieve_text = 0x9A
    const val header_read_status = 0x9B

    const val mms_version_1_2 = 0x92
    const val address_present_token = 0x80
    const val insert_address_token = 0x81
    const val expiry_absolute_token = 0x80
    const val expiry_relative_token = 0x81
    const val status_retrieved = 0x81
    const val report_allowed_no = 0x81
    const val value_yes = 0x80
    const val value_no = 0x81
    const val priority_normal = 0x81
    const val response_status_ok = 0x80
    const val retrieve_status_ok = 0x80

    const val part_header_content_id = 0x40
    const val part_header_content_location = 0x0E

    const val param_charset = 0x01
    const val param_name = 0x05
    const val param_filename = 0x06
    const val param_type = 0x09
    const val param_start = 0x0A
    const val param_name_v14 = 0x17
    const val param_filename_v14 = 0x18
    const val param_start_v14 = 0x19

    const val charset_utf8 = 106
    const val charset_us_ascii = 3
    const val charset_iso_8859_1 = 4
    const val charset_utf16 = 1015

    const val mime_text_plain = "text/plain"
    const val mime_smil = "application/smil"
    const val mime_multipart_mixed = "application/vnd.wap.multipart.mixed"
    const val mime_multipart_related = "application/vnd.wap.multipart.related"

    val well_known_content_types: Map<Int, String> = mapOf(
        0x00 to "*/*",
        0x01 to "text/*",
        0x02 to "text/html",
        0x03 to "text/plain",
        0x06 to "text/x-vCalendar",
        0x07 to "text/x-vCard",
        0x0B to "multipart/*",
        0x0C to "multipart/mixed",
        0x0F to "multipart/alternative",
        0x10 to "application/*",
        0x1C to "image/*",
        0x1D to "image/gif",
        0x1E to "image/jpeg",
        0x1F to "image/tiff",
        0x20 to "image/png",
        0x21 to "image/vnd.wap.wbmp",
        0x22 to "application/vnd.wap.multipart.*",
        0x23 to "application/vnd.wap.multipart.mixed",
        0x26 to "application/vnd.wap.multipart.alternative",
        0x27 to "application/xml",
        0x28 to "text/xml",
        0x33 to "application/vnd.wap.multipart.related",
        0x3E to "application/vnd.wap.mms-message",
        0x4F to "audio/*",
        0x50 to "video/*",
        0x56 to "text/x-vMessage",
    )

    val content_type_codes: Map<String, Int> = well_known_content_types.entries.associate { it.value to it.key }

    fun charset_for(code: Int): Charset = MmsText.charset_for_mib(code) ?: Charsets.UTF_8
}

data class PduContentType(
    val mime: String,
    val params: Map<String, String> = emptyMap(),
) {
    val charset: Int
        get() = params["charset"]?.toIntOrNull() ?: MmsPduConstants.charset_utf8
    val is_multipart: Boolean
        get() = mime.startsWith("application/vnd.wap.multipart") || mime.startsWith("multipart/")
    val is_text: Boolean
        get() = mime.equals(MmsPduConstants.mime_text_plain, ignoreCase = true)
}

class PduPart(
    val content_type: PduContentType,
    val content_id: String?,
    val content_location: String?,
    val data: ByteArray,
) {
    val mime: String
        get() = content_type.mime
    val name: String?
        get() = content_location ?: content_type.params["name"] ?: content_type.params["filename"]
    val text: String?
        get() = if (content_type.is_text) String(data, MmsPduConstants.charset_for(content_type.charset)) else null

    override fun equals(other: Any?): Boolean =
        other is PduPart && content_type == other.content_type && content_id == other.content_id &&
            content_location == other.content_location && data.contentEquals(other.data)

    override fun hashCode(): Int = content_type.hashCode() * 31 + data.contentHashCode()
}

data class NotificationInd(
    val transaction_id: String,
    val content_location: String,
    val from: String?,
    val subject: String?,
    val message_size: Long,
    val expiry: Long,
    val message_class: String?,
)

data class RetrieveConf(
    val transaction_id: String?,
    val message_id: String?,
    val from: String?,
    val to: List<String>,
    val cc: List<String>,
    val subject: String?,
    val date: Long,
    val retrieve_status: Int,
    val content_type: PduContentType,
    val parts: List<PduPart>,
)

data class SendConf(
    val transaction_id: String?,
    val message_id: String?,
    val response_status: Int,
)

data class SendReq(
    val transaction_id: String,
    val to: List<String>,
    val subject: String?,
    val date_seconds: Long,
    val expiry_seconds: Long,
    val parts: List<PduPart>,
    val related_start_id: String?,
    val delivery_report: Boolean = false,
)

class PduFormatException(message: String) : Exception(message)

class PduReader(private val bytes: ByteArray, start: Int = 0) {
    var position: Int = start
        private set

    val remaining: Int
        get() = bytes.size - position

    fun has_more(): Boolean = position < bytes.size

    fun peek(): Int {
        if (position >= bytes.size) throw PduFormatException("unexpected end at $position")
        return bytes[position].toInt() and 0xFF
    }

    fun read_byte(): Int {
        val value = peek()
        position++
        return value
    }

    fun skip(count: Int) {
        if (count < 0 || count > bytes.size - position) throw PduFormatException("skip past end at $position")
        position += count
    }

    fun seek(target: Int) {
        if (target < position || target > bytes.size) throw PduFormatException("seek to $target from $position")
        position = target
    }

    fun read_bytes(count: Int): ByteArray {
        if (count < 0 || count > bytes.size - position) throw PduFormatException("read past end at $position")
        val out = bytes.copyOfRange(position, position + count)
        position += count
        return out
    }

    fun read_uintvar(): Long {
        var value = 0L
        var count = 0
        while (true) {
            val b = read_byte()
            value = (value shl 7) or (b and 0x7F).toLong()
            count++
            if ((b and 0x80) == 0) return value
            if (count > 5) throw PduFormatException("uintvar too long")
        }
    }

    fun read_short_int(): Int = read_byte() and 0x7F

    fun read_long_int(): Long {
        val length = read_byte()
        if (length > 30) throw PduFormatException("long integer length $length")
        var value = 0L
        repeat(length) { value = (value shl 8) or read_byte().toLong() }
        return value
    }

    fun read_integer_value(): Long = if (peek() >= 0x80) read_short_int().toLong() else read_long_int()

    fun read_value_length(): Int {
        val first = read_byte()
        return when {
            first < 31 -> first
            first == 31 -> {
                val length = read_uintvar()
                if (length > Int.MAX_VALUE) throw PduFormatException("value length $length")
                length.toInt()
            }
            else -> throw PduFormatException("value length $first")
        }
    }

    fun read_text_bytes(quoted: Boolean = true): ByteArray {
        val lead = peek()
        if (lead == 0x7F || (quoted && lead == 0x22)) read_byte()
        val start = position
        while (has_more() && peek() != 0) position++
        val out = bytes.copyOfRange(start, position)
        if (has_more()) read_byte()
        return out
    }

    fun read_text_string(): String = String(read_text_bytes(), Charsets.ISO_8859_1)

    fun read_encoded_string(): String {
        val first = peek()
        if (first >= 32) return String(read_text_bytes(quoted = false), Charsets.UTF_8)
        val length = read_value_length()
        if (length == 0) return ""
        if (length > remaining) throw PduFormatException("encoded string length $length at $position")
        val end = position + length
        val charset = MmsPduConstants.charset_for(read_integer_value().toInt())
        if (position > end) throw PduFormatException("encoded string charset past $end")
        val raw = bytes.copyOfRange(position, end)
        position = end
        return String(trim_encoded_text(raw, code_unit_size(charset)), charset)
    }

    private fun code_unit_size(charset: Charset): Int {
        val name = charset.name()
        return when {
            name.startsWith("UTF-16", ignoreCase = true) -> 2
            name.startsWith("UTF-32", ignoreCase = true) -> 4
            else -> 1
        }
    }

    private fun trim_encoded_text(raw: ByteArray, unit: Int): ByteArray {
        if (unit == 1) {
            val from = if (raw.isNotEmpty() && raw[0].toInt() == 0x7F) 1 else 0
            var to = from
            while (to < raw.size && raw[to].toInt() != 0) to++
            return raw.copyOfRange(from, to)
        }
        val from = if (raw.size >= 2 && raw[0].toInt() == 0x7F && (raw[1].toInt() and 0xFF) >= 0x80) 1 else 0
        var to = raw.size
        while (to > from && raw[to - 1].toInt() == 0) to--
        val aligned = to + (unit - (to - from) % unit) % unit
        return raw.copyOfRange(from, minOf(aligned, raw.size))
    }

    fun read_content_type(): PduContentType {
        val first = peek()
        if (first >= 0x80) return PduContentType(well_known_mime(read_short_int()))
        if (first >= 32) return PduContentType(read_text_string())
        val length = read_value_length()
        val end = position + length
        val mime = when {
            peek() >= 0x80 -> well_known_mime(read_short_int())
            peek() >= 32 -> read_text_string()
            else -> well_known_mime(read_long_int().toInt())
        }
        return PduContentType(mime, PduReader(read_bytes(end - position)).read_parameters())
    }

    private fun read_parameters(): Map<String, String> {
        val params = LinkedHashMap<String, String>()
        try {
            while (has_more()) read_parameter(params)
        } catch (e: PduFormatException) {
            return params
        }
        return params
    }

    private fun read_parameter(params: MutableMap<String, String>) {
        val code = peek()
        if (code < 0x80) {
            val name = read_text_string().lowercase()
            val lead = peek()
            when {
                lead >= 0x80 -> params[name] = read_short_int().toString()
                lead in 1..31 -> skip_generic_value()
                else -> params[name] = read_text_string()
            }
            return
        }
        read_byte()
        when (code and 0x7F) {
            MmsPduConstants.param_charset -> read_charset()?.let { params["charset"] = it }
            MmsPduConstants.param_name, MmsPduConstants.param_name_v14 -> params["name"] = read_text_string()
            MmsPduConstants.param_filename, MmsPduConstants.param_filename_v14 -> params["filename"] = read_text_string()
            MmsPduConstants.param_type -> params["type"] = if (peek() >= 0x80) well_known_mime(read_short_int()) else read_text_string()
            MmsPduConstants.param_start, MmsPduConstants.param_start_v14 -> params["start"] = read_text_string()
            else -> skip_generic_value()
        }
    }

    private fun read_charset(): String? =
        if (peek() in 32 until 0x80) {
            MmsText.mib_for_charset(read_text_string())?.toString()
        } else {
            read_integer_value().toString()
        }

    fun skip_application_header() {
        read_text_string()
        if (has_more()) skip_generic_value()
    }

    fun read_header_text_value(): String? {
        val first = peek()
        return if (first in 32 until 0x80 || first == 0) {
            read_text_string()
        } else {
            skip_generic_value()
            null
        }
    }

    fun skip_generic_value() {
        val first = peek()
        when {
            first >= 0x80 -> read_byte()
            first >= 32 -> read_text_string()
            else -> skip(read_value_length())
        }
    }

    private fun well_known_mime(code: Int): String =
        MmsPduConstants.well_known_content_types[code] ?: "application/octet-stream"
}

class PduWriter {
    private val out = ByteArrayOutputStream()

    fun bytes(): ByteArray = out.toByteArray()

    fun byte(value: Int): PduWriter {
        out.write(value and 0xFF)
        return this
    }

    fun raw(data: ByteArray): PduWriter {
        out.write(data)
        return this
    }

    fun short_int(value: Int): PduWriter = byte(value or 0x80)

    fun uintvar(value: Long): PduWriter {
        var v = value
        val groups = ArrayList<Int>()
        do {
            groups.add((v and 0x7F).toInt())
            v = v ushr 7
        } while (v > 0)
        for (i in groups.indices.reversed()) byte(if (i == 0) groups[i] else groups[i] or 0x80)
        return this
    }

    fun long_int(value: Long): PduWriter {
        val octets = ArrayList<Int>()
        var v = value
        do {
            octets.add((v and 0xFF).toInt())
            v = v ushr 8
        } while (v > 0)
        byte(octets.size)
        for (i in octets.indices.reversed()) byte(octets[i])
        return this
    }

    fun integer_value(value: Long): PduWriter =
        if (value in 0..127) short_int(value.toInt()) else long_int(value)

    fun value_length(length: Int): PduWriter =
        if (length < 31) byte(length) else byte(31).uintvar(length.toLong())

    fun text_string(text: String): PduWriter {
        val data = without_nul(text.toByteArray(Charsets.UTF_8))
        if (data.isNotEmpty() && (data[0].toInt() and 0xFF) >= 0x80) byte(0x7F)
        raw(data)
        return byte(0)
    }

    fun quoted_string(text: String): PduWriter {
        byte(0x22)
        raw(without_nul(text.toByteArray(Charsets.UTF_8)))
        return byte(0)
    }

    fun encoded_string(text: String): PduWriter {
        val body = PduWriter().short_int(MmsPduConstants.charset_utf8).text_string(text).bytes()
        value_length(body.size)
        return raw(body)
    }

    fun content_type(type: PduContentType): PduWriter {
        val code = MmsPduConstants.content_type_codes[type.mime]
        if (type.params.isEmpty()) {
            return if (code != null) short_int(code) else text_string(type.mime)
        }
        val inner = PduWriter()
        if (code != null) inner.short_int(code) else inner.text_string(type.mime)
        type.params["charset"]?.toIntOrNull()?.let { inner.short_int(MmsPduConstants.param_charset).integer_value(it.toLong()) }
        type.params["type"]?.let { inner.short_int(MmsPduConstants.param_type).constrained_media(it) }
        type.params["start"]?.let { inner.short_int(MmsPduConstants.param_start).text_string(it) }
        type.params["name"]?.let { inner.short_int(MmsPduConstants.param_name).text_string(it) }
        val body = inner.bytes()
        value_length(body.size)
        return raw(body)
    }

    private fun without_nul(data: ByteArray): ByteArray =
        if (data.none { it.toInt() == 0 }) data else data.filter { it.toInt() != 0 }.toByteArray()

    private fun constrained_media(mime: String): PduWriter {
        val code = MmsPduConstants.content_type_codes[mime]
        return if (code != null) short_int(code) else text_string(mime)
    }
}

object MmsPdu {
    fun pdu_address(address: String): String = when {
        address.contains("/TYPE=", ignoreCase = true) -> address
        address.contains('@') -> address
        else -> "$address/TYPE=PLMN"
    }

    const val max_recipients = 100
    const val max_address_chars = 256

    fun strip_address(raw: String?): String? {
        if (raw.isNullOrBlank()) return null
        val clean = if (raw.any { it.isISOControl() }) raw.filterNot { it.isISOControl() } else raw
        return plain_mms_address(clean).takeIf { it.isNotEmpty() && it.length <= max_address_chars }
    }

    private class Headers {
        var message_type = 0
        var transaction_id: String? = null
        var message_id: String? = null
        var content_location: String? = null
        var from: String? = null
        val to = ArrayList<String>()
        val cc = ArrayList<String>()
        val room: Boolean
            get() = to.size + cc.size < max_recipients
        var subject: String? = null
        var message_size = 0L
        var expiry = 0L
        var date = 0L
        var message_class: String? = null
        var response_status = MmsPduConstants.response_status_ok
        var retrieve_status = MmsPduConstants.retrieve_status_ok
        var content_type: PduContentType? = null
    }

    private fun read_from(reader: PduReader): String? {
        val length = reader.read_value_length()
        val end = reader.position + length
        val token = reader.read_byte()
        val value = if (token == MmsPduConstants.address_present_token) reader.read_encoded_string() else null
        reader.seek(end)
        return strip_address(value)
    }

    private fun read_expiry(reader: PduReader): Long {
        val length = reader.read_value_length()
        val end = reader.position + length
        val token = reader.read_byte()
        val value = reader.read_long_int()
        reader.seek(end)
        return if (token == MmsPduConstants.expiry_relative_token) System.currentTimeMillis() / 1000L + value else value
    }

    private fun message_class_name(code: Int): String = when (code) {
        0x81 -> "advertisement"
        0x82 -> "informational"
        0x83 -> "auto"
        else -> "personal"
    }

    private fun read_headers(bytes: ByteArray): Pair<Headers, PduReader> {
        val reader = PduReader(bytes)
        val h = Headers()
        while (reader.has_more()) {
            if (reader.peek() < 0x80) {
                reader.skip_application_header()
                continue
            }
            val field = reader.read_byte()
            when (field) {
                MmsPduConstants.header_message_type -> h.message_type = reader.read_byte()
                MmsPduConstants.header_transaction_id -> h.transaction_id = reader.read_text_string()
                MmsPduConstants.header_message_id -> h.message_id = reader.read_text_string()
                MmsPduConstants.header_content_location -> h.content_location = reader.read_text_string()
                MmsPduConstants.header_from -> h.from = read_from(reader)
                MmsPduConstants.header_to -> strip_address(reader.read_encoded_string())?.let { if (h.room) h.to.add(it) }
                MmsPduConstants.header_cc -> strip_address(reader.read_encoded_string())?.let { if (h.room) h.cc.add(it) }
                MmsPduConstants.header_bcc -> reader.read_encoded_string()
                MmsPduConstants.header_subject -> h.subject = reader.read_encoded_string()
                MmsPduConstants.header_message_size -> h.message_size = reader.read_long_int()
                MmsPduConstants.header_expiry -> h.expiry = read_expiry(reader)
                MmsPduConstants.header_delivery_time -> read_expiry(reader)
                MmsPduConstants.header_date -> h.date = reader.read_long_int()
                MmsPduConstants.header_message_class ->
                    h.message_class = if (reader.peek() >= 0x80) message_class_name(reader.read_byte()) else reader.read_text_string()
                MmsPduConstants.header_response_status -> h.response_status = reader.read_byte()
                MmsPduConstants.header_retrieve_status -> h.retrieve_status = reader.read_byte()
                MmsPduConstants.header_response_text, MmsPduConstants.header_retrieve_text -> reader.read_encoded_string()
                MmsPduConstants.header_mms_version, MmsPduConstants.header_delivery_report, MmsPduConstants.header_priority,
                MmsPduConstants.header_read_report, MmsPduConstants.header_report_allowed, MmsPduConstants.header_sender_visibility,
                MmsPduConstants.header_status, MmsPduConstants.header_read_status,
                -> reader.read_byte()
                MmsPduConstants.header_content_type -> {
                    h.content_type = reader.read_content_type()
                    return h to reader
                }
                else -> reader.skip_generic_value()
            }
        }
        return h to reader
    }

    fun parse_notification_ind(bytes: ByteArray): NotificationInd? = try {
        val (h, _) = read_headers(bytes)
        val tr = h.transaction_id
        val location = h.content_location
        if (h.message_type != MmsPduConstants.message_type_notification_ind || tr.isNullOrEmpty() || location.isNullOrEmpty()) {
            null
        } else {
            NotificationInd(tr, location, h.from, h.subject, h.message_size, h.expiry, h.message_class)
        }
    } catch (e: PduFormatException) {
        null
    } catch (e: RuntimeException) {
        null
    }

    fun parse_retrieve_conf(bytes: ByteArray): RetrieveConf? = try {
        val (h, reader) = read_headers(bytes)
        val bodiless_success = h.content_type == null && h.retrieve_status == MmsPduConstants.retrieve_status_ok
        if (h.message_type != MmsPduConstants.message_type_retrieve_conf || bodiless_success) {
            null
        } else {
            val declared = h.content_type
            val type = declared ?: PduContentType(MmsPduConstants.mime_text_plain)
            val parts = when {
                declared == null -> emptyList()
                type.is_multipart -> read_multipart(reader)
                else -> listOf(PduPart(type, null, null, reader.read_bytes(reader.remaining)))
            }
            RetrieveConf(h.transaction_id, h.message_id, h.from, h.to, h.cc, h.subject, h.date, h.retrieve_status, type, parts)
        }
    } catch (e: PduFormatException) {
        null
    } catch (e: RuntimeException) {
        null
    }

    fun parse_send_conf(bytes: ByteArray): SendConf? = try {
        val (h, _) = read_headers(bytes)
        if (h.message_type != MmsPduConstants.message_type_send_conf) null else SendConf(h.transaction_id, h.message_id, h.response_status)
    } catch (e: PduFormatException) {
        null
    } catch (e: RuntimeException) {
        null
    }

    const val max_multipart_parts = 64

    fun read_multipart(reader: PduReader): List<PduPart> {
        val declared = reader.read_uintvar()
        if (declared < 0 || declared > reader.remaining) throw PduFormatException("part count $declared exceeds remaining ${reader.remaining}")
        if (declared > max_multipart_parts) throw PduFormatException("part count $declared exceeds $max_multipart_parts")
        val count = declared.toInt()
        val parts = ArrayList<PduPart>(count)
        repeat(count) {
            val headers_declared = reader.read_uintvar()
            val data_declared = reader.read_uintvar()
            if (headers_declared < 0 || data_declared < 0 || headers_declared > reader.remaining || data_declared > reader.remaining) {
                throw PduFormatException("part length out of range")
            }
            val headers_length = headers_declared.toInt()
            val data_length = data_declared.toInt()
            val headers_start = reader.position
            val type = reader.read_content_type()
            val headers_end = headers_start + headers_length
            val headers = read_part_headers(PduReader(reader.read_bytes(headers_end - reader.position)))
            val data = reader.read_bytes(data_length)
            parts.add(PduPart(type, headers.content_id?.trim('<', '>'), headers.content_location, data))
        }
        return parts
    }

    private class PartHeaders {
        var content_id: String? = null
        var content_location: String? = null
    }

    private fun read_part_headers(reader: PduReader): PartHeaders {
        val headers = PartHeaders()
        try {
            while (reader.has_more()) read_part_header(reader, headers)
        } catch (e: PduFormatException) {
            return headers
        }
        return headers
    }

    private fun read_part_header(reader: PduReader, headers: PartHeaders) {
        val code = reader.peek()
        if (code >= 0x80) {
            reader.read_byte()
            when (code and 0x7F) {
                MmsPduConstants.part_header_content_id -> headers.content_id = reader.read_text_string()
                MmsPduConstants.part_header_content_location -> headers.content_location = reader.read_text_string()
                else -> reader.skip_generic_value()
            }
        } else {
            val name = reader.read_text_string().lowercase()
            val value = reader.read_header_text_value()
            when (name) {
                "content-id" -> headers.content_id = value ?: headers.content_id
                "content-location" -> headers.content_location = value ?: headers.content_location
            }
        }
    }

    fun write_multipart(writer: PduWriter, parts: List<PduPart>) {
        writer.uintvar(parts.size.toLong())
        for (part in parts) {
            val header = PduWriter().content_type(part.content_type)
            part.content_id?.let { header.short_int(MmsPduConstants.part_header_content_id).quoted_string("<$it>") }
            part.content_location?.let { header.short_int(MmsPduConstants.part_header_content_location).text_string(it) }
            val header_bytes = header.bytes()
            writer.uintvar(header_bytes.size.toLong())
            writer.uintvar(part.data.size.toLong())
            writer.raw(header_bytes)
            writer.raw(part.data)
        }
    }

    fun encode_send_req(req: SendReq): ByteArray {
        val w = PduWriter()
        w.byte(MmsPduConstants.header_message_type).byte(MmsPduConstants.message_type_send_req)
        w.byte(MmsPduConstants.header_transaction_id).text_string(req.transaction_id)
        w.byte(MmsPduConstants.header_mms_version).byte(MmsPduConstants.mms_version_1_2)
        w.byte(MmsPduConstants.header_date).long_int(req.date_seconds)
        w.byte(MmsPduConstants.header_from).value_length(1).byte(MmsPduConstants.insert_address_token)
        for (to in req.to) w.byte(MmsPduConstants.header_to).text_string(pdu_address(to))
        req.subject?.takeIf { it.isNotBlank() }?.let { w.byte(MmsPduConstants.header_subject).encoded_string(it) }
        w.byte(MmsPduConstants.header_delivery_report).byte(if (req.delivery_report) MmsPduConstants.value_yes else MmsPduConstants.value_no)
        w.byte(MmsPduConstants.header_read_report).byte(MmsPduConstants.value_no)
        w.byte(MmsPduConstants.header_priority).byte(MmsPduConstants.priority_normal)
        val expiry = PduWriter().byte(MmsPduConstants.expiry_relative_token).long_int(req.expiry_seconds).bytes()
        w.byte(MmsPduConstants.header_expiry).value_length(expiry.size).raw(expiry)
        val start = req.related_start_id
        val type = if (start != null) {
            PduContentType(MmsPduConstants.mime_multipart_related, mapOf("type" to MmsPduConstants.mime_smil, "start" to "<$start>"))
        } else {
            PduContentType(MmsPduConstants.mime_multipart_mixed)
        }
        w.byte(MmsPduConstants.header_content_type).content_type(type)
        write_multipart(w, req.parts)
        return w.bytes()
    }

    fun encode_notify_resp_ind(transaction_id: String, status: Int = MmsPduConstants.status_retrieved): ByteArray {
        val w = PduWriter()
        w.byte(MmsPduConstants.header_message_type).byte(MmsPduConstants.message_type_notifyresp_ind)
        w.byte(MmsPduConstants.header_transaction_id).text_string(transaction_id)
        w.byte(MmsPduConstants.header_mms_version).byte(MmsPduConstants.mms_version_1_2)
        w.byte(MmsPduConstants.header_status).byte(status)
        w.byte(MmsPduConstants.header_report_allowed).byte(MmsPduConstants.report_allowed_no)
        return w.bytes()
    }

    fun encode_acknowledge_ind(transaction_id: String): ByteArray {
        val w = PduWriter()
        w.byte(MmsPduConstants.header_message_type).byte(MmsPduConstants.message_type_acknowledge_ind)
        w.byte(MmsPduConstants.header_transaction_id).text_string(transaction_id)
        w.byte(MmsPduConstants.header_mms_version).byte(MmsPduConstants.mms_version_1_2)
        w.byte(MmsPduConstants.header_report_allowed).byte(MmsPduConstants.report_allowed_no)
        return w.bytes()
    }

    fun encode_notification_ind(ind: NotificationInd): ByteArray {
        val w = PduWriter()
        w.byte(MmsPduConstants.header_message_type).byte(MmsPduConstants.message_type_notification_ind)
        w.byte(MmsPduConstants.header_transaction_id).text_string(ind.transaction_id)
        w.byte(MmsPduConstants.header_mms_version).byte(MmsPduConstants.mms_version_1_2)
        ind.from?.let { write_from(w, it) }
        ind.subject?.let { w.byte(MmsPduConstants.header_subject).encoded_string(it) }
        w.byte(MmsPduConstants.header_message_class).byte(0x80)
        w.byte(MmsPduConstants.header_message_size).long_int(ind.message_size)
        val expiry = PduWriter().byte(MmsPduConstants.expiry_absolute_token).long_int(ind.expiry).bytes()
        w.byte(MmsPduConstants.header_expiry).value_length(expiry.size).raw(expiry)
        w.byte(MmsPduConstants.header_content_location).text_string(ind.content_location)
        return w.bytes()
    }

    fun encode_retrieve_conf(conf: RetrieveConf): ByteArray {
        val w = PduWriter()
        w.byte(MmsPduConstants.header_message_type).byte(MmsPduConstants.message_type_retrieve_conf)
        conf.transaction_id?.let { w.byte(MmsPduConstants.header_transaction_id).text_string(it) }
        w.byte(MmsPduConstants.header_mms_version).byte(MmsPduConstants.mms_version_1_2)
        conf.message_id?.let { w.byte(MmsPduConstants.header_message_id).text_string(it) }
        w.byte(MmsPduConstants.header_date).long_int(conf.date)
        conf.from?.let { write_from(w, it) }
        for (to in conf.to) w.byte(MmsPduConstants.header_to).encoded_string(pdu_address(to))
        for (cc in conf.cc) w.byte(MmsPduConstants.header_cc).encoded_string(cc)
        conf.subject?.let { w.byte(MmsPduConstants.header_subject).encoded_string(it) }
        w.byte(MmsPduConstants.header_retrieve_status).byte(conf.retrieve_status)
        w.byte(MmsPduConstants.header_content_type).content_type(conf.content_type)
        write_multipart(w, conf.parts)
        return w.bytes()
    }

    private fun write_from(w: PduWriter, address: String) {
        val inner = PduWriter().byte(MmsPduConstants.address_present_token).encoded_string(pdu_address(address)).bytes()
        w.byte(MmsPduConstants.header_from).value_length(inner.size).raw(inner)
    }
}
