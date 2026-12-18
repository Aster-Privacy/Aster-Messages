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

enum class NotificationContentMode { full, hide_body, hide_all }

object NotificationPrivacy {
    const val slot_reply = 0
    const val slot_mark_read = 1
    const val slot_dismissed = 2
    const val slot_copy_code = 3
    const val slot_open = 4
    const val slot_bubble = 5
    const val slot_delete = 6
    const val slot_settings = 7

    fun content_mode(show_previews: Boolean, app_lock_enabled: Boolean): NotificationContentMode = when {
        app_lock_enabled -> NotificationContentMode.hide_all
        !show_previews -> NotificationContentMode.hide_body
        else -> NotificationContentMode.full
    }

    fun shows_sender(mode: NotificationContentMode): Boolean = mode != NotificationContentMode.hide_all

    fun shows_body(mode: NotificationContentMode): Boolean = mode == NotificationContentMode.full

    fun actions_require_auth(mode: NotificationContentMode): Boolean = mode == NotificationContentMode.hide_all

    fun reply_opens_app(mode: NotificationContentMode): Boolean = mode == NotificationContentMode.hide_all

    fun background_actions_shown(mode: NotificationContentMode): Boolean = !reply_opens_app(mode)

    fun offers_scheduled_retry(missing_attachment: Boolean, app_lock_on: Boolean): Boolean = !missing_attachment && !app_lock_on

    fun local_only(mode: NotificationContentMode, is_code: Boolean): Boolean = is_code || mode == NotificationContentMode.hide_all

    fun request_code(thread_id: Long, slot: Int): Int = ((thread_id and 0x0FFF_FFFFL).toInt() shl 3) or (slot and 7)

    fun thread_notification_id(thread_id: Long): Int = (thread_id and 0x7FFF_FFFFL).toInt()

    fun message_notification_id(message_id: Long): Int = (message_id and 0x7FFF_FFFFL).toInt()

    fun is_copyable_code(code: String?): Boolean =
        code != null && code.length in 4..10 && code.all { it in '0'..'9' || it in 'A'..'Z' }

    fun offers_copy_code(mode: NotificationContentMode): Boolean = mode != NotificationContentMode.hide_all

    fun copy_code_allowed(code: String?, device_locked: Boolean, app_lock_enabled: Boolean): Boolean =
        !device_locked && !app_lock_enabled && is_copyable_code(code)

    const val burst_window_ms = 2_000L

    const val max_preview_chars = 1_000

    private const val zero_width_joiner = '\u200D'

    private fun is_hidden_char(c: Char): Boolean = when {
        c == '\n' -> false
        c == zero_width_joiner -> false
        Character.getType(c) == Character.FORMAT.toInt() -> true
        Character.isISOControl(c) -> true
        else -> false
    }

    fun clean_text(text: String): String = if (text.none(::is_hidden_char)) text else text.filterNot(::is_hidden_char)

    fun clean_name(name: String): String = clean_text(name).replace('\n', ' ').trim()

    fun preview_text(raw: String): String {
        val body = clean_text(raw)
        if (body.length <= max_preview_chars) return body
        val end = if (Character.isHighSurrogate(body[max_preview_chars - 1])) max_preview_chars - 1 else max_preview_chars
        return body.substring(0, end) + "\u2026"
    }

    fun keeps_code_local(seen_code: Boolean, is_code: Boolean): Boolean = seen_code || is_code

    fun threads_to_evict(posted: List<Pair<Int, Long>>, incoming_id: Int, max: Int): List<Int> {
        val others = posted.filter { it.first != incoming_id }.sortedBy { it.second }
        val excess = others.size - (max - 1)
        return if (excess <= 0) emptyList() else others.take(excess).map { it.first }
    }

    fun badge_count(shown: Int, stored: Int?): Int = maxOf(shown, stored ?: 0).coerceAtLeast(1)

    fun alert_quietly(duplicate: Boolean, last_alert: Long, now: Long): Boolean =
        duplicate || (last_alert > 0L && now - last_alert in 0 until burst_window_ms)

    fun same_message(
        id_a: Long,
        mms_a: Boolean,
        body_a: String,
        time_a: Long,
        id_b: Long,
        mms_b: Boolean,
        body_b: String,
        time_b: Long,
    ): Boolean = if (id_a > 0L && id_b > 0L) id_a == id_b && mms_a == mms_b else mms_a == mms_b && time_a == time_b && body_a == body_b
}
