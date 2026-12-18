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

internal data class otp_entry(val code: String?)

internal class otp_code_cache(
    private val capacity: Int = default_capacity,
    private val detect: (String) -> String? = OtpDetector::detect,
) {
    private val entries = LinkedHashMap<String, otp_entry>(16, 0.75f, true)

    fun key(message_id: Long, body: String): String = "$message_id:${body.hashCode()}:${body.length}"

    fun peek(key: String): otp_entry? = synchronized(entries) { entries[key] }

    fun code(key: String, body: String): String? {
        peek(key)?.let { return it.code }
        val found = detect(body)
        synchronized(entries) {
            entries[key] = otp_entry(found)
            while (entries.size > capacity) {
                val eldest = entries.keys.iterator()
                eldest.next()
                eldest.remove()
            }
        }
        return found
    }

    companion object {
        const val default_capacity = 512
    }
}

internal val thread_otp_codes = otp_code_cache()
