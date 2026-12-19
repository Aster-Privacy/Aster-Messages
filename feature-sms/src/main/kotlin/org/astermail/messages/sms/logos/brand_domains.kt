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

private val domain_pattern = Regex(
    """(?i)(?<![@\w.-])(https?://)?(www\.)?((?:[a-z0-9](?:[a-z0-9-]{0,61}[a-z0-9])?\.)+[a-z]{2,24})(?![\w@-])""",
)

private val common_tlds = setOf(
    "com", "net", "org", "io", "co", "app", "us", "uk", "ca", "de", "fr", "au", "in", "jp", "nl", "es",
    "it", "se", "no", "dk", "fi", "ie", "nz", "br", "mx", "ch", "at", "be", "pl", "gov", "edu", "bank",
    "info", "biz", "ai", "dev", "shop", "store", "health", "insurance", "delivery", "travel",
)

private val sender_brand_tlds = setOf(
    "com", "net", "org", "gov", "edu", "bank", "uk", "ca", "de", "fr", "au", "in", "jp", "nl", "es",
    "it", "se", "no", "dk", "fi", "ie", "nz", "br", "mx", "ch", "at", "be", "pl", "za", "sg", "hk", "kr",
)

private const val max_domain_scan_chars = 4096

private val multi_part_suffixes = setOf(
    "co.uk", "org.uk", "ac.uk", "gov.uk", "com.au", "net.au", "org.au", "co.nz", "co.jp", "co.in",
    "com.br", "com.mx", "co.za", "com.sg", "com.hk", "com.tr", "co.kr",
)

private val link_shorteners = setOf(
    "bit.ly", "t.co", "tinyurl.com", "goo.gl", "ow.ly", "is.gd", "buff.ly", "rebrand.ly", "cutt.ly",
    "shorturl.at", "tiny.cc", "lnkd.in", "rb.gy", "t.ly", "s.id", "bl.ink", "short.io", "spr.ly",
    "qrco.de", "linktr.ee", "g.co", "aka.ms", "amzn.to", "fb.me", "youtu.be", "wa.me", "trib.al",
    "smsurl.co", "txt.so", "urlgeni.us", "surl.li", "shorturl.com", "lnk.to", "app.link", "page.link",
)

fun registrable_domain(host: String): String? {
    val labels = host.lowercase().trimEnd('.').split('.').filter { it.isNotEmpty() }
    if (labels.size < 2) return null
    val last_two = labels.takeLast(2).joinToString(".")
    val domain = if (labels.size >= 3 && last_two in multi_part_suffixes) labels.takeLast(3).joinToString(".") else last_two
    val name = domain.substringBefore('.')
    if (name.all { it.isDigit() }) return null
    return domain
}

private const val max_domain_token_chars = 300

private val domain_token_break = Regex("\\s+")

private fun domain_candidates(text: String): Sequence<MatchResult> =
    text.split(domain_token_break).asSequence()
        .filter { it.length in 4..max_domain_token_chars && it.contains('.') }
        .flatMap { token ->
            try {
                domain_pattern.findAll(token).toList()
            } catch (e: StackOverflowError) {
                emptyList()
            }
        }

fun extract_domains(text: String): List<String> {
    val out = LinkedHashSet<String>()
    val bounded = if (text.length > max_domain_scan_chars) text.substring(0, max_domain_scan_chars) else text
    domain_candidates(bounded).forEach { match ->
        val explicit = match.groupValues[1].isNotEmpty() || match.groupValues[2].isNotEmpty()
        val host = match.groupValues[3].lowercase()
        val tld = host.substringAfterLast('.')
        if (!explicit && tld !in common_tlds) return@forEach
        if (host in link_shorteners) return@forEach
        val domain = registrable_domain(host) ?: return@forEach
        if (domain in link_shorteners) return@forEach
        out.add(domain)
    }
    return out.toList()
}

fun pick_brand_domain(bodies_newest_first: List<String>): String? {
    val counts = LinkedHashMap<String, Int>()
    bodies_newest_first.forEach { body ->
        extract_domains(body).forEach { counts[it] = (counts[it] ?: 0) + 1 }
    }
    return counts.entries.maxByOrNull { it.value }?.key
}

private const val min_sender_match_chars = 3

private val sender_word_break = Regex("[^\\p{L}\\p{N}]+")

fun sender_matches_domain(sender: String, domain: String): Boolean {
    val words = sender.lowercase().split(sender_word_break).filter { it.isNotEmpty() }
    val label = domain.substringBefore('.').lowercase().filter { it.isLetterOrDigit() }
    if (label.length < min_sender_match_chars) return false
    if (domain.substringAfterLast('.').lowercase() !in sender_brand_tlds) return false
    for (start in words.indices) {
        val joined = StringBuilder()
        for (end in start until words.size) {
            joined.append(words[end])
            if (joined.length >= label.length) break
        }
        if (joined.toString() == label) return true
    }
    return false
}

fun pick_sender_brand_domain(sender: String, bodies_newest_first: List<String>): String? {
    if (sender.none { it.isLetter() }) return null
    val counts = LinkedHashMap<String, Int>()
    bodies_newest_first.forEach { body ->
        extract_domains(body).filter { sender_matches_domain(sender, it) }.forEach { counts[it] = (counts[it] ?: 0) + 1 }
    }
    return counts.entries.maxByOrNull { it.value }?.key
}
