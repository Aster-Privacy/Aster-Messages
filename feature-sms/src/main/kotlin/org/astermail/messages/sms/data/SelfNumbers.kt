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

import org.astermail.messages.sms.util.comparison_key
import org.astermail.messages.sms.util.normalize_address

object SelfNumbers {
    private const val address_token = "insert-address-token"
    private const val min_digits = 7
    private const val min_distinct_senders = 2
    private const val max_age_ms = 10L * 60L * 1000L

    fun is_fresh(age_ms: Long): Boolean = age_ms in 0 until max_age_ms

    fun sims_complete(active: Int, reporting: Int, any_number: Boolean): Boolean =
        if (active <= 1) any_number else reporting == active

    fun infer(
        messages: List<RcsAddrMessage>,
        trust_inbox: Boolean = true,
        is_contact: (String) -> Boolean = { false },
    ): Set<String> {
        val out = LinkedHashSet<String>()
        messages.forEach { message ->
            if (!message.outgoing) return@forEach
            message.addresses
                .filter { it.type == RcsAddresses.type_from && is_usable(it.address) }
                .forEach { out.add(normalize_address(it.address)) }
        }
        if (!trust_inbox) return out
        val known = out.mapTo(HashSet()) { comparison_key(it) }
        inbox_self_candidates(messages, require_no_cc = true).forEach { (key, address) ->
            if (is_contact(address) && !is_always_addressed(messages, key)) return@forEach
            if (known.add(key)) out.add(address)
        }
        return out
    }

    private fun is_always_addressed(messages: List<RcsAddrMessage>, key: String): Boolean =
        messages.filter { !it.outgoing }.all { message ->
            val recipients = message.addresses
                .filter { it.type == RcsAddresses.type_to || it.type == RcsAddresses.type_cc }
                .mapNotNull { key_of(it.address) }
            recipients.isEmpty() || key in recipients
        }

    fun inbox_self_candidates(messages: List<RcsAddrMessage>, require_no_cc: Boolean): Map<String, String> {
        val senders = HashSet<String>()
        val sent_to = HashSet<String>()
        val candidates = LinkedHashMap<String, String>()
        val candidate_senders = HashMap<String, MutableSet<String>>()
        messages.forEach { message ->
            if (message.outgoing) {
                message.addresses
                    .filter { it.type == RcsAddresses.type_to || it.type == RcsAddresses.type_cc }
                    .forEach { row -> key_of(row.address)?.let(sent_to::add) }
                return@forEach
            }
            val from_keys = message.addresses.filter { it.type == RcsAddresses.type_from }.mapNotNull { key_of(it.address) }
            senders.addAll(from_keys)
            val to = message.addresses.filter { it.type == RcsAddresses.type_to && is_usable(it.address) }
            val cc = message.addresses.count { it.type == RcsAddresses.type_cc }
            if (to.size != 1 || (require_no_cc && cc > 0) || from_keys.size != 1) return@forEach
            val key = key_of(to[0].address) ?: return@forEach
            candidates.putIfAbsent(key, normalize_address(to[0].address))
            candidate_senders.getOrPut(key) { HashSet() }.add(from_keys[0])
        }
        val out = LinkedHashMap<String, String>()
        candidates.forEach { (key, address) ->
            val distinct = candidate_senders[key]?.size ?: 0
            if (distinct >= min_distinct_senders && key !in senders && key !in sent_to) out[key] = address
        }
        return out
    }

    private fun key_of(address: String): String? {
        val trimmed = address.trim()
        if (trimmed.isEmpty() || trimmed.equals(address_token, ignoreCase = true)) return null
        return comparison_key(trimmed).takeIf { it.isNotEmpty() }
    }

    fun is_usable(address: String): Boolean {
        val trimmed = address.trim()
        if (trimmed.isEmpty() || trimmed.equals(address_token, ignoreCase = true)) return false
        val normalized = normalize_address(trimmed)
        if (normalized.any { it.isLetter() }) return false
        return normalized.count { it.isDigit() } >= min_digits
    }

    fun merge(primary: Collection<String>, inferred: Collection<String>): Set<String> {
        val out = LinkedHashSet<String>()
        primary.forEach { number -> normalize_address(number).takeIf { it.isNotEmpty() }?.let(out::add) }
        inferred.forEach { number -> normalize_address(number).takeIf { it.isNotEmpty() }?.let(out::add) }
        return out
    }
}
