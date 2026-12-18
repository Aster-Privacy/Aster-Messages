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

package org.astermail.messages.sms.ui

import android.content.ClipData
import org.astermail.android.design.components.app_toast
import android.content.ClipboardManager
import android.content.Context
import android.os.Build
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import compose.icons.TablerIcons
import compose.icons.tablericons.ArrowLeft
import compose.icons.tablericons.Bell
import compose.icons.tablericons.BellOff
import compose.icons.tablericons.Copy
import compose.icons.tablericons.DotsVertical
import compose.icons.tablericons.EyeOff
import java.io.IOException
import kotlinx.coroutines.launch
import org.astermail.android.design.AsterMaterial
import org.astermail.android.design.aster_reduce_motion
import org.astermail.android.design.aster_side_insets
import org.astermail.android.design.components.AsterIconButton
import org.astermail.android.design.components.aster_menu_item
import org.astermail.android.design.components.aster_menu
import org.astermail.messages.sms.R
import org.astermail.messages.sms.channel.AsterChannel
import org.astermail.messages.sms.channel.ChannelPost
import org.astermail.messages.sms.channel.remember_aster_channel_state
import org.astermail.messages.sms.model.DeliveryState
import org.astermail.messages.sms.model.Message
import org.astermail.messages.sms.model.MessageBox
import org.astermail.messages.sms.reactions.ReactionBadge
import org.astermail.messages.sms.ui.components.bubble_status
import org.astermail.messages.sms.ui.components.remember_thread_menu_state
import org.astermail.messages.sms.ui.components.thread_menu_action
import org.astermail.messages.sms.ui.components.thread_menu_capture
import org.astermail.messages.sms.ui.components.thread_menu_state
import org.astermail.messages.sms.ui.components.thread_message_menu
import org.astermail.messages.sms.ui.components.thread_group_position
import org.astermail.messages.sms.ui.components.thread_message_row
import org.astermail.messages.sms.ui.components.aster_channel_avatar
import org.astermail.messages.sms.ui.components.format_day_header
import org.astermail.messages.sms.ui.components.format_message_time
import org.astermail.messages.sms.ui.components.incoming_bubble_color
import org.astermail.messages.sms.ui.components.same_day
import org.astermail.messages.sms.ui.components.verified_badge
import org.astermail.messages.sms.ui.components.verified_badge_gap
import org.astermail.android.design.bubble_outgoing
import org.astermail.android.design.hairline

private val header_height = 56.dp
private val header_avatar = 40.dp
private val chip_shape = RoundedCornerShape(12.dp)
private val footer_min_height = 52.dp
private const val mute_crossfade_ms = 150
private const val mute_press_ms = 100
private const val mute_pressed_alpha = 0.5f

private fun post_key(seq: Int): String = "post_$seq"

@Immutable
private sealed interface ChannelEntry {
    val key: String

    data class Day(val millis: Long) : ChannelEntry {
        override val key: String get() = "day_$millis"
    }

    data class Post(val post: ChannelPost) : ChannelEntry {
        override val key: String get() = post_key(post.seq)
    }
}

private fun build_entries(posts: List<ChannelPost>): List<ChannelEntry> {
    val out = ArrayList<ChannelEntry>(posts.size * 2)
    var previous: Long? = null
    posts.sortedBy { it.posted_at }.forEach { post ->
        if (previous == null || !same_day(previous!!, post.posted_at)) out += ChannelEntry.Day(post.posted_at)
        out += ChannelEntry.Post(post)
        previous = post.posted_at
    }
    return out.asReversed()
}

@Composable
fun AsterChannelScreen(on_back: () -> Unit) {
    val colors = AsterMaterial.colors
    val context = LocalContext.current
    val resources = LocalResources.current
    val channel = remember { AsterChannel.get(context) }
    val state = remember_aster_channel_state()
    val scope = rememberCoroutineScope()
    var menu_open by remember { mutableStateOf(false) }
    var muted_override by remember { mutableStateOf<Boolean?>(null) }
    val reaction_overrides = remember { mutableStateMapOf<Int, Set<String>>() }
    val entries = remember(state.posts) { build_entries(state.posts) }
    val list_state = rememberLazyListState()
    val post_menu = remember_thread_menu_state()
    val post_layer = rememberGraphicsLayer()
    val post_rects = remember { HashMap<String, Rect>() }
    val muted = muted_override ?: state.muted

    LaunchedEffect(Unit) { channel.mark_read() }
    LaunchedEffect(state.muted) {
        if (muted_override == state.muted) muted_override = null
    }
    LaunchedEffect(state.reactions) {
        reaction_overrides.keys.toList().forEach { seq ->
            if (reaction_overrides[seq] == state.reactions[seq].orEmpty()) reaction_overrides.remove(seq)
        }
    }

    fun show_toast(text: String) {
        app_toast.show(context, text)
    }

    fun post_reactions(seq: Int): Set<String> = reaction_overrides[seq] ?: state.reactions[seq].orEmpty()

    fun toggle_reaction(seq: Int, emoji: String) {
        val current = post_reactions(seq)
        val add = emoji !in current
        val next = if (add) current + emoji else current - emoji
        reaction_overrides[seq] = next
        scope.launch {
            try {
                channel.set_reaction(seq, emoji, add)
            } catch (e: IOException) {
                if (reaction_overrides[seq] == next) reaction_overrides.remove(seq)
                show_toast(resources.getString(R.string.channel_reaction_failed))
            }
        }
    }

    val leave: () -> Unit = { on_back() }
    val toggle_mute: () -> Unit = {
        val target = !muted
        muted_override = target
        show_toast(resources.getString(if (target) R.string.channel_muted_toast else R.string.channel_unmuted_toast))
        scope.launch {
            try {
                channel.set_muted(target)
            } catch (e: IOException) {
                if (muted_override == target) muted_override = null
                show_toast(resources.getString(R.string.channel_mute_failed))
            }
        }
    }
    val hide: () -> Unit = {
        menu_open = false
        scope.launch { channel.set_hidden(true) }
        leave()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.bg_primary),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .aster_side_insets()
                .statusBarsPadding(),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = header_height)
                    .padding(horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                AsterIconButton(
                    icon = TablerIcons.ArrowLeft,
                    content_description = stringResource(R.string.channel_back),
                    onClick = leave,
                    icon_size = 24,
                    auto_mirror = true,
                )
                Spacer(Modifier.width(4.dp))
                aster_channel_avatar(size = header_avatar)
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = stringResource(R.string.channel_name),
                            color = colors.text_primary,
                            fontSize = 18.sp,
                            lineHeight = 24.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier
                                .weight(1f, fill = false)
                                .semantics { heading() },
                        )
                        Spacer(Modifier.width(verified_badge_gap))
                        verified_badge(text_size = 18.sp)
                    }
                    Text(
                        text = stringResource(R.string.channel_subtitle),
                        color = colors.text_tertiary,
                        fontSize = 13.sp,
                        lineHeight = 18.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Box {
                    AsterIconButton(
                        icon = TablerIcons.DotsVertical,
                        content_description = stringResource(R.string.channel_more),
                        onClick = { menu_open = true },
                    )
                    aster_menu(expanded = menu_open, on_dismiss = { menu_open = false }) {
                        aster_menu_item(
                            label = stringResource(if (muted) R.string.channel_unmute else R.string.channel_mute),
                            icon = if (muted) TablerIcons.Bell else TablerIcons.BellOff,
                            on_click = {
                                menu_open = false
                                toggle_mute()
                            },
                        )
                        aster_menu_item(
                            label = stringResource(R.string.channel_hide),
                            icon = TablerIcons.EyeOff,
                            on_click = hide,
                        )
                    }
                }
            }
            LazyColumn(
                state = list_state,
                reverseLayout = true,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp, Alignment.Bottom),
            ) {
                items(
                    items = entries,
                    key = { it.key },
                    contentType = { if (it is ChannelEntry.Day) "day" else "post" },
                ) { entry ->
                    when (entry) {
                        is ChannelEntry.Day -> day_chip(entry.millis)
                        is ChannelEntry.Post -> {
                            val seq = entry.post.seq
                            post_row(
                                post = entry.post,
                                reactions = post_reactions(seq),
                                menu = post_menu,
                                layer = post_layer,
                                rects = post_rects,
                                on_long_click = {
                                    post_rects[entry.key]?.let { post_menu.open(entry.key, it, false) }
                                },
                                on_reaction_click = { emoji ->
                                    if (post_reactions(seq).size > 1) {
                                        post_rects[entry.key]?.let { post_menu.open(entry.key, it, false) }
                                    } else {
                                        toggle_reaction(seq, emoji)
                                    }
                                },
                            )
                        }
                    }
                }
            }
            channel_mute_bar(muted = muted, on_toggle = toggle_mute)
        }
        val menu_post = post_menu.key?.let { key -> state.posts.firstOrNull { post_key(it.seq) == key } }
        if (menu_post != null) {
            val menu_seq = menu_post.seq
            val menu_body = post_text(context, menu_post)
            val copied_label = stringResource(R.string.thread_message_copied)
            thread_message_menu(
                state = post_menu,
                layer = post_layer,
                mine = post_reactions(menu_seq),
                actions = listOf(
                    thread_menu_action(stringResource(R.string.thread_copy), TablerIcons.Copy) {
                        post_menu.close()
                        copy_post(context, menu_body)
                        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) show_toast(copied_label)
                    },
                ),
                reactions_enabled = true,
                on_react = { emoji -> toggle_reaction(menu_seq, emoji) },
                react_label = { resources.getString(R.string.thread_react_with, it) },
                more_label = stringResource(R.string.thread_menu_more_reactions),
                dismiss_label = stringResource(R.string.thread_menu_dismiss),
                backspace_label = stringResource(R.string.thread_emoji_backspace),
            )
        }
    }
}

private fun post_text(context: Context, post: ChannelPost): String =
    context.getString(post.title_res) + "\n\n" + context.getString(post.body_res)

private fun copy_post(context: Context, text: String) {
    val clipboard = context.getSystemService(ClipboardManager::class.java) ?: return
    clipboard.setPrimaryClip(ClipData.newPlainText("", text))
}

@Composable
private fun channel_mute_bar(muted: Boolean, on_toggle: () -> Unit) {
    val colors = AsterMaterial.colors
    val reduce_motion = aster_reduce_motion()
    val mute_state = stringResource(if (muted) R.string.channel_muted_state else R.string.channel_unmuted_state)
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val press_alpha by animateFloatAsState(
        targetValue = if (pressed) mute_pressed_alpha else 1f,
        animationSpec = if (reduce_motion) snap() else tween(mute_press_ms),
        label = "channel_mute_press",
    )
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(colors.bg_primary)
            .navigationBarsPadding(),
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .height(0.5.dp)
                .background(colors.hairline),
        )
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = footer_min_height)
                .clickable(
                    interactionSource = interaction,
                    indication = null,
                    role = Role.Button,
                    onClick = on_toggle,
                )
                .semantics { stateDescription = mute_state }
                .graphicsLayer { alpha = press_alpha },
            contentAlignment = Alignment.Center,
        ) {
            Crossfade(
                targetState = muted,
                animationSpec = if (reduce_motion) snap() else tween(mute_crossfade_ms),
                label = "channel_mute_state",
            ) { is_muted ->
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                ) {
                    Icon(
                        imageVector = if (is_muted) TablerIcons.Bell else TablerIcons.BellOff,
                        contentDescription = null,
                        tint = colors.accent_blue,
                        modifier = Modifier.size(20.dp),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = stringResource(if (is_muted) R.string.channel_unmute else R.string.channel_mute),
                        color = colors.accent_blue,
                        fontSize = 16.sp,
                        lineHeight = 22.sp,
                        fontWeight = FontWeight.Medium,
                    )
                }
            }
        }
    }
}

@Composable
private fun day_chip(millis: Long) {
    val colors = AsterMaterial.colors
    val context = LocalContext.current
    val label = remember(millis) { format_day_header(context, millis) }
    Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        Text(
            text = label,
            color = colors.text_secondary,
            fontSize = 13.sp,
            lineHeight = 18.sp,
            fontWeight = FontWeight.Medium,
            modifier = Modifier
                .background(colors.bg_hover, chip_shape)
                .padding(horizontal = 12.dp, vertical = 4.dp)
                .semantics { heading() },
        )
    }
}

@Composable
private fun post_row(
    post: ChannelPost,
    reactions: Set<String>,
    menu: thread_menu_state,
    layer: GraphicsLayer,
    rects: HashMap<String, Rect>,
    on_long_click: () -> Unit,
    on_reaction_click: (String) -> Unit,
) {
    val colors = AsterMaterial.colors
    val context = LocalContext.current
    val title = stringResource(post.title_res)
    val body = stringResource(post.body_res)
    val time = remember(post.posted_at) { format_message_time(context, post.posted_at) }
    val message = remember(post.seq, post.posted_at, title, body) {
        Message(
            id = post.seq.toLong(),
            thread_id = 0L,
            address = "",
            body = title + "\n\n" + body,
            date = post.posted_at,
            date_sent = post.posted_at,
            box = MessageBox.inbox,
            delivery = DeliveryState.none,
            read = true,
            sub_id = -1,
            is_mms = false,
            error_code = 0,
        )
    }
    val key = post_key(post.seq)
    val badges = remember(reactions) { reactions.map { ReactionBadge(it, true, 1) } }
    Box(
        Modifier
            .onGloballyPositioned {
                val at = it.positionInRoot()
                val rect = Rect(at.x, at.y, at.x + it.size.width, at.y + it.size.height)
                rects[key] = rect
                menu.track(key, rect)
            }
            .thread_menu_capture(menu, key, layer),
    ) {
        thread_message_row(
            message = message,
            position = thread_group_position.single,
            status = bubble_status.none,
            outgoing_color = colors.bubble_outgoing,
            incoming_color = incoming_bubble_color(colors),
            time_label = time,
            status_label = null,
            expanded = false,
            show_status = false,
            show_time = true,
            on_click = {},
            on_long_click = on_long_click,
            on_retry = {},
            reactions = badges,
            on_reaction_click = on_reaction_click,
        )
    }
}
