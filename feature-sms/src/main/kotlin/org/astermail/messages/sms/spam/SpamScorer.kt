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

import androidx.compose.runtime.Immutable
import org.astermail.messages.sms.util.OtpDetector
import org.astermail.messages.sms.util.normalize_address
import java.text.Normalizer
import java.util.Locale

enum class spam_reason {
    unknown_sender,
    email_sender,
    shortened_link,
    risky_link,
    link_from_unknown,
    scam_phrase,
    sender_id_with_link,
    marked_spam,
}

@Immutable
data class spam_input(
    val address: String,
    val body: String,
    val is_known_contact: Boolean = false,
    val has_outgoing: Boolean = false,
    val marked_not_spam: Boolean = false,
    val marked_spam: Boolean = false,
)

@Immutable
data class spam_verdict(
    val score: Int,
    val reasons: List<spam_reason>,
) {
    val is_spam: Boolean get() = score >= SpamScorer.spam_threshold

    companion object {
        val clean = spam_verdict(0, emptyList())
    }
}

object SpamScorer {
    const val spam_threshold = 4
    private const val weight_unknown = 1
    private const val weight_email = 1
    private const val weight_shortener = 2
    private const val weight_risky_link = 1
    private const val weight_link = 1
    private const val weight_phrase = 2
    private const val max_phrase_weight = 4
    private const val weight_sender_id_link = 1
    private const val trusted_short_code_bonus = 1
    private const val marked_spam_score = 100
    private const val max_scan_chars = 4096

    private val link_pattern = Regex(
        "(?i)(?<![a-z0-9-])(?<![a-z0-9]\\.)(?:https?://)?(?:www\\.)?((?:[a-z0-9](?:[a-z0-9-]{0,61}[a-z0-9])?\\.){1,127}[a-z]{2,24})(?::\\d{1,5})?(?:[/?#][^\\s]{0,2048})?",
    )

    private val shortener_hosts = setOf(
        "bit.ly", "bitly.com", "tinyurl.com", "t.co", "goo.gl", "is.gd", "ow.ly", "rb.gy", "cutt.ly",
        "shorturl.at", "tiny.cc", "rebrand.ly", "buff.ly", "t.ly", "s.id", "bit.do", "v.gd", "shorte.st",
        "adf.ly", "tr.im", "qr.ae", "lnkd.in", "trib.al", "soo.gd", "clck.ru", "u.to", "x.co", "short.io",
        "tiny.one", "urlz.fr", "rebrandly.com", "bl.ink", "kutt.it", "2u.pw", "zpr.io", "1url.com",
    )

    private val risky_tlds = setOf(
        "top", "xyz", "icu", "click", "live", "buzz", "cyou", "rest", "cfd", "sbs", "bond", "zip", "mov",
        "gq", "ml", "cf", "tk", "ga", "work", "shop", "vip", "support", "info", "online", "site", "fun",
    )

    private val scam_phrases = listOf(
        "your package",
        "parcel",
        "delivery attempt",
        "redelivery",
        "unable to deliver",
        "could not be delivered",
        "update your address",
        "customs fee",
        "unpaid toll",
        "toll balance",
        "outstanding toll",
        "final notice",
        "final reminder",
        "account has been suspended",
        "account has been locked",
        "account is locked",
        "account will be suspended",
        "unusual activity",
        "suspicious activity",
        "unauthorized transaction",
        "verify your account",
        "verify your identity",
        "confirm your identity",
        "confirm your details",
        "update your payment",
        "payment failed",
        "claim your",
        "you have won",
        "you've won",
        "you are a winner",
        "congratulations you",
        "gift card",
        "free gift",
        "act now",
        "limited time",
        "click the link",
        "click here",
        "tap the link",
        "click below",
        "refund is pending",
        "tax refund",
        "irs",
        "student loan forgiveness",
        "loan approved",
        "pre-approved",
        "crypto",
        "bitcoin",
        "investment opportunity",
        "guaranteed return",
        "work from home",
        "earn \$",
        "daily income",
        "remote job offer",
        "part-time job",
        "recruiter",
        "whatsapp me",
        "telegram me",
        "add me on whatsapp",
        "reply y to",
        "reply yes to",
        "your subscription has expired",
        "your apple id",
        "your amazon account",
        "your netflix",
        "suspended due to",
    )

    fun score(input: spam_input): spam_verdict {
        if (input.marked_spam) return spam_verdict(marked_spam_score, listOf(spam_reason.marked_spam))
        if (input.marked_not_spam || input.is_known_contact || input.has_outgoing) return spam_verdict.clean
        val body = input.body.take(max_scan_chars)
        val hosts = link_hosts(body)
        if (hosts.isEmpty() && OtpDetector.is_otp(body)) return spam_verdict.clean
        val address = normalize_address(input.address)
        val folded = fold(body)
        val reasons = ArrayList<spam_reason>()
        var score = 0

        val email_sender = address.contains('@')
        val sender_id = !email_sender && address.any { it.isLetter() }
        val numeric_short_code = !email_sender && !sender_id && address.count { it.isDigit() } in 3..6

        score += weight_unknown
        reasons.add(spam_reason.unknown_sender)

        if (email_sender) {
            score += weight_email
            reasons.add(spam_reason.email_sender)
        }

        if (hosts.isNotEmpty()) {
            score += weight_link
            reasons.add(spam_reason.link_from_unknown)
            if (hosts.any { is_shortener(it) }) {
                score += weight_shortener
                reasons.add(spam_reason.shortened_link)
            }
            if (hosts.any { is_risky_host(it) }) {
                score += weight_risky_link
                reasons.add(spam_reason.risky_link)
            }
            if (sender_id) {
                score += weight_sender_id_link
                reasons.add(spam_reason.sender_id_with_link)
            }
        }

        val phrase_hits = scam_phrases.count { contains_phrase(folded, it) }
        if (phrase_hits > 0) {
            score += (phrase_hits * weight_phrase).coerceAtMost(max_phrase_weight)
            reasons.add(spam_reason.scam_phrase)
        }

        if (numeric_short_code && hosts.none { is_shortener(it) || is_risky_host(it) }) {
            score -= trusted_short_code_bonus
        }

        return spam_verdict(score.coerceAtLeast(0), reasons)
    }

    fun is_plain_code(body: String): Boolean {
        val scanned = body.take(max_scan_chars)
        return link_hosts(scanned).isEmpty() && OtpDetector.is_otp(scanned)
    }

    fun link_hosts(body: String): List<String> {
        if (body.isBlank()) return emptyList()
        val scanned = if (body.length > max_scan_chars) body.take(max_scan_chars) else body
        val out = ArrayList<String>()
        link_pattern.findAll(scanned).forEach { match ->
            val host = match.groupValues[1].lowercase(Locale.ROOT).trimEnd('.')
            val tld = host.substringAfterLast('.', "")
            if (tld.length < 2 || tld.all { it.isDigit() }) return@forEach
            val start = match.range.first
            if (start > 0 && scanned[start - 1] == '@') return@forEach
            if (!match.value.contains("://") && !match.value.contains('/') && tld !in known_bare_tlds && tld !in risky_tlds) return@forEach
            out.add(host)
        }
        return out
    }

    fun is_shortener(host: String): Boolean {
        val clean = host.lowercase(Locale.ROOT).removePrefix("www.")
        return clean in shortener_hosts
    }

    fun is_risky_host(host: String): Boolean {
        val tld = host.lowercase(Locale.ROOT).substringAfterLast('.', "")
        return tld in risky_tlds
    }

    private val known_bare_tlds = setOf(
        "com", "net", "org", "io", "co", "us", "uk", "ca", "de", "fr", "es", "it", "nl", "au", "in", "ly", "gl", "gd", "cc", "me", "app", "ai",
    )

    private fun contains_phrase(folded: String, phrase: String): Boolean {
        var index = folded.indexOf(phrase)
        while (index >= 0) {
            val before_ok = index == 0 || !folded[index - 1].isLetterOrDigit()
            val end = index + phrase.length
            val after_ok = end >= folded.length || !folded[end].isLetterOrDigit() || !phrase.last().isLetterOrDigit()
            if (before_ok && after_ok) return true
            index = folded.indexOf(phrase, index + 1)
        }
        return false
    }

    private fun fold(value: String): String {
        val decomposed = Normalizer.normalize(value, Normalizer.Form.NFKD)
        val sb = StringBuilder(decomposed.length)
        var last_space = false
        decomposed.forEach { c ->
            val type = Character.getType(c)
            if (type == Character.NON_SPACING_MARK.toInt() || type == Character.FORMAT.toInt()) return@forEach
            val mapped = when (c) {
                '’', '‘', '`' -> '\''
                else -> c
            }
            if (mapped.isWhitespace()) {
                if (!last_space) sb.append(' ')
                last_space = true
            } else {
                sb.append(mapped.lowercaseChar())
                last_space = false
            }
        }
        return sb.toString().trim()
    }
}
