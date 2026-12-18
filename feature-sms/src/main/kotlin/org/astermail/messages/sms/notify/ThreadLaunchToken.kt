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

package org.astermail.messages.sms.notify

import android.content.Context
import android.content.Intent
import java.security.MessageDigest
import java.security.SecureRandom

object ThreadLaunchToken {
    const val extra_token = "org.astermail.messages.extra.OPEN_TOKEN"
    private const val prefs_name = "thread_launch_token"
    private const val key_token = "token"
    private const val token_bytes = 16

    @Volatile
    private var cached: String? = null

    fun token(context: Context): String {
        cached?.let { return it }
        synchronized(this) {
            cached?.let { return it }
            val prefs = context.applicationContext.getSharedPreferences(prefs_name, Context.MODE_PRIVATE)
            val stored = prefs.getString(key_token, null)?.takeIf { it.isNotBlank() }
            val value = stored ?: generate().also { prefs.edit().putString(key_token, it).apply() }
            cached = value
            return value
        }
    }

    fun stamp(context: Context, intent: Intent): Intent = intent.putExtra(extra_token, token(context))

    fun matches(expected: String?, presented: String?): Boolean {
        if (expected.isNullOrEmpty() || presented.isNullOrEmpty()) return false
        return MessageDigest.isEqual(expected.toByteArray(Charsets.UTF_8), presented.toByteArray(Charsets.UTF_8))
    }

    private fun generate(): String {
        val bytes = ByteArray(token_bytes)
        SecureRandom().nextBytes(bytes)
        return bytes.joinToString("") { (it.toInt() and 0xff).toString(16).padStart(2, '0') }
    }
}
