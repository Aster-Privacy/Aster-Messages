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

object OtpDetector {
    private const val max_cue_gap = 32
    private const val max_body_length = 2048
    private const val context_window = 256
    private const val suffix_window = 64

    private val latin_keywords = listOf(
        "codes?",
        "otp",
        "passcode",
        "passwords?",
        "passwort",
        "pin",
        "one[- ]?time",
        "verif[a-zçãáàéèíóòú]*",
        "2fa",
        "mfa",
        "two[- ]?factor",
        "2-step",
        "auth(?:entication|orization)?",
        "token",
        "bestätigungscode",
        "sicherheitscode",
        "verifizierungscode",
        "anmeldecode",
        "verificatiecode",
        "beveiligingscode",
        "inlogcode",
        "codice",
        "c[oó]digos?",
        "kod(?:u|e|en|unuz|enya)?",
        "koodi",
        "vahvistuskoodi",
        "mot de passe",
        "mã xác minh",
        "mã xác thực",
    )

    private val other_keywords = listOf(
        "验证码",
        "驗證碼",
        "校验码",
        "校驗碼",
        "动态码",
        "動態碼",
        "认证码",
        "認證碼",
        "確認碼",
        "認証コード",
        "確認コード",
        "認証番号",
        "ワンタイムパスワード",
        """인증\s?번호""",
        """인증\s?코드""",
        """보안\s?코드""",
        """승인\s?번호""",
        "(?<![а-яё])код(?:а|ом|у)?(?![а-яё])",
        "(?<![а-яё])парол(?:ь|я|ем)(?![а-яё])",
        "κωδικ[οό]ς?",
        "קוד",
        "رمز التحقق",
        "رمز التفعيل",
        "كود",
        "کد",
        "รหัส",
    )

    private val cue = Regex(
        "(?<![A-Za-z])(?:" + latin_keywords.joinToString("|") + ")(?![A-Za-z])|" + other_keywords.joinToString("|"),
        RegexOption.IGNORE_CASE,
    )

    private val non_otp_cue_context = Regex(
        """(?<![A-Za-z])(?:promo(?:tion(?:al)?)?|coupon|discount|voucher|referral|gift(?:\s?card)?|offer|invite|invitation|reward|postal|zip|area|country|dialing|bar|qr|error|track(?:ing)?|product|colou?r|swift|sort|ifsc|routing|branch|tax)\s*$""",
        RegexOption.IGNORE_CASE,
    )

    private val prefixed = Regex("""(?<![A-Za-z0-9])[A-Z]{1,3}-([0-9]{4,8})(?![A-Za-z0-9\-])(?![.,][0-9])""")

    private val grouped = Regex(
        """(?<![A-Za-z0-9€£¥₹+#/.,_\$\-])(?<![0-9] )(?:[0-9]{3}[ \-][0-9]{3}|[0-9]{4}[ \-][0-9]{4})(?![A-Za-z0-9/_\-])(?![.,:][0-9])(?! [0-9])""",
    )

    private val plain = Regex(
        """(?<![A-Za-z0-9€£¥₹+#/.,_\$\-])(?<![0-9] )(?<![0-9]:)[0-9]{4,10}(?![A-Za-z0-9/_\-])(?![.,:][0-9])(?!%)""",
    )

    private val alnum_after_cue = Regex(
        """^(?:\s*(?:is|es|est|ist|lautet|é|:|=|-|：))?\s*([A-Za-z0-9]{4,10})(?![A-Za-z0-9])""",
        RegexOption.IGNORE_CASE,
    )

    private val excluded_prefix = Regex(
        """(?:(?<![A-Za-z])(?:orders?|tracking|track|shipment|parcel|package|consignment|awb|ref|reference|invoice|receipt|acct|account|a/c|card|ending(?:\s+(?:in|with))?|ticket|booking|reservation|pnr|flight|id|txn|transaction|amount|balance|total|fee|paid|pay|payment|rs|inr|usd|eur|gbp|cad|aud|aed|sar|rp|php|mxn|brl|phone|mobile|tel|call(?:\s+us)?|contact(?:\s+us)?|dial|whatsapp|fax|room|flat|suite|unit|zip|postcode|extension|ext|(?:sent|send|texted|delivered)\s+to|no\.|nr\.?|nº)(?:\s+(?:is|of|was|at|on|to|no\.?|nr\.?|number|#)){0,2}\s*[#:.\-]?\s*|(?:r\$|\$|€|£|¥|₹)\s*)$""",
        RegexOption.IGNORE_CASE,
    )

    private val excluded_suffix = Regex(
        """^\s*(?:%|usd|eur|gbp|inr|rs\.?|dollars?|euros?|rupees?|pounds?|yen|points?|pts|miles?|km|kg|lbs?|mb|gb|kb|steps|calories|followers|views|likes)(?![A-Za-z])""",
        RegexOption.IGNORE_CASE,
    )

    private val sentence_break = Regex("""[.!?](?:\s|$)|[。！？\n]""")

    private val year_like = Regex("^(19|20)[0-9]{2}$")

    private val whitespace_run = Regex("""\s+""")

    private class Candidate(val value: String, val start: Int, val end: Int, val checked: Boolean, val bonus: Int)

    fun detect(input: String): String? {
        if (input.isBlank()) return null
        val body = bounded(input)
        if (body.isBlank()) return null
        val cues = cue_ranges(body)
        if (cues.isEmpty()) return null
        var best: Candidate? = null
        var best_score = Int.MIN_VALUE
        for (candidate in collect_candidates(body, cues).sortedBy { it.start }) {
            val score = score(body, cues, candidate) ?: continue
            if (score > best_score) {
                best = candidate
                best_score = score
            }
        }
        return best?.value
    }

    fun is_otp(body: String): Boolean = detect(body) != null

    private fun cue_ranges(body: String): List<IntRange> =
        cue.findAll(body)
            .map { it.range }
            .filterNot { range -> non_otp_cue_context.containsMatchIn(context_before(body, range.first)) }
            .toList()

    private fun collect_candidates(body: String, cues: List<IntRange>): List<Candidate> {
        val found = mutableListOf<Candidate>()
        val taken = BooleanArray(body.length)
        prefixed.findAll(body).forEach { match ->
            add_if_free(found, taken, Candidate(match.groupValues[1], match.range.first, match.range.last + 1, checked = true, bonus = 1))
        }
        grouped.findAll(body).forEach { match ->
            add_if_free(found, taken, Candidate(match.value.filter { it in '0'..'9' }, match.range.first, match.range.last + 1, checked = true, bonus = 0))
        }
        plain.findAll(body).forEach { match ->
            add_if_free(found, taken, Candidate(match.value, match.range.first, match.range.last + 1, checked = true, bonus = 0))
        }
        cues.forEach { range ->
            val offset = range.last + 1
            val matcher = alnum_after_cue.toPattern().matcher(body)
                .region(offset, minOf(body.length, offset + context_window))
                .useTransparentBounds(true)
            if (!matcher.lookingAt() || matcher.start(1) < 0) return@forEach
            val value = matcher.group(1) ?: return@forEach
            if (value.none { it in '0'..'9' } || value.none { it in 'A'..'Z' } || value.any { it in 'a'..'z' }) return@forEach
            add_if_free(found, taken, Candidate(value, matcher.start(1), matcher.end(1), checked = false, bonus = 1))
        }
        return found
    }

    private fun add_if_free(found: MutableList<Candidate>, taken: BooleanArray, candidate: Candidate) {
        for (index in candidate.start until candidate.end) {
            if (taken[index]) return
        }
        for (index in candidate.start until candidate.end) taken[index] = true
        found.add(candidate)
    }

    private fun score(body: String, cues: List<IntRange>, candidate: Candidate): Int? {
        val value = candidate.value
        if (value.length == 4 && year_like.matches(value)) return null
        if (candidate.checked) {
            if (excluded_prefix.containsMatchIn(context_before(body, candidate.start))) return null
            if (has_excluded_suffix(body, candidate.end)) return null
        }
        val before = cue_before(body, cues, candidate.start)
        val after = cue_after(body, cues, candidate.end)
        if (!before && !after && value.length !in 6..8) return null
        val proximity = when {
            before -> 4
            after -> 3
            else -> 0
        }
        val length = when (value.length) {
            in 6..8 -> 2
            in 4..5 -> 1
            else -> 0
        }
        return proximity + length + candidate.bonus
    }

    private fun bounded(body: String): String {
        if (body.length <= max_body_length) return body
        var cut = max_body_length
        while (cut > 0 && body[cut - 1].isLetterOrDigit() && body[cut].isLetterOrDigit()) cut--
        return body.substring(0, cut)
    }

    private fun context_before(body: String, end: Int): String {
        var stop = end
        while (stop > 0 && body[stop - 1].isWhitespace()) stop--
        var start = maxOf(0, stop - context_window)
        while (start in 1 until stop && body[start - 1].isLetter() && body[start].isLetter()) start++
        val window = whitespace_run.replace(body.substring(start, stop), " ")
        return if (stop < end) "$window " else window
    }

    private fun has_excluded_suffix(body: String, end: Int): Boolean {
        var start = end
        while (start < body.length && body[start].isWhitespace()) start++
        return excluded_suffix.toPattern().matcher(body)
            .region(start, minOf(body.length, start + suffix_window))
            .useTransparentBounds(true)
            .lookingAt()
    }

    private fun first_index(cues: List<IntRange>, predicate: (IntRange) -> Boolean): Int {
        var low = 0
        var high = cues.size
        while (low < high) {
            val mid = (low + high) ushr 1
            if (predicate(cues[mid])) high = mid else low = mid + 1
        }
        return low
    }

    private fun cue_before(body: String, cues: List<IntRange>, start: Int): Boolean {
        var index = first_index(cues) { it.last >= start - max_cue_gap - 1 }
        while (index < cues.size && cues[index].last < start) {
            if (gap_is_close(body, cues[index].last + 1, start)) return true
            index++
        }
        return false
    }

    private fun cue_after(body: String, cues: List<IntRange>, end: Int): Boolean {
        var index = first_index(cues) { it.first >= end }
        while (index < cues.size && cues[index].first - end <= max_cue_gap) {
            if (gap_is_close(body, end, cues[index].first)) return true
            index++
        }
        return false
    }

    private fun gap_is_close(body: String, from: Int, to: Int): Boolean {
        if (to - from > max_cue_gap) return false
        return !sentence_break.containsMatchIn(body.substring(from, to))
    }
}
