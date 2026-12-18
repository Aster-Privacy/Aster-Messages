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

import android.os.SystemClock
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import compose.icons.TablerIcons
import compose.icons.tablericons.Ban
import compose.icons.tablericons.Check
import compose.icons.tablericons.ExternalLink
import compose.icons.tablericons.Pencil
import compose.icons.tablericons.Photo
import compose.icons.tablericons.Refresh
import java.io.File
import kotlinx.coroutines.launch
import org.astermail.android.design.AsterDuration
import org.astermail.android.design.AsterSpacing
import org.astermail.android.design.SquircleShape
import org.astermail.android.design.aster_reduce_motion
import org.astermail.android.design.components.AsterBottomSheet
import org.astermail.android.design.components.AsterButton
import org.astermail.android.design.components.AsterSecondaryButton
import org.astermail.android.design.components.AsterSpinner
import org.astermail.android.design.components.aster_spinner_size
import org.astermail.android.design.local_aster_colors
import org.astermail.messages.sms.R
import org.astermail.messages.sms.local.ThreadTheme
import org.astermail.messages.sms.ui.theme_store.wallpaper_catalog
import org.astermail.messages.sms.ui.theme_store.wallpaper_catalog_status
import org.astermail.messages.sms.ui.theme_store.wallpaper_category
import org.astermail.messages.sms.ui.theme_store.wallpaper_item
import org.astermail.messages.sms.ui.theme_store.wallpaper_kind
import org.astermail.messages.sms.ui.theme_store.wallpaper_licenses
import org.astermail.messages.sms.ui.theme_store.wallpaper_store
import org.astermail.android.design.accent_container
import org.astermail.android.design.on_accent_container

private const val draft_none = "none"
private const val draft_photo = "photo"
private const val remote_tile_prefix = "tile:"

internal fun remote_tile_key(slug: String): String = remote_tile_prefix + slug

internal fun fixed_tile_keys(): Set<String> = setOf(draft_none, draft_photo)
private const val header_prefix = "header:"
private const val photo_cache_prefix = "theme_photo:"
private const val grid_columns = 3
private const val fixed_items = 2
private const val thumb_width_px = 240
private const val thumb_height_px = 320
private const val thumb_fade_ms = 150
private const val picker_guard_ms = 800L
private const val grid_height_share = 0.46f
private val side_padding = 16.dp
private val tile_gap = 10.dp
private val tile_inset = 3.dp
private val tile_corner = 12.dp
private val ring_width = 2.5.dp
private val badge_size = 20.dp
private val preview_height = 184.dp
private val preview_corner = 20.dp
private val bubble_corner = 18.dp
private val credit_height = 44.dp
private val chip_height = 36.dp
private val status_min_height = 128.dp
private val grid_min_height = 160.dp
private val tile_glyph = Color(0xFFF4F4F5)
private val tile_glyph_fill = Color(0x66000000)

private fun committed_key(theme: ThreadTheme, wallpaper_uri: String?): String = when {
    thread_remote_slug(theme.background) != null -> theme.background.orEmpty()
    !wallpaper_uri.isNullOrBlank() -> draft_photo
    else -> draft_none
}

private class sheet_scroll_guard(private val at_top: () -> Boolean) : NestedScrollConnection {
    private var tracking = false
    private var started_at_top = true

    override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
        if (!tracking && source == NestedScrollSource.UserInput) {
            tracking = true
            started_at_top = at_top()
        }
        return Offset.Zero
    }

    override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset =
        if (tracking && !started_at_top && available.y > 0f) Offset(0f, available.y) else Offset.Zero

    override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity {
        val swallow = tracking && !started_at_top
        tracking = false
        started_at_top = true
        return if (swallow) available else Velocity.Zero
    }
}

private data class theme_section(val category: wallpaper_category, val header_index: Int, val tiles: List<wallpaper_item>)

@Composable
fun thread_theme_sheet(
    theme: ThreadTheme,
    wallpaper_uri: String?,
    on_dismiss: () -> Unit,
    on_pick_background: (String?) -> Unit,
    on_pick_photo: () -> Unit,
    on_use_photo: () -> Unit,
) {
    val context = LocalContext.current
    val resources = LocalResources.current
    val reduce_motion = aster_reduce_motion()
    val scope = rememberCoroutineScope()
    val items by wallpaper_catalog.items.collectAsState()
    val status by wallpaper_catalog.status.collectAsState()
    val committed = committed_key(theme, wallpaper_uri)
    var draft by rememberSaveable { mutableStateOf(committed) }
    var revealed by rememberSaveable { mutableStateOf(false) }
    val initial_wallpaper = remember { wallpaper_uri }
    val last_picker = remember { longArrayOf(0L) }
    val has_photo = !wallpaper_uri.isNullOrBlank()

    LaunchedEffect(Unit) { wallpaper_catalog.refresh(context.applicationContext) }
    LaunchedEffect(wallpaper_uri) {
        if (has_photo && wallpaper_uri != initial_wallpaper) draft = draft_photo
    }

    val open_picker: () -> Unit = {
        val now = SystemClock.elapsedRealtime()
        if (now - last_picker[0] >= picker_guard_ms) {
            last_picker[0] = now
            on_pick_photo()
        }
    }

    val draft_theme = ThreadTheme(background = draft.takeIf { thread_remote_slug(it) != null })
    val draft_wallpaper = if (draft == draft_photo) wallpaper_uri else null
    val painted = draft != draft_none
    val palette by remember_theme_palette(draft_theme, draft_wallpaper)
    val draft_item = remember(items, draft) { wallpaper_catalog.find(thread_remote_slug(draft)) }

    val sections = remember(items) {
        val grouped = items.groupBy { it.category }
        var index = fixed_items
        wallpaper_category.entries.mapNotNull { category ->
            val tiles = grouped[category].orEmpty()
            if (tiles.isEmpty()) return@mapNotNull null
            val section = theme_section(category, index, tiles)
            index += tiles.size + 1
            section
        }
    }
    val grid_state = rememberLazyGridState()
    val chip_state = rememberLazyListState()
    val guard = remember(grid_state) {
        sheet_scroll_guard { grid_state.firstVisibleItemIndex == 0 && grid_state.firstVisibleItemScrollOffset == 0 }
    }
    val active_category by remember(sections) {
        derivedStateOf {
            val first = grid_state.firstVisibleItemIndex
            sections.lastOrNull { it.header_index <= first }?.category ?: sections.firstOrNull()?.category
        }
    }
    LaunchedEffect(active_category, sections) {
        val index = sections.indexOfFirst { it.category == active_category }
        if (index >= 0) {
            if (reduce_motion) chip_state.scrollToItem(index) else chip_state.animateScrollToItem(index)
        }
    }
    LaunchedEffect(sections) {
        if (revealed) return@LaunchedEffect
        val slug = thread_remote_slug(committed) ?: return@LaunchedEffect
        val section = sections.firstOrNull { section -> section.tiles.any { it.slug == slug } } ?: return@LaunchedEffect
        revealed = true
        if (grid_state.firstVisibleItemIndex == 0) grid_state.scrollToItem(section.header_index)
    }

    val grid_max_height = (LocalConfiguration.current.screenHeightDp * grid_height_share).dp.coerceAtLeast(grid_min_height)

    AsterBottomSheet(on_dismiss = on_dismiss, title = resources.getString(R.string.thread_chat_theme)) {
        theme_preview(
            theme = draft_theme,
            wallpaper_uri = draft_wallpaper,
            painted = painted,
            auto_color = palette.firstOrNull(),
            incoming_text = resources.getString(R.string.thread_theme_preview_incoming),
            outgoing_text = resources.getString(R.string.thread_theme_preview_outgoing),
        )
        credit_slot(
            item = draft_item,
            on_source = { slug ->
                scope.launch {
                    val url = wallpaper_licenses.source_url(context.applicationContext, slug)
                    if (url != null) wallpaper_licenses.open_source(context, url)
                }
            },
        )
        if (sections.isNotEmpty()) {
            LazyRow(
                state = chip_state,
                contentPadding = PaddingValues(horizontal = side_padding),
                horizontalArrangement = Arrangement.spacedBy(AsterSpacing.sm),
                modifier = Modifier.padding(bottom = AsterSpacing.sm),
            ) {
                items(sections, key = { it.category.key }, contentType = { "chip" }) { section ->
                    category_chip(
                        label = resources.getString(section.category.label_res),
                        selected = active_category == section.category,
                        on_click = {
                            scope.launch {
                                if (reduce_motion) {
                                    grid_state.scrollToItem(section.header_index)
                                } else {
                                    grid_state.animateScrollToItem(section.header_index)
                                }
                            }
                        },
                    )
                }
            }
        }
        LazyVerticalGrid(
            columns = GridCells.Fixed(grid_columns),
            state = grid_state,
            contentPadding = PaddingValues(start = side_padding, end = side_padding, top = AsterSpacing.xs, bottom = AsterSpacing.md),
            horizontalArrangement = Arrangement.spacedBy(tile_gap),
            verticalArrangement = Arrangement.spacedBy(tile_gap),
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f, fill = false)
                .heightIn(max = grid_max_height)
                .nestedScroll(guard),
        ) {
            item(key = draft_none, contentType = "glyph") {
                theme_tile_frame(
                    label = resources.getString(R.string.thread_theme_none),
                    selected = draft == draft_none,
                    reduce_motion = reduce_motion,
                    on_click = { draft = draft_none },
                ) {
                    glyph_tile(TablerIcons.Ban, resources.getString(R.string.thread_theme_none))
                }
            }
            item(key = draft_photo, contentType = "photo") {
                val selected = draft == draft_photo
                theme_tile_frame(
                    label = resources.getString(if (selected) R.string.thread_theme_change_photo else R.string.thread_theme_your_photo),
                    selected = selected,
                    reduce_motion = reduce_motion,
                    on_click = {
                        if (has_photo && !selected) draft = draft_photo else open_picker()
                    },
                ) {
                    if (has_photo) {
                        photo_thumb(File(wallpaper_uri.orEmpty()), reduce_motion)
                        if (selected) {
                            Box(
                                modifier = Modifier
                                    .align(Alignment.BottomStart)
                                    .padding(6.dp)
                                    .size(badge_size + 4.dp)
                                    .background(tile_glyph_fill, CircleShape),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(imageVector = TablerIcons.Pencil, contentDescription = null, tint = tile_glyph, modifier = Modifier.size(14.dp))
                            }
                        }
                    } else {
                        glyph_tile(TablerIcons.Photo, resources.getString(R.string.thread_theme_your_photo))
                    }
                }
            }
            if (items.isEmpty() && status != wallpaper_catalog_status.ready) {
                item(key = "status", span = { GridItemSpan(maxLineSpan) }, contentType = "status") {
                    gallery_status(
                        failed = status == wallpaper_catalog_status.failed,
                        on_retry = { scope.launch { wallpaper_catalog.refresh(context.applicationContext, force = true) } },
                    )
                }
            }
            sections.forEach { section ->
                val category_label = resources.getString(section.category.label_res)
                item(key = header_prefix + section.category.key, span = { GridItemSpan(maxLineSpan) }, contentType = "header") {
                    section_label(category_label)
                }
                itemsIndexed(section.tiles, key = { _, item -> remote_tile_key(item.slug) }, contentType = { _, _ -> "remote" }) { index, item ->
                    val background = thread_theme_remote_prefix + item.slug
                    remote_tile(
                        item = item,
                        label = resources.getString(R.string.theme_wallpaper_label, category_label, index + 1),
                        failed_label = resources.getString(R.string.theme_wallpaper_failed, category_label, index + 1),
                        selected = draft == background,
                        reduce_motion = reduce_motion,
                        on_select = {
                            draft = background
                            wallpaper_store.prefetch(context, item.slug, wallpaper_kind.full)
                        },
                    )
                }
            }
        }
        AsterButton(
            label = resources.getString(R.string.thread_theme_apply),
            onClick = {
                when (draft) {
                    committed -> Unit
                    draft_none -> on_pick_background(null)
                    draft_photo -> on_use_photo()
                    else -> {
                        thread_remote_slug(draft)?.let { wallpaper_store.prefetch(context, it, wallpaper_kind.full) }
                        on_pick_background(draft)
                    }
                }
                on_dismiss()
            },
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = side_padding, end = side_padding, top = AsterSpacing.sm),
            enabled = draft != committed,
        )
        Spacer(Modifier.height(AsterSpacing.sm))
    }
}

@Composable
private fun photo_thumb(file: File, reduce_motion: Boolean) {
    val context = LocalContext.current
    val key = photo_cache_prefix + file.path
    val request = remember(file.path, reduce_motion) {
        ImageRequest.Builder(context)
            .data(file)
            .size(thumb_width_px, thumb_height_px)
            .memoryCacheKey(key)
            .placeholderMemoryCacheKey(key)
            .crossfade(if (reduce_motion) 0 else thumb_fade_ms)
            .build()
    }
    AsyncImage(
        model = request,
        contentDescription = null,
        contentScale = ContentScale.Crop,
        modifier = Modifier.fillMaxSize(),
    )
}

@Composable
private fun remote_tile(
    item: wallpaper_item,
    label: String,
    failed_label: String,
    selected: Boolean,
    reduce_motion: Boolean,
    on_select: () -> Unit,
) {
    val context = LocalContext.current
    val failed_keys by wallpaper_store.failed.collectAsState()
    var attempt by remember(item.slug) { mutableIntStateOf(0) }
    var file by remember(item.slug) { mutableStateOf(wallpaper_store.cached(context, item.slug, wallpaper_kind.thumb)) }
    LaunchedEffect(item.slug, attempt) {
        if (file == null) file = wallpaper_store.ensure(context.applicationContext, item.slug, wallpaper_kind.thumb)
    }
    val key = wallpaper_store.key_of(item.slug, wallpaper_kind.thumb)
    val failed = file == null && key in failed_keys
    theme_tile_frame(
        label = if (failed) failed_label else label,
        selected = selected,
        reduce_motion = reduce_motion,
        on_click = {
            if (failed) {
                wallpaper_store.clear_failure(item.slug, wallpaper_kind.thumb)
                attempt += 1
            }
            on_select()
        },
    ) {
        Box(Modifier.fillMaxSize().background(item.tint), contentAlignment = Alignment.Center) {
            val current = file
            when {
                current != null -> {
                    val request = remember(current.path, reduce_motion) {
                        ImageRequest.Builder(context)
                            .data(current)
                            .size(thumb_width_px, thumb_height_px)
                            .memoryCacheKey(key)
                            .placeholderMemoryCacheKey(key)
                            .crossfade(if (reduce_motion) 0 else thumb_fade_ms)
                            .build()
                    }
                    AsyncImage(
                        model = request,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
                failed -> Icon(imageVector = TablerIcons.Refresh, contentDescription = null, tint = tile_glyph, modifier = Modifier.size(22.dp))
                else -> AsterSpinner(size = aster_spinner_size.small, color = tile_glyph)
            }
        }
    }
}

@Composable
private fun credit_slot(item: wallpaper_item?, on_source: (String) -> Unit) {
    val colors = local_aster_colors.current
    val resources = LocalResources.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(credit_height)
            .padding(horizontal = side_padding),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(AsterSpacing.sm),
    ) {
        if (item != null) {
            Text(
                text = resources.getString(R.string.theme_photo_credit, item.credit),
                fontSize = 13.sp,
                lineHeight = 18.sp,
                color = colors.text_secondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Row(
                modifier = Modifier
                    .height(credit_height)
                    .clip(RoundedCornerShape(8.dp))
                    .clickable(role = Role.Button, onClick = { on_source(item.slug) })
                    .padding(horizontal = AsterSpacing.xs),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = resources.getString(R.string.theme_photo_source),
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Medium,
                    color = colors.accent_blue,
                    maxLines = 1,
                )
                Icon(imageVector = TablerIcons.ExternalLink, contentDescription = null, tint = colors.accent_blue, modifier = Modifier.size(16.dp))
            }
        }
    }
}

@Composable
private fun gallery_status(failed: Boolean, on_retry: () -> Unit) {
    val colors = local_aster_colors.current
    val resources = LocalResources.current
    Column(
        modifier = Modifier.fillMaxWidth().heightIn(min = status_min_height),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(AsterSpacing.sm, Alignment.CenterVertically),
    ) {
        if (failed) {
            Text(
                text = resources.getString(R.string.theme_gallery_failed),
                fontSize = 14.sp,
                lineHeight = 20.sp,
                color = colors.text_secondary,
            )
            AsterSecondaryButton(label = resources.getString(R.string.theme_gallery_retry), onClick = on_retry)
        } else {
            val loading = resources.getString(R.string.theme_gallery_loading)
            AsterSpinner(modifier = Modifier.semantics { contentDescription = loading }, size = aster_spinner_size.medium)
        }
    }
}

@Composable
private fun theme_preview(
    theme: ThreadTheme,
    wallpaper_uri: String?,
    painted: Boolean,
    auto_color: Color?,
    incoming_text: String,
    outgoing_text: String,
) {
    val colors = local_aster_colors.current
    val reduce_motion = aster_reduce_motion()
    val high_contrast = thread_high_contrast()
    val spec: AnimationSpec<Color> = if (reduce_motion) snap() else tween(AsterDuration.short_4)
    val outgoing_target = thread_outgoing_color(colors, auto_color)
    val incoming_target = thread_incoming_color(painted, colors, high_contrast)
    val outgoing = animateColorAsState(outgoing_target, spec, label = "theme_preview_outgoing")
    val incoming = animateColorAsState(incoming_target, spec, label = "theme_preview_incoming")
    Box(
        modifier = Modifier
            .padding(horizontal = side_padding)
            .fillMaxWidth()
            .height(preview_height)
            .clip(SquircleShape(preview_corner))
            .background(colors.bg_primary),
    ) {
        thread_background_layer(theme, wallpaper_uri, Modifier.fillMaxSize())
        Column(
            modifier = Modifier.fillMaxSize().padding(side_padding),
            verticalArrangement = Arrangement.spacedBy(AsterSpacing.sm, Alignment.Bottom),
        ) {
            preview_bubble(
                text = incoming_text,
                fill = { incoming.value },
                text_color = thread_on_bubble_color(incoming_target),
                modifier = Modifier.align(Alignment.Start),
            )
            preview_bubble(
                text = outgoing_text,
                fill = { outgoing.value },
                text_color = thread_on_bubble_color(outgoing_target),
                modifier = Modifier.align(Alignment.End),
            )
        }
    }
}

@Composable
private fun preview_bubble(text: String, fill: () -> Color, text_color: Color, modifier: Modifier = Modifier) {
    Text(
        text = text,
        color = text_color,
        fontSize = 15.sp,
        lineHeight = 20.sp,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
        modifier = modifier
            .widthIn(max = 240.dp)
            .clip(RoundedCornerShape(bubble_corner))
            .drawBehind { drawRect(fill()) }
            .padding(horizontal = 14.dp, vertical = 9.dp),
    )
}

@Composable
private fun section_label(text: String) {
    val colors = local_aster_colors.current
    Text(
        text = text,
        fontSize = 14.sp,
        fontWeight = FontWeight.SemiBold,
        color = colors.text_secondary,
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = AsterSpacing.md, bottom = AsterSpacing.xs)
            .semantics { heading() },
    )
}

@Composable
private fun category_chip(label: String, selected: Boolean, on_click: () -> Unit) {
    val colors = local_aster_colors.current
    val reduce_motion = aster_reduce_motion()
    val spec: AnimationSpec<Color> = if (reduce_motion) snap() else tween(AsterDuration.short_4)
    val background = animateColorAsState(
        targetValue = if (selected) colors.accent_container else colors.bg_secondary,
        animationSpec = spec,
        label = "theme_chip_bg",
    )
    Box(
        modifier = Modifier
            .height(chip_height)
            .clip(CircleShape)
            .drawBehind { drawRect(background.value) }
            .selectable(selected = selected, role = Role.Tab, onClick = on_click)
            .padding(horizontal = AsterSpacing.lg),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            fontSize = 14.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            color = if (selected) colors.on_accent_container else colors.text_secondary,
            maxLines = 1,
        )
    }
}

@Composable
private fun glyph_tile(icon: ImageVector, label: String) {
    val colors = local_aster_colors.current
    Column(
        modifier = Modifier.fillMaxSize().background(colors.bg_secondary).padding(AsterSpacing.xs),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(imageVector = icon, contentDescription = null, tint = colors.text_secondary, modifier = Modifier.size(22.dp))
        Spacer(Modifier.height(6.dp))
        Text(
            text = label,
            fontSize = 12.sp,
            lineHeight = 14.sp,
            fontWeight = FontWeight.Medium,
            color = colors.text_secondary,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun theme_tile_frame(
    label: String,
    selected: Boolean,
    reduce_motion: Boolean,
    on_click: () -> Unit,
    content: @Composable BoxScope.() -> Unit,
) {
    val colors = local_aster_colors.current
    val spec: AnimationSpec<Float> = if (reduce_motion) snap() else tween(AsterDuration.short_4)
    val progress = animateFloatAsState(if (selected) 1f else 0f, spec, label = "theme_tile_ring")
    val ring_color = colors.accent_blue
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(3f / 4f)
            .drawBehind {
                val p = progress.value.coerceIn(0f, 1f)
                if (p > 0f) {
                    val stroke = ring_width.toPx()
                    val half = stroke / 2f
                    val radius = (tile_corner + tile_inset).toPx() - half
                    drawRoundRect(
                        color = ring_color.copy(alpha = p),
                        topLeft = Offset(half, half),
                        size = Size(size.width - stroke, size.height - stroke),
                        cornerRadius = CornerRadius(radius, radius),
                        style = Stroke(width = stroke),
                    )
                }
            }
            .clip(RoundedCornerShape(tile_corner + tile_inset))
            .selectable(selected = selected, role = Role.RadioButton, onClick = on_click)
            .semantics { contentDescription = label }
            .padding(tile_inset),
    ) {
        Box(modifier = Modifier.fillMaxSize().clip(RoundedCornerShape(tile_corner))) {
            content()
        }
        Box(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(6.dp)
                .size(badge_size)
                .graphicsLayer { alpha = progress.value.coerceIn(0f, 1f) }
                .background(ring_color, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(imageVector = TablerIcons.Check, contentDescription = null, tint = colors.on_accent, modifier = Modifier.size(14.dp))
        }
    }
}
