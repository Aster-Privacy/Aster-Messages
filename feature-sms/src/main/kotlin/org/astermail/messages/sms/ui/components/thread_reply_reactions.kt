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

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import compose.icons.TablerIcons
import compose.icons.tablericons.ArrowBackUp
import compose.icons.tablericons.X
import org.astermail.android.design.local_aster_colors
import org.astermail.android.design.AsterSpacing
import org.astermail.android.design.SquircleShape
import org.astermail.android.design.components.AsterBottomSheet
import org.astermail.android.design.components.AsterIconButton
import org.astermail.messages.sms.reactions.ReactionBadge

data class thread_reply_target(val key: String, val name: String, val body: String)

data class thread_reaction_entry(val emoji: String, val name: String, val mine: Boolean)

data class thread_reaction_patch(val badges: List<ReactionBadge>, val base: List<ReactionBadge>, val at: Long)

private val reply_bar_width = 3.dp
private val reply_bar_height = 36.dp
private val reply_icon_size = 18.dp
private val reaction_row_height = 56.dp
private const val reactions_sheet_fraction = 0.7f

fun thread_patch_reactions(current: List<ReactionBadge>, emoji: String, add: Boolean): List<ReactionBadge> {
    if (add) {
        val existing = current.firstOrNull { it.emoji == emoji } ?: return current + ReactionBadge(emoji, true, 1)
        if (existing.from_me) return current
        return current.map { if (it.emoji == emoji) it.copy(from_me = true, count = it.count + 1) else it }
    }
    return current.mapNotNull { badge ->
        when {
            badge.emoji != emoji || !badge.from_me -> badge
            badge.count > 1 -> badge.copy(from_me = false, count = badge.count - 1)
            else -> null
        }
    }
}

fun thread_reaction_total(badges: List<ReactionBadge>): Int = badges.sumOf { it.count.coerceAtLeast(1) }

fun thread_reaction_entries(
    badges: List<ReactionBadge>,
    you_label: String,
    other_label: (Int) -> String,
): List<thread_reaction_entry> {
    val mine = badges.filter { it.from_me }.map { thread_reaction_entry(it.emoji, you_label, true) }
    val others = badges.mapNotNull { badge ->
        val count = badge.count.coerceAtLeast(1) - if (badge.from_me) 1 else 0
        if (count <= 0) null else thread_reaction_entry(badge.emoji, other_label(count), false)
    }
    return mine + others
}

@Composable
fun thread_reply_preview(
    title: String,
    body: String,
    accent: Color,
    text_color: Color,
    muted_color: Color,
    cancel_label: String,
    on_cancel: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(start = AsterSpacing.md, end = AsterSpacing.xs, top = AsterSpacing.sm),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .width(reply_bar_width)
                .height(reply_bar_height)
                .clip(SquircleShape(2.dp))
                .background(accent),
        )
        Spacer(Modifier.width(AsterSpacing.sm))
        Icon(
            imageVector = TablerIcons.ArrowBackUp,
            contentDescription = null,
            tint = accent,
            modifier = Modifier.size(reply_icon_size),
        )
        Spacer(Modifier.width(AsterSpacing.sm))
        Column(Modifier.weight(1f)) {
            Text(
                text = title,
                color = text_color,
                fontSize = 13.sp,
                lineHeight = 18.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = body,
                color = muted_color,
                fontSize = 14.sp,
                lineHeight = 18.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        AsterIconButton(
            icon = TablerIcons.X,
            content_description = cancel_label,
            onClick = on_cancel,
            tint = muted_color,
            icon_size = 20,
        )
    }
}

@Composable
fun thread_reactions_sheet(
    title: String,
    entries: List<thread_reaction_entry>,
    remove_label: String,
    can_remove: Boolean,
    on_remove: (String) -> Unit,
    on_dismiss: () -> Unit,
) {
    val colors = local_aster_colors.current
    val max_height = (LocalConfiguration.current.screenHeightDp * reactions_sheet_fraction).dp
    AsterBottomSheet(on_dismiss = on_dismiss, title = title) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = max_height)
                .verticalScroll(rememberScrollState())
                .padding(bottom = AsterSpacing.md),
        ) {
            entries.forEach { entry ->
                val removable = entry.mine && can_remove
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = reaction_row_height)
                        .then(if (removable) Modifier.clickable(role = Role.Button, onClick = { on_remove(entry.emoji) }) else Modifier)
                        .padding(horizontal = AsterSpacing.xxl),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(
                        Modifier
                            .weight(1f)
                            .padding(vertical = AsterSpacing.sm),
                    ) {
                        Text(
                            text = entry.name,
                            color = colors.text_primary,
                            fontSize = 16.sp,
                            lineHeight = 22.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (removable) {
                            Text(
                                text = remove_label,
                                color = colors.text_tertiary,
                                fontSize = 13.sp,
                                lineHeight = 18.sp,
                                maxLines = 1,
                            )
                        }
                    }
                    Spacer(Modifier.width(AsterSpacing.md))
                    Text(text = entry.emoji, fontSize = 24.sp, lineHeight = 30.sp)
                }
            }
        }
    }
}
