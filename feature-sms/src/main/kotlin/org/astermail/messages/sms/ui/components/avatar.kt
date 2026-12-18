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
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.absoluteOffset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.imageLoader
import coil.memory.MemoryCache
import coil.request.ImageRequest
import coil.size.Precision
import kotlinx.coroutines.delay
import org.astermail.android.design.AsterDuration
import org.astermail.android.design.AsterMaterial
import org.astermail.android.design.AsterSemanticColors
import org.astermail.android.design.aster_reduce_motion
import org.astermail.messages.sms.data.ContactPhotoCache

val local_contact_photo_cache = staticCompositionLocalOf<ContactPhotoCache?> { null }

data class AvatarColors(val background: Color, val foreground: Color)

private const val short_code_max_digits = 6
private const val group_member_fraction = 0.64f
private val group_gap = 1.5.dp
const val avatar_initial_scale = 0.42f

private val avatar_palette = listOf(
    Color(0xFFFF9F43),
    Color(0xFF45C4FF),
    Color(0xFFFFD53D),
    Color(0xFFFF6B7A),
    Color(0xFF4CDA7C),
    Color(0xFFB388FF),
    Color(0xFF2EDBC9),
    Color(0xFFFF8AC2),
    Color(0xFF7F9BFF),
    Color(0xFFFFB627),
    Color(0xFFB4EA52),
    Color(0xFF5AB9FF),
)
private val avatar_glyph_color = Color(0xFF15161A)

fun avatar_colors_for(seed: String): AvatarColors {
    val n = avatar_palette.size
    val idx = ((seed.hashCode() % n) + n) % n
    return AvatarColors(avatar_palette[idx], avatar_glyph_color)
}

fun neutral_avatar_colors(colors: AsterSemanticColors): AvatarColors = AvatarColors(
    background = shift_lightness(colors.bg_primary, if (colors.is_dark) 0.13f else -0.115f),
    foreground = colors.text_secondary,
)

fun avatar_initial(title: String): String {
    val first = title.trim().firstOrNull { it.isLetterOrDigit() } ?: return ""
    return first.uppercaseChar().toString()
}

fun is_short_code(title: String): Boolean {
    val digits = title.filter { it.isDigit() }
    return digits.isNotEmpty() && digits.length <= short_code_max_digits && title.none { it.isLetter() }
}

fun is_business_sender(title: String, key: String): Boolean =
    is_short_code(key.ifBlank { title }) || (key.any { it.isLetter() } && key.none { it == '@' })

private enum class avatar_glyph { group, person, initial }

private fun glyph_for(title: String, key: String, is_group: Boolean): avatar_glyph = when {
    is_group -> avatar_glyph.group
    title.any { it.isLetter() } -> avatar_glyph.initial
    else -> avatar_glyph.person
}

@Composable
fun ContactAvatar(
    title: String,
    key: String,
    size: Dp = 40.dp,
    modifier: Modifier = Modifier,
    photo_uri: String? = null,
    is_group: Boolean = false,
    on_click: (() -> Unit)? = null,
    content_description: String? = null,
    member_names: List<String> = emptyList(),
    ring_color: Color? = null,
    initial_weight: FontWeight = FontWeight.Medium,
    initial_scale: Float = avatar_initial_scale,
    on_long_click: (() -> Unit)? = null,
    on_long_click_label: String? = null,
) {
    val colors = AsterMaterial.colors
    val palette = remember(key) { avatar_colors_for(key) }
    val glyph = remember(title, key, is_group) { glyph_for(title, key, is_group) }
    val click_modifier = if (on_click != null && on_long_click != null) {
        Modifier.combinedClickable(
            role = Role.Button,
            onClickLabel = content_description,
            onClick = on_click,
            onLongClickLabel = on_long_click_label,
            onLongClick = on_long_click,
            hapticFeedbackEnabled = true,
        )
    } else if (on_click != null) {
        Modifier.clickable(role = Role.Button, onClickLabel = content_description, onClick = on_click)
    } else {
        Modifier
    }
    if (glyph == avatar_glyph.group && member_names.size >= 2 && photo_uri == null) {
        group_avatar(
            names = member_names,
            size = size,
            ring_color = ring_color ?: colors.bg_card,
            modifier = modifier.size(size).then(click_modifier),
        )
        return
    }
    var photo_failed by remember(photo_uri) { mutableStateOf(false) }
    val context = LocalContext.current
    val reduce_motion = aster_reduce_motion()
    val size_px = with(LocalDensity.current) { size.roundToPx() }.coerceAtLeast(1)
    val cache_key = photo_uri?.let { "avatar:$it:$size_px" }
    val photo_cache = local_contact_photo_cache.current
    val cached = remember(cache_key, key, photo_cache) {
        cache_key?.let { context.imageLoader.memoryCache?.get(MemoryCache.Key(it))?.bitmap?.asImageBitmap() }
            ?: photo_uri?.let { uri -> photo_cache?.cached_for(key, uri)?.asImageBitmap() }
    }
    val fade_ms = if (reduce_motion || cached != null) 0 else AsterDuration.medium_1
    val photo_request = remember(photo_uri, fade_ms, size_px) {
        photo_uri?.let {
            ImageRequest.Builder(context)
                .data(it)
                .size(size_px, size_px)
                .precision(Precision.INEXACT)
                .memoryCacheKey(cache_key)
                .crossfade(fade_ms)
                .build()
        }
    }
    var photo_loaded by remember(photo_uri) { mutableStateOf(cached != null) }
    var photo_settled by remember(photo_uri) { mutableStateOf(cached != null) }
    LaunchedEffect(photo_loaded) {
        if (photo_loaded && !photo_settled) {
            delay(fade_ms.toLong())
            photo_settled = true
        }
    }
    val show_glyph = photo_uri == null || photo_failed || !photo_settled
    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .then(if (show_glyph) Modifier.background(palette.background) else Modifier)
            .then(click_modifier),
        contentAlignment = Alignment.Center,
    ) {
        if (show_glyph) {
            avatar_glyph_content(glyph, title, size, palette, initial_weight, initial_scale)
        }
        if (photo_uri != null && !photo_failed) {
            if (cached != null) {
                Image(
                    bitmap = cached,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.size(size).clip(CircleShape),
                )
            } else {
                AsyncImage(
                    model = photo_request,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.size(size).clip(CircleShape),
                    onSuccess = { photo_loaded = true },
                    onError = { photo_failed = true },
                )
            }
        }
    }
}

@Composable
private fun avatar_glyph_content(
    glyph: avatar_glyph,
    title: String,
    size: Dp,
    palette: AvatarColors,
    initial_weight: FontWeight = FontWeight.Medium,
    initial_scale: Float = avatar_initial_scale,
) {
    when (glyph) {
        avatar_glyph.group -> Canvas(Modifier.size(size)) { draw_group(palette.foreground) }
        avatar_glyph.person -> Canvas(Modifier.size(size)) { draw_person(palette.foreground) }
        avatar_glyph.initial -> Text(
            text = avatar_initial(title),
            color = palette.foreground,
            style = TextStyle(
                fontSize = (size.value * initial_scale).sp,
                fontWeight = initial_weight,
                platformStyle = PlatformTextStyle(includeFontPadding = false),
                lineHeightStyle = LineHeightStyle(
                    alignment = LineHeightStyle.Alignment.Center,
                    trim = LineHeightStyle.Trim.Both,
                ),
            ),
        )
    }
}

private fun DrawScope.draw_person(tint: Color) {
    val s = size.minDimension
    drawCircle(color = tint, radius = s * 0.17f, center = Offset(s * 0.5f, s * 0.37f))
    drawOval(
        color = tint,
        topLeft = Offset(s * 0.17f, s * 0.62f),
        size = Size(s * 0.66f, s * 0.7f),
    )
}

private fun DrawScope.draw_group(tint: Color) {
    val s = size.minDimension
    drawCircle(color = tint, radius = s * 0.12f, center = Offset(s * 0.34f, s * 0.38f))
    drawOval(color = tint, topLeft = Offset(s * 0.1f, s * 0.56f), size = Size(s * 0.48f, s * 0.6f))
    drawCircle(color = tint, radius = s * 0.12f, center = Offset(s * 0.68f, s * 0.38f))
    drawOval(color = tint, topLeft = Offset(s * 0.44f, s * 0.56f), size = Size(s * 0.48f, s * 0.6f))
}

@Composable
private fun group_avatar(names: List<String>, size: Dp, ring_color: Color, modifier: Modifier) {
    val member = size * group_member_fraction
    val shift = size - member
    Box(modifier = modifier) {
        member_circle(
            names[0],
            member,
            Modifier
                .align(Alignment.TopStart)
                .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
                .drawWithContent {
                    drawContent()
                    val r = member.toPx() / 2f
                    val c = shift.toPx() + r
                    drawCircle(Color.Black, radius = r + group_gap.toPx(), center = Offset(c, c), blendMode = BlendMode.Clear)
                },
        )
        member_circle(names[1], member, Modifier.align(Alignment.TopStart).absoluteOffset(x = shift, y = shift))
    }
}

@Composable
private fun member_circle(name: String, size: Dp, modifier: Modifier) {
    val palette = remember(name) { avatar_colors_for(name) }
    val glyph = remember(name) { glyph_for(name, name, false) }
    Box(
        modifier = modifier.size(size).clip(CircleShape).background(palette.background),
        contentAlignment = Alignment.Center,
    ) {
        avatar_glyph_content(glyph, name, size, palette)
    }
}
