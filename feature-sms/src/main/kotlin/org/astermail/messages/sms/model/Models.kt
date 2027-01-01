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

package org.astermail.messages.sms.model

import androidx.compose.runtime.Immutable

enum class MessageBox { inbox, sent, outbox, failed, queued, draft }

enum class DeliveryState { none, pending, delivered, failed }

@Immutable
data class Attachment(
    val part_id: Long,
    val content_type: String,
    val uri: String,
    val file_name: String?,
    val text: String?,
)

@Immutable
data class Message(
    val id: Long,
    val thread_id: Long,
    val address: String,
    val body: String,
    val date: Long,
    val date_sent: Long,
    val box: MessageBox,
    val delivery: DeliveryState,
    val read: Boolean,
    val sub_id: Int,
    val is_mms: Boolean,
    val error_code: Int,
    val attachments: List<Attachment> = emptyList(),
    val locked: Boolean = false,
    val needs_download: Boolean = false,
    val starred: Boolean = false,
    val satellite_pending: Boolean = false,
) {
    val is_outgoing: Boolean
        get() = box == MessageBox.sent || box == MessageBox.outbox || box == MessageBox.failed || box == MessageBox.queued
    val key: String
        get() = message_key(id, is_mms)
}

fun message_key(id: Long, is_mms: Boolean): String = if (is_mms) "mms:$id" else "sms:$id"

@Immutable
data class Conversation(
    val thread_id: Long,
    val recipients: List<String>,
    val title: String,
    val snippet: String,
    val date: Long,
    val unread_count: Int,
    val message_count: Int,
    val is_group: Boolean,
    val archived: Boolean,
    val has_draft: Boolean,
    val last_box: MessageBox,
    val pinned: Boolean = false,
    val muted: Boolean = false,
    val is_known_contact: Boolean = false,
    val blocked: Boolean = false,
    val attachment_type: String? = null,
    val failed_count: Int = 0,
    val photo_uri: String? = null,
    val member_names: List<String> = emptyList(),
    val marked_unread: Boolean = false,
    val identity_key: String = "",
) {
    val is_unread: Boolean
        get() = unread_count > 0 || marked_unread
}

@Immutable
data class ThreadPrefs(
    val thread_id: Long,
    val pinned: Boolean = false,
    val muted: Boolean = false,
    val sub_id: Int = -1,
    val locked: Boolean = false,
    val wallpaper_uri: String? = null,
    val custom_title: String? = null,
)

@Immutable
data class Contact(
    val display_name: String,
    val lookup_key: String?,
    val photo_uri: String?,
)
