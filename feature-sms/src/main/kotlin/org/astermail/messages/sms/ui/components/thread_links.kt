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

package org.astermail.messages.sms.ui.components

import android.os.Build
import android.content.ActivityNotFoundException
import org.astermail.android.design.components.app_toast
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.LocaleList
import android.provider.CalendarContract
import android.provider.ContactsContract
import android.text.format.DateFormat
import android.util.Patterns
import android.view.textclassifier.TextClassificationManager
import android.view.textclassifier.TextClassifier
import android.view.textclassifier.TextLinks
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextDecoration
import compose.icons.TablerIcons
import compose.icons.tablericons.Copy
import compose.icons.tablericons.ExternalLink
import compose.icons.tablericons.Message
import compose.icons.tablericons.Phone
import compose.icons.tablericons.UserPlus
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.TextStyle
import java.net.IDN
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.astermail.android.design.components.AsterBottomSheet
import org.astermail.android.design.components.AsterSheetRow
import org.astermail.messages.sms.R
import org.astermail.messages.sms.util.SafeLog
import org.astermail.messages.sms.util.find_tracking_numbers
import org.astermail.messages.sms.util.sensitive_clipboard

enum class thread_link_kind { url, phone, email, date, address, tracking }

data class thread_link(
    val start: Int,
    val end: Int,
    val kind: thread_link_kind,
    val value: String,
    val instant: Long? = null,
    val all_day: Boolean = false,
    val target: String? = null,
)

private const val link_cache_limit = 512
private const val min_phone_digits = 7
private const val min_classifier_confidence = 0.5f
private const val default_event_hour = 9
private const val evening_hour = 19
private const val event_length_ms = 60L * 60L * 1000L
private const val year_rollover_days = 300L
private const val max_scan_length = 8192
private const val max_merge_gap = 16
private val web_schemes = setOf("http", "https")
private val scheme_prefix = Regex("^[a-zA-Z][a-zA-Z0-9+.-]*:")

private val link_cache = object : LinkedHashMap<String, List<thread_link>>(64, 0.75f, true) {
    override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, List<thread_link>>?): Boolean = size > link_cache_limit
}

private fun cached_links(key: String): List<thread_link>? = synchronized(link_cache) { link_cache[key] }

private fun store_links(key: String, links: List<thread_link>) {
    synchronized(link_cache) { link_cache[key] = links }
}

@Composable
fun remember_thread_links(message_id: Long, body: String, reference: Long): State<List<thread_link>> {
    val context = LocalContext.current.applicationContext
    val key = remember(message_id, body) { "$message_id:${body.hashCode()}:${body.length}" }
    val cached = remember(key) { cached_links(key) }
    return produceState(initialValue = cached ?: emptyList(), key) {
        if (cached == null && body.isNotBlank()) {
            value = withContext(Dispatchers.Default) {
                detect_thread_links(context, body, reference).also { store_links(key, it) }
            }
        }
    }
}

fun detect_thread_links(context: Context, full_body: String, reference: Long): List<thread_link> {
    val locale = context.resources.configuration.locales[0] ?: Locale.getDefault()
    val zone = ZoneId.systemDefault()
    val body = bounded_scan_text(full_body)
    val taken = link_occupancy(body.length)
    val found = ArrayList<thread_link>()
    tracking_links(body).forEach { found += it }
    found.forEach { taken.claim(it.start, it.end) }
    claim_free(found, taken, classifier_links(context, body, locale))
    claim_free(found, taken, pattern_links(body, locale))
    return merge_date_time(body, found.sortedBy { it.start }).map { link ->
        if (link.kind == thread_link_kind.date) link.with_instant(reference, zone, locale) else link
    }
}

internal fun bounded_scan_text(body: String): String {
    if (body.length <= max_scan_length) return body
    var cut = max_scan_length
    while (cut > 0 && body[cut - 1].isLetterOrDigit() && body[cut].isLetterOrDigit()) cut--
    return body.substring(0, cut)
}

internal class link_occupancy(private val length: Int) {
    private val taken = BooleanArray(length)

    fun is_free(start: Int, end: Int): Boolean {
        val from = start.coerceIn(0, length)
        val to = end.coerceIn(from, length)
        for (index in from until to) {
            if (taken[index]) return false
        }
        return true
    }

    fun mark(start: Int, end: Int) {
        val from = start.coerceIn(0, length)
        val to = end.coerceIn(from, length)
        for (index in from until to) taken[index] = true
    }

    fun claim(start: Int, end: Int): Boolean {
        if (!is_free(start, end)) return false
        mark(start, end)
        return true
    }
}

private fun claim_free(found: MutableList<thread_link>, taken: link_occupancy, candidates: List<thread_link>) {
    val accepted = candidates.filter { taken.is_free(it.start, it.end) }
    accepted.forEach { taken.mark(it.start, it.end) }
    found += accepted
}

private inline fun guarded_scan(label: String, block: () -> Unit) {
    try {
        block()
    } catch (e: RuntimeException) {
        SafeLog.w("$label scan failed: ${e.javaClass.simpleName}")
    } catch (e: StackOverflowError) {
        SafeLog.w("$label scan overflowed")
    }
}

private fun tracking_links(body: String): List<thread_link> = find_tracking_numbers(body).map { match ->
    thread_link(match.range.first, match.range.last + 1, thread_link_kind.tracking, match.number, target = match.url)
}

private fun classifier_links(context: Context, body: String, locale: Locale): List<thread_link> {
    val classifier = try {
        context.getSystemService(TextClassificationManager::class.java)?.textClassifier ?: return emptyList()
    } catch (e: RuntimeException) {
        SafeLog.w("text classifier unavailable", e)
        return emptyList()
    }
    val links = try {
        classifier.generateLinks(TextLinks.Request.Builder(body).setDefaultLocales(LocaleList(locale)).build())
    } catch (e: RuntimeException) {
        SafeLog.w("text classifier failed", e)
        return emptyList()
    }
    return links.links.mapNotNull { link ->
        if (link.entityCount == 0) return@mapNotNull null
        val type = link.getEntity(0)
        if (link.getConfidenceScore(type) < min_classifier_confidence) return@mapNotNull null
        val kind = when (type) {
            TextClassifier.TYPE_URL -> thread_link_kind.url
            TextClassifier.TYPE_PHONE -> thread_link_kind.phone
            TextClassifier.TYPE_EMAIL -> thread_link_kind.email
            TextClassifier.TYPE_DATE, TextClassifier.TYPE_DATE_TIME -> thread_link_kind.date
            TextClassifier.TYPE_ADDRESS -> thread_link_kind.address
            else -> return@mapNotNull null
        }
        val start = link.start.coerceIn(0, body.length)
        val end = link.end.coerceIn(start, body.length)
        if (end <= start) return@mapNotNull null
        val value = body.substring(start, end)
        if (kind == thread_link_kind.phone && value.count { it.isDigit() } < min_phone_digits) return@mapNotNull null
        thread_link(start, end, kind, value.trim())
    }
}

private val month_names = "jan(?:uary)?|feb(?:ruary)?|mar(?:ch)?|apr(?:il)?|may|jun(?:e)?|jul(?:y)?|aug(?:ust)?|sep(?:t(?:ember)?)?|oct(?:ober)?|nov(?:ember)?|dec(?:ember)?"
private val weekday_names = "mon(?:day)?|tue(?:s(?:day)?)?|wed(?:nesday)?|thu(?:rs(?:day)?)?|fri(?:day)?|sat(?:urday)?|sun(?:day)?"
internal val time_pattern = Regex("""\b(?:[01]?[0-9]|2[0-3])(?::[0-5][0-9])?\s?(?:am|pm|a\.m\.|p\.m\.)(?![a-z])|\b(?:[01]?[0-9]|2[0-3]):[0-5][0-9]\b|\b(?:noon|midnight)\b""", RegexOption.IGNORE_CASE)
internal val date_pattern = Regex(
    """\b(?:$month_names)\.?\s+[0-9]{1,2}(?:st|nd|rd|th)?(?:,?\s+[0-9]{4})?\b""" +
        """|\b[0-9]{1,2}(?:st|nd|rd|th)?\s+(?:$month_names)\.?(?:,?\s+[0-9]{4})?\b""" +
        """|\b[0-9]{1,2}/[0-9]{1,2}(?:/[0-9]{2,4})?\b""" +
        """|\b[0-9]{4}-[0-9]{2}-[0-9]{2}\b""" +
        """|\b(?:today|tomorrow|tonight|$weekday_names)\b""",
    RegexOption.IGNORE_CASE,
)
private val gap_pattern = Regex("""^\s*(?:at|@|,|on|-)?\s*$""", RegexOption.IGNORE_CASE)
private val trailing_punctuation = Regex("""[.,;:!?)\]]+$""")

private fun pattern_links(body: String, locale: Locale): List<thread_link> {
    val out = ArrayList<thread_link>()
    val taken = link_occupancy(body.length)
    guarded_scan("url") {
        val m = Patterns.WEB_URL.matcher(body)
        while (m.find()) {
            val value = body.substring(m.start(), m.end()).replace(trailing_punctuation, "")
            if (value.contains('.') && !value.contains('@')) {
                val link = thread_link(m.start(), m.start() + value.length, thread_link_kind.url, value)
                taken.mark(link.start, link.end)
                out += link
            }
        }
    }
    guarded_scan("email") {
        val m = Patterns.EMAIL_ADDRESS.matcher(body)
        while (m.find()) {
            if (taken.claim(m.start(), m.end())) out += thread_link(m.start(), m.end(), thread_link_kind.email, body.substring(m.start(), m.end()))
        }
    }
    guarded_scan("phone") {
        val m = Patterns.PHONE.matcher(body)
        while (m.find()) {
            val value = body.substring(m.start(), m.end()).trim()
            val digits = value.count { it.isDigit() }
            if (digits in min_phone_digits..15 && taken.is_free(m.start(), m.end())) {
                taken.mark(m.start(), m.end())
                out += thread_link(m.start(), m.start() + value.length, thread_link_kind.phone, value)
            }
        }
    }
    val day_first = day_first(locale)
    guarded_scan("date") {
        date_pattern.findAll(body).forEach { match ->
            val end = match.range.last + 1
            if (taken.is_free(match.range.first, end) && plausible_date(match.value, day_first)) {
                taken.mark(match.range.first, end)
                out += thread_link(match.range.first, end, thread_link_kind.date, match.value)
            }
        }
    }
    guarded_scan("time") {
        time_pattern.findAll(body).forEach { match ->
            val end = match.range.last + 1
            if (taken.claim(match.range.first, end)) out += thread_link(match.range.first, end, thread_link_kind.date, match.value)
        }
    }
    return out
}

private fun plausible_date(text: String, day_first: Boolean): Boolean {
    val slash = text.split('/')
    if (slash.size >= 2 && slash[0].all { it.isDigit() }) {
        val first = slash[0].toIntOrNull() ?: return false
        val second = slash[1].toIntOrNull() ?: return false
        val (month, day) = if (day_first) second to first else first to second
        return month in 1..12 && day in 1..31
    }
    return true
}

internal fun merge_date_time(body: String, sorted: List<thread_link>): List<thread_link> {
    val out = ArrayList<thread_link>()
    var index = 0
    while (index < sorted.size) {
        val first = sorted[index]
        var end = first.end
        var next = index + 1
        if (first.kind == thread_link_kind.date) {
            while (next < sorted.size) {
                val link = sorted[next]
                if (link.kind != thread_link_kind.date || link.start < end || !mergeable_gap(body, end, link.start)) break
                end = link.end
                next++
            }
        }
        out += if (next == index + 1) first else first.copy(end = end, value = body.substring(first.start, end))
        index = next
    }
    return out
}

private fun mergeable_gap(body: String, from: Int, to: Int): Boolean =
    to - from <= max_merge_gap && gap_pattern.matches(body.substring(from, to))

private fun day_first(locale: Locale): Boolean {
    val pattern = try {
        DateFormat.getBestDateTimePattern(locale, "Md")
    } catch (e: RuntimeException) {
        "M/d"
    }
    val month_at = pattern.indexOfFirst { it == 'M' || it == 'L' }
    val day_at = pattern.indexOf('d')
    return day_at in 0 until month_at
}

private fun month_index(token: String): Int? {
    val head = token.lowercase(Locale.ROOT).take(3)
    val months = listOf("jan", "feb", "mar", "apr", "may", "jun", "jul", "aug", "sep", "oct", "nov", "dec")
    return months.indexOf(head).takeIf { it >= 0 }?.plus(1)
}

private fun weekday_index(token: String): DayOfWeek? {
    val head = token.lowercase(Locale.ROOT).take(3)
    return DayOfWeek.entries.firstOrNull { it.getDisplayName(TextStyle.SHORT, Locale.ENGLISH).lowercase(Locale.ROOT).take(3) == head }
}

internal val month_day_regex = Regex("""($month_names)\.?\s+([0-9]{1,2})(?:st|nd|rd|th)?(?:,?\s+([0-9]{4}))?""", RegexOption.IGNORE_CASE)
internal val day_month_regex = Regex("""([0-9]{1,2})(?:st|nd|rd|th)?\s+($month_names)\.?(?:,?\s+([0-9]{4}))?""", RegexOption.IGNORE_CASE)
internal val slash_regex = Regex("""([0-9]{1,2})/([0-9]{1,2})(?:/([0-9]{2,4}))?""")
internal val iso_regex = Regex("""([0-9]{4})-([0-9]{2})-([0-9]{2})""")
private val relative_regex = Regex("""\b(today|tomorrow|tonight|$weekday_names)\b""", RegexOption.IGNORE_CASE)
internal val clock_regex = Regex("""\b([01]?[0-9]|2[0-3])(?::([0-5][0-9]))?\s?(am|pm|a\.m\.|p\.m\.)(?![a-z])|\b([01]?[0-9]|2[0-3]):([0-5][0-9])\b|\b(noon|midnight)\b""", RegexOption.IGNORE_CASE)

private fun thread_link.with_instant(reference: Long, zone: ZoneId, locale: Locale): thread_link {
    val reference_date = Instant.ofEpochMilli(reference).atZone(zone).toLocalDate()
    val date = parse_date(value, reference_date, day_first(locale))
    val time = parse_time(value)
    if (date == null && time == null) return this
    val day = date ?: reference_date
    val all_day = time == null && !value.contains("tonight", ignoreCase = true)
    val clock = time ?: if (value.contains("tonight", ignoreCase = true)) LocalTime.of(evening_hour, 0) else LocalTime.of(default_event_hour, 0)
    val millis = day.atTime(clock).atZone(zone).toInstant().toEpochMilli()
    return copy(instant = millis, all_day = all_day)
}

private fun parse_date(text: String, reference: LocalDate, day_first: Boolean): LocalDate? {
    iso_regex.find(text)?.let { m ->
        val year = m.groupValues[1].toIntOrNull() ?: return null
        val month = m.groupValues[2].toIntOrNull() ?: return null
        val day = m.groupValues[3].toIntOrNull() ?: return null
        return safe_date(year, month, day)
    }
    month_day_regex.find(text)?.let { m ->
        val month = month_index(m.groupValues[1]) ?: return@let
        val day = m.groupValues[2].toIntOrNull() ?: return null
        return roll_year(month, day, m.groupValues[3].toIntOrNull(), reference)
    }
    day_month_regex.find(text)?.let { m ->
        val month = month_index(m.groupValues[2]) ?: return@let
        val day = m.groupValues[1].toIntOrNull() ?: return null
        return roll_year(month, day, m.groupValues[3].toIntOrNull(), reference)
    }
    slash_regex.find(text)?.let { m ->
        val first = m.groupValues[1].toIntOrNull() ?: return null
        val second = m.groupValues[2].toIntOrNull() ?: return null
        val (month, day) = if (day_first) second to first else first to second
        val year = m.groupValues[3].toIntOrNull()?.let { if (it < 100) 2000 + it else it }
        return roll_year(month, day, year, reference)
    }
    relative_regex.find(text)?.let { m ->
        val token = m.groupValues[1].lowercase(Locale.ROOT)
        return when (token) {
            "today", "tonight" -> reference
            "tomorrow" -> reference.plusDays(1)
            else -> {
                val target = weekday_index(token) ?: return@let
                val ahead = ((target.value - reference.dayOfWeek.value) + 7) % 7
                reference.plusDays(ahead.toLong())
            }
        }
    }
    return null
}

private fun roll_year(month: Int, day: Int, year: Int?, reference: LocalDate): LocalDate? {
    if (year != null) return safe_date(year, month, day)
    val same_year = safe_date(reference.year, month, day) ?: return null
    return if (same_year.isBefore(reference.minusDays(year_rollover_days))) safe_date(reference.year + 1, month, day) else same_year
}

private fun safe_date(year: Int, month: Int, day: Int): LocalDate? = try {
    LocalDate.of(year, month, day)
} catch (e: java.time.DateTimeException) {
    null
}

internal fun parse_time(text: String): LocalTime? {
    val m = clock_regex.find(text) ?: return null
    m.groupValues[6].takeIf { it.isNotEmpty() }?.let { word ->
        return if (word.equals("noon", ignoreCase = true)) LocalTime.NOON else LocalTime.MIDNIGHT
    }
    if (m.groupValues[4].isNotEmpty()) {
        val hour = m.groupValues[4].toIntOrNull() ?: return null
        val minute = m.groupValues[5].toIntOrNull() ?: return null
        return if (hour in 0..23 && minute in 0..59) LocalTime.of(hour, minute) else null
    }
    var hour = m.groupValues[1].toIntOrNull() ?: return null
    val minute = m.groupValues[2].toIntOrNull() ?: 0
    val pm = m.groupValues[3].lowercase(Locale.ROOT).startsWith("p")
    if (hour == 12) hour = 0
    if (pm) hour += 12
    return if (hour in 0..23 && minute in 0..59) LocalTime.of(hour, minute) else null
}

fun open_thread_link(context: Context, link: thread_link): Boolean {
    val intent = when (link.kind) {
        thread_link_kind.url -> Intent(Intent.ACTION_VIEW, Uri.parse(normalize_url(link.value) ?: return false)).addCategory(Intent.CATEGORY_BROWSABLE)
        thread_link_kind.email -> Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:" + Uri.encode(link.value)))
        thread_link_kind.address -> Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0?q=" + Uri.encode(link.value)))
        thread_link_kind.date -> Intent(Intent.ACTION_INSERT).setData(CalendarContract.Events.CONTENT_URI).apply {
            val begin = link.instant
            if (begin != null) {
                putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, begin)
                putExtra(CalendarContract.EXTRA_EVENT_END_TIME, begin + event_length_ms)
                putExtra(CalendarContract.EXTRA_EVENT_ALL_DAY, link.all_day)
            }
        }
        thread_link_kind.phone -> Intent(Intent.ACTION_DIAL, Uri.fromParts("tel", link.value, null))
        thread_link_kind.tracking -> Intent(Intent.ACTION_VIEW, Uri.parse(secure_tracking_url(link.target) ?: return false)).addCategory(Intent.CATEGORY_BROWSABLE)
    }
    return try {
        context.startActivity(intent)
        true
    } catch (e: ActivityNotFoundException) {
        app_toast.show(context, R.string.thread_link_open_failed)
        false
    } catch (e: SecurityException) {
        SafeLog.w("link open denied: ${e.javaClass.simpleName}")
        app_toast.show(context, R.string.thread_link_open_failed)
        false
    }
}

fun add_contact_from_link(context: Context, link: thread_link): Boolean {
    val intent = Intent(Intent.ACTION_INSERT_OR_EDIT).apply {
        type = ContactsContract.Contacts.CONTENT_ITEM_TYPE
        putExtra(ContactsContract.Intents.Insert.PHONE, link.value)
    }
    return try {
        context.startActivity(intent)
        true
    } catch (e: ActivityNotFoundException) {
        app_toast.show(context, R.string.thread_link_open_failed)
        false
    } catch (e: SecurityException) {
        SafeLog.w("contact insert denied: ${e.javaClass.simpleName}")
        app_toast.show(context, R.string.thread_link_open_failed)
        false
    }
}

fun with_link_styles(base: AnnotatedString, links: List<thread_link>, color: Color): AnnotatedString {
    if (links.isEmpty()) return base
    return buildAnnotatedString {
        append(base)
        links.forEach { link ->
            val start = link.start.coerceIn(0, base.length)
            val end = link.end.coerceIn(start, base.length)
            if (end > start) addStyle(SpanStyle(color = color, textDecoration = TextDecoration.Underline), start, end)
        }
    }
}

fun thread_link_at(links: List<thread_link>, offset: Int): thread_link? = links.firstOrNull { offset >= it.start && offset < it.end }

fun message_thread_link(context: Context, link: thread_link): Boolean {
    val intent = Intent(Intent.ACTION_SENDTO, Uri.fromParts("smsto", link.value, null))
    return try {
        context.startActivity(intent)
        true
    } catch (e: ActivityNotFoundException) {
        app_toast.show(context, R.string.thread_link_open_failed)
        false
    }
}

fun copy_sensitive(context: Context, text: String) {
    sensitive_clipboard.copy(context, "", text)
}

fun copy_thread_link(context: Context, link: thread_link) {
    copy_sensitive(context, link.value)
    if (copy_needs_notice(Build.VERSION.SDK_INT)) app_toast.show(context, R.string.thread_message_copied)
}

internal fun copy_needs_notice(sdk_int: Int): Boolean = sdk_int < Build.VERSION_CODES.TIRAMISU

internal fun normalize_url(raw: String): String? {
    val trimmed = raw.trim()
    if (trimmed.isEmpty() || trimmed.any { it.isWhitespace() || it.isISOControl() }) return null
    val separator = trimmed.indexOf("://")
    val candidate = if (separator >= 0) {
        val scheme = trimmed.substring(0, separator).lowercase(Locale.ROOT)
        if (scheme !in web_schemes) return null
        scheme + trimmed.substring(separator)
    } else {
        val prefix = scheme_prefix.find(trimmed)
        if (prefix != null && trimmed.getOrNull(prefix.range.last + 1)?.isDigit() != true) return null
        "https://$trimmed"
    }
    return if (link_host(candidate).isNullOrEmpty()) null else candidate
}

internal fun secure_tracking_url(raw: String?): String? {
    val url = normalize_url(raw ?: return null) ?: return null
    return if (url.startsWith("https://")) url else null
}

private fun link_authority(url: String): String? {
    val separator = url.indexOf("://")
    if (separator < 0) return null
    val rest = url.substring(separator + 3)
    val end = rest.indexOfAny(charArrayOf('/', '?', '#'))
    return if (end < 0) rest else rest.substring(0, end)
}

internal fun link_host(url: String): String? {
    val host_port = link_authority(url)?.substringAfterLast('@') ?: return null
    val host = if (host_port.startsWith("[")) host_port.substringBefore(']') + "]" else host_port.substringBefore(':')
    return host.trimEnd('.').lowercase(Locale.ROOT).ifEmpty { null }
}

internal fun has_user_info(url: String): Boolean = link_authority(url)?.contains('@') == true

internal fun host_needs_review(host: String): Boolean =
    host.any { it.code > 0x7F } || host.split('.').any { it.startsWith("xn--") }

internal fun ascii_host(host: String): String = try {
    IDN.toASCII(host, IDN.ALLOW_UNASSIGNED).ifEmpty { host }
} catch (e: IllegalArgumentException) {
    host
}

fun thread_link_needs_review(link: thread_link): Boolean {
    if (link.kind != thread_link_kind.url) return false
    val url = normalize_url(link.value) ?: return false
    val host = link_host(url) ?: return false
    return has_user_info(url) || host_needs_review(host)
}

@Composable
fun thread_link_sheet(link: thread_link, on_dismiss: () -> Unit) {
    if (link.kind == thread_link_kind.phone) thread_phone_link_sheet(link, on_dismiss) else thread_url_review_sheet(link, on_dismiss)
}

@Composable
private fun thread_url_review_sheet(link: thread_link, on_dismiss: () -> Unit) {
    val context = LocalContext.current
    val resources = LocalResources.current
    val host = normalize_url(link.value)?.let { link_host(it) }?.let { ascii_host(it) }.orEmpty()
    AsterBottomSheet(
        on_dismiss = on_dismiss,
        title = host,
        subtitle = resources.getString(R.string.integ_link_warning, host),
    ) {
        AsterSheetRow(
            label = resources.getString(R.string.integ_link_open_anyway),
            icon = TablerIcons.ExternalLink,
            subtitle = link.value,
            destructive = true,
            on_click = {
                on_dismiss()
                open_thread_link(context, link)
            },
        )
        AsterSheetRow(
            label = resources.getString(R.string.thread_link_copy),
            icon = TablerIcons.Copy,
            on_click = {
                on_dismiss()
                copy_thread_link(context, link)
            },
        )
    }
}

@Composable
fun thread_phone_link_sheet(link: thread_link, on_dismiss: () -> Unit) {
    val context = LocalContext.current
    val resources = LocalResources.current
    AsterBottomSheet(on_dismiss = on_dismiss, title = link.value) {
        AsterSheetRow(
            label = resources.getString(R.string.thread_call),
            icon = TablerIcons.Phone,
            on_click = {
                on_dismiss()
                open_thread_link(context, link)
            },
        )
        AsterSheetRow(
            label = resources.getString(R.string.thread_link_message),
            icon = TablerIcons.Message,
            on_click = {
                on_dismiss()
                message_thread_link(context, link)
            },
        )
        AsterSheetRow(
            label = resources.getString(R.string.thread_link_add_contact),
            icon = TablerIcons.UserPlus,
            on_click = {
                on_dismiss()
                add_contact_from_link(context, link)
            },
        )
        AsterSheetRow(
            label = resources.getString(R.string.thread_link_copy),
            icon = TablerIcons.Copy,
            on_click = {
                on_dismiss()
                copy_thread_link(context, link)
            },
        )
    }
}
