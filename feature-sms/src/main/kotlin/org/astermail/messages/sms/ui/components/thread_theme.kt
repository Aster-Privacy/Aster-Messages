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

import android.app.UiModeManager
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.Build
import android.provider.Settings
import android.view.accessibility.AccessibilityManager
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.core.graphics.ColorUtils
import coil.compose.AsyncImage
import coil.request.ImageRequest
import coil.size.Precision
import java.io.File
import java.io.IOException
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.astermail.android.design.AsterDuration
import org.astermail.android.design.AsterSemanticColors
import org.astermail.android.design.aster_reduce_motion
import org.astermail.android.design.mix_tone
import org.astermail.messages.sms.local.ThreadTheme
import org.astermail.messages.sms.ui.theme_store.wallpaper_catalog
import org.astermail.messages.sms.ui.theme_store.wallpaper_kind
import org.astermail.messages.sms.ui.theme_store.wallpaper_store
import org.astermail.messages.sms.util.SafeLog
import org.astermail.android.design.bubble_outgoing

const val thread_theme_remote_prefix = "remote:"
private const val file_key_prefix = "file:"
private const val sample_longest = 96
private const val accent_min_saturation = 0.55f
private const val accent_lightness = 0.48f
private const val palette_buckets = 12
private const val palette_min_weight = 0.16f
private const val palette_min_share = 0.06f
private const val palette_max_colors = 5
private const val palette_min_hue_gap = 24f
private const val peak_percentile = 0.95f
private const val dim_target = 0.12f
private const val dim_target_high_contrast = 0.06f
private const val dim_min = 0.1f
private const val dim_min_high_contrast = 0.25f
private const val dim_max = 0.66f
private const val dim_max_high_contrast = 0.76f
private const val dim_unknown = 0.42f
private const val gamma = 2.2f
private const val min_text_contrast = 4.5
private const val readable_step = 0.02f
private const val glass_tint_presence = 0.55f
private const val glass_accent_bleed = 0.2f
private const val glass_lift = 0.07f * 0.55f
private const val glass_light_tint = 0.06f
private const val glass_alpha_dark = 0.58f
private const val glass_alpha_dark_high_contrast = 0.84f
private const val glass_alpha_light = 0.72f
private const val glass_alpha_light_high_contrast = 0.88f
private const val glass_alpha_solid_dark = 0.84f
private const val glass_alpha_solid_light = 0.9f
private const val glass_alpha_solid_high_contrast = 0.95f
private const val glass_edge_alpha_dark = 0.12f
private const val glass_edge_alpha_light = 0.55f
private const val glass_edge_alpha_high_contrast = 0.3f
private const val pill_alpha_dark = 0.72f
private const val pill_alpha_light = 0.82f
private const val pill_alpha_high_contrast = 0.94f
private const val field_alpha_dark = 0.08f
private const val field_alpha_light = 0.05f
private const val field_alpha_high_contrast = 0.12f
private const val bubble_alpha_dark = 0.7f
private const val bubble_alpha_light = 0.84f
private const val bubble_alpha_high_contrast = 0.94f
private const val high_text_contrast_key = "high_text_contrast_enabled"
private const val high_contrast_level = 0.5f
private val glass_ink = Color(0xFF0A0A0C)
private val glass_edge = 1.dp
private val glass_blur = 24.dp
private val dark_glass = Color(0xFF1C1C22)
private val on_dark_glass = Color(0xFFE8E8EC)
private val on_dark_glass_muted = Color(0xFFB4B4BC)
private val on_light_glass = Color(0xFF18181B)
private val on_light_glass_muted = Color(0xFF3F3F46)
private val on_dark_scrim = Color(0xFFF4F4F5)
private val on_dark_scrim_muted = Color(0xFFE4E4E7)
private val on_light_bubble = Color(0xFF26272B)
private val on_dark_bubble = Color(0xFFEDEDEF)
private val fallback_tint = Color(0xFF16161A)

@Immutable
data class thread_overlay_tones(
    val painted: Boolean,
    val light: Boolean,
    val pill: Color,
    val on_pill: Color,
    val on_pill_muted: Color,
    val field: Color,
    val scrim: Color,
    val on_scrim: Color,
    val on_scrim_muted: Color,
)

fun thread_overlay_tones(
    theme: ThreadTheme,
    wallpaper_uri: String?,
    colors: AsterSemanticColors,
    high_contrast: Boolean = false,
): thread_overlay_tones = when {
    !thread_has_background(theme, wallpaper_uri) -> thread_overlay_tones(
        painted = false,
        light = !colors.is_dark,
        pill = colors.bg_card,
        on_pill = colors.text_secondary,
        on_pill_muted = colors.text_secondary,
        field = colors.bg_secondary,
        scrim = Color.Transparent,
        on_scrim = colors.text_primary,
        on_scrim_muted = if (high_contrast) colors.text_primary else colors.text_secondary,
    )
    colors.is_dark -> thread_overlay_tones(
        painted = true,
        light = false,
        pill = dark_glass.copy(alpha = if (high_contrast) pill_alpha_high_contrast else pill_alpha_dark),
        on_pill = if (high_contrast) on_dark_scrim else on_dark_glass,
        on_pill_muted = if (high_contrast) on_dark_scrim else on_dark_glass_muted,
        field = Color.White.copy(alpha = if (high_contrast) field_alpha_high_contrast else field_alpha_dark),
        scrim = Color.Black,
        on_scrim = on_dark_scrim,
        on_scrim_muted = if (high_contrast) on_dark_scrim else on_dark_scrim_muted,
    )
    else -> thread_overlay_tones(
        painted = true,
        light = true,
        pill = Color.White.copy(alpha = if (high_contrast) pill_alpha_high_contrast else pill_alpha_light),
        on_pill = on_light_glass,
        on_pill_muted = if (high_contrast) on_light_glass else on_light_glass_muted,
        field = Color.Black.copy(alpha = if (high_contrast) field_alpha_high_contrast else field_alpha_light),
        scrim = Color.Black,
        on_scrim = on_dark_scrim,
        on_scrim_muted = if (high_contrast) on_dark_scrim else on_dark_scrim_muted,
    )
}

private fun contrast_of(foreground: Color, background: Color): Double =
    ColorUtils.calculateContrast(foreground.copy(alpha = 1f).toArgb(), background.copy(alpha = 1f).toArgb())

fun thread_on_bubble_color(bubble: Color): Color =
    if (contrast_of(on_dark_bubble, bubble) >= contrast_of(on_light_bubble, bubble)) on_dark_bubble else on_light_bubble

fun thread_readable_bubble(bubble: Color): Color {
    val opaque = bubble.copy(alpha = 1f)
    if (contrast_of(thread_on_bubble_color(opaque), opaque) >= min_text_contrast) return opaque
    val hsl = FloatArray(3)
    ColorUtils.colorToHSL(opaque.toArgb(), hsl)
    var candidate = opaque
    while (hsl[2] > 0f) {
        hsl[2] = (hsl[2] - readable_step).coerceAtLeast(0f)
        candidate = Color(ColorUtils.HSLToColor(hsl))
        if (contrast_of(on_dark_bubble, candidate) >= min_text_contrast) return candidate
    }
    return candidate
}

fun thread_remote_slug(background: String?): String? =
    background?.takeIf { it.startsWith(thread_theme_remote_prefix) }
        ?.removePrefix(thread_theme_remote_prefix)
        ?.takeIf { wallpaper_store.is_valid_slug(it) }

fun thread_has_background(theme: ThreadTheme, wallpaper_uri: String?): Boolean =
    thread_remote_slug(theme.background) != null || !wallpaper_uri.isNullOrBlank()

fun thread_outgoing_color(colors: AsterSemanticColors, auto_color: Color? = null): Color =
    thread_readable_bubble(auto_color ?: colors.bubble_outgoing)

fun thread_incoming_color(painted: Boolean, colors: AsterSemanticColors, high_contrast: Boolean = false): Color = when {
    !painted -> incoming_bubble_color(colors)
    colors.is_dark -> dark_glass.copy(alpha = if (high_contrast) bubble_alpha_high_contrast else bubble_alpha_dark)
    else -> Color.White.copy(alpha = if (high_contrast) bubble_alpha_high_contrast else bubble_alpha_light)
}

fun thread_theme_source_key(theme: ThreadTheme, wallpaper_uri: String?): String? =
    theme.background?.takeIf { thread_remote_slug(it) != null }
        ?: wallpaper_uri?.takeIf { it.isNotBlank() }?.let { file_key_prefix + it }

fun thread_dim_for(peak: Float?, high_contrast: Boolean): Float {
    val floor = if (high_contrast) dim_min_high_contrast else dim_min
    val ceiling = if (high_contrast) dim_max_high_contrast else dim_max
    val target = if (high_contrast) dim_target_high_contrast else dim_target
    if (peak == null) return max(dim_unknown, floor)
    if (peak <= target) return floor
    val keep = (target / peak).pow(1f / gamma)
    return (1f - keep).coerceIn(floor, ceiling)
}

@Immutable
data class thread_theme_analysis(
    val palette: List<Color>,
    val peak: Float?,
    val tint: Color?,
    val backdrop: ImageBitmap?,
)

private val analysis_cache = HashMap<String, thread_theme_analysis>()

private fun cached_analysis(key: String): thread_theme_analysis? = synchronized(analysis_cache) { analysis_cache[key] }

@Composable
private fun remember_analysis_for_key(key: String?): State<thread_theme_analysis?> {
    val context = LocalContext.current.applicationContext
    val state = remember(key) { mutableStateOf(key?.let { cached_analysis(it) }) }
    val waiting = key != null && key.startsWith(thread_theme_remote_prefix) && state.value?.peak == null
    val ready = if (waiting) wallpaper_store.ready.collectAsState().value else 0L
    LaunchedEffect(key, ready) {
        if (key == null) return@LaunchedEffect
        val cached = cached_analysis(key)
        if (cached != null) {
            state.value = cached
            return@LaunchedEffect
        }
        analyze_theme(context, key)?.let { state.value = it }
    }
    return state
}

@Composable
fun remember_theme_analysis(theme: ThreadTheme, wallpaper_uri: String?): State<thread_theme_analysis?> =
    remember_analysis_for_key(thread_theme_source_key(theme, wallpaper_uri))

@Composable
fun remember_theme_palette(theme: ThreadTheme, wallpaper_uri: String?): State<List<Color>> {
    val analysis = remember_theme_analysis(theme, wallpaper_uri)
    return remember(analysis) { derivedStateOf { analysis.value?.palette.orEmpty() } }
}

@Composable
fun remember_theme_accent(theme: ThreadTheme, wallpaper_uri: String?): State<Color?> {
    val analysis = remember_theme_analysis(theme, wallpaper_uri)
    return remember(analysis) { derivedStateOf { analysis.value?.palette?.firstOrNull() } }
}

private suspend fun analyze_theme(context: Context, key: String): thread_theme_analysis? {
    val slug = thread_remote_slug(key)
    val item = if (slug != null) {
        wallpaper_catalog.load_cached(context)
        wallpaper_catalog.find(slug)
    } else {
        null
    }
    val bitmap = withContext(Dispatchers.IO) {
        val file = when {
            slug != null -> wallpaper_store.cached(context, slug, wallpaper_kind.thumb) ?: wallpaper_store.cached(context, slug, wallpaper_kind.full)
            key.startsWith(file_key_prefix) -> File(key.removePrefix(file_key_prefix)).takeIf { it.isFile }
            else -> null
        }
        file?.let { decode_small(it) }
    }
    val declared = listOfNotNull(item?.accent)
    if (bitmap == null) {
        if (slug == null) return null
        return thread_theme_analysis(distinct_tones(declared), null, item?.tint, null)
    }
    val result = withContext(Dispatchers.Default) {
        thread_theme_analysis(
            palette = distinct_tones(declared + vivid_colors_of(bitmap)),
            peak = peak_luminance_of(bitmap),
            tint = item?.tint,
            backdrop = bitmap.asImageBitmap(),
        )
    }
    synchronized(analysis_cache) { analysis_cache[key] = result }
    return result
}

private fun decode_small(file: File): Bitmap? = try {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(file.path, bounds)
    val longest = max(bounds.outWidth, bounds.outHeight)
    if (longest <= 0) {
        null
    } else {
        var sample = 1
        while (longest / (sample * 2) >= sample_longest) sample *= 2
        val decoded = BitmapFactory.decodeFile(file.path, BitmapFactory.Options().apply { inSampleSize = sample })
        if (decoded == null) {
            null
        } else {
            val scale = sample_longest.toFloat() / max(decoded.width, decoded.height)
            if (scale >= 1f) {
                decoded
            } else {
                val width = (decoded.width * scale).roundToInt().coerceAtLeast(1)
                val height = (decoded.height * scale).roundToInt().coerceAtLeast(1)
                val scaled = Bitmap.createScaledBitmap(decoded, width, height, true)
                if (scaled != decoded) decoded.recycle()
                scaled
            }
        }
    }
} catch (e: IOException) {
    SafeLog.w("theme decode failed", e)
    null
} catch (e: OutOfMemoryError) {
    null
}

private fun peak_luminance_of(bitmap: Bitmap): Float {
    val pixels = IntArray(bitmap.width * bitmap.height)
    bitmap.getPixels(pixels, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)
    if (pixels.isEmpty()) return 1f
    val values = FloatArray(pixels.size) { ColorUtils.calculateLuminance(pixels[it]).toFloat() }
    values.sort()
    return values[((values.size - 1) * peak_percentile).toInt()]
}

private fun vivid_colors_of(bitmap: Bitmap): List<Color> {
    val width = bitmap.width
    val height = bitmap.height
    if (width == 0 || height == 0) return emptyList()
    val pixels = IntArray(width * height)
    bitmap.getPixels(pixels, 0, width, 0, 0, width, height)
    val hsl = FloatArray(3)
    val weights = FloatArray(palette_buckets)
    val hue_sin = FloatArray(palette_buckets)
    val hue_cos = FloatArray(palette_buckets)
    val saturations = FloatArray(palette_buckets)
    var plain_r = 0L
    var plain_g = 0L
    var plain_b = 0L
    pixels.forEach { argb ->
        ColorUtils.colorToHSL(argb, hsl)
        plain_r += (argb shr 16) and 0xFF
        plain_g += (argb shr 8) and 0xFF
        plain_b += argb and 0xFF
        val weight = hsl[1] * (1f - abs(hsl[2] - 0.5f) * 2f)
        if (weight <= palette_min_weight) return@forEach
        val bucket = min(((hsl[0] / 360f) * palette_buckets).toInt(), palette_buckets - 1)
        val radians = Math.toRadians(hsl[0].toDouble())
        weights[bucket] += weight
        hue_sin[bucket] += (kotlin.math.sin(radians) * weight).toFloat()
        hue_cos[bucket] += (kotlin.math.cos(radians) * weight).toFloat()
        saturations[bucket] += hsl[1] * weight
    }
    val total = weights.sum()
    if (total <= 0f) {
        val count = pixels.size.toLong()
        return listOf(vivid_tone(Color(red = plain_r / count / 255f, green = plain_g / count / 255f, blue = plain_b / count / 255f)))
    }
    return weights.indices
        .filter { weights[it] / total >= palette_min_share }
        .sortedByDescending { weights[it] }
        .take(palette_max_colors)
        .map { bucket ->
            val hue = ((Math.toDegrees(kotlin.math.atan2(hue_sin[bucket].toDouble(), hue_cos[bucket].toDouble())).toFloat() % 360f) + 360f) % 360f
            Color(ColorUtils.HSLToColor(floatArrayOf(hue, (saturations[bucket] / weights[bucket]).coerceIn(0f, 1f), accent_lightness)))
        }
        .map { vivid_tone(it) }
}

private fun distinct_tones(tones: List<Color>): List<Color> {
    val out = ArrayList<Color>(palette_max_colors)
    tones.forEach { tone ->
        if (out.size >= palette_max_colors) return@forEach
        if (out.none { hue_distance(it, tone) < palette_min_hue_gap }) out += tone
    }
    return out
}

private fun hue_of(color: Color): Float {
    val hsl = FloatArray(3)
    ColorUtils.colorToHSL(color.toArgb(), hsl)
    return hsl[0]
}

private fun hue_distance(a: Color, b: Color): Float {
    val delta = abs(hue_of(a) - hue_of(b)) % 360f
    return if (delta > 180f) 360f - delta else delta
}

private fun vivid_tone(base: Color): Color {
    val hsl = FloatArray(3)
    ColorUtils.colorToHSL(base.toArgb(), hsl)
    hsl[1] = maxOf(hsl[1], accent_min_saturation)
    hsl[2] = accent_lightness
    return Color(ColorUtils.HSLToColor(hsl))
}

private fun read_high_contrast(context: Context): Boolean {
    if (Build.VERSION.SDK_INT >= 36) {
        if (context.getSystemService(AccessibilityManager::class.java)?.isHighContrastTextEnabled == true) return true
    } else {
        val enabled = try {
            Settings.Secure.getInt(context.contentResolver, high_text_contrast_key, 0) == 1
        } catch (e: SecurityException) {
            false
        }
        if (enabled) return true
    }
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
        val contrast = context.getSystemService(UiModeManager::class.java)?.contrast ?: 0f
        if (contrast >= high_contrast_level) return true
    }
    return false
}

@Composable
fun thread_high_contrast(): Boolean {
    val context = LocalContext.current.applicationContext
    val configuration = LocalConfiguration.current
    val state = remember(configuration) { mutableStateOf(read_high_contrast(context)) }
    if (Build.VERSION.SDK_INT >= 36) {
        DisposableEffect(context, state) {
            val manager = context.getSystemService(AccessibilityManager::class.java)
            val listener = AccessibilityManager.HighContrastTextStateChangeListener { state.value = read_high_contrast(context) }
            manager?.addHighContrastTextStateChangeListener(context.mainExecutor, listener)
            onDispose { manager?.removeHighContrastTextStateChangeListener(listener) }
        }
    }
    return state.value
}

@Composable
fun thread_background_layer(theme: ThreadTheme, wallpaper_uri: String?, modifier: Modifier = Modifier) {
    val reduce_motion = aster_reduce_motion()
    val key = thread_theme_source_key(theme, wallpaper_uri)
    Crossfade(
        targetState = key,
        animationSpec = tween(if (reduce_motion) AsterDuration.instant else AsterDuration.medium_1),
        modifier = modifier.fillMaxSize(),
        label = "thread_background",
    ) { current ->
        Box(Modifier.fillMaxSize()) {
            val slug = thread_remote_slug(current)
            when {
                slug != null -> thread_remote_wallpaper(slug, Modifier.fillMaxSize())
                current != null && current.startsWith(file_key_prefix) ->
                    thread_photo_wallpaper(File(current.removePrefix(file_key_prefix)), Modifier.fillMaxSize())
            }
            if (current != null) thread_dim_layer(current)
        }
    }
}

@Composable
private fun thread_dim_layer(key: String) {
    val reduce_motion = aster_reduce_motion()
    val high_contrast = thread_high_contrast()
    val analysis by remember_analysis_for_key(key)
    val target = thread_dim_for(analysis?.peak, high_contrast)
    val dim = animateFloatAsState(
        targetValue = target,
        animationSpec = if (reduce_motion) snap() else tween(AsterDuration.medium_2),
        label = "thread_dim",
    )
    Spacer(Modifier.fillMaxSize().drawBehind { drawRect(Color.Black.copy(alpha = dim.value)) })
}

@Composable
fun thread_remote_wallpaper(slug: String, modifier: Modifier = Modifier, kind: wallpaper_kind? = null) {
    val context = LocalContext.current.applicationContext
    val items by wallpaper_catalog.items.collectAsState()
    val ready by wallpaper_store.ready.collectAsState()
    val tint = remember(items, slug) { wallpaper_catalog.find(slug)?.tint ?: fallback_tint }
    val file = remember(slug, kind) { mutableStateOf<File?>(null) }
    LaunchedEffect(Unit) { wallpaper_catalog.load_cached(context) }
    LaunchedEffect(slug, kind, ready) {
        val found = withContext(Dispatchers.IO) {
            if (kind == null) wallpaper_store.best_cached(context, slug) else wallpaper_store.cached(context, slug, kind)
        }
        if (found?.path != file.value?.path) file.value = found
    }
    Box(modifier.background(tint)) {
        file.value?.let { current ->
            AsyncImage(
                model = current,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

enum class thread_glass_edge { top, bottom, outline, none }

private fun glass_fill(analysis: thread_theme_analysis?, light: Boolean, high_contrast: Boolean): Color {
    val tint = analysis?.tint ?: fallback_tint
    val accent = analysis?.palette?.firstOrNull()
    val has_backdrop = analysis?.backdrop != null
    if (light) {
        val card = mix_tone(accent ?: tint, Color.White, glass_light_tint)
        val alpha = when {
            !has_backdrop && high_contrast -> glass_alpha_solid_high_contrast
            !has_backdrop -> glass_alpha_solid_light
            high_contrast -> glass_alpha_light_high_contrast
            else -> glass_alpha_light
        }
        return card.copy(alpha = alpha)
    }
    val canvas = mix_tone(tint, glass_ink, glass_tint_presence)
    val harmonized = accent?.let { mix_tone(it, canvas, glass_accent_bleed) } ?: canvas
    val card = mix_tone(Color.White, harmonized, glass_lift)
    val alpha = when {
        !has_backdrop && high_contrast -> glass_alpha_solid_high_contrast
        !has_backdrop -> glass_alpha_solid_dark
        high_contrast -> glass_alpha_dark_high_contrast
        else -> glass_alpha_dark
    }
    return card.copy(alpha = alpha)
}

@Composable
fun Modifier.thread_glass_surface(
    theme: ThreadTheme,
    wallpaper_uri: String?,
    tones: thread_overlay_tones,
    shape: Shape = RectangleShape,
    edge: thread_glass_edge = thread_glass_edge.outline,
): Modifier {
    if (!tones.painted) return this
    val high_contrast = thread_high_contrast()
    val analysis by remember_theme_analysis(theme, wallpaper_uri)
    val view = LocalView.current
    val origin = remember { mutableStateOf(Offset.Zero) }
    val blur_layer = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) rememberGraphicsLayer() else null
    val current = analysis
    val backdrop = current?.backdrop
    val dim = thread_dim_for(current?.peak, high_contrast)
    val light = tones.light
    val fill = remember(current, light, high_contrast) { glass_fill(current, light, high_contrast) }
    val edge_color = Color.White.copy(
        alpha = when {
            high_contrast -> glass_edge_alpha_high_contrast
            light -> glass_edge_alpha_light
            else -> glass_edge_alpha_dark
        },
    )
    return this
        .onGloballyPositioned { origin.value = it.positionInWindow() }
        .clip(shape)
        .drawWithCache {
            val outline = shape.createOutline(size, layoutDirection, this)
            val stroke = glass_edge.toPx()
            val radius = glass_blur.toPx()
            onDrawBehind {
                if (backdrop != null) {
                    val root = view.rootView
                    val window_width = root.width.toFloat().coerceAtLeast(size.width)
                    val window_height = root.height.toFloat().coerceAtLeast(size.height)
                    val scale = max(window_width / backdrop.width, window_height / backdrop.height)
                    val drawn_width = backdrop.width * scale
                    val drawn_height = backdrop.height * scale
                    val left = (window_width - drawn_width) / 2f - origin.value.x
                    val top = (window_height - drawn_height) / 2f - origin.value.y
                    val paint_backdrop: DrawScope.() -> Unit = {
                        drawImage(
                            image = backdrop,
                            srcOffset = IntOffset.Zero,
                            srcSize = IntSize(backdrop.width, backdrop.height),
                            dstOffset = IntOffset(left.roundToInt(), top.roundToInt()),
                            dstSize = IntSize(drawn_width.roundToInt(), drawn_height.roundToInt()),
                            filterQuality = FilterQuality.High,
                        )
                        drawRect(Color.Black.copy(alpha = dim))
                    }
                    if (blur_layer != null) {
                        blur_layer.clip = true
                        blur_layer.renderEffect = BlurEffect(radius, radius, TileMode.Clamp)
                        blur_layer.record { paint_backdrop() }
                        drawLayer(blur_layer)
                    } else {
                        paint_backdrop()
                    }
                }
                drawRect(fill)
                when (edge) {
                    thread_glass_edge.top -> drawRect(edge_color, size = size.copy(height = stroke))
                    thread_glass_edge.bottom -> drawRect(edge_color, topLeft = Offset(0f, size.height - stroke), size = size.copy(height = stroke))
                    thread_glass_edge.outline -> drawOutline(outline, edge_color, style = Stroke(width = stroke * 2f))
                    thread_glass_edge.none -> Unit
                }
            }
        }
}

private fun photo_aspect(file: File): Float? {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(file.path, bounds)
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
    return bounds.outWidth.toFloat() / bounds.outHeight.toFloat()
}

@Composable
private fun thread_photo_wallpaper(file: File, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val configuration = LocalConfiguration.current
    val box_aspect = configuration.screenWidthDp.toFloat() / configuration.screenHeightDp.coerceAtLeast(1).toFloat()
    val source_aspect by produceState<Float?>(initialValue = null, file.path) {
        value = withContext(Dispatchers.IO) { photo_aspect(file) }
    }
    val aspect = source_aspect ?: return
    val request = remember(file.path, aspect, box_aspect) {
        ImageRequest.Builder(context)
            .data(file)
            .scale(media_decode_scale(aspect, box_aspect))
            .precision(Precision.INEXACT)
            .build()
    }
    AsyncImage(
        model = request,
        contentDescription = null,
        contentScale = ContentScale.Crop,
        modifier = modifier,
    )
}
