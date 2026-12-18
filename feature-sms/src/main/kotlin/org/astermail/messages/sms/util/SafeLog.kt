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

import android.util.Log

object SafeLog {
    private const val tag = "AsterMessages"
    private const val max_chain = 8

    fun redact_address(address: String?): String {
        if (address.isNullOrBlank()) return "<none>"
        val digits = address.filter { it.isDigit() }
        if (digits.length < 4) return "<short>"
        return "…" + digits.takeLast(2)
    }

    fun d(message: String) {
        Log.d(tag, message)
    }

    internal fun with_error(message: String, error: Throwable?): String {
        if (error == null) return message
        val chain = generateSequence(error) { it.cause.takeIf { cause -> cause !== it } }
            .take(max_chain)
            .joinToString(" < ") { it.javaClass.simpleName.ifEmpty { "Throwable" } }
        return "$message: $chain"
    }

    fun w(message: String, error: Throwable? = null) {
        Log.w(tag, with_error(message, error))
    }

    fun e(message: String, error: Throwable? = null) {
        Log.e(tag, with_error(message, error))
    }
}
