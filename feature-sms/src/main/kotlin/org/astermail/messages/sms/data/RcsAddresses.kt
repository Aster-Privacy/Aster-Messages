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

package org.astermail.messages.sms.data

import java.nio.ByteBuffer
import java.nio.charset.CharacterCodingException
import java.nio.charset.CodingErrorAction
import org.astermail.messages.sms.mms.MmsText
import org.astermail.messages.sms.util.comparison_key

class RcsAddrRow(val address: String, val type: Int)

class RcsAddrMessage(val outgoing: Boolean, val addresses: List<RcsAddrRow>)

object RcsAddresses {
    const val type_from = 137
    const val type_to = 151
    const val type_cc = 130
    private const val group_domain = "@rcs.google.com"
    private const val bot_domain = "@bot.rcs.google.com"
    private const val base32_alphabet = "abcdefghijklmnopqrstuvwxyz234567"
    private const val max_name_length = 80

    fun is_rcs_group(address: String): Boolean = address.trim().endsWith(group_domain, ignoreCase = true)

    fun is_rcs_bot(address: String): Boolean = address.trim().endsWith(bot_domain, ignoreCase = true)

    fun is_rcs(address: String): Boolean = is_rcs_group(address) || is_rcs_bot(address)

    fun base32_decode(input: String): ByteArray? {
        val clean = input.trim().trimEnd('=').lowercase()
        if (clean.isEmpty()) return null
        val out = java.io.ByteArrayOutputStream(clean.length * 5 / 8)
        var buffer = 0
        var bits = 0
        clean.forEach { c ->
            val value = base32_alphabet.indexOf(c)
            if (value < 0) return null
            buffer = (buffer shl 5) or value
            bits += 5
            if (bits >= 8) {
                bits -= 8
                out.write((buffer shr bits) and 0xFF)
            }
            buffer = buffer and ((1 shl bits) - 1)
        }
        return out.toByteArray()
    }

    fun bot_display_name(address: String): String? {
        if (!is_rcs_bot(address)) return null
        val local = address.trim().substringBefore('@')
        val bytes = base32_decode(local) ?: return null
        val decoded = try {
            Charsets.UTF_8.newDecoder()
                .onMalformedInput(CodingErrorAction.REPORT)
                .onUnmappableCharacter(CodingErrorAction.REPORT)
                .decode(ByteBuffer.wrap(bytes))
                .toString()
        } catch (e: CharacterCodingException) {
            return null
        }
        val segments = decoded.split(';')
        if (segments.size < 2) return null
        val name = MmsText.clean_text(segments[1].trim('_', ' ')).replace('\n', ' ')
        if (name.isEmpty()) return null
        return if (name.length > max_name_length) name.take(max_name_length).trimEnd() else name
    }

    fun group_members(messages: List<RcsAddrMessage>, self_numbers: Collection<String>): List<String> {
        val self_keys = HashSet<String>()
        self_numbers.forEach { number -> comparison_key(number).takeIf { it.isNotEmpty() }?.let(self_keys::add) }
        messages.forEach { message ->
            if (message.outgoing) {
                message.addresses.filter { it.type == type_from }.forEach { row -> usable_key(row.address)?.let(self_keys::add) }
            }
        }
        self_keys.addAll(SelfNumbers.inbox_self_candidates(messages, require_no_cc = false).keys)
        val seen = HashSet<String>()
        val members = ArrayList<String>()
        messages.forEach { message ->
            if (!message.outgoing && !has_real_sender(message)) return@forEach
            message.addresses.forEach { row ->
                if (row.type != type_from && row.type != type_to && row.type != type_cc) return@forEach
                val key = usable_key(row.address) ?: return@forEach
                if (key in self_keys || !seen.add(key)) return@forEach
                members.add(row.address.trim())
            }
        }
        return members
    }

    private fun has_real_sender(message: RcsAddrMessage): Boolean =
        message.addresses.any { it.type == type_from && usable_key(it.address) != null }

    private fun usable_key(address: String): String? {
        val trimmed = address.trim()
        if (trimmed.isEmpty() || is_rcs(trimmed) || trimmed == "insert-address-token") return null
        return comparison_key(trimmed).takeIf { it.isNotEmpty() }
    }
}
