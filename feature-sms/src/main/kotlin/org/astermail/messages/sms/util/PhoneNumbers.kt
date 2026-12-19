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

package org.astermail.messages.sms.util

private val country_codes: Map<String, String> = mapOf(
    "US" to "1", "CA" to "1", "GB" to "44", "DE" to "49", "FR" to "33", "ES" to "34", "IT" to "39",
    "NL" to "31", "BE" to "32", "CH" to "41", "AT" to "43", "SE" to "46", "NO" to "47", "DK" to "45",
    "FI" to "358", "PL" to "48", "PT" to "351", "IE" to "353", "AU" to "61", "NZ" to "64", "JP" to "81",
    "KR" to "82", "CN" to "86", "IN" to "91", "BR" to "55", "MX" to "52", "AR" to "54", "RU" to "7",
    "TR" to "90", "ZA" to "27", "IL" to "972", "AE" to "971", "SG" to "65", "HK" to "852", "TW" to "886",
    "CZ" to "420", "HU" to "36", "RO" to "40", "GR" to "30", "UA" to "380",
)

private val national_prefix_zero: Set<String> = setOf(
    "GB", "DE", "FR", "NL", "BE", "CH", "AT", "SE", "FI", "IE", "AU", "NZ", "JP",
    "KR", "IN", "BR", "AR", "TR", "ZA", "IL", "TW", "RO", "UA",
)

private val other_trunk_prefixes: Map<String, String> = mapOf("HU" to "06", "RU" to "8")

fun trunk_prefix(iso: String): String? {
    val key = iso.trim().uppercase()
    return other_trunk_prefixes[key] ?: if (key in national_prefix_zero) "0" else null
}

fun country_calling_code(iso: String): String? = country_codes[iso.trim().uppercase()]

fun calling_codes_prefixing(digits: String): List<String> =
    country_codes.values.distinct().filter { digits.startsWith(it) }

fun calling_code_uses_trunk_zero(code: String): Boolean =
    country_codes.any { (iso, value) -> value == code && iso in national_prefix_zero }

fun normalize_address(raw: String): String {
    val trimmed = strip_invisible(raw).trim()
    if (trimmed.isEmpty()) return trimmed
    if (trimmed.any { it.isLetter() }) return trimmed
    val sb = StringBuilder()
    var index = 0
    while (index < trimmed.length) {
        val c = trimmed[index]
        when {
            c.isDigit() -> sb.append(ascii_digit(c))
            c == '+' && sb.isEmpty() -> sb.append(c)
            c == '(' && skips_trunk_zero(trimmed, index, sb) -> index += trunk_zero_mark.length - 1
        }
        index += 1
    }
    return sb.toString()
}

private const val trunk_zero_mark = "(0)"
private const val italy_calling_code = "39"

private fun skips_trunk_zero(text: String, index: Int, emitted: CharSequence): Boolean {
    if (!text.startsWith(trunk_zero_mark, index) || emitted.firstOrNull() != '+') return false
    val code = emitted.drop(1).toString()
    return code != italy_calling_code && code in country_codes.values
}

fun ascii_digit(c: Char): Char {
    val value = Character.digit(c, 10)
    return if (value in 0..9) '0' + value else c
}

fun is_alphanumeric_sender(address: String): Boolean {
    val trimmed = address.trim()
    if (trimmed.isEmpty() || '@' in trimmed || trimmed.none { it.isLetter() }) return false
    val looks_dialable = trimmed.first() == '+' || trimmed.first().isDigit()
    return !looks_dialable
}

fun all_alphanumeric_senders(addresses: List<String>): Boolean =
    addresses.isNotEmpty() && addresses.all { is_alphanumeric_sender(it) }

fun is_short_code(address: String): Boolean {
    val normalized = normalize_address(address)
    if (normalized.any { it.isLetter() }) return true
    val digits = normalized.filter { it.isDigit() }
    return digits.length in 1..6
}

fun to_e164(raw: String, default_country_iso: String = "US"): String? {
    val normalized = normalize_address(raw)
    if (normalized.isEmpty() || normalized.any { it.isLetter() }) return null
    val iso = default_country_iso.uppercase()
    if (normalized.startsWith("+")) {
        val digits = normalized.drop(1)
        return if (digits.length in 8..15 && !digits.startsWith("0")) "+$digits" else null
    }
    val digits = normalized
    if (digits.startsWith("00") && digits.length in 10..17) return "+" + digits.drop(2)
    if (digits.startsWith("011") && (iso == "US" || iso == "CA") && digits.length in 11..18) return "+" + digits.drop(3)
    val cc = country_codes[iso] ?: return null
    if (cc == "1") {
        return when {
            digits.length == 10 && digits[0] in '2'..'9' -> "+1$digits"
            digits.length == 11 && digits.startsWith("1") && digits[1] in '2'..'9' -> "+$digits"
            else -> null
        }
    }
    val trunk = trunk_prefix(iso)?.takeIf { digits.startsWith(it) }
    val national = if (trunk != null) digits.drop(trunk.length) else digits
    if (national.length < 6 || national.length + cc.length > 15) return null
    val longest_national = if (iso == "BR") 11 else 10
    if (trunk == null && national.startsWith(cc) && national.length > longest_national) return "+$national"
    return "+$cc$national"
}

fun format_for_display(address: String): String {
    val normalized = normalize_address(address)
    if (normalized.any { it.isLetter() }) return strip_bidi(address).trim()
    val digits = normalized.filter { it.isDigit() }
    return when {
        normalized.startsWith("+1") && digits.length == 11 ->
            "+1 (${digits.substring(1, 4)}) ${digits.substring(4, 7)}-${digits.substring(7)}"
        !normalized.startsWith("+") && digits.length == 10 ->
            "(${digits.substring(0, 3)}) ${digits.substring(3, 6)}-${digits.substring(6)}"
        !normalized.startsWith("+") && digits.length == 11 && digits.startsWith("1") ->
            "+1 (${digits.substring(1, 4)}) ${digits.substring(4, 7)}-${digits.substring(7)}"
        normalized.startsWith("+") && digits.length > 6 -> international_display(digits)
        else -> normalized
    }
}

@Volatile
private var display_formatter: ((String) -> String?)? = null

fun install_display_formatter(formatter: ((String) -> String?)?) {
    display_formatter = formatter
}

private fun international_display(digits: String): String {
    val e164 = "+$digits"
    val platform = display_formatter?.let { format -> runCatching { format(e164) }.getOrNull() }?.trim()
    if (platform != null && platform.startsWith("+") && platform.filter { it.isDigit() } == digits) return platform
    val code = calling_codes_prefixing(digits).maxByOrNull { it.length }
    return if (code != null && digits.length > code.length) "+$code ${digits.drop(code.length)}" else e164
}

@Volatile
private var match_region_source: () -> String = { default_match_region }

@Volatile
private var match_fallback: ((String, String) -> String?)? = null

private const val default_match_region = "US"
private const val local_number_min_digits = 7

fun install_number_matching(region: () -> String, fallback: ((String, String) -> String?)? = null) {
    match_region_source = region
    match_fallback = fallback
}

fun current_match_region(): String {
    val raw = runCatching { match_region_source() }.getOrNull().orEmpty().trim().uppercase(java.util.Locale.ROOT)
    return if (raw.length == 2 && raw.all { it in 'A'..'Z' }) raw else default_match_region
}

fun addresses_match(a: String, b: String, country_iso: String = current_match_region()): Boolean {
    val ka = comparison_key(a, country_iso)
    if (ka.isEmpty()) return false
    return ka == comparison_key(b, country_iso)
}

fun comparison_key(address: String, country_iso: String = current_match_region()): String {
    val normalized = normalize_address(address)
    if (normalized.isEmpty()) return ""
    if (normalized.any { it.isLetter() }) return clean_text_key(normalized)
    val digits = normalized.filter { it.isDigit() }
    if (digits.isEmpty()) return ""
    val international = normalized.startsWith("+")
    if (!international && digits.length < local_number_min_digits) return digits
    to_e164(normalized, country_iso)?.let { return it }
    val fallback = match_fallback?.let { convert -> runCatching { convert(normalized, country_iso) }.getOrNull() }
    if (fallback != null && fallback.length > 1 && fallback.startsWith("+") && fallback.drop(1).all { it.isDigit() }) return fallback
    return if (international) "+$digits" else digits
}

private fun clean_text_key(value: String): String {
    val sb = StringBuilder(value.length)
    value.forEach { c -> sb.append(if (Character.isISOControl(c)) ' ' else c) }
    return sb.toString().trim().lowercase(java.util.Locale.ROOT)
}

fun phone_identity(raw: String, country_iso: String): String {
    val normalized = normalize_address(raw)
    if (normalized.isEmpty()) return ""
    if (normalized.any { it.isLetter() }) return normalized.lowercase()
    val digits = normalized.filter { it.isDigit() }
    if (digits.length in 1..6 && !normalized.startsWith("+")) return digits
    return to_e164(normalized, country_iso) ?: comparison_key(normalized, country_iso)
}

fun national_dial_string(raw: String, country_iso: String): String {
    val normalized = normalize_address(raw)
    if (normalized.isEmpty() || normalized.any { it.isLetter() }) return raw.trim()
    val e164 = to_e164(normalized, country_iso) ?: return normalized
    val iso = country_iso.trim().uppercase()
    val cc = country_codes[iso] ?: return e164
    val prefix = "+$cc"
    if (!e164.startsWith(prefix)) return e164
    val national = e164.drop(prefix.length)
    if (cc == "1" && national.length != 10) return e164
    return trunk_prefix(iso).orEmpty() + national
}

private val uri_schemes = listOf("tel:", "sips:", "sip:", "mailto:", "smsto:", "sms:")
private const val opaque_min_length = 16
private const val address_type_marker = "/TYPE="
private val number_domains = setOf("rcs.google.com")

private fun closes_mailbox(text: String, open: Int, close: Int): Boolean {
    if (text.substring(0, open).count { it == '"' } % 2 != 0) return false
    val tail = text.substring(close + 1).trim()
    return tail.isEmpty() ||
        tail.startsWith(address_type_marker, ignoreCase = true) &&
        is_address_type_suffix(tail.substring(address_type_marker.length))
}

fun plain_mms_address(raw: String): String {
    var text = raw.trim()
    val open = text.lastIndexOf('<')
    val close = text.lastIndexOf('>')
    if (open >= 0 && close > open + 1 && closes_mailbox(text, open, close)) text = text.substring(open + 1, close).trim()
    val cut = text.indexOf(address_type_marker, ignoreCase = true)
    if (cut >= 0 && is_address_type_suffix(text.substring(cut + address_type_marker.length))) text = text.substring(0, cut)
    return text.trim()
}

private fun is_address_type_suffix(value: String): Boolean =
    value.isNotEmpty() && value.length <= 16 && value.all { it.isLetterOrDigit() }

fun is_network_number_domain(domain: String): Boolean {
    val labels = domain.trim().trimEnd('.').lowercase().split('.')
    if (labels.size < 2 || labels.any { it.isEmpty() }) return false
    return labels.takeLast(2) == listOf("3gppnetwork", "org") || labels.joinToString(".") in number_domains
}

fun readable_address(raw: String): String? {
    var text = plain_mms_address(raw)
    uri_schemes.firstOrNull { text.startsWith(it, ignoreCase = true) }?.let { text = text.substring(it.length).trim() }
    if (text.isEmpty()) return null
    val at = text.indexOf('@')
    if (at > 0) {
        val local = normalize_address(text.substring(0, at).substringBefore(';'))
        val domain = text.substring(at + 1)
        if (local.none { it.isLetter() } && local.count { it.isDigit() } >= 3 && is_network_number_domain(domain)) return local
        return if (domain.contains('.') && !is_opaque_mailbox(text.substring(0, at))) text else null
    }
    val normalized = normalize_address(text)
    if (normalized.none { it.isLetter() }) return normalized.takeIf { value -> value.any { it.isDigit() } }
    if (is_opaque_id(text)) return null
    return text
}

private fun is_opaque_mailbox(local: String): Boolean =
    is_opaque_id(local) && local.all { it.isDigit() || it in 'a'..'f' || it in 'A'..'F' || it == '-' }

fun is_opaque_id(text: String): Boolean {
    val trimmed = text.trim()
    if (trimmed.length < opaque_min_length) return false
    if (trimmed.any { it.isWhitespace() }) return false
    if (trimmed.count { it.isDigit() } < 4) return false
    return trimmed.all { it.isLetterOrDigit() || it in "-_=+/.:#" }
}

fun send_targets(thread_id: Long, members: List<String>, typed: String, country_iso: String): List<String>? {
    if (thread_id > 0) {
        val known = members.filter { it.isNotBlank() }
        if (known.isNotEmpty()) return known
    }
    return typed_send_targets(typed, country_iso)
}

fun typed_send_targets(typed: String, country_iso: String): List<String>? {
    val iso = country_iso.trim().ifEmpty { "US" }.uppercase(java.util.Locale.ROOT)
    val parts = strip_invisible(typed).split(',', ';', '\n').map { it.trim() }.filter { it.isNotEmpty() }
    if (parts.isEmpty()) return null
    return parts.map { raw ->
        val normalized = normalize_address(raw)
        val sendable = if (normalized.any { it.isLetter() }) is_email_address(normalized) else normalized.any { it.isDigit() }
        if (!sendable) return null
        if (iso == "US" || iso == "CA") to_e164(normalized, iso) ?: normalized else normalized
    }
}

fun is_email_address(value: String): Boolean {
    val at = value.indexOf('@')
    return at > 0 && at == value.lastIndexOf('@') && value.indexOf('.', at) > at + 1 &&
        !value.endsWith('.') && value.none { it.isWhitespace() }
}

fun strip_invisible(raw: String): String {
    val out = StringBuilder(raw.length)
    raw.forEach { c ->
        when (Character.getType(c)) {
            Character.FORMAT.toInt() -> Unit
            Character.SPACE_SEPARATOR.toInt() -> out.append(' ')
            else -> out.append(c)
        }
    }
    return out.toString()
}

private val dial_extension = Regex("""^([+(\p{Nd}][\p{Nd}\s().\-/]*)[,;pPwW][\p{Nd}\s,;pPwW*#().\-]*$""")
private const val dialable_min_digits = 3

fun dialable_part(raw: String): String {
    val base = dial_extension.find(strip_invisible(raw).trim())?.groupValues?.get(1)?.trim() ?: return raw
    return if (base.count { it.isDigit() } >= dialable_min_digits) base else raw
}
