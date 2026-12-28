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

import android.os.Bundle
import android.telephony.SmsManager
import org.astermail.messages.sms.data.SmsRepository
import org.astermail.messages.sms.util.SafeLog
import org.astermail.messages.sms.util.addresses_match

const val max_part_name_chars = 96
const val max_part_name_bytes = 180
const val max_location_chars = 2048

data class MmsCarrierFlags(
    val append_transaction_id: Boolean = false,
    val notify_wap_mmsc: Boolean = false,
)

fun mms_carrier_flags(manager: () -> SmsManager): MmsCarrierFlags = try {
    val config: Bundle? = manager().carrierConfigValues
    MmsCarrierFlags(
        append_transaction_id = config?.getBoolean(SmsManager.MMS_CONFIG_APPEND_TRANSACTION_ID) == true,
        notify_wap_mmsc = config?.getBoolean(SmsManager.MMS_CONFIG_NOTIFY_WAP_MMSC_ENABLED) == true,
    )
} catch (e: RuntimeException) {
    SafeLog.w("mms carrier config unavailable", e)
    MmsCarrierFlags()
}

fun mms_download_url(content_location: String, transaction_id: String?, append_transaction_id: Boolean): String {
    if (!append_transaction_id || transaction_id.isNullOrEmpty()) return content_location
    if (!content_location.endsWith('=') || content_location.endsWith(transaction_id)) return content_location
    return content_location + transaction_id
}

fun mms_notify_location(download_url: String?, notify_wap_mmsc: Boolean): String? =
    download_url?.takeIf { notify_wap_mmsc && is_mms_fetch_location(it) }

fun mms_fetch_host(location: String?): String? {
    val text = location?.trim() ?: return null
    if (text.length > max_location_chars || text.any { it.isWhitespace() || it.isISOControl() }) return null
    val scheme_end = text.indexOf("://")
    if (scheme_end <= 0) return null
    val scheme = text.substring(0, scheme_end).lowercase()
    if (scheme != "http" && scheme != "https") return null
    val authority = text.substring(scheme_end + 3).substringBefore('/').substringBefore('?').substringBefore('#')
    if (authority.any { it == '@' || it == '\\' || it == '%' }) return null
    val host = if (authority.startsWith('[')) {
        authority.substringBefore(']', "").takeIf { it.length > 1 }?.plus("]")
    } else {
        authority.substringBefore(':')
    }
    return host?.lowercase()?.takeIf { it.isNotEmpty() }
}

fun is_mms_fetch_location(location: String?): Boolean =
    mms_fetch_host(location)?.let { !is_non_carrier_host(it) } == true

fun is_non_carrier_host(host: String): Boolean {
    if (host.startsWith('[')) return is_non_carrier_ipv6(host.removeSurrounding("[", "]"))
    val name = host.trimEnd('.')
    if (name.isEmpty() || name == "localhost" || name.endsWith(".localhost")) return true
    val parts = name.split('.')
    if (parts.last().toLongOrNull() == null && !parts.last().startsWith("0x")) return false
    val address = numeric_ipv4(parts) ?: return true
    return is_non_carrier_ipv4(address)
}

private fun numeric_ipv4(parts: List<String>): Long? {
    if (parts.size > 4) return null
    val numbers = parts.map { part ->
        when {
            part.startsWith("0x") -> part.drop(2).toLongOrNull(16)
            part.length > 1 && part.startsWith('0') -> part.toLongOrNull(8)
            else -> part.toLongOrNull()
        }?.takeIf { it >= 0 } ?: return null
    }
    val leading = numbers.dropLast(1)
    val last_bits = 8 * (4 - leading.size)
    if (leading.any { it > 0xFF } || numbers.last() >= (1L shl last_bits)) return null
    return leading.fold(0L) { total, part -> (total shl 8) or part }.shl(last_bits) or numbers.last()
}

private fun is_non_carrier_ipv4(address: Long): Boolean {
    val first = (address shr 24).toInt()
    return first == 0 || first == 127 || first >= 224 || (address shr 16) == 0xA9FEL
}

private fun is_non_carrier_ipv6(text: String): Boolean {
    val groups = ipv6_groups(text) ?: return true
    if (groups.take(5).all { it == 0 } && (groups[5] == 0xFFFF || groups[5] == 0)) {
        return is_non_carrier_ipv4((groups[6].toLong() shl 16) or groups[7].toLong())
    }
    return (groups[0] and 0xFFC0) == 0xFE80 || (groups[0] and 0xFF00) == 0xFF00
}

private fun ipv6_groups(text: String): List<Int>? {
    val halves = text.split("::")
    if (halves.size > 2) return null
    val head = ipv6_half(halves[0]) ?: return null
    if (halves.size == 1) return head.takeIf { it.size == 8 }
    val tail = ipv6_half(halves[1]) ?: return null
    val missing = 8 - head.size - tail.size
    if (missing < 1) return null
    return head + List(missing) { 0 } + tail
}

private fun ipv6_half(text: String): List<Int>? {
    if (text.isEmpty()) return emptyList()
    val parts = text.split(':')
    return parts.flatMapIndexed { index, part ->
        if (index == parts.lastIndex && part.contains('.')) {
            val address = numeric_ipv4(part.split('.')) ?: return null
            listOf((address shr 16).toInt(), (address and 0xFFFF).toInt())
        } else {
            listOf(part.takeIf { it.length in 1..4 }?.toIntOrNull(16)?.takeIf { it >= 0 } ?: return null)
        }
    }
}

fun is_same_mms_origin(
    stored_from: String?,
    stored_location: String?,
    stored_sub: Int,
    from: String?,
    location: String?,
    sub_id: Int,
): Boolean {
    val same_sender = if (stored_from == null || from == null) stored_from == from else addresses_match(stored_from, from)
    val same_sub = stored_sub < 0 || sub_id < 0 || stored_sub == sub_id
    val stored_host = mms_fetch_host(stored_location)
    return same_sender && same_sub && stored_host != null && stored_host == mms_fetch_host(location)
}

fun mms_auto_download_allowed(auto_enabled: Boolean, sender_blocked: Boolean, marked_spam: Boolean): Boolean =
    auto_enabled && !sender_blocked && !marked_spam

fun mms_notification_thread_address(from: String?): String =
    from?.takeIf { it.isNotBlank() } ?: SmsRepository.unknown_sender_address

fun mms_placeholder_thread(placeholder_thread: Long?, notified_from: String?, retrieved_from: String): Long? {
    val thread = placeholder_thread?.takeIf { it > 0 } ?: return null
    if (notified_from.isNullOrBlank()) return null
    return thread.takeIf { addresses_match(notified_from, retrieved_from) }
}

data class MmsDownloadFailure(val code: String, val auto_retry: Boolean = true)

object MmsDownloadFailures {
    private const val http_not_found = 404
    private const val first_transient_status = 0xC0
    private const val first_permanent_status = 0xE0

    private val user_action_results = setOf(
        SmsManager.MMS_ERROR_INVALID_APN,
        SmsManager.MMS_ERROR_CONFIGURATION_ERROR,
        SmsManager.MMS_ERROR_INVALID_SUBSCRIPTION_ID,
        SmsManager.MMS_ERROR_INACTIVE_SUBSCRIPTION,
        SmsManager.MMS_ERROR_DATA_DISABLED,
        SmsManager.MMS_ERROR_MMS_DISABLED_BY_CARRIER,
    )

    val no_data = MmsDownloadFailure("E")
    val unreadable = MmsDownloadFailure("F")
    val storage = MmsDownloadFailure("S")
    val request = MmsDownloadFailure("R", auto_retry = false)
    val file_access = MmsDownloadFailure("W", auto_retry = false)
    val handling = MmsDownloadFailure("X")

    fun platform(result_code: Int, http_status: Int): MmsDownloadFailure =
        if (result_code == SmsManager.MMS_ERROR_HTTP_FAILURE && http_status > 0) {
            MmsDownloadFailure("H$http_status", auto_retry = http_status != http_not_found)
        } else {
            MmsDownloadFailure("P$result_code", auto_retry = result_code !in user_action_results)
        }

    fun retrieve(status: Int): MmsDownloadFailure? =
        if (status == MmsPduConstants.retrieve_status_ok) {
            null
        } else {
            MmsDownloadFailure("C$status", auto_retry = status in first_transient_status until first_permanent_status)
        }
}

fun should_retry_failed_duplicate(message_type: Int?, downloading: Boolean, failed: Boolean): Boolean =
    message_type == MmsPduConstants.message_type_notification_ind && !downloading && failed

fun mms_part_name(raw: String): String {
    var start = raw.length
    var bytes = 0
    while (start > 0) {
        val point = Character.codePointBefore(raw, start)
        val width = Character.charCount(point)
        val size = when {
            point < 0x80 -> 1
            point < 0x800 -> 2
            point < 0x10000 -> 3
            else -> 4
        }
        if (bytes + size > max_part_name_bytes || raw.length - start + width > max_part_name_chars) break
        bytes += size
        start -= width
    }
    return raw.substring(start)
}
