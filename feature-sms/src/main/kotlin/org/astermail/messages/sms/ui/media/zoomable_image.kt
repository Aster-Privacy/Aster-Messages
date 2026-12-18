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

import android.net.Uri
import android.util.LruCache
import androidx.compose.animation.core.AnimationState
import androidx.compose.animation.core.DecayAnimationSpec
import androidx.compose.foundation.MutatorMutex
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.animateDecay
import androidx.compose.animation.rememberSplineBasedDecay
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.Image
import coil.compose.AsyncImage
import coil.imageLoader
import coil.memory.MemoryCache
import coil.compose.AsyncImagePainter
import coil.request.ImageRequest
import compose.icons.TablerIcons
import compose.icons.tablericons.PhotoOff
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.astermail.android.design.AsterSpring
import org.astermail.messages.sms.R
import org.astermail.messages.sms.ui.components.remember_sms_image_loader
import org.astermail.messages.sms.ui.components.still_decoder_factory
import org.astermail.messages.sms.ui.components.thread_font_family

private const val animated_max_edge = 720
private const val base_max_edge = 4096
private const val tile_settle_ms = 60L
private const val fling_min_velocity = 60f
private const val zoom_slop_fraction = 0.04f
private const val edge_tolerance = 0.5f
private val error_tone = Color(0xFFB0B0B5)
private const val preview_cache_bytes = 48 * 1024 * 1024

private object viewer_preview_cache {
    private val cache = object : LruCache<String, ImageBitmap>(preview_cache_bytes) {
        override fun sizeOf(key: String, value: ImageBitmap): Int = (value.width * value.height * 4).coerceAtLeast(1)
    }

    fun base_for(uri: String): ImageBitmap? = cache.get(uri)

    fun remember_base(uri: String, base: ImageBitmap) {
        if (cache.get(uri) !== base) cache.put(uri, base)
    }
}

@Stable
class zoom_state {
    var scale by mutableFloatStateOf(1f)
        private set
    var offset by mutableStateOf(Offset.Zero)
        private set
    var container by mutableStateOf(Size.Zero)
    var content by mutableStateOf(Size.Zero)
    private val mutex = MutatorMutex()

    val fitted: Size
        get() {
            val (w, h) = fit_size(content.width, content.height, container.width, container.height)
            return Size(w, h)
        }

    val is_zoomed: Boolean get() = scale > zoom_min + 0.01f

    private fun bounds(at_scale: Float): Offset {
        val fit = fitted
        return Offset(pan_bound(fit.width, container.width, at_scale), pan_bound(fit.height, container.height, at_scale))
    }

    private fun clamp(value: Offset, at_scale: Float): Offset {
        val bound = bounds(at_scale)
        return Offset(value.x.coerceIn(-bound.x, bound.x), value.y.coerceIn(-bound.y, bound.y))
    }

    fun at_edge(dx: Float): Boolean {
        val bound = bounds(scale).x
        return if (dx > 0f) offset.x >= bound - edge_tolerance else offset.x <= -bound + edge_tolerance
    }

    fun apply_gesture(centroid: Offset, pan: Offset, zoom: Float) {
        val next_scale = rubber_scale(scale, zoom, zoom_min, zoom_max)
        val center = Offset(container.width / 2f, container.height / 2f)
        val anchor = centroid - center
        val grown = next_scale / scale
        val moved = (offset - anchor) * grown + anchor + pan
        scale = next_scale
        offset = clamp(moved, next_scale)
    }

    suspend fun stop() {
        mutex.mutate { }
    }

    fun snap_reset() {
        scale = zoom_min
        offset = Offset.Zero
    }

    private suspend fun animate_to(target_scale: Float, target_offset: Offset, reduce_motion: Boolean) {
        val from_scale = scale
        val from_offset = offset
        if (reduce_motion) {
            scale = target_scale
            offset = target_offset
            return
        }
        animate(0f, 1f, animationSpec = AsterSpring.spatial_default()) { fraction, _ ->
            scale = from_scale + (target_scale - from_scale) * fraction
            offset = from_offset + (target_offset - from_offset) * fraction
        }
    }

    suspend fun reset(reduce_motion: Boolean) = mutex.mutate {
        animate_to(zoom_min, Offset.Zero, reduce_motion)
    }

    suspend fun zoom_at(tap: Offset, reduce_motion: Boolean) = mutex.mutate {
        val center = Offset(container.width / 2f, container.height / 2f)
        val anchor = tap - center
        val grown = zoom_double_tap / scale
        val target = clamp((offset - anchor) * grown + anchor, zoom_double_tap)
        animate_to(zoom_double_tap, target, reduce_motion)
    }

    suspend fun settle(velocity: Velocity, decay: DecayAnimationSpec<Float>, reduce_motion: Boolean) = mutex.mutate {
        val target_scale = scale.coerceIn(zoom_min, zoom_max)
        if (abs(target_scale - scale) > 0.001f || offset != clamp(offset, scale)) {
            val ratio = target_scale / scale
            animate_to(target_scale, clamp(offset * ratio, target_scale), reduce_motion)
            return@mutate
        }
        if (reduce_motion || !is_zoomed) return@mutate
        val bound = bounds(scale)
        coroutineScope {
            launch { fling_axis(offset.x, velocity.x, bound.x, decay) { offset = Offset(it, offset.y) } }
            launch { fling_axis(offset.y, velocity.y, bound.y, decay) { offset = Offset(offset.x, it) } }
        }
    }

    private suspend fun fling_axis(start: Float, velocity: Float, bound: Float, decay: DecayAnimationSpec<Float>, apply: (Float) -> Unit) {
        if (bound <= 0f || abs(velocity) < fling_min_velocity) return
        AnimationState(initialValue = start, initialVelocity = velocity).animateDecay(decay) {
            val clamped = value.coerceIn(-bound, bound)
            apply(clamped)
            if (clamped != value) cancelAnimation()
        }
    }
}

private enum class gesture_mode { undecided, transform, pass, dismiss }

fun Modifier.media_gestures(
    state: zoom_state,
    zoom_enabled: Boolean,
    reduce_motion: Boolean,
    decay: DecayAnimationSpec<Float>,
    launch_effect: (suspend () -> Unit) -> Unit,
    on_tap: () -> Unit,
    on_long_press: () -> Unit,
    on_dismiss_drag: (Float) -> Unit,
    on_dismiss_end: (Float, Float) -> Unit,
): Modifier = this
    .pointerInput(state, zoom_enabled, reduce_motion) {
        detectTapGestures(
            onTap = { on_tap() },
            onDoubleTap = if (zoom_enabled) {
                { tap ->
                    launch_effect {
                        if (state.is_zoomed) state.reset(reduce_motion) else state.zoom_at(tap, reduce_motion)
                    }
                }
            } else {
                null
            },
            onLongPress = { on_long_press() },
        )
    }
    .pointerInput(state, zoom_enabled, reduce_motion, decay) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false)
            if (zoom_enabled) launch_effect { state.stop() }
            val slop = viewConfiguration.touchSlop
            val zoom_slop = size.width.coerceAtMost(size.height) * zoom_slop_fraction
            var tracker = VelocityTracker()
            tracker.addPosition(down.uptimeMillis, down.position)
            var pointer_count = 1
            var mode = gesture_mode.undecided
            var travel = Offset.Zero
            var zoom_travel = 1f
            var dismiss_y = 0f
            while (true) {
                val event = awaitPointerEvent()
                val pressed = event.changes.filter { it.pressed }
                if (pressed.isEmpty()) break
                if (pressed.size != pointer_count) {
                    pointer_count = pressed.size
                    tracker = VelocityTracker()
                }
                val centroid = event.calculateCentroid(useCurrent = true)
                if (centroid != Offset.Unspecified) tracker.addPosition(pressed.first().uptimeMillis, centroid)
                val zoom = event.calculateZoom()
                val pan = event.calculatePan()
                if (mode == gesture_mode.undecided) {
                    if (event.changes.any { it.isConsumed }) {
                        mode = gesture_mode.pass
                    } else {
                        travel += pan
                        zoom_travel *= zoom
                        val multi = pressed.size > 1
                        val zoom_moved = abs(1f - zoom_travel) * size.width.coerceAtMost(size.height) / 2f > zoom_slop
                        if (travel.getDistance() > slop || (multi && zoom_moved)) {
                            mode = when {
                                zoom_enabled && multi -> gesture_mode.transform
                                zoom_enabled && state.is_zoomed ->
                                    if (abs(travel.x) > abs(travel.y) && state.at_edge(travel.x)) gesture_mode.pass else gesture_mode.transform
                                abs(travel.y) > abs(travel.x) -> gesture_mode.dismiss
                                else -> gesture_mode.pass
                            }
                        }
                    }
                }
                when (mode) {
                    gesture_mode.transform -> {
                        if (centroid != Offset.Unspecified) state.apply_gesture(centroid, pan, zoom)
                        event.changes.forEach { consume_motion(it) }
                    }
                    gesture_mode.dismiss -> {
                        dismiss_y += pan.y
                        on_dismiss_drag(dismiss_y)
                        event.changes.forEach { consume_motion(it) }
                    }
                    else -> Unit
                }
            }
            val velocity = try {
                tracker.calculateVelocity()
            } catch (e: IllegalArgumentException) {
                Velocity.Zero
            }
            when (mode) {
                gesture_mode.transform -> launch_effect { state.settle(velocity, decay, reduce_motion) }
                gesture_mode.dismiss -> on_dismiss_end(dismiss_y, velocity.y)
                else -> Unit
            }
        }
    }

private fun consume_motion(change: PointerInputChange) {
    if (change.positionChanged()) change.consume()
}

@Composable
fun remember_media_decay(): DecayAnimationSpec<Float> = rememberSplineBasedDecay()

@Composable
fun zoomable_photo(
    uri: String,
    label: String,
    is_current: Boolean,
    reduce_motion: Boolean,
    state: zoom_state,
    on_tap: () -> Unit,
    on_long_press: () -> Unit,
    on_dismiss_drag: (Float) -> Unit,
    on_dismiss_end: (Float, Float) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val resources = LocalResources.current
    val scope = rememberCoroutineScope()
    val decay = remember_media_decay()
    val max_dim = remember(resources) {
        val metrics = resources.displayMetrics
        max(metrics.widthPixels, metrics.heightPixels).coerceIn(1, base_max_edge)
    }
    val load by produceState<photo_load>(initialValue = photo_load.loading, uri, max_dim) {
        value = load_photo(context, uri, max_dim)
    }
    var animated_failed by remember(uri) { mutableStateOf(false) }
    val current = load
    DisposableEffect(current) {
        onDispose { (current as? photo_load.still)?.region?.close() }
    }
    val content_size = when (current) {
        is photo_load.still -> Size(current.oriented_w.toFloat(), current.oriented_h.toFloat())
        is photo_load.animated -> Size(current.oriented_w.toFloat(), current.oriented_h.toFloat())
        else -> Size.Zero
    }
    SideEffect {
        if (state.content != content_size) state.content = content_size
        if (current is photo_load.still) viewer_preview_cache.remember_base(uri, current.base)
    }
    val zoom_enabled = (current is photo_load.still) || (current is photo_load.animated && !animated_failed)
    Box(
        modifier = modifier
            .fillMaxSize()
            .onSizeChanged { state.container = Size(it.width.toFloat(), it.height.toFloat()) }
            .semantics { contentDescription = label }
            .media_gestures(
                state = state,
                zoom_enabled = zoom_enabled,
                reduce_motion = reduce_motion,
                decay = decay,
                launch_effect = { block -> scope.launch { block() } },
                on_tap = on_tap,
                on_long_press = on_long_press,
                on_dismiss_drag = on_dismiss_drag,
                on_dismiss_end = on_dismiss_end,
            ),
        contentAlignment = Alignment.Center,
    ) {
        when (current) {
            is photo_load.still -> still_canvas(current, is_current, state)
            is photo_load.animated -> if (animated_failed) {
                media_error_tile()
            } else {
                animated_layer(uri, is_current && !reduce_motion, state) { animated_failed = true }
            }
            photo_load.failed -> media_error_tile()
            photo_load.loading -> cached_preview(uri)
        }
    }
}

@Composable
private fun still_canvas(load: photo_load.still, is_current: Boolean, state: zoom_state) {
    val tiles = remember(load) { tile_store() }
    val region = load.region
    LaunchedEffect(load, is_current) {
        if (!is_current || region == null) {
            tiles.clear()
            return@LaunchedEffect
        }
        snapshotFlow {
            val fit = state.fitted
            val shown_w = fit.width * state.scale
            val shown_h = fit.height * state.scale
            plan_tiles(
                oriented_w = load.oriented_w,
                oriented_h = load.oriented_h,
                displayed_w = shown_w,
                displayed_h = shown_h,
                left = state.container.width / 2f - shown_w / 2f + state.offset.x,
                top = state.container.height / 2f - shown_h / 2f + state.offset.y,
                container_w = state.container.width,
                container_h = state.container.height,
                base_w = load.base.width,
            )
        }
            .distinctUntilChanged()
            .collectLatest { plan ->
                tiles.show(plan)
                if (plan == null) return@collectLatest
                delay(tile_settle_ms)
                for (spec in plan.tiles) {
                    if (tiles.get(spec.key) != null) continue
                    val bitmap = withContext(region.dispatcher) { region.decode(spec.box, spec.sample) } ?: continue
                    tiles.put(decoded_tile(spec, bitmap.asImageBitmap(), bitmap.allocationByteCount))
                    tiles.show(plan)
                }
            }
    }
    Canvas(modifier = Modifier.fillMaxSize()) {
        val fit = state.fitted.takeIf { it.width > 0f && it.height > 0f }
            ?: fit_size(load.oriented_w.toFloat(), load.oriented_h.toFloat(), size.width, size.height)
                .let { (w, h) -> Size(w, h) }
        if (fit.width <= 0f || fit.height <= 0f) return@Canvas
        val shown_w = fit.width * state.scale
        val shown_h = fit.height * state.scale
        val left = size.width / 2f - shown_w / 2f + state.offset.x
        val top = size.height / 2f - shown_h / 2f + state.offset.y
        drawImage(
            image = load.base,
            srcOffset = IntOffset.Zero,
            srcSize = IntSize(load.base.width, load.base.height),
            dstOffset = IntOffset(left.roundToInt(), top.roundToInt()),
            dstSize = IntSize(shown_w.roundToInt().coerceAtLeast(1), shown_h.roundToInt().coerceAtLeast(1)),
            filterQuality = FilterQuality.Low,
        )
        val unit = shown_w / load.oriented_w
        tiles.ready.forEach { tile ->
            val box = tile.spec.box
            val tile_left = (left + box.left * unit).roundToInt()
            val tile_top = (top + box.top * unit).roundToInt()
            val tile_right = (left + box.right * unit).roundToInt()
            val tile_bottom = (top + box.bottom * unit).roundToInt()
            if (tile_right > tile_left && tile_bottom > tile_top) {
                drawImage(
                    image = tile.image,
                    srcOffset = IntOffset.Zero,
                    srcSize = IntSize(tile.image.width, tile.image.height),
                    dstOffset = IntOffset(tile_left, tile_top),
                    dstSize = IntSize(tile_right - tile_left, tile_bottom - tile_top),
                    filterQuality = FilterQuality.Low,
                )
            }
        }
    }
}

@Composable
private fun cached_preview(uri: String) {
    val context = LocalContext.current
    val preview = remember(uri, context) {
        viewer_preview_cache.base_for(uri)
            ?: context.imageLoader.memoryCache?.get(MemoryCache.Key(uri))?.bitmap
                ?.takeIf { !it.isRecycled }
                ?.asImageBitmap()
    }
    if (preview == null) return
    Image(
        bitmap = preview,
        contentDescription = null,
        contentScale = ContentScale.Fit,
        filterQuality = FilterQuality.Low,
        modifier = Modifier.fillMaxSize(),
    )
}

@Composable
private fun animated_layer(uri: String, play: Boolean, state: zoom_state, on_error: () -> Unit) {
    val context = LocalContext.current
    val request = remember(uri, play, context) {
        ImageRequest.Builder(context)
            .data(Uri.parse(uri))
            .size(animated_max_edge, animated_max_edge)
            .crossfade(false)
            .apply {
                if (!play) {
                    decoderFactory(still_decoder_factory)
                    memoryCacheKey("$uri#still")
                }
            }
            .build()
    }
    AsyncImage(
        model = request,
        imageLoader = remember_sms_image_loader(),
        contentDescription = null,
        contentScale = ContentScale.Fit,
        onState = { if (it is AsyncImagePainter.State.Error) on_error() },
        modifier = Modifier
            .fillMaxSize()
            .graphicsLayer {
                scaleX = state.scale
                scaleY = state.scale
                translationX = state.offset.x
                translationY = state.offset.y
            },
    )
}

@Composable
fun media_error_tile(modifier: Modifier = Modifier) {
    val resources = LocalResources.current
    Column(
        modifier = modifier.padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(imageVector = TablerIcons.PhotoOff, contentDescription = null, tint = error_tone, modifier = Modifier.size(36.dp))
        Text(
            text = resources.getString(R.string.media_cant_show),
            color = error_tone,
            fontSize = 15.sp,
            lineHeight = 20.sp,
            fontFamily = thread_font_family,
            fontWeight = FontWeight.Medium,
            textAlign = TextAlign.Center,
        )
    }
}
