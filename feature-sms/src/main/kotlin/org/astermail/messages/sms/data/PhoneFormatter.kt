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

import android.content.Context
import android.telephony.PhoneNumberUtils
import android.telephony.TelephonyManager
import org.astermail.messages.sms.util.format_for_display
import org.astermail.messages.sms.util.install_display_formatter
import org.astermail.messages.sms.util.install_number_matching
import org.astermail.messages.sms.util.national_dial_string
import org.astermail.messages.sms.util.normalize_address
import org.astermail.messages.sms.util.phone_identity
import org.astermail.messages.sms.util.strip_bidi
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

class PhoneFormatter(private val context: Context) {
    @Volatile
    private var iso_cache: String? = null
    private val format_cache = ConcurrentHashMap<String, String>()
    private val identity_cache = ConcurrentHashMap<String, String>()
    private val e164_cache = ConcurrentHashMap<String, String>()

    init {
        install_number_matching({ country_iso() }, ::platform_e164)
        install_display_formatter(::platform_display)
    }

    fun country_iso(): String {
        iso_cache?.let { return it }
        val iso = resolve_iso()
        iso_cache = iso
        return iso
    }

    fun format(address: String): String {
        val trimmed = address.trim()
        if (trimmed.isEmpty()) return trimmed
        format_cache[trimmed]?.let { return it }
        val formatted = compute_format(trimmed)
        if (format_cache.size > max_cache) format_cache.clear()
        format_cache[trimmed] = formatted
        return formatted
    }

    fun identity(address: String): String {
        val trimmed = address.trim()
        if (trimmed.isEmpty()) return trimmed
        identity_cache[trimmed]?.let { return it }
        val key = phone_identity(trimmed, country_iso())
        if (identity_cache.size > max_cache) identity_cache.clear()
        identity_cache[trimmed] = key
        return key
    }

    fun group_identity(addresses: List<String>): String =
        addresses.map(::identity).filter { it.isNotEmpty() }.sorted().joinToString(",")

    fun invalidate() {
        iso_cache = null
        format_cache.clear()
        identity_cache.clear()
        e164_cache.clear()
    }

    private fun platform_e164(number: String, iso: String): String? {
        val cache_key = "$iso|$number"
        e164_cache[cache_key]?.let { return it.ifEmpty { null } }
        val result = runCatching { PhoneNumberUtils.formatNumberToE164(number, iso) }.getOrNull().orEmpty()
        if (e164_cache.size > max_cache) e164_cache.clear()
        e164_cache[cache_key] = result
        return result.ifEmpty { null }
    }

    private fun platform_display(e164: String): String? =
        runCatching { PhoneNumberUtils.formatNumber(e164, country_iso()) }.getOrNull()

    private fun compute_format(address: String): String {
        val normalized = normalize_address(address)
        if (normalized.isEmpty() || normalized.any { it.isLetter() }) return strip_bidi(address)
        val iso = country_iso()
        val dial = national_dial_string(normalized, iso)
        val formatted = try {
            PhoneNumberUtils.formatNumber(dial, iso)
        } catch (e: RuntimeException) {
            null
        }
        return formatted?.takeIf { it.isNotBlank() } ?: format_for_display(dial)
    }

    private fun resolve_iso(): String {
        val tm = try {
            context.getSystemService(TelephonyManager::class.java)
        } catch (e: RuntimeException) {
            null
        }
        val sim = safe_iso { tm?.simCountryIso }
        if (sim != null) return sim
        val network = safe_iso { tm?.networkCountryIso }
        if (network != null) return network
        val locale = Locale.getDefault().country.orEmpty()
        return if (locale.length == 2) locale.uppercase(Locale.US) else default_iso
    }

    private inline fun safe_iso(block: () -> String?): String? {
        val raw = try {
            block()
        } catch (e: RuntimeException) {
            null
        }
        return raw?.trim()?.takeIf { it.length == 2 }?.uppercase(Locale.US)
    }

    companion object {
        private const val default_iso = "US"
        private const val max_cache = 4096
    }
}
