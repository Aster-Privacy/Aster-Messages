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


package org.astermail.messages.sms.ui.media

import android.util.LruCache
import androidx.compose.runtime.Immutable
import org.astermail.messages.sms.model.Attachment
import org.astermail.messages.sms.model.Message

@Immutable
data class media_viewer_item(
    val attachment: Attachment,
    val message_key: String? = null,
    val date_ms: Long = 0L,
    val sender: String? = null,
)

fun media_page_key(attachment: Attachment): String = "${attachment.part_id}:${attachment.uri}"

fun is_viewer_media(attachment: Attachment): Boolean =
    attachment.content_type.startsWith("image/") || attachment.content_type.startsWith("video/")

fun conversation_media(messages: List<Message>): List<media_viewer_item> =
    messages
        .sortedBy { it.date }
        .flatMap { message ->
            message.attachments
                .filter { is_viewer_media(it) }
                .map { media_viewer_item(it, message.key, message.date, if (message.is_outgoing) null else message.address) }
        }
        .distinctBy { media_page_key(it.attachment) }

object media_gallery {
    private val groups = LruCache<String, List<Attachment>>(512)

    fun register(items: List<Attachment>) {
        if (items.size < 2) return
        items.forEach { groups.put(it.uri, items) }
    }

    fun items_for(attachment: Attachment): List<media_viewer_item> {
        val group = groups.get(attachment.uri)?.takeIf { list -> list.any { it.uri == attachment.uri } } ?: listOf(attachment)
        return group.filter { is_viewer_media(it) }.map { media_viewer_item(it) }.ifEmpty { listOf(media_viewer_item(attachment)) }
    }
}
