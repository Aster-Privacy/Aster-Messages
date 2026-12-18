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

package org.astermail.messages.security

import android.content.Intent
import android.net.Uri
import java.util.Locale
import org.astermail.messages.sms.util.SafeLog
import org.astermail.messages.ui.LaunchTarget
import org.astermail.messages.ui.launch_target_from_intent

object inbound_intent_guard {
    const val max_shared_text_chars = 20_000
    const val max_address_chars = 256
    const val max_recipients = 100
    const val max_shared_attachments = 10
    const val max_attachment_uri_chars = 2_048
    private val privileged_authorities = setOf(
        "sms", "mms", "mms-sms", "telephony", "icc", "call_log", "contacts", "com.android.contacts",
        "com.android.contacts.directory", "com.android.blockednumber", "settings", "user_dictionary",
    )

    fun read(intent: Intent?, own_package: String, expected_token: String?): LaunchTarget? {
        val parsed = try {
            launch_target_from_intent(intent, expected_token)
        } catch (e: RuntimeException) {
            SafeLog.w("inbound intent rejected: ${e.javaClass.simpleName}")
            null
        }
        over_limit = exceeds_attachment_limit(parsed, own_package)
        return sanitize(parsed, own_package)
    }

    @Volatile
    private var over_limit = false

    fun take_over_limit(): Boolean {
        val value = over_limit
        over_limit = false
        return value
    }

    fun exceeds_attachment_limit(target: LaunchTarget?, own_package: String): Boolean {
        if (target !is LaunchTarget.Compose) return false
        val offered = listOfNotNull(target.attachment) + target.more_attachments
        return offered.filter { is_allowed_attachment(it, own_package) }.distinct().size > max_shared_attachments
    }

    fun sanitize(target: LaunchTarget?, own_package: String): LaunchTarget? = when (target) {
        is LaunchTarget.Compose -> {
            val offered = listOfNotNull(target.attachment) + target.more_attachments
            val allowed = offered.filter { is_allowed_attachment(it, own_package) }.distinct().take(max_shared_attachments)
            if (allowed.size < offered.size) SafeLog.w("shared attachment rejected")
            LaunchTarget.Compose(
                address = target.address?.let { cap_recipients(it) },
                body = target.body?.take_whole(max_shared_text_chars),
                attachment = allowed.firstOrNull(),
                more_attachments = allowed.drop(1),
            )
        }
        else -> target
    }

    fun is_allowed_attachment(raw: String, own_package: String): Boolean {
        if (raw.length > max_attachment_uri_chars) return false
        val uri = try {
            Uri.parse(raw)
        } catch (e: RuntimeException) {
            return false
        }
        if (uri.scheme?.lowercase(Locale.ROOT) != "content") return false
        val authority = uri.authority?.lowercase(Locale.ROOT) ?: return false
        if (authority.isBlank() || authority.contains('@')) return false
        val own = own_package.lowercase(Locale.ROOT)
        if (authority == own || authority.startsWith("$own.")) return false
        if (authority in privileged_authorities) return false
        val path = uri.encodedPath.orEmpty().lowercase(Locale.ROOT).replace("%25", "%").replace("%2e", ".")
        if (path.contains("..")) return false
        return true
    }

    private fun cap_recipients(address: String): String {
        val recipients = address.split(',', ';').map { it.trim() }.filter { it.isNotEmpty() }
        if (recipients.size <= 1) return address.take_whole(max_address_chars)
        if (recipients.size > max_recipients) SafeLog.w("shared recipients over the limit")
        return recipients.take(max_recipients).joinToString(", ") { it.take_whole(max_address_chars) }
    }

    private fun String.take_whole(count: Int): String {
        if (length <= count) return this
        val end = if (count > 0 && this[count - 1].isHighSurrogate()) count - 1 else count
        return substring(0, end)
    }
}
