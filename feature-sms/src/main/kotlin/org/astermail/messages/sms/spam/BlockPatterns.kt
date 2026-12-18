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

package org.astermail.messages.sms.spam

import org.astermail.messages.sms.util.ascii_digit
import org.astermail.messages.sms.util.calling_code_uses_trunk_zero
import org.astermail.messages.sms.util.calling_codes_prefixing
import org.astermail.messages.sms.util.country_calling_code
import org.astermail.messages.sms.util.normalize_address
import org.astermail.messages.sms.util.to_e164
import java.util.Locale

object BlockPatterns {
    const val min_pattern_digits = 2
    const val max_pattern_length = 20

    fun clean(raw: String): String? {
        val trimmed = raw.trim()
        if (trimmed.isEmpty() || trimmed.length > max_pattern_length) return null
        if (trimmed.any { it.isLetter() }) {
            val lowered = name_key(trimmed)
            return lowered.takeIf { it.length >= min_pattern_digits }
        }
        val sb = StringBuilder()
        trimmed.forEachIndexed { index, c ->
            if (c.isDigit()) sb.append(ascii_digit(c)) else if (c == '+' && index == 0) sb.append(c)
        }
        val value = sb.toString()
        return value.takeIf { it.count { c -> c.isDigit() } >= min_pattern_digits }
    }

    fun matches(pattern: String, address: String, country_iso: String = ""): Boolean {
        val clean_pattern = clean(pattern) ?: return false
        val normalized = normalize_address(address)
        if (normalized.isEmpty()) return false
        if (clean_pattern.any { it.isLetter() }) {
            return name_key(normalized).startsWith(clean_pattern)
        }
        if (normalized.any { it.isLetter() }) return false
        if (normalized.startsWith(clean_pattern)) return true
        val pattern_digits = clean_pattern.removePrefix("+")
        val address_digits = normalized.removePrefix("+")
        if (clean_pattern.startsWith("+")) {
            if (normalized.startsWith("+")) return address_digits.startsWith(pattern_digits)
            val international = country_iso.takeIf { it.isNotBlank() }?.let { to_e164(normalized, it) } ?: return false
            return international.removePrefix("+").startsWith(pattern_digits)
        }
        if (normalized.startsWith("+")) return national_pattern_matches(pattern_digits, address_digits, country_iso)
        return address_digits.startsWith(pattern_digits)
    }

    private fun name_key(text: String): String =
        text.lowercase(Locale.ROOT).filter { it.isLetterOrDigit() || it == '.' || it == '-' || it == '_' || it == '@' }

    fun matches_any(patterns: Collection<String>, address: String, country_iso: String = ""): Boolean =
        patterns.any { matches(it, address, country_iso) }

    private fun national_pattern_matches(pattern: String, address: String, country_iso: String): Boolean {
        val home = country_iso.takeIf { it.isNotBlank() }?.let { country_calling_code(it) }
        val codes = if (home != null) listOf(home) else calling_codes_prefixing(address)
        return codes.any { code ->
            if (!address.startsWith(code)) return@any false
            if (pattern.startsWith(code) && pattern.length >= code.length + min_pattern_digits && address.startsWith(pattern)) return@any true
            val national = address.drop(code.length)
            val form = when {
                !pattern.startsWith("0") -> pattern
                calling_code_uses_trunk_zero(code) && pattern.length > min_pattern_digits -> pattern.drop(1)
                else -> return@any false
            }
            national.startsWith(form)
        }
    }
}
