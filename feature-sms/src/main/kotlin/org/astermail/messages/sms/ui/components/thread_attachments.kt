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

import android.content.Context
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.text.format.Formatter
import android.util.LruCache
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.compose.AsyncImagePainter
import coil.request.ImageRequest
import coil.size.Precision
import coil.size.Scale
import compose.icons.TablerIcons
import compose.icons.tablericons.Paperclip
import compose.icons.tablericons.PhotoOff
import compose.icons.tablericons.PlayerPause
import compose.icons.tablericons.PlayerPlay
import java.io.IOException
import java.util.Locale
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import org.astermail.android.design.AsterSpring
import org.astermail.android.design.aster_reduce_motion
import org.astermail.android.design.local_aster_colors
import org.astermail.messages.sms.model.Attachment
import org.astermail.messages.sms.model.Message
import org.astermail.messages.sms.ui.media.media_gallery
import org.astermail.messages.sms.R
import org.astermail.messages.sms.ui.media.grid_tile_target
import org.astermail.messages.sms.ui.media.plan_media_grid
import org.astermail.messages.sms.util.SafeLog
import org.astermail.android.design.bg_elevated

private val media_corner = 18.dp
private val media_max_width = 320.dp
private const val media_width_fraction = 0.78f
private const val media_default_aspect = 4f / 3f
private const val media_min_aspect = 0.7f
private const val media_max_aspect = 2f
private val play_badge_size = 48.dp
private val file_icon_size = 40.dp
private val media_grid_gap = 3.dp
private val media_grid_inner_corner = 4.dp
private val media_grid_tile_size = 180.dp
private val media_grid_play_size = 36.dp
private const val media_selected_scale = 0.94f
private val media_grid_scrim = Color(0x73000000)
private const val hashed_name_min_length = 12
private const val prewarm_limit = 48

class media_probe(val aspect: Float, val duration_ms: Long)

private val probe_cache = LruCache<String, media_probe>(256)

fun cached_media_probe(uri: String): media_probe? = probe_cache.get(uri)

fun is_media_attachment(attachment: Attachment): Boolean =
    attachment.content_type.startsWith("image/") || attachment.content_type.startsWith("video/")

fun display_attachment_name(name: String?, fallback: String): String {
    val visible = name?.filterNot { Character.getType(it) == Character.FORMAT.toInt() || it.isISOControl() }
    val trimmed = visible?.trim()?.trim('<', '>')?.trim().orEmpty()
    if (trimmed.isEmpty() || trimmed.contains('@')) return fallback
    val stem = trimmed.substringBeforeLast('.')
    val looks_hashed = stem.length >= hashed_name_min_length &&
        stem.all { it.isLetterOrDigit() } &&
        stem.count { it.isDigit() } >= stem.length / 3
    return if (looks_hashed) fallback else trimmed
}

fun format_clock(ms: Long): String {
    val total_seconds = (ms.coerceAtLeast(0L) + 500L) / 1000L
    val minutes = total_seconds / 60
    val seconds = total_seconds % 60
    return String.format(Locale.getDefault(), "%d:%02d", minutes, seconds)
}

suspend fun probe_media(context: Context, attachment: Attachment): media_probe? = withContext(Dispatchers.IO) {
    probe_cache.get(attachment.uri)?.let { return@withContext it }
    val uri = Uri.parse(attachment.uri)
    val probe = try {
        if (attachment.content_type.startsWith("image/")) probe_image(context, uri) else probe_av(context, uri)
    } catch (e: IOException) {
        SafeLog.w("attachment probe failed", e)
        null
    } catch (e: RuntimeException) {
        SafeLog.w("attachment probe unavailable", e)
        null
    }
    probe?.also { probe_cache.put(attachment.uri, it) }
}

private fun probe_image(context: Context, uri: Uri): media_probe? {
    val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, options) }
    if (options.outWidth <= 0 || options.outHeight <= 0) return null
    return media_probe(options.outWidth.toFloat() / options.outHeight.toFloat(), 0L)
}

private fun probe_av(context: Context, uri: Uri): media_probe? = MediaMetadataRetriever().use { retriever ->
    retriever.setDataSource(context, uri)
    val duration = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
    val width = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toFloatOrNull() ?: 0f
    val height = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toFloatOrNull() ?: 0f
    val rotation = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)?.toIntOrNull() ?: 0
    val aspect = when {
        width <= 0f || height <= 0f -> media_default_aspect
        rotation == 90 || rotation == 270 -> height / width
        else -> width / height
    }
    media_probe(aspect, duration)
}

private suspend fun attachment_size(context: Context, uri: String): Long? = withContext(Dispatchers.IO) {
    try {
        context.contentResolver.openFileDescriptor(Uri.parse(uri), "r")?.use { it.statSize.takeIf { size -> size > 0L } }
    } catch (e: IOException) {
        null
    } catch (e: RuntimeException) {
        null
    }
}

private fun media_aspect(probe: media_probe?): Float =
    (probe?.aspect ?: media_default_aspect).coerceIn(media_min_aspect, media_max_aspect)

private const val media_crossfade_ms = 150

private const val animated_max_edge_px = 720

private fun is_animated_type(content_type: String): Boolean {
    val type = content_type.lowercase(Locale.ROOT)
    return type == "image/gif" || type == "image/webp"
}

private const val max_fill_stretch = 3f

internal fun media_decode_scale(source_aspect: Float?, box_aspect: Float): Scale {
    if (source_aspect == null || !source_aspect.isFinite() || source_aspect <= 0f) return Scale.FIT
    if (!box_aspect.isFinite() || box_aspect <= 0f) return Scale.FIT
    val stretch = source_aspect / box_aspect
    return if (stretch in (1f / max_fill_stretch)..max_fill_stretch) Scale.FILL else Scale.FIT
}

private fun media_request(
    context: Context,
    attachment: Attachment,
    aspect: Float,
    width_px: Int,
    reduce_motion: Boolean = false,
    source_aspect: Float? = null,
): ImageRequest {
    val animated = is_animated_type(attachment.content_type)
    val base_width = if (animated) minOf(width_px, animated_max_edge_px) else width_px
    val height = (base_width / aspect).roundToInt().coerceAtLeast(1)
    val scale_down = if (animated && height > animated_max_edge_px) animated_max_edge_px.toFloat() / height else 1f
    val final_width = (base_width * scale_down).roundToInt().coerceAtLeast(1)
    val final_height = (height * scale_down).roundToInt().coerceAtLeast(1)
    return ImageRequest.Builder(context)
        .data(Uri.parse(attachment.uri))
        .size(final_width, final_height)
        .scale(media_decode_scale(source_aspect, aspect))
        .precision(Precision.INEXACT)
        .apply {
            if (reduce_motion) crossfade(false) else crossfade(media_crossfade_ms)
            if (animated && reduce_motion) {
                decoderFactory(still_decoder_factory)
                memoryCacheKey("${attachment.uri}#still")
            }
        }
        .build()
}

internal fun preview_request(context: Context, uri: String, edge_px: Int): ImageRequest = ImageRequest.Builder(context)
    .data(Uri.parse(uri))
    .size(preview_decode_edge(edge_px), preview_decode_edge(edge_px))
    .scale(preview_decode_scale)
    .precision(Precision.INEXACT)
    .build()

internal fun preview_decode_edge(edge_px: Int): Int = edge_px.coerceAtLeast(1) * 2

internal val preview_decode_scale = Scale.FIT

@Composable
private fun media_failed_mark() {
    val colors = local_aster_colors.current
    Icon(
        imageVector = TablerIcons.PhotoOff,
        contentDescription = null,
        tint = colors.text_secondary,
        modifier = Modifier.size(28.dp),
    )
}

@Composable
fun prewarm_thread_media(messages: List<Message>) {
    val context = LocalContext.current
    val loader = remember_sms_image_loader()
    val width_px = with(LocalDensity.current) { media_max_width.roundToPx() }
    val reduce_motion = aster_reduce_motion()
    val media = remember(messages) {
        messages
            .sortedByDescending { it.date }
            .flatMap { message -> message.attachments.filter { is_media_attachment(it) } }
            .take(prewarm_limit)
    }
    LaunchedEffect(media, width_px, reduce_motion) {
        media.forEach { attachment ->
            val probe = probe_media(context, attachment)
            loader.execute(media_request(context, attachment, media_aspect(probe), width_px, reduce_motion, probe?.aspect))
        }
    }
}

private fun Modifier.attachment_max_width(fraction: Float, cap: Dp): Modifier = layout { measurable, constraints ->
    val limit = minOf((constraints.maxWidth * fraction).roundToInt(), cap.roundToPx())
    val placeable = measurable.measure(constraints.copy(minWidth = minOf(constraints.minWidth, limit), maxWidth = limit))
    layout(placeable.width, placeable.height) { placeable.place(0, 0) }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun thread_media_attachment(
    attachment: Attachment,
    content_description: String,
    play_label: String,
    on_click: () -> Unit,
    on_long_click: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = local_aster_colors.current
    val context = LocalContext.current
    val is_video = attachment.content_type.startsWith("video/")
    val probe by produceState(initialValue = cached_media_probe(attachment.uri), attachment.uri) {
        if (value == null) value = probe_media(context, attachment)
    }
    val reduce_motion = aster_reduce_motion()
    val target_aspect = media_aspect(probe)
    val known_at_start = remember(attachment.uri) { cached_media_probe(attachment.uri) != null }
    val aspect by animateFloatAsState(
        targetValue = target_aspect,
        animationSpec = if (reduce_motion || known_at_start) snap() else AsterSpring.spatial_default(),
        label = "media_aspect",
    )
    val width_px = with(LocalDensity.current) { media_max_width.roundToPx() }
    val source_aspect = probe?.aspect
    val request = remember(attachment.uri, context, target_aspect, source_aspect, width_px, reduce_motion) {
        media_request(context, attachment, target_aspect, width_px, reduce_motion, source_aspect)
    }
    var failed by remember(attachment.uri) { mutableStateOf(false) }
    Box(
        modifier = modifier
            .attachment_max_width(media_width_fraction, media_max_width)
            .fillMaxWidth()
            .aspectRatio(aspect)
            .clip(RoundedCornerShape(media_corner))
            .background(colors.bg_secondary)
            .combinedClickable(
                role = if (is_video) Role.Button else Role.Image,
                onClick = on_click,
                onLongClick = on_long_click,
                hapticFeedbackEnabled = false,
            ),
        contentAlignment = Alignment.Center,
    ) {
        AsyncImage(
            model = request,
            imageLoader = remember_sms_image_loader(),
            contentDescription = content_description,
            contentScale = ContentScale.Crop,
            onState = { failed = it is AsyncImagePainter.State.Error },
            modifier = Modifier.fillMaxSize(),
        )
        if (failed && !is_video) media_failed_mark()
        if (is_video) {
            Box(
                modifier = Modifier
                    .size(play_badge_size)
                    .clip(CircleShape)
                    .background(colors.bg_elevated),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = TablerIcons.PlayerPlay,
                    contentDescription = play_label,
                    tint = colors.text_primary,
                    modifier = Modifier.size(22.dp),
                )
            }
            val duration = probe?.duration_ms ?: 0L
            if (duration > 0L) {
                Text(
                    text = format_clock(duration),
                    color = colors.text_primary,
                    fontSize = 11.sp,
                    lineHeight = 14.sp,
                    fontFamily = thread_font_family,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(8.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(colors.bg_elevated)
                        .padding(horizontal = 6.dp, vertical = 2.dp),
                )
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun thread_media_grid(
    items: List<Attachment>,
    is_outgoing: Boolean,
    image_label: String,
    video_label: String,
    play_label: String,
    on_click: (Attachment) -> Unit,
    on_long_click: () -> Unit,
    selected: Boolean,
    modifier: Modifier = Modifier,
) {
    val colors = local_aster_colors.current
    val reduce_motion = aster_reduce_motion()
    val select_scale = animateFloatAsState(
        targetValue = if (selected) media_selected_scale else 1f,
        animationSpec = if (reduce_motion) snap() else AsterSpring.spatial_fast(),
        label = "media_select_scale",
    )
    val ring_modifier = Modifier
        .graphicsLayer {
            scaleX = select_scale.value
            scaleY = select_scale.value
            transformOrigin = TransformOrigin(if (is_outgoing) 1f else 0f, 0.5f)
        }
        .then(if (selected) Modifier.border(3.dp, colors.accent_blue, RoundedCornerShape(media_corner)) else Modifier)
    SideEffect { media_gallery.register(items) }
    if (items.size == 1) {
        val attachment = items[0]
        val is_video = attachment.content_type.startsWith("video/")
        thread_media_attachment(
            attachment = attachment,
            content_description = display_attachment_name(attachment.file_name, if (is_video) video_label else image_label),
            play_label = play_label,
            on_click = { on_click(attachment) },
            on_long_click = on_long_click,
            modifier = modifier.then(ring_modifier),
        )
        return
    }
    val plan = plan_media_grid(items.size)
    val shown = items.take(plan.shown)
    val overflow = plan.overflow
    val label_for = { attachment: Attachment ->
        display_attachment_name(attachment.file_name, if (attachment.content_type.startsWith("video/")) video_label else image_label)
    }
    val aspect = plan.aspect
    Box(
        modifier = modifier
            .attachment_max_width(media_width_fraction, media_max_width)
            .fillMaxWidth()
            .aspectRatio(aspect)
            .then(ring_modifier)
            .clip(RoundedCornerShape(media_corner)),
    ) {
        when (shown.size) {
            2 -> Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(media_grid_gap)) {
                shown.forEach { attachment ->
                    media_grid_tile(attachment, label_for(attachment), play_label, 0, { on_click(attachment) }, on_long_click, Modifier.weight(1f).fillMaxHeight())
                }
            }
            3 -> Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(media_grid_gap)) {
                media_grid_tile(shown[0], label_for(shown[0]), play_label, 0, { on_click(shown[0]) }, on_long_click, Modifier.weight(1f).fillMaxHeight())
                Column(Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(media_grid_gap)) {
                    media_grid_tile(shown[1], label_for(shown[1]), play_label, 0, { on_click(shown[1]) }, on_long_click, Modifier.weight(1f).fillMaxWidth())
                    media_grid_tile(shown[2], label_for(shown[2]), play_label, 0, { on_click(shown[2]) }, on_long_click, Modifier.weight(1f).fillMaxWidth())
                }
            }
            else -> Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(media_grid_gap)) {
                listOf(0, 2).forEach { start ->
                    Row(Modifier.weight(1f).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(media_grid_gap)) {
                        listOf(start, start + 1).forEach { index ->
                            val attachment = shown[index]
                            val extra = if (index == shown.lastIndex) overflow else 0
                            val target = items.getOrElse(grid_tile_target(plan, index)) { attachment }
                            media_grid_tile(attachment, label_for(attachment), play_label, extra, { on_click(target) }, on_long_click, Modifier.weight(1f).fillMaxHeight())
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun media_grid_tile(
    attachment: Attachment,
    content_description: String,
    play_label: String,
    extra: Int,
    on_click: () -> Unit,
    on_long_click: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = local_aster_colors.current
    val context = LocalContext.current
    val is_video = attachment.content_type.startsWith("video/")
    val reduce_motion = aster_reduce_motion()
    val tile_px = with(LocalDensity.current) { media_grid_tile_size.roundToPx() }
    val tile_probe by produceState(initialValue = cached_media_probe(attachment.uri), attachment.uri) {
        if (value == null) value = probe_media(context, attachment)
    }
    val tile_source_aspect = tile_probe?.aspect
    val request = remember(attachment.uri, context, tile_px, reduce_motion, tile_source_aspect) {
        media_request(context, attachment, 1f, tile_px, reduce_motion, tile_source_aspect)
    }
    var failed by remember(attachment.uri) { mutableStateOf(false) }
    val resources = LocalContext.current.resources
    val more_label = if (extra > 0) resources.getQuantityString(R.plurals.media_more_label, extra, extra) else null
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(media_grid_inner_corner))
            .background(colors.bg_secondary)
            .combinedClickable(
                role = if (is_video) Role.Button else Role.Image,
                onClick = on_click,
                onLongClick = on_long_click,
                hapticFeedbackEnabled = false,
            ),
        contentAlignment = Alignment.Center,
    ) {
        AsyncImage(
            model = request,
            imageLoader = remember_sms_image_loader(),
            contentDescription = more_label ?: content_description,
            contentScale = ContentScale.Crop,
            onState = { failed = it is AsyncImagePainter.State.Error },
            modifier = Modifier.fillMaxSize(),
        )
        if (failed && !is_video) media_failed_mark()
        if (is_video && extra <= 0) {
            Box(
                modifier = Modifier
                    .size(media_grid_play_size)
                    .clip(CircleShape)
                    .background(colors.bg_elevated),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = TablerIcons.PlayerPlay,
                    contentDescription = play_label,
                    tint = colors.text_primary,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
        if (extra > 0) {
            Box(
                modifier = Modifier.fillMaxSize().background(media_grid_scrim),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = resources.getString(R.string.media_more_count, extra),
                    color = Color.White,
                    fontSize = 24.sp,
                    lineHeight = 28.sp,
                    fontFamily = thread_font_family,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }
    }
}

@Composable
fun thread_file_attachment(
    attachment: Attachment,
    accent: Color,
    on_accent: Color,
    text_color: Color,
    fallback_label: String,
    on_click: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val name = remember(attachment.file_name, fallback_label) { display_attachment_name(attachment.file_name, fallback_label) }
    val size_label by produceState<String?>(initialValue = null, attachment.uri) {
        value = attachment_size(context, attachment.uri)?.let { Formatter.formatShortFileSize(context, it) }
    }
    Row(
        modifier = modifier
            .clickable(role = Role.Button, onClick = on_click)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(file_icon_size)
                .clip(CircleShape)
                .background(accent),
            contentAlignment = Alignment.Center,
        ) {
            Icon(imageVector = TablerIcons.Paperclip, contentDescription = null, tint = on_accent, modifier = Modifier.size(18.dp))
        }
        Spacer(Modifier.width(10.dp))
        Column {
            Text(
                text = name,
                color = text_color,
                fontSize = 14.sp,
                lineHeight = 18.sp,
                fontFamily = thread_font_family,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
            )
            if (size_label != null) {
                Text(
                    text = size_label.orEmpty(),
                    color = text_color,
                    fontSize = 12.sp,
                    lineHeight = 14.sp,
                    fontFamily = thread_font_family,
                    fontWeight = FontWeight.Normal,
                    maxLines = 1,
                )
            }
        }
    }
}
