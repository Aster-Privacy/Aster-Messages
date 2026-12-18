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

import java.net.URLEncoder
import java.util.Locale

enum class Carrier {
    ups,
    fedex,
    usps,
    dhl,
    dhl_ecommerce,
    amazon,
    ontrac,
    lasership,
    canada_post,
    royal_mail,
    purolator,
    australia_post,
    other_upu,
}

data class TrackingMatch(val range: IntRange, val number: String, val carrier: Carrier, val url: String)

private const val min_text_length = 10
private const val max_window_tokens = 8
private const val max_candidate_length = 34
private const val min_spaced_digits = 12
private const val phone_lead_window = 32
private const val max_text_length = 8192
private const val max_excluded_run = 256
private const val word_start = "(?<![\\p{L}\\p{N}])"
private const val word_end = "(?![\\p{L}\\p{N}])"

private val token_regex = Regex("[A-Za-z0-9]+")
private val non_space_run_regex = Regex("\\S+")
private val excluded_span_regex = Regex(
    "(?:https?://|www\\.)\\S+|[A-Za-z0-9.-]+\\.[A-Za-z]{2,}/\\S*|[^\\s@]+@[^\\s@]+\\.[^\\s@]+",
    RegexOption.IGNORE_CASE,
)
private val keyword_regex = Regex(
    word_start +
        "(?:track(?:ing|ed)?|trk|ship|shipp(?:ed|ing)|shipments?|packages?|parcels?|deliver(?:y|ed|ies|ing)?|courier|carrier|" +
        "waybill|awb|consignment|dispatched|in\\s+transit|envío|envio|paquete|seguimiento|colis|suivi|livraison|sendung|paket|" +
        "lieferung|spedizione|pacco|consegna|encomenda|rastreamento|entrega)" +
        word_end,
    RegexOption.IGNORE_CASE,
)
private val carrier_mentions: List<Pair<Carrier, Regex>> = listOf(
    Carrier.ups to Regex(word_start + "(?:UPS|(?i:united\\s+parcel\\s+service))" + word_end),
    Carrier.fedex to Regex(word_start + "fed\\s?ex" + word_end, RegexOption.IGNORE_CASE),
    Carrier.usps to Regex(word_start + "(?:usps|u\\.?s\\.?\\s+postal\\s+service|united\\s+states\\s+postal\\s+service)" + word_end, RegexOption.IGNORE_CASE),
    Carrier.dhl to Regex(word_start + "dhl" + word_end, RegexOption.IGNORE_CASE),
    Carrier.amazon to Regex(word_start + "amazon" + word_end, RegexOption.IGNORE_CASE),
    Carrier.ontrac to Regex(word_start + "on\\s?trac" + word_end, RegexOption.IGNORE_CASE),
    Carrier.lasership to Regex(word_start + "laser\\s?ship" + word_end, RegexOption.IGNORE_CASE),
    Carrier.canada_post to Regex(word_start + "(?:canada\\s+post|postes\\s+canada)" + word_end, RegexOption.IGNORE_CASE),
    Carrier.royal_mail to Regex(word_start + "(?:royal\\s+mail|parcelforce)" + word_end, RegexOption.IGNORE_CASE),
    Carrier.purolator to Regex(word_start + "purolator" + word_end, RegexOption.IGNORE_CASE),
    Carrier.australia_post to Regex(word_start + "(?:australia\\s+post|auspost)" + word_end, RegexOption.IGNORE_CASE),
)
private val phone_lead_regex = Regex(
    "(?<![\\p{L}])(?:call|phone|tel|text|sms|whatsapp|fax|dial|mobile|cell|hotline)(?![\\p{L}])" +
        "[^\\p{L}\\p{N}]*(?:(?:us|me|them|at|on)[^\\p{L}\\p{N}]+){0,2}$",
    RegexOption.IGNORE_CASE,
)
private val toll_free_regex = Regex("1?8(?:00|33|44|55|66|77|88)[2-9][0-9]{6}")

private val ups_regex = Regex("1Z[0-9A-Z]{15}[0-9]")
private val amazon_regex = Regex("TB[ACM][0-9]{12}")
private val s10_regex = Regex("[A-Z]{2}[0-9]{9}[A-Z]{2}")
private val lasership_prefixed_regex = Regex("1LS7[12][0-9]{10}|1LSCX[0-9A-Z]{10}")
private val dhl_ecommerce_regex = Regex("GM[0-9]{16,22}")
private val ups_waybill_regex = Regex("[AHJKTV][0-9]{10}")
private val amazon_international_regex = Regex("[AFC][0-9]{10}")
private val ontrac_regex = Regex("[CD][0-9]{14}")
private val lasership_regex = Regex("L[AIEHNX][1-3][0-9]{7}")
private val purolator_alpha_regex = Regex("[A-Z]{3}[0-9]{9}")

private val fedex_express_weights = intArrayOf(3, 1, 7, 3, 1, 7, 3, 1, 7, 3, 1)
private val s10_weights = intArrayOf(8, 6, 4, 2, 3, 5, 9, 7)
private val iso_countries: Set<String> = Locale.getISOCountries().toHashSet()

private class TrackingContext(val keyword: Boolean, val mentioned: Set<Carrier>) {
    val gated: Boolean get() = keyword || mentioned.isNotEmpty()

    fun mentions(carrier: Carrier): Boolean = carrier in mentioned
}

private class Classified(val carrier: Carrier, val number: String, val ambiguous: Boolean)

fun find_tracking_numbers(input: String): List<TrackingMatch> {
    if (input.length < min_text_length) return emptyList()
    val text = bounded_text(input)
    val tokens = token_regex.findAll(text).map { it.range }.toList()
    if (tokens.isEmpty()) return emptyList()
    val excluded = excluded_spans(text)
    val context = TrackingContext(
        keyword = keyword_regex.containsMatchIn(text),
        mentioned = carrier_mentions.filter { it.second.containsMatchIn(text) }.map { it.first }.toSet(),
    )
    val out = ArrayList<TrackingMatch>()
    var first = 0
    while (first < tokens.size) {
        var best: TrackingMatch? = null
        var best_last = first
        val compact = StringBuilder()
        var last = first
        while (last < tokens.size && last - first < max_window_tokens) {
            if (last > first && !single_space_between(text, tokens[last - 1], tokens[last])) break
            compact.append(text, tokens[last].first, tokens[last].last + 1)
            if (compact.length > max_candidate_length) break
            val match = evaluate_window(text, tokens, first, last, compact.toString(), context, excluded)
            if (match != null) {
                best = match
                best_last = last
            }
            last++
        }
        if (best != null) {
            out += best
            first = best_last + 1
        } else {
            first++
        }
    }
    return out
}

fun tracking_url(carrier: Carrier, number: String): String {
    val encoded = URLEncoder.encode(number, "UTF-8")
    return when (carrier) {
        Carrier.ups -> "https://www.ups.com/track?tracknum=$encoded"
        Carrier.fedex -> "https://www.fedex.com/fedextrack/?trknbr=$encoded"
        Carrier.usps, Carrier.other_upu -> "https://tools.usps.com/go/TrackConfirmAction?tLabels=$encoded"
        Carrier.dhl -> "https://www.dhl.com/global-en/home/tracking/tracking-express.html?submit=1&tracking-id=$encoded"
        Carrier.dhl_ecommerce -> "https://www.dhl.com/us-en/home/tracking/tracking-ecommerce.html?submit=1&tracking-id=$encoded"
        Carrier.amazon -> "https://track.amazon.com/tracking/$encoded"
        Carrier.ontrac, Carrier.lasership -> "https://www.ontrac.com/tracking/?number=$encoded"
        Carrier.canada_post -> "https://www.canadapost-postescanada.ca/track-reperage/en#/search?searchFor=$encoded"
        Carrier.royal_mail -> "https://www.royalmail.com/track-your-item#/tracking-results/$encoded"
        Carrier.purolator -> "https://www.purolator.com/en/shipping/tracker?pin=$encoded"
        Carrier.australia_post -> "https://auspost.com.au/mypost/track/details/$encoded"
    }
}

private fun bounded_text(text: String): String {
    if (text.length <= max_text_length) return text
    var cut = max_text_length
    while (cut > 0 && text[cut - 1].isLetterOrDigit() && text[cut].isLetterOrDigit()) cut--
    return text.substring(0, cut)
}

private fun excluded_spans(text: String): List<IntRange> {
    val out = ArrayList<IntRange>()
    non_space_run_regex.findAll(text).forEach { run ->
        val start = run.range.first
        if (run.value.length > max_excluded_run) {
            out += run.range
            return@forEach
        }
        excluded_span_regex.findAll(run.value).forEach { out += (start + it.range.first)..(start + it.range.last) }
    }
    return out
}

private fun overlaps_excluded(excluded: List<IntRange>, start: Int, end: Int): Boolean {
    var low = 0
    var high = excluded.size
    while (low < high) {
        val mid = (low + high) ushr 1
        if (excluded[mid].last >= start) high = mid else low = mid + 1
    }
    return low < excluded.size && excluded[low].first <= end
}

private fun single_space_between(text: String, previous: IntRange, next: IntRange): Boolean =
    next.first - previous.last == 2 && text[previous.last + 1] == ' '

private fun evaluate_window(
    text: String,
    tokens: List<IntRange>,
    first: Int,
    last: Int,
    compact: String,
    context: TrackingContext,
    excluded: List<IntRange>,
): TrackingMatch? {
    val start = tokens[first].first
    val end = tokens[last].last
    val digits_only = compact.all { it in '0'..'9' }
    if (last > first && !multi_token_shape_ok(text, tokens, first, last, compact, digits_only)) return null
    if (!boundary_ok(text, start, end)) return null
    if (overlaps_excluded(excluded, start, end)) return null
    val classified = classify(compact, context) ?: return null
    if (classified.ambiguous) {
        if (looks_like_phone(text, start, end, compact)) return null
        if (conflicts_with_mentions(classified.carrier, context)) return null
    }
    return TrackingMatch(start..end, classified.number, classified.carrier, tracking_url(classified.carrier, classified.number))
}

private fun multi_token_shape_ok(
    text: String,
    tokens: List<IntRange>,
    first: Int,
    last: Int,
    compact: String,
    digits_only: Boolean,
): Boolean {
    for (index in first..last) {
        val token = tokens[index]
        val value = text.substring(token.first, token.last + 1)
        if (value.any { it in '0'..'9' }) continue
        val uppercase = value.all { it in 'A'..'Z' }
        val leading_prefix = index == first && uppercase && value.length <= 3
        val trailing_country = index == last && uppercase && value.length == 2
        if (!leading_prefix && !trailing_country) return false
    }
    if (!digits_only) return true
    if (compact.length < min_spaced_digits) return false
    if (first > 0 && single_space_between(text, tokens[first - 1], tokens[first]) && is_digit_token(text, tokens[first - 1])) return false
    if (last + 1 < tokens.size && single_space_between(text, tokens[last], tokens[last + 1]) && is_digit_token(text, tokens[last + 1])) return false
    return true
}

private fun is_digit_token(text: String, token: IntRange): Boolean = (token.first..token.last).all { text[it] in '0'..'9' }

private fun boundary_ok(text: String, start: Int, end: Int): Boolean {
    val before = text.getOrNull(start - 1)
    if (before != null) {
        if (before.isLetterOrDigit()) return false
        if (before in "+$€£¥₹/\\@_=&%~") return false
        if (before in ".,:-" && text.getOrNull(start - 2)?.isDigit() == true) return false
    }
    val after = text.getOrNull(end + 1)
    if (after != null) {
        if (after.isLetterOrDigit()) return false
        if (after in "/\\@_=&%~") return false
        if (after in ".,:-" && text.getOrNull(end + 2)?.isDigit() == true) return false
    }
    return true
}

private fun looks_like_phone(text: String, start: Int, end: Int, compact: String): Boolean {
    if (toll_free_regex.matches(compact)) return true
    if (text.getOrNull(start - 1) == '(' || text.getOrNull(end + 1) == ')') return true
    val lead = text.substring(maxOf(0, start - phone_lead_window), start)
    return phone_lead_regex.containsMatchIn(lead)
}

private fun conflicts_with_mentions(carrier: Carrier, context: TrackingContext): Boolean {
    val named = context.mentioned - Carrier.amazon
    if (named.isEmpty()) return false
    if (carrier in named) return false
    if ((carrier == Carrier.lasership || carrier == Carrier.ontrac) && (Carrier.lasership in named || Carrier.ontrac in named)) return false
    return true
}

private fun classify(value: String, context: TrackingContext): Classified? {
    if (ups_regex.matches(value) && mod10_alternating(value.substring(2, 17), value[17])) return Classified(Carrier.ups, value, false)
    if (amazon_regex.matches(value)) return Classified(Carrier.amazon, value, false)
    if (s10_regex.matches(value) && s10_valid(value)) {
        val country = value.substring(11)
        if (country in iso_countries) return Classified(s10_carrier(country), value, false)
    }
    if (lasership_prefixed_regex.matches(value)) return Classified(Carrier.lasership, value, false)
    if (dhl_ecommerce_regex.matches(value)) return Classified(Carrier.dhl_ecommerce, value, false)
    if (value.all { it in '0'..'9' }) return classify_digits(value, context)
    if (!context.gated) return null
    if (ups_waybill_regex.matches(value) && context.mentions(Carrier.ups) && mod10_alternating(value.substring(1, 10), value[10])) {
        return Classified(Carrier.ups, value, true)
    }
    if (amazon_international_regex.matches(value) && context.mentions(Carrier.amazon)) return Classified(Carrier.amazon, value, true)
    if (ontrac_regex.matches(value)) {
        val serial = (if (value[0] == 'C') "4" else "5") + value.substring(1, 14)
        if (mod10_alternating(serial, value[14])) return Classified(Carrier.ontrac, value, true)
    }
    if (lasership_regex.matches(value)) return Classified(Carrier.lasership, value, true)
    if (purolator_alpha_regex.matches(value) && context.mentions(Carrier.purolator)) return Classified(Carrier.purolator, value, true)
    return null
}

private fun classify_digits(value: String, context: TrackingContext): Classified? {
    impb_number(value)?.let { number ->
        val carrier = if (number.startsWith("92") && context.mentions(Carrier.fedex) && !context.mentions(Carrier.usps)) Carrier.fedex else Carrier.usps
        return Classified(carrier, number, false)
    }
    if (value.length == 22 && value.startsWith("96") && gs1_valid(value.substring(7, 21), value[21])) {
        return Classified(Carrier.fedex, value, false)
    }
    if (!context.gated) return null
    when (value.length) {
        10, 11 -> if (context.mentions(Carrier.dhl) && mod7_valid(value)) return Classified(Carrier.dhl, value, true)
        12 -> {
            if (context.mentions(Carrier.purolator) && value[0] in '0'..'5' && luhn_valid(value)) return Classified(Carrier.purolator, value, true)
            if (fedex_express_valid(value)) return Classified(Carrier.fedex, value, true)
        }
        15 -> if (gs1_valid(value.substring(0, 14), value[14])) return Classified(Carrier.fedex, value, true)
        16 -> if (gs1_valid(value.substring(0, 15), value[15])) return Classified(Carrier.canada_post, value, true)
        18 -> if (value[0] == '0' && value[1] in '0'..'4' && gs1_valid(value.substring(0, 17), value[17])) return Classified(Carrier.fedex, value, true)
        20 -> {
            val payload = value.substring(0, 19)
            if (gs1_valid(payload, value[19]) || gs1_valid("91$payload", value[19])) return Classified(Carrier.usps, value, true)
        }
    }
    return null
}

private fun impb_number(value: String): String? {
    val candidates = ArrayList<String>(3)
    candidates += value
    if (value.startsWith("420")) {
        if (value.length == 30 || value.length == 34) candidates += value.substring(8)
        if (value.length == 34) candidates += value.substring(12)
    }
    for (candidate in candidates) {
        val shape = (candidate.length == 22 && candidate[0] == '9' && candidate[1] in '1'..'5') ||
            (candidate.length == 26 && candidate[0] == '9' && candidate[1] in '2'..'5')
        if (shape && gs1_valid(candidate.substring(0, candidate.length - 1), candidate.last())) return candidate
    }
    return null
}

private fun s10_carrier(country: String): Carrier = when (country) {
    "US" -> Carrier.usps
    "CA" -> Carrier.canada_post
    "GB" -> Carrier.royal_mail
    "AU" -> Carrier.australia_post
    else -> Carrier.other_upu
}

private fun digit_value(ch: Char): Int = if (ch in '0'..'9') ch - '0' else (ch.code - 3) % 10

private fun mod10_alternating(payload: String, check: Char): Boolean {
    var total = 0
    payload.forEachIndexed { index, ch -> total += digit_value(ch) * (if (index % 2 == 0) 1 else 2) }
    return (10 - total % 10) % 10 == check - '0'
}

private fun gs1_valid(payload: String, check: Char): Boolean {
    var total = 0
    var weight = 3
    for (index in payload.length - 1 downTo 0) {
        total += (payload[index] - '0') * weight
        weight = if (weight == 3) 1 else 3
    }
    return (10 - total % 10) % 10 == check - '0'
}

private fun fedex_express_valid(value: String): Boolean {
    var total = 0
    for (index in 0 until 11) total += (value[index] - '0') * fedex_express_weights[index]
    return (total % 11) % 10 == value[11] - '0'
}

private fun mod7_valid(value: String): Boolean {
    val serial = value.substring(0, value.length - 1).toLongOrNull() ?: return false
    return serial % 7 == (value.last() - '0').toLong()
}

private fun luhn_valid(value: String): Boolean {
    var total = 0
    for (offset in value.indices) {
        var digit = value[value.length - 1 - offset] - '0'
        if (offset % 2 == 1) {
            digit *= 2
            if (digit > 9) digit -= 9
        }
        total += digit
    }
    return total % 10 == 0
}

private fun s10_valid(value: String): Boolean {
    var total = 0
    for (index in 0 until 8) total += (value[2 + index] - '0') * s10_weights[index]
    val check = when (val raw = 11 - total % 11) {
        10 -> 0
        11 -> 5
        else -> raw
    }
    return check == value[10] - '0'
}
