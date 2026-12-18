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

import org.astermail.messages.sms.model.Attachment
import org.astermail.messages.sms.model.Message
import org.astermail.messages.sms.reactions.ReactionBadge
import org.astermail.messages.sms.reactions.TargetKind
import org.astermail.messages.sms.reactions.fold_text_reactions
import org.astermail.messages.sms.util.comparison_key

data class thread_item(
    val key: String,
    val message: Message,
    val members: List<Message>,
    val album: List<Attachment>?,
    val reactions: List<ReactionBadge>,
) {
    val is_outgoing: Boolean get() = message.is_outgoing
    val body: String get() = message.body
}

private fun visible_parts(message: Message): List<Attachment> =
    message.attachments.filter { it.text == null && !it.content_type.contains("smil", ignoreCase = true) }

private fun media_only_parts(message: Message): List<Attachment>? {
    if (message.body.isNotBlank() || message.needs_download) return null
    val parts = visible_parts(message)
    if (parts.isEmpty() || !parts.all { is_media_attachment(it) }) return null
    return parts
}

fun thread_target_kind(message: Message): TargetKind {
    if (message.body.isNotBlank()) return TargetKind.text
    val parts = visible_parts(message)
    return when {
        parts.isEmpty() -> TargetKind.text
        parts.any { it.content_type.startsWith("image/") } -> TargetKind.image
        parts.any { it.content_type.startsWith("video/") } -> TargetKind.video
        parts.any { it.content_type.startsWith("audio/") } -> TargetKind.audio
        else -> TargetKind.attachment
    }
}

private fun merge_badges(lists: List<List<ReactionBadge>>): List<ReactionBadge> {
    if (lists.size == 1) return lists[0]
    val merged = LinkedHashMap<String, ReactionBadge>()
    for (list in lists) {
        for (badge in list) {
            val current = merged[badge.emoji]
            merged[badge.emoji] = if (current == null) {
                badge
            } else {
                current.copy(from_me = current.from_me || badge.from_me, count = current.count + badge.count)
            }
        }
    }
    return merged.values.toList()
}

fun build_thread_items(messages_oldest_first: List<Message>, labels: thread_date_labels): List<thread_item> {
    if (messages_oldest_first.isEmpty()) return emptyList()
    val fold = fold_text_reactions(
        items_oldest_first = messages_oldest_first,
        body = { it.body },
        is_outgoing = { it.is_outgoing },
        key = { it.key },
        kind = { thread_target_kind(it) },
        date = { it.date },
        has_attachments = { visible_parts(it).isNotEmpty() || it.needs_download },
        sender = { comparison_key(it.address).ifEmpty { it.address } },
    )
    val visible = if (fold.hidden_keys.isEmpty()) {
        messages_oldest_first
    } else {
        messages_oldest_first.filter { it.key !in fold.hidden_keys }
    }
    val items = ArrayList<thread_item>(visible.size)
    var index = 0
    while (index < visible.size) {
        val first = visible[index]
        val first_media = media_only_parts(first)
        val members = arrayListOf(first)
        val album = ArrayList<Attachment>()
        if (first_media != null) {
            album += first_media
            var next = index + 1
            while (next < visible.size) {
                val candidate = visible[next]
                val candidate_media = media_only_parts(candidate) ?: break
                val previous = members.last()
                if (candidate.address != previous.address || !same_bubble_group(previous, candidate, labels)) break
                members += candidate
                album += candidate_media
                next++
            }
        }
        val badge_lists = members.mapNotNull { fold.badges[it.key] }
        items += thread_item(
            key = first.key,
            message = members.last(),
            members = members,
            album = if (members.size > 1) album else null,
            reactions = if (badge_lists.isEmpty()) emptyList() else merge_badges(badge_lists),
        )
        index += members.size
    }
    return items
}
