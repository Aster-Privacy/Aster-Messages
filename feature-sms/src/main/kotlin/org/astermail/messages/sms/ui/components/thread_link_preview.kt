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

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import compose.icons.TablerIcons
import compose.icons.tablericons.Link
import java.util.Locale
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import org.astermail.android.design.aster_reduce_motion
import org.astermail.android.design.local_aster_colors
import org.astermail.messages.sms.R
import org.astermail.messages.sms.linkpreview.link_preview
import org.astermail.messages.sms.linkpreview.link_preview_lookup
import org.astermail.messages.sms.linkpreview.link_preview_repository

private const val preview_fill_mix = 0.09f
private const val preview_thumb_mix = 0.16f
private const val preview_bar_alpha = 0.16f
private const val preview_crossfade_ms = 200
private const val preview_pulse_ms = 900
private const val preview_pulse_low = 0.45f
private const val preview_neutral_chroma = 0.12f
private val preview_inset = 4.dp
private val preview_padding = 8.dp
private val preview_gap = 10.dp
private val preview_thumb_size = 56.dp
private val preview_thumb_radius = thread_bubble_inset_radius - preview_padding / 2
private val preview_icon_size = 22.dp
private val preview_bar_height = 10.dp

private sealed interface preview_state {
    data object hidden : preview_state
    data object loading : preview_state
    data object fallback : preview_state
    data class ready(val preview: link_preview) : preview_state
}

fun thread_preview_url(links: List<thread_link>): String? {
    val link = links.firstOrNull { it.kind == thread_link_kind.url } ?: return null
    val raw = link.value.trim()
    val candidate = if (raw.contains("://")) raw else "https://$raw"
    val url = candidate.toHttpUrlOrNull() ?: return null
    if (!url.isHttps) return null
    if (url.username.isNotEmpty() || url.password.isNotEmpty()) return null
    if (is_map_link(url)) return null
    return url.toString()
}

private val map_hosts = listOf(
    "maps.app.goo.gl",
    "maps.apple.com",
    "maps.apple",
    "openstreetmap.org",
    "osm.org",
    "waze.com",
    "here.com",
    "what3words.com",
    "w3w.co",
    "mapquest.com",
)

private val map_path_sites = listOf("google", "goo.gl", "bing.com", "yandex", "duckduckgo.com")

private val coordinate_pattern = Regex("-?\\d{1,3}\\.\\d{3,}\\s*,\\s*-?\\d{1,3}\\.\\d{3,}")

internal fun is_map_link(url: HttpUrl): Boolean {
    val host = url.host.lowercase(Locale.ROOT).removePrefix("www.")
    if (host.startsWith("maps.") || host.startsWith("map.")) return true
    if (map_hosts.any { host == it || host.endsWith(".$it") }) return true
    val path = url.encodedPath.lowercase(Locale.ROOT)
    val labels = host.split('.')
    val map_path = path == "/maps" || path.startsWith("/maps/") || path.startsWith("/maps@") || path.startsWith("/map/")
    if (map_path && map_path_sites.any { site -> host == site || host.endsWith(".$site") || site in labels }) return true
    val query = url.query.orEmpty()
    return coordinate_pattern.containsMatchIn(url.pathSegments.joinToString("/")) || coordinate_pattern.containsMatchIn(query)
}

private fun has_content(preview: link_preview): Boolean = preview.title != null || preview.description != null

private fun initial_state(lookup: link_preview_lookup): preview_state = when (lookup) {
    is link_preview_lookup.hit -> if (has_content(lookup.preview)) preview_state.ready(lookup.preview) else preview_state.hidden
    link_preview_lookup.failed -> preview_state.hidden
    link_preview_lookup.miss -> preview_state.loading
}

private fun is_neutral(color: Color): Boolean =
    maxOf(color.red, color.green, color.blue) - minOf(color.red, color.green, color.blue) < preview_neutral_chroma

@Composable
fun thread_link_preview_card(
    url: String,
    bubble_color: Color,
    text_color: Color,
    enabled: Boolean,
    on_open: () -> Unit,
) {
    val context = LocalContext.current
    val repository = remember { link_preview_repository.get(context) }
    val holder = remember(url) { mutableStateOf(initial_state(repository.lookup_now(url))) }
    var state by holder
    LaunchedEffect(url) {
        if (state == preview_state.loading) {
            val loaded = repository.load(url)
            state = if (loaded != null && has_content(loaded)) preview_state.ready(loaded) else preview_state.fallback
        }
    }
    if (state == preview_state.hidden) return
    val reduce_motion = aster_reduce_motion()
    val colors = local_aster_colors.current
    val parsed = remember(url) { url.toHttpUrlOrNull() }
    val full_domain = remember(parsed) { parsed?.host?.let(link_preview_repository::display_domain) ?: url }
    val url_domain = remember(parsed) { parsed?.host?.let(link_preview_repository::card_domain) ?: url }
    val url_label = remember(parsed) {
        parsed?.let { link_preview_repository.card_domain(it.host) + it.encodedPath.trimEnd('/') } ?: url
    }
    val fill = remember(bubble_color, text_color) { lerp(bubble_color, text_color, preview_fill_mix) }
    val thumb_fill = remember(bubble_color, text_color) { lerp(bubble_color, text_color, preview_thumb_mix) }
    val secondary = remember(bubble_color, text_color, colors) {
        if (is_neutral(bubble_color)) colors.text_tertiary else text_color.copy(alpha = 0.7f)
    }
    val shape = remember { RoundedCornerShape(thread_bubble_inset_radius) }
    val open_label = stringResource(R.string.link_preview_open, full_domain)
    Box(
        modifier = Modifier
            .padding(start = preview_inset, end = preview_inset, bottom = preview_inset)
            .fillMaxWidth()
            .clip(shape)
            .drawBehind { drawRect(fill) }
            .clickable(enabled = enabled, role = Role.Button, onClick = on_open)
            .semantics { contentDescription = open_label },
    ) {
        Crossfade(
            targetState = state,
            animationSpec = tween(if (reduce_motion) 0 else preview_crossfade_ms, easing = LinearEasing),
            label = "link_preview",
        ) { current ->
            when (current) {
                preview_state.loading -> preview_loading_row(url_domain, text_color, secondary, thumb_fill, reduce_motion)
                preview_state.fallback -> preview_row(
                    title = url_label,
                    domain = url_domain,
                    text_color = text_color,
                    secondary = secondary,
                    thumb_fill = thumb_fill,
                ) { preview_link_glyph(secondary) }
                is preview_state.ready -> preview_ready_row(current.preview, repository, url_label, url_domain, text_color, secondary, thumb_fill, reduce_motion)
                preview_state.hidden -> Unit
            }
        }
    }
}

@Composable
private fun preview_ready_row(
    preview: link_preview,
    repository: link_preview_repository,
    url_label: String,
    url_domain: String,
    text_color: Color,
    secondary: Color,
    thumb_fill: Color,
    reduce_motion: Boolean,
) {
    val context = LocalContext.current
    val image = remember(preview) { repository.image_file(preview) }
    preview_row(
        title = preview.title ?: preview.description ?: preview.site_name ?: url_label,
        domain = url_domain,
        text_color = text_color,
        secondary = secondary,
        thumb_fill = thumb_fill,
    ) {
        if (image != null) {
            AsyncImage(
                model = remember(image, reduce_motion) {
                    ImageRequest.Builder(context)
                        .data(image)
                        .crossfade(if (reduce_motion) 0 else preview_crossfade_ms)
                        .build()
                },
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            preview_link_glyph(secondary)
        }
    }
}

@Composable
private fun preview_loading_row(
    domain: String,
    text_color: Color,
    secondary: Color,
    thumb_fill: Color,
    reduce_motion: Boolean,
) {
    val pulse = remember_preview_pulse(reduce_motion)
    val bar_color = text_color.copy(alpha = preview_bar_alpha)
    val bar_shape = remember { RoundedCornerShape(preview_bar_height / 2) }
    preview_row(
        title = " ",
        domain = domain,
        text_color = Color.Transparent,
        secondary = secondary,
        thumb_fill = thumb_fill,
        thumb_modifier = Modifier.graphicsLayer { alpha = pulse.value },
        title_overlay = {
            Column(
                modifier = Modifier
                    .matchParentSize()
                    .graphicsLayer { alpha = pulse.value },
                verticalArrangement = Arrangement.SpaceEvenly,
            ) {
                Box(
                    Modifier
                        .fillMaxWidth(0.92f)
                        .height(preview_bar_height)
                        .background(bar_color, bar_shape),
                )
                Box(
                    Modifier
                        .fillMaxWidth(0.58f)
                        .height(preview_bar_height)
                        .background(bar_color, bar_shape),
                )
            }
        },
    ) {}
}

@Composable
private fun remember_preview_pulse(reduce_motion: Boolean): State<Float> {
    if (reduce_motion) return remember { mutableFloatStateOf(1f) }
    val transition = rememberInfiniteTransition(label = "link_preview_pulse")
    return transition.animateFloat(
        initialValue = 1f,
        targetValue = preview_pulse_low,
        animationSpec = infiniteRepeatable(tween(preview_pulse_ms, easing = LinearEasing), RepeatMode.Reverse),
        label = "link_preview_pulse_alpha",
    )
}

@Composable
private fun preview_link_glyph(tint: Color) {
    Icon(
        imageVector = TablerIcons.Link,
        contentDescription = null,
        tint = tint,
        modifier = Modifier.size(preview_icon_size),
    )
}

@Composable
private fun preview_row(
    title: String,
    domain: String,
    text_color: Color,
    secondary: Color,
    thumb_fill: Color,
    thumb_modifier: Modifier = Modifier,
    title_overlay: @Composable BoxScope.() -> Unit = {},
    thumb: @Composable () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(preview_padding),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(preview_thumb_size)
                .then(thumb_modifier)
                .clip(RoundedCornerShape(preview_thumb_radius))
                .drawBehind { drawRect(thumb_fill) },
            contentAlignment = Alignment.Center,
        ) { thumb() }
        Spacer(Modifier.width(preview_gap))
        Column(modifier = Modifier.weight(1f)) {
            Box {
                Text(
                    text = title,
                    color = text_color,
                    fontSize = 15.sp,
                    lineHeight = 20.sp,
                    fontFamily = thread_font_family,
                    fontWeight = FontWeight.Medium,
                    minLines = 2,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.fillMaxWidth(),
                )
                title_overlay()
            }
            Text(
                text = domain,
                color = secondary,
                fontSize = 12.sp,
                lineHeight = 16.sp,
                fontFamily = thread_font_family,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 2.dp),
            )
        }
    }
}
