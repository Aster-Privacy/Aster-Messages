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

import java.nio.ByteBuffer
import java.nio.CharBuffer
import java.nio.charset.CharacterCodingException
import java.nio.charset.Charset
import java.nio.charset.CodingErrorAction

enum class MmsPartKind { text, smil, media, rich, hidden, unsupported }

class MmsPartContent(val content_type: String, val text: String?)

class MmsSummary(
    val text: String,
    val attachment_types: List<String>,
    val unsupported: Boolean,
) {
    val attachment_type: String?
        get() = attachment_types.firstOrNull()
    val renderable: Boolean
        get() = text.isNotEmpty() || attachment_types.isNotEmpty() || unsupported
}

object MmsText {
    fun mib_for_charset(name: String): Int? =
        mib_names.entries.firstOrNull { entry -> entry.value.first().equals(name.trim(), ignoreCase = true) }?.key

    private val mib_names: Map<Int, List<String>> = mapOf(
        3 to listOf("US-ASCII"),
        4 to listOf("ISO-8859-1"),
        5 to listOf("ISO-8859-2"),
        6 to listOf("ISO-8859-3"),
        7 to listOf("ISO-8859-4"),
        8 to listOf("ISO-8859-5"),
        9 to listOf("ISO-8859-6"),
        10 to listOf("ISO-8859-7"),
        11 to listOf("ISO-8859-8"),
        12 to listOf("ISO-8859-9"),
        13 to listOf("ISO-8859-10"),
        17 to listOf("Shift_JIS"),
        18 to listOf("EUC-JP"),
        36 to listOf("x-windows-949", "windows-949", "EUC-KR"),
        37 to listOf("ISO-2022-KR"),
        38 to listOf("EUC-KR"),
        39 to listOf("ISO-2022-JP"),
        40 to listOf("ISO-2022-JP-2", "ISO-2022-JP"),
        104 to listOf("ISO-2022-CN"),
        106 to listOf("UTF-8"),
        109 to listOf("ISO-8859-13"),
        110 to listOf("ISO-8859-14"),
        111 to listOf("ISO-8859-15"),
        112 to listOf("ISO-8859-16"),
        113 to listOf("GBK"),
        114 to listOf("GB18030"),
        1000 to listOf("UTF-16BE"),
        1001 to listOf("UTF-32BE"),
        1013 to listOf("UTF-16BE"),
        1014 to listOf("UTF-16LE"),
        1015 to listOf("UTF-16"),
        1017 to listOf("UTF-32"),
        1018 to listOf("UTF-32BE"),
        1019 to listOf("UTF-32LE"),
        2024 to listOf("windows-31j", "Shift_JIS"),
        2025 to listOf("GB2312", "GBK"),
        2026 to listOf("Big5"),
        2084 to listOf("KOI8-R"),
        2088 to listOf("KOI8-U"),
        2101 to listOf("Big5-HKSCS", "Big5"),
        2250 to listOf("windows-1250"),
        2251 to listOf("windows-1251"),
        2252 to listOf("windows-1252"),
        2253 to listOf("windows-1253"),
        2254 to listOf("windows-1254"),
        2255 to listOf("windows-1255"),
        2256 to listOf("windows-1256"),
        2257 to listOf("windows-1257"),
        2258 to listOf("windows-1258"),
        2259 to listOf("TIS-620"),
    )

    private val hidden_types = setOf(
        "message/imdn+xml",
        "application/im-iscomposing+xml",
        "application/vnd.gsma.rcs-is-composing+xml",
    )

    private val rich_types = setOf(
        "application/vnd.gsma.botmessage.v1.0+json",
        "application/vnd.gsma.botsuggestion.v1.0+json",
        "application/vnd.gsma.rcspushlocation+xml",
        "application/json",
        "text/html",
    )

    private val rich_json_markers = listOf("\"generalPurposeCard\"", "\"carouselCard\"", "\"richCard\"", "\"contentMessage\"", "\"suggestions\"")
    private val primary_json_keys = setOf("title", "description")
    private val fallback_json_keys = setOf("displayText", "text")
    private val location_pos = Regex("<(?:[A-Za-z0-9]+:)?pos>\\s*(-?\\d{1,3}(?:\\.\\d+)?)[\\s,]+(-?\\d{1,3}(?:\\.\\d+)?)\\s*</(?:[A-Za-z0-9]+:)?pos>")
    private val html_break_tags = setOf("br", "br/", "/p", "/div")
    const val max_text_chars = 64 * 1024
    const val max_text_bytes = 4 * max_text_chars
    const val max_subject_chars = 200
    const val max_json_fields = 512
    private val excess_newlines = Regex("\n{3,}")
    private val mojibake_signature = Regex("[Â-ô][-¿ŒœŠšŸŽžƒˆ˜–—‘-„†-•…‰‹›€™]")

    fun charset_for_mib(code: Int): Charset? {
        val names = mib_names[code] ?: return null
        names.forEach { name ->
            val found = charset_named(name)
            if (found != null) return found
        }
        return null
    }

    fun declared_charset(content_type: String): Charset? {
        val name = content_type
            .split(';')
            .drop(1)
            .map { it.trim() }
            .firstOrNull { it.startsWith("charset=", ignoreCase = true) }
            ?.substringAfter('=')
            ?.trim('"', '\'', ' ')
            ?: return null
        return charset_named(name)
    }

    fun decode(bytes: ByteArray, content_type: String, charset_code: Int): String {
        val chosen = declared_charset(content_type) ?: charset_for_mib(charset_code)
        if (chosen != null) return String(bytes, chosen)
        if (bytes.size >= 2) {
            val first = bytes[0].toInt() and 0xFF
            val second = bytes[1].toInt() and 0xFF
            if ((first == 0xFE && second == 0xFF) || (first == 0xFF && second == 0xFE)) return String(bytes, Charsets.UTF_16)
        }
        return strict_decode(bytes, Charsets.UTF_8) ?: String(bytes, Charsets.UTF_8)
    }

    fun kind_of(content_type: String?): MmsPartKind {
        val base = content_type.orEmpty().substringBefore(';').trim().lowercase()
        return when {
            base.isEmpty() -> MmsPartKind.hidden
            base == MmsPduConstants.mime_text_plain -> MmsPartKind.text
            base == MmsPduConstants.mime_smil -> MmsPartKind.smil
            base in hidden_types -> MmsPartKind.hidden
            base in rich_types -> MmsPartKind.rich
            base.startsWith("image/") || base.startsWith("video/") || base.startsWith("audio/") -> MmsPartKind.media
            base.startsWith("text/") -> MmsPartKind.media
            base.endsWith("+xml") || base.endsWith("+json") -> MmsPartKind.unsupported
            base.startsWith("message/") || base.startsWith("multipart/") || base.startsWith("application/vnd.gsma") -> MmsPartKind.unsupported
            else -> MmsPartKind.media
        }
    }

    fun needs_payload(content_type: String?): Boolean {
        val kind = kind_of(content_type)
        return kind == MmsPartKind.text || kind == MmsPartKind.rich
    }

    fun summarize(subject: String?, parts: List<MmsPartContent>): MmsSummary {
        val texts = ArrayList<String>()
        val media = ArrayList<String>()
        var unsupported = false
        parts.forEach { part ->
            when (kind_of(part.content_type)) {
                MmsPartKind.text -> {
                    val plain = plain_text(part.text.orEmpty())
                    if (plain == null) unsupported = true else if (plain.isNotEmpty()) texts.add(plain)
                }
                MmsPartKind.rich -> {
                    val rich = rich_text(part.content_type, part.text.orEmpty())
                    if (rich.isNullOrEmpty()) unsupported = true else texts.add(rich)
                }
                MmsPartKind.media -> media.add(part.content_type)
                MmsPartKind.unsupported -> unsupported = true
                MmsPartKind.smil, MmsPartKind.hidden -> Unit
            }
        }
        val body = join(clean_text(bounded_subject(subject).orEmpty()), texts.joinToString("\n"))
        return MmsSummary(body, media, unsupported && body.isEmpty() && media.isEmpty())
    }

    fun plain_text(raw: String): String? {
        val bounded = bounded(raw)
        if (looks_like_rich_json(bounded)) return rich_json_text(bounded)
        return clean_text(bounded)
    }

    fun rich_text(content_type: String, raw: String): String? {
        val payload = bounded(raw)
        val base = content_type.substringBefore(';').trim().lowercase()
        return when {
            base == "application/vnd.gsma.rcspushlocation+xml" -> location_text(payload)
            base == "text/html" -> html_text(payload)
            base.endsWith("+json") || base == "application/json" -> rich_json_text(payload)
            else -> null
        }
    }

    fun looks_like_rich_json(raw: String): Boolean {
        val trimmed = raw.trim()
        if (!trimmed.startsWith("{") || !trimmed.endsWith("}")) return false
        return rich_json_markers.any { trimmed.contains(it) }
    }

    fun rich_json_text(json: String): String? {
        val fields = json_string_fields(bounded(json))
        val primary = fields.filter { it.first in primary_json_keys }.map { clean_text(it.second) }.filter { it.isNotEmpty() }
        val chosen = primary.ifEmpty {
            fields.filter { it.first in fallback_json_keys }.map { clean_text(it.second) }.filter { it.isNotEmpty() }.take(1)
        }
        return chosen.distinct().joinToString("\n").takeIf { it.isNotEmpty() }
    }

    fun location_text(xml: String): String? {
        val match = location_pos.find(xml) ?: return null
        val latitude = match.groupValues[1].toDoubleOrNull() ?: return null
        val longitude = match.groupValues[2].toDoubleOrNull() ?: return null
        if (latitude < -90.0 || latitude > 90.0 || longitude < -180.0 || longitude > 180.0) return null
        return "geo:${match.groupValues[1]},${match.groupValues[2]}"
    }

    fun html_text(html: String): String? {
        val stripped = strip_html_tags(bounded(html))
            .replace("&nbsp;", " ")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&quot;", "\"")
            .replace("&#39;", "'")
            .replace("&amp;", "&")
        return clean_text(stripped).takeIf { it.isNotEmpty() }
    }

    fun clean_text(raw: String): String {
        if (raw.isEmpty()) return raw
        val cleaned = sanitize(repair_mojibake(bounded(raw)))
        return if (is_visually_blank(cleaned)) "" else cleaned
    }

    fun sanitize(input: String): String {
        if (input.isEmpty()) return input
        val out = StringBuilder(input.length)
        val length = input.length
        var index = 0
        while (index < length) {
            val c = input[index]
            if (Character.isHighSurrogate(c)) {
                if (index + 1 < length && Character.isLowSurrogate(input[index + 1])) {
                    val code_point = Character.toCodePoint(c, input[index + 1])
                    if (!is_noncharacter(code_point)) out.append(c).append(input[index + 1])
                    index += 2
                } else {
                    index += 1
                }
                continue
            }
            val code = c.code
            when {
                Character.isLowSurrogate(c) -> Unit
                c == '\r' -> if (index + 1 >= length || input[index + 1] != '\n') out.append('\n')
                c == '\n' || c == '\t' -> out.append(c)
                code < 0x20 || code == 0x7F -> Unit
                code in 0x80..0x9F -> Unit
                code == 0xFFFD || code == 0xFFFC || code == 0xFEFF -> Unit
                code == 0x200B || code == 0x2060 -> Unit
                code in 0x202A..0x202E || code in 0x2066..0x2069 -> Unit
                is_noncharacter(code) -> Unit
                else -> out.append(c)
            }
            index += 1
        }
        return excess_newlines.replace(out, "\n\n").trim()
    }

    fun is_visually_blank(text: String): Boolean {
        var index = 0
        while (index < text.length) {
            val code_point = text.codePointAt(index)
            val invisible = Character.isWhitespace(code_point) ||
                Character.isSpaceChar(code_point) ||
                Character.getType(code_point) == Character.FORMAT.toInt() ||
                code_point in 0xFE00..0xFE0F ||
                code_point in 0xE0100..0xE01EF
            if (!invisible) return false
            index += Character.charCount(code_point)
        }
        return true
    }

    fun repair_mojibake(text: String): String {
        if (!mojibake_signature.containsMatchIn(text)) return text
        val bytes = strict_encode(text, Charsets.ISO_8859_1)
            ?: charset_named("windows-1252")?.let { strict_encode(text, it) }
            ?: return text
        val repaired = strict_decode(bytes, Charsets.UTF_8) ?: return text
        return if (repaired.length < text.length) repaired else text
    }

    fun join(subject: String, text: String): String = when {
        subject.isEmpty() -> text
        text.isEmpty() -> subject
        else -> "$subject\n$text"
    }

    fun bounded_subject(subject: String?): String? {
        if (subject == null || subject.length <= max_subject_chars) return subject
        val end = if (Character.isHighSurrogate(subject[max_subject_chars - 1])) max_subject_chars - 1 else max_subject_chars
        return subject.substring(0, end)
    }

    fun bounded(text: String): String {
        if (text.length <= max_text_chars) return text
        val end = if (Character.isHighSurrogate(text[max_text_chars - 1])) max_text_chars - 1 else max_text_chars
        return text.substring(0, end)
    }

    fun strip_html_tags(html: String): String {
        val out = StringBuilder(html.length)
        val length = html.length
        var index = 0
        while (index < length) {
            val open = html.indexOf('<', index)
            if (open < 0) {
                out.append(html, index, length)
                break
            }
            val close = html.indexOf('>', open + 1)
            if (close < 0) {
                out.append(html, index, length)
                break
            }
            out.append(html, index, open)
            if (is_break_tag(html, open + 1, close)) out.append('\n')
            index = close + 1
        }
        return out.toString()
    }

    fun json_string_fields(json: String): List<Pair<String, String>> {
        val fields = ArrayList<Pair<String, String>>()
        val length = json.length
        var pending_key: String? = null
        var index = 0
        while (index < length && fields.size < max_json_fields) {
            if (json[index] != '"') {
                index += 1
                continue
            }
            val end = json_string_end(json, index + 1)
            if (end < 0) break
            val key = pending_key
            if (key != null) {
                fields.add(key to unescape_json(json.substring(index + 1, end)))
                pending_key = null
                index = end + 1
                continue
            }
            var next = skip_json_space(json, end + 1)
            if (next < length && json[next] == ':' && is_json_key(json, index + 1, end)) {
                next = skip_json_space(json, next + 1)
                if (next < length && json[next] == '"') pending_key = json.substring(index + 1, end)
                index = next
                continue
            }
            index = end + 1
        }
        return fields
    }

    private fun json_string_end(json: String, start: Int): Int {
        var index = start
        while (index < json.length) {
            when (json[index]) {
                '\\' -> index += 2
                '"' -> return index
                else -> index += 1
            }
        }
        return -1
    }

    private fun skip_json_space(json: String, start: Int): Int {
        var index = start
        while (index < json.length && json[index].isWhitespace()) index += 1
        return index
    }

    private fun is_json_key(json: String, start: Int, end: Int): Boolean {
        if (start >= end) return false
        for (index in start until end) {
            val c = json[index]
            if (c !in 'A'..'Z' && c !in 'a'..'z') return false
        }
        return true
    }

    private fun is_break_tag(html: String, start: Int, end: Int): Boolean {
        if (end - start > 16) return false
        val name = buildString {
            for (index in start until end) {
                val c = html[index]
                if (!c.isWhitespace()) append(c.lowercaseChar())
            }
        }
        return name in html_break_tags
    }

    private fun is_noncharacter(code_point: Int): Boolean =
        code_point in 0xFDD0..0xFDEF || (code_point and 0xFFFE) == 0xFFFE

    private fun unescape_json(raw: String): String {
        if (raw.indexOf('\\') < 0) return raw
        val out = StringBuilder(raw.length)
        var index = 0
        while (index < raw.length) {
            val c = raw[index]
            if (c != '\\' || index + 1 >= raw.length) {
                out.append(c)
                index += 1
                continue
            }
            when (val next = raw[index + 1]) {
                'n' -> out.append('\n')
                'r' -> out.append('\r')
                't' -> out.append('\t')
                'b', 'f' -> Unit
                'u' -> {
                    if (index + 5 < raw.length) {
                        raw.substring(index + 2, index + 6).toIntOrNull(16)?.let { out.append(it.toChar()) }
                        index += 6
                    } else {
                        index = raw.length
                    }
                    continue
                }
                else -> out.append(next)
            }
            index += 2
        }
        return out.toString()
    }

    private fun charset_named(name: String): Charset? = try {
        if (Charset.isSupported(name)) Charset.forName(name) else null
    } catch (e: IllegalArgumentException) {
        null
    }

    private fun strict_decode(bytes: ByteArray, charset: Charset): String? = try {
        charset.newDecoder()
            .onMalformedInput(CodingErrorAction.REPORT)
            .onUnmappableCharacter(CodingErrorAction.REPORT)
            .decode(ByteBuffer.wrap(bytes))
            .toString()
    } catch (e: CharacterCodingException) {
        null
    }

    private fun strict_encode(text: String, charset: Charset): ByteArray? = try {
        val buffer = charset.newEncoder()
            .onMalformedInput(CodingErrorAction.REPORT)
            .onUnmappableCharacter(CodingErrorAction.REPORT)
            .encode(CharBuffer.wrap(text))
        ByteArray(buffer.remaining()).also { buffer.get(it) }
    } catch (e: CharacterCodingException) {
        null
    }
}
