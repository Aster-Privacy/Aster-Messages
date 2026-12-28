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

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.text.format.Formatter
import android.view.ViewGroup
import android.view.WindowManager
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.snap
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import coil.compose.AsyncImage
import coil.request.ImageRequest
import compose.icons.TablerIcons
import compose.icons.tablericons.Copy
import compose.icons.tablericons.CornerUpLeft
import compose.icons.tablericons.CornerUpRight
import compose.icons.tablericons.DotsVertical
import compose.icons.tablericons.Download
import compose.icons.tablericons.ExternalLink
import compose.icons.tablericons.Message
import compose.icons.tablericons.MoodSmile
import compose.icons.tablericons.PlayerPause
import compose.icons.tablericons.PlayerPlay
import compose.icons.tablericons.Share
import compose.icons.tablericons.X
import kotlin.math.abs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.astermail.android.design.AsterSpring
import org.astermail.android.design.aster_reduce_motion
import org.astermail.android.design.components.AsterEdgeToEdgeDialogWindow
import org.astermail.android.design.components.aster_bar_appearance
import org.astermail.messages.sms.R
import org.astermail.messages.sms.contacts.hides_number
import org.astermail.messages.sms.contacts.local_hide_contact_numbers
import org.astermail.messages.sms.contacts.lookup_contact
import org.astermail.messages.sms.model.Attachment
import org.astermail.messages.sms.ui.media.copy_for_export
import org.astermail.messages.sms.ui.media.copy_media
import org.astermail.messages.sms.ui.media.export_uri
import org.astermail.messages.sms.ui.media.media_action
import org.astermail.messages.sms.ui.media.media_action_sheet
import org.astermail.messages.sms.ui.media.media_bar_button
import org.astermail.messages.sms.ui.media.media_gallery
import org.astermail.messages.sms.ui.media.media_gestures
import org.astermail.messages.sms.ui.media.media_page_key
import org.astermail.messages.sms.ui.media.media_viewer_item
import org.astermail.messages.sms.ui.media.read_media_details
import org.astermail.messages.sms.ui.media.remember_media_decay
import org.astermail.messages.sms.ui.media.save_media
import org.astermail.messages.sms.ui.media.share_media
import org.astermail.messages.sms.ui.media.zoom_state
import org.astermail.messages.sms.ui.media.zoomable_photo
import org.astermail.messages.sms.util.SafeLog

private val viewer_background = Color(0xFF000000)
private val viewer_bar_appearance = aster_bar_appearance(light_status = false, light_navigation = false)
private val viewer_track_tone = Color(0xFF3A3A3C)
private val viewer_pill_tone = Color(0xFF2C2C2E)
private val viewer_foreground = Color.White
private val viewer_scrim_top = Color(0x99000000)
private val viewer_play_size = 56.dp
private val viewer_bar_height = 64.dp
private val viewer_page_gap = 16.dp
private const val dismiss_fraction = 0.18f
private const val dismiss_scale_drop = 0.15f
private const val dismiss_fade_drop = 0.7f
private const val entrance_scale_from = 0.94f
private const val position_poll_ms = 250L
private const val notice_ms = 2200L
private const val dismiss_velocity_dp = 1100f

@Composable
fun media_viewer(
    attachment: Attachment,
    on_dismiss: () -> Unit,
    on_open_externally: (Attachment) -> Unit,
    on_notice: (String) -> Unit,
) {
    val items = remember(attachment.uri, attachment.part_id) { media_gallery.items_for(attachment) }
    val start = remember(items, attachment.uri) { items.indexOfFirst { it.attachment.uri == attachment.uri }.coerceAtLeast(0) }
    media_viewer(
        items = items,
        start_index = start,
        on_dismiss = on_dismiss,
        on_open_externally = on_open_externally,
        on_notice = on_notice,
    )
}

@Composable
fun media_viewer(
    items: List<media_viewer_item>,
    start_index: Int,
    on_dismiss: () -> Unit,
    on_open_externally: (Attachment) -> Unit,
    on_notice: (String) -> Unit,
    on_reply: ((media_viewer_item) -> Unit)? = null,
    on_forward: ((media_viewer_item) -> Unit)? = null,
    on_react: ((media_viewer_item) -> Unit)? = null,
    on_show_in_chat: ((media_viewer_item) -> Unit)? = null,
) {
    if (items.isEmpty()) {
        LaunchedEffect(Unit) { on_dismiss() }
        return
    }
    val context = LocalContext.current
    val resources = LocalResources.current
    val hide_numbers = local_hide_contact_numbers.current
    val density = LocalDensity.current
    val haptics = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val reduce_motion = aster_reduce_motion()
    val decay = remember_media_decay()
    val pager = rememberPagerState(initialPage = start_index.coerceIn(0, items.lastIndex)) { items.size }
    var controls_visible by remember { mutableStateOf(true) }
    var sheet_open by remember { mutableStateOf(false) }
    var closing by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var notice by remember { mutableStateOf<String?>(null) }
    var container_height by remember { mutableFloatStateOf(0f) }
    val drag_y = remember { Animatable(0f) }
    val entrance = remember { Animatable(if (reduce_motion) 1f else 0f) }
    val dismiss_velocity = with(density) { dismiss_velocity_dp.dp.toPx() }
    LaunchedEffect(Unit) { if (!reduce_motion) entrance.animateTo(1f, AsterSpring.spatial()) }
    LaunchedEffect(notice) {
        if (notice != null) {
            delay(notice_ms)
            notice = null
        }
    }
    val current_index = pager.currentPage.coerceIn(0, items.lastIndex)
    val current_item = items[current_index]

    fun close() {
        if (closing) return
        closing = true
        sheet_open = false
        if (reduce_motion) {
            on_dismiss()
            return
        }
        scope.launch {
            coroutineScope {
                launch { entrance.animateTo(0f, AsterSpring.effects()) }
                if (abs(drag_y.value) > 1f) {
                    val target = if (drag_y.value < 0f) -container_height else container_height
                    launch { drag_y.animateTo(target, AsterSpring.fast_spatial()) }
                }
            }
            withFrameNanos { }
            on_dismiss()
        }
    }

    fun open_sheet(from_long_press: Boolean) {
        if (sheet_open || closing) return
        if (from_long_press) haptics.performHapticFeedback(HapticFeedbackType.LongPress)
        sheet_open = true
    }

    fun run_action(work: suspend () -> Boolean, success: String?, failure: String) {
        if (busy) return
        busy = true
        sheet_open = false
        scope.launch {
            val done = try {
                work()
            } finally {
                busy = false
            }
            val text = if (done) success else failure
            if (text != null) notice = text
        }
    }

    fun hand_off(callback: (media_viewer_item) -> Unit) {
        if (closing) return
        val item = current_item
        callback(item)
        close()
    }

    val on_dismiss_drag: (Float) -> Unit = { y -> scope.launch { drag_y.snapTo(y) } }
    val on_dismiss_end: (Float, Float) -> Unit = { y, velocity ->
        if (abs(y) > container_height * dismiss_fraction || abs(velocity) > dismiss_velocity) {
            close()
        } else {
            scope.launch { if (reduce_motion) drag_y.snapTo(0f) else drag_y.animateTo(0f, AsterSpring.spatial()) }
        }
    }

    val is_video_current = current_item.attachment.content_type.startsWith("video/")
    val sheet_actions = buildList {
        on_reply?.let { add(media_action("reply", TablerIcons.CornerUpLeft, resources.getString(R.string.media_action_reply)) { hand_off(it) }) }
        on_react?.let { add(media_action("react", TablerIcons.MoodSmile, resources.getString(R.string.media_action_react)) { hand_off(it) }) }
        on_forward?.let { add(media_action("forward", TablerIcons.CornerUpRight, resources.getString(R.string.media_action_forward)) { hand_off(it) }) }
        on_show_in_chat?.let { add(media_action("show", TablerIcons.Message, resources.getString(R.string.media_action_show_in_chat)) { hand_off(it) }) }
        add(
            media_action("save", TablerIcons.Download, resources.getString(R.string.media_action_save)) {
                run_action(
                    work = { save_media(context, current_item.attachment) },
                    success = resources.getString(R.string.media_saved_to_device),
                    failure = resources.getString(R.string.media_viewer_save_failed),
                )
            },
        )
        add(
            media_action("share", TablerIcons.Share, resources.getString(R.string.media_action_share)) {
                run_action(
                    work = { share_media(context, current_item.attachment) },
                    success = null,
                    failure = resources.getString(R.string.media_viewer_share_failed),
                )
            },
        )
        if (!is_video_current) {
            add(
                media_action("copy", TablerIcons.Copy, resources.getString(R.string.media_action_copy)) {
                    run_action(
                        work = { copy_media(context, current_item.attachment, resources.getString(R.string.media_viewer_image)) },
                        success = if (copy_needs_notice(Build.VERSION.SDK_INT)) resources.getString(R.string.media_copied) else null,
                        failure = resources.getString(R.string.media_copy_failed),
                    )
                },
            )
        }
    }

    Dialog(
        onDismissRequest = { if (sheet_open) sheet_open = false else close() },
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        AsterEdgeToEdgeDialogWindow(viewer_bar_appearance)
        val window = (LocalView.current.parent as? DialogWindowProvider)?.window
        SideEffect {
            window?.let {
                it.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
                it.clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
                it.setDimAmount(0f)
                it.setWindowAnimations(0)
            }
        }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .onSizeChanged { container_height = it.height.toFloat() },
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        val progress = (abs(drag_y.value) / size.height.coerceAtLeast(1f)).coerceIn(0f, 1f)
                        alpha = (1f - progress * dismiss_fade_drop) * entrance.value
                    }
                    .background(viewer_background),
            )
            HorizontalPager(
                state = pager,
                beyondViewportPageCount = 1,
                pageSpacing = viewer_page_gap,
                userScrollEnabled = !sheet_open,
                key = { media_page_key(items[it].attachment) },
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        val progress = (abs(drag_y.value) / size.height.coerceAtLeast(1f)).coerceIn(0f, 1f)
                        val grow = entrance_scale_from + (1f - entrance_scale_from) * entrance.value
                        val drop = (1f - progress * dismiss_scale_drop) * grow
                        translationY = drag_y.value
                        scaleX = drop
                        scaleY = drop
                        alpha = entrance.value
                    },
            ) { page ->
                val item = items[page]
                val is_current = pager.settledPage == page
                val zoom = remember { zoom_state() }
                LaunchedEffect(is_current) { if (!is_current) zoom.snap_reset() }
                val label = display_attachment_name(item.attachment.file_name, resources.getString(R.string.media_viewer_image))
                if (item.attachment.content_type.startsWith("video/")) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .media_gestures(
                                state = zoom,
                                zoom_enabled = false,
                                reduce_motion = reduce_motion,
                                decay = decay,
                                launch_effect = { block -> scope.launch { block() } },
                                on_tap = { controls_visible = !controls_visible },
                                on_long_press = { open_sheet(true) },
                                on_dismiss_drag = on_dismiss_drag,
                                on_dismiss_end = on_dismiss_end,
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (is_current && !closing) {
                            viewer_video(item.attachment, controls_visible, reduce_motion, viewer_bar_height, on_open_externally)
                        } else {
                            val poster = remember(item.attachment.uri, context) {
                                ImageRequest.Builder(context).data(Uri.parse(item.attachment.uri)).crossfade(false).build()
                            }
                            AsyncImage(
                                model = poster,
                                imageLoader = remember_sms_image_loader(),
                                contentDescription = null,
                                contentScale = ContentScale.Fit,
                                modifier = Modifier.fillMaxSize(),
                            )
                        }
                    }
                } else {
                    zoomable_photo(
                        uri = item.attachment.uri,
                        label = label,
                        is_current = is_current,
                        reduce_motion = reduce_motion,
                        state = zoom,
                        on_tap = { controls_visible = !controls_visible },
                        on_long_press = { open_sheet(true) },
                        on_dismiss_drag = on_dismiss_drag,
                        on_dismiss_end = on_dismiss_end,
                    )
                }
            }
            AnimatedVisibility(
                visible = controls_visible && !closing,
                enter = if (reduce_motion) fadeIn(snap()) else fadeIn(AsterSpring.effects()),
                exit = if (reduce_motion) fadeOut(snap()) else fadeOut(AsterSpring.fast_effects()),
                modifier = Modifier.align(Alignment.TopCenter),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Brush.verticalGradient(listOf(viewer_scrim_top, Color.Transparent)))
                        .statusBarsPadding()
                        .padding(horizontal = 4.dp, vertical = 4.dp)
                        .heightIn(min = 56.dp),
                ) {
                    media_bar_button(TablerIcons.X, resources.getString(R.string.media_viewer_close), Modifier.align(Alignment.CenterStart)) { close() }
                    if (items.size > 1) {
                        Text(
                            text = resources.getString(R.string.media_position, current_index + 1, items.size),
                            color = viewer_foreground,
                            fontSize = 15.sp,
                            lineHeight = 20.sp,
                            fontFamily = thread_font_family,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier
                                .align(Alignment.Center)
                                .semantics { liveRegion = LiveRegionMode.Polite },
                        )
                    }
                    media_bar_button(TablerIcons.DotsVertical, resources.getString(R.string.media_more_options), Modifier.align(Alignment.CenterEnd)) {
                        open_sheet(false)
                    }
                }
            }
            AnimatedVisibility(
                visible = controls_visible && !closing,
                enter = if (reduce_motion) fadeIn(snap()) else fadeIn(AsterSpring.effects()),
                exit = if (reduce_motion) fadeOut(snap()) else fadeOut(AsterSpring.fast_effects()),
                modifier = Modifier.align(Alignment.BottomCenter),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Brush.verticalGradient(listOf(Color.Transparent, viewer_scrim_top)))
                        .navigationBarsPadding()
                        .heightIn(min = viewer_bar_height)
                        .padding(horizontal = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceEvenly,
                ) {
                    media_bar_button(TablerIcons.Share, resources.getString(R.string.media_action_share)) {
                        run_action(
                            work = { share_media(context, current_item.attachment) },
                            success = null,
                            failure = resources.getString(R.string.media_viewer_share_failed),
                        )
                    }
                    on_react?.let { callback ->
                        media_bar_button(TablerIcons.MoodSmile, resources.getString(R.string.media_action_react)) { hand_off(callback) }
                    }
                    on_reply?.let { callback ->
                        media_bar_button(TablerIcons.CornerUpLeft, resources.getString(R.string.media_action_reply)) { hand_off(callback) }
                    }
                    on_forward?.let { callback ->
                        media_bar_button(TablerIcons.CornerUpRight, resources.getString(R.string.media_action_forward)) { hand_off(callback) }
                    }
                    media_bar_button(TablerIcons.Download, resources.getString(R.string.media_action_save)) {
                        run_action(
                            work = { save_media(context, current_item.attachment) },
                            success = resources.getString(R.string.media_saved_to_device),
                            failure = resources.getString(R.string.media_viewer_save_failed),
                        )
                    }
                }
            }
            AnimatedVisibility(
                visible = notice != null,
                enter = if (reduce_motion) fadeIn(snap()) else fadeIn(AsterSpring.effects()),
                exit = if (reduce_motion) fadeOut(snap()) else fadeOut(AsterSpring.fast_effects()),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(bottom = viewer_bar_height + 16.dp),
            ) {
                Text(
                    text = notice.orEmpty(),
                    color = viewer_foreground,
                    fontSize = 14.sp,
                    lineHeight = 20.sp,
                    fontFamily = thread_font_family,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier
                        .padding(horizontal = 24.dp)
                        .clip(RoundedCornerShape(18.dp))
                        .background(viewer_pill_tone)
                        .padding(horizontal = 16.dp, vertical = 10.dp)
                        .semantics { liveRegion = LiveRegionMode.Polite },
                )
            }
            media_action_sheet(
                visible = sheet_open,
                reduce_motion = reduce_motion,
                actions = sheet_actions,
                info_key = media_page_key(current_item.attachment),
                load_info = { media_info_rows(context, current_item, hide_numbers) },
                on_close = { sheet_open = false },
            )
        }
    }
}

private suspend fun media_info_rows(context: Context, item: media_viewer_item, hide_numbers: Boolean): List<Pair<String, String>> {
    val details = read_media_details(context, item.attachment)
    val unknown = context.getString(R.string.media_info_unknown)
    return buildList {
        if (item.date_ms > 0L) {
            add(context.getString(R.string.media_info_date) to format_schedule_time(context, item.date_ms, show_year = true))
        }
        item.sender?.takeIf { it.isNotBlank() }?.let { sender ->
            val saved_name = if (hide_numbers) withContext(Dispatchers.IO) { lookup_contact(context, sender)?.display_name } else null
            add(context.getString(R.string.media_info_from) to (saved_name?.takeIf { hides_number(hide_numbers, it) } ?: sender))
        }
        add(context.getString(R.string.media_info_size) to (details.size_bytes?.let { Formatter.formatShortFileSize(context, it) } ?: unknown))
        if (details.width > 0 && details.height > 0) {
            add(context.getString(R.string.media_info_dimensions) to context.getString(R.string.media_info_dimensions_value, details.width, details.height))
        }
        add(context.getString(R.string.media_info_type) to (details.mime ?: item.attachment.content_type.ifBlank { unknown }))
    }
}

@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
@Composable
private fun viewer_video(
    attachment: Attachment,
    controls_visible: Boolean,
    reduce_motion: Boolean,
    bottom_inset: Dp,
    on_open_externally: (Attachment) -> Unit,
) {
    val context = LocalContext.current
    val resources = LocalResources.current
    val player = remember(attachment.uri) {
        ExoPlayer.Builder(context).build().apply {
            setMediaItem(MediaItem.fromUri(Uri.parse(attachment.uri)))
            prepare()
            playWhenReady = true
        }
    }
    var playing by remember(player) { mutableStateOf(false) }
    var duration_ms by remember(player) { mutableLongStateOf(0L) }
    var position_ms by remember(player) { mutableLongStateOf(0L) }
    var failed by remember(player) { mutableStateOf(false) }
    var scrubbing by remember(player) { mutableStateOf(false) }
    var scrub_fraction by remember(player) { mutableFloatStateOf(0f) }
    DisposableEffect(player) {
        val listener = object : Player.Listener {
            override fun onIsPlayingChanged(isPlaying: Boolean) {
                playing = isPlaying
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                if (playbackState == Player.STATE_READY) duration_ms = player.duration.coerceAtLeast(0L)
                if (playbackState == Player.STATE_ENDED) position_ms = duration_ms
            }

            override fun onPlayerError(error: PlaybackException) {
                SafeLog.w("video attachment playback failed", error)
                failed = true
            }
        }
        player.addListener(listener)
        onDispose {
            player.removeListener(listener)
            player.release()
        }
    }
    LifecycleEventEffect(Lifecycle.Event.ON_PAUSE) { player.pause() }
    LaunchedEffect(playing, scrubbing) {
        while (playing && !scrubbing) {
            position_ms = player.currentPosition.coerceAtLeast(0L)
            delay(position_poll_ms)
        }
    }
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        AndroidView(
            factory = { view_context ->
                PlayerView(view_context).apply {
                    useController = false
                    resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                    setShutterBackgroundColor(android.graphics.Color.TRANSPARENT)
                    this.player = player
                }
            },
            update = { it.player = player },
            onRelease = { it.player = null },
            modifier = Modifier.fillMaxSize(),
        )
        if (failed) {
            Column(
                modifier = Modifier.padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    text = resources.getString(R.string.media_viewer_video_failed),
                    color = viewer_foreground,
                    fontSize = 15.sp,
                    lineHeight = 20.sp,
                    fontFamily = thread_font_family,
                    fontWeight = FontWeight.Medium,
                )
                Row(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(viewer_pill_tone)
                        .clickable(role = Role.Button) { on_open_externally(attachment) }
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(imageVector = TablerIcons.ExternalLink, contentDescription = null, tint = viewer_foreground, modifier = Modifier.size(18.dp))
                    Text(
                        text = resources.getString(R.string.media_viewer_open_with),
                        color = viewer_foreground,
                        fontSize = 14.sp,
                        fontFamily = thread_font_family,
                        fontWeight = FontWeight.Medium,
                    )
                }
            }
        }
        AnimatedVisibility(
            visible = controls_visible && !failed,
            enter = if (reduce_motion) fadeIn(snap()) else fadeIn(AsterSpring.effects()),
            exit = if (reduce_motion) fadeOut(snap()) else fadeOut(AsterSpring.fast_effects()),
            modifier = Modifier.align(Alignment.BottomCenter),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(bottom = bottom_inset)
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box(
                    modifier = Modifier
                        .size(viewer_play_size)
                        .clip(CircleShape)
                        .clickable(role = Role.Button) {
                            if (player.playbackState == Player.STATE_ENDED) player.seekTo(0L)
                            if (playing) player.pause() else player.play()
                        }
                        .semantics { contentDescription = resources.getString(if (playing) R.string.wire_pause else R.string.wire_play) },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = if (playing) TablerIcons.PlayerPause else TablerIcons.PlayerPlay,
                        contentDescription = null,
                        tint = viewer_foreground,
                        modifier = Modifier.size(30.dp),
                    )
                }
                Spacer(Modifier.height(8.dp))
                val shown_fraction = if (scrubbing) scrub_fraction else if (duration_ms > 0L) (position_ms.toFloat() / duration_ms).coerceIn(0f, 1f) else 0f
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = format_clock(if (scrubbing) (scrub_fraction * duration_ms).toLong() else position_ms),
                        color = viewer_foreground,
                        fontSize = 12.sp,
                        fontFamily = thread_font_family,
                        fontWeight = FontWeight.Medium,
                    )
                    Slider(
                        value = shown_fraction,
                        onValueChange = {
                            scrubbing = true
                            scrub_fraction = it
                        },
                        onValueChangeFinished = {
                            player.seekTo((scrub_fraction * duration_ms).toLong())
                            position_ms = (scrub_fraction * duration_ms).toLong()
                            scrubbing = false
                        },
                        enabled = duration_ms > 0L,
                        colors = SliderDefaults.colors(
                            thumbColor = viewer_foreground,
                            activeTrackColor = viewer_foreground,
                            inactiveTrackColor = viewer_track_tone,
                            disabledThumbColor = viewer_track_tone,
                            disabledActiveTrackColor = viewer_track_tone,
                            disabledInactiveTrackColor = viewer_track_tone,
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .padding(horizontal = 12.dp)
                            .semantics { contentDescription = resources.getString(R.string.media_viewer_seek) },
                    )
                    Text(
                        text = format_clock(duration_ms),
                        color = viewer_foreground,
                        fontSize = 12.sp,
                        fontFamily = thread_font_family,
                        fontWeight = FontWeight.Medium,
                    )
                }
            }
        }
    }
}

suspend fun share_message_content(context: Context, text: String, attachments: List<Attachment>, on_notice: (String) -> Unit) {
    val uris = ArrayList<Uri>()
    val types = ArrayList<String>()
    for (attachment in attachments) {
        val export = copy_for_export(context, attachment) ?: continue
        val uri = export_uri(context, export.file) ?: continue
        uris += uri
        types += export.mime
    }
    if (text.isBlank() && uris.isEmpty()) {
        on_notice(context.getString(R.string.media_viewer_share_failed))
        return
    }
    val shared_type = types.distinct().singleOrNull() ?: "*/*"
    val send = when {
        uris.isEmpty() -> Intent(Intent.ACTION_SEND).setType("text/plain")
        uris.size == 1 -> Intent(Intent.ACTION_SEND).setType(shared_type).putExtra(Intent.EXTRA_STREAM, uris[0])
        else -> Intent(Intent.ACTION_SEND_MULTIPLE).setType(shared_type).putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
    }
    if (text.isNotBlank()) send.putExtra(Intent.EXTRA_TEXT, text)
    if (uris.isNotEmpty()) {
        send.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        val clip = ClipData.newRawUri(null, uris[0])
        uris.drop(1).forEach { clip.addItem(ClipData.Item(it)) }
        send.clipData = clip
    }
    val chooser = Intent.createChooser(send, null).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
    try {
        context.startActivity(chooser)
    } catch (e: ActivityNotFoundException) {
        on_notice(context.getString(R.string.media_viewer_share_failed))
    }
}
