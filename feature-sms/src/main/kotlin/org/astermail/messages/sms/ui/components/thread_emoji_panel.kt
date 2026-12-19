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
import android.net.Uri
import android.os.SystemClock
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.rememberTransition
import androidx.compose.animation.core.snap
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.DragInteraction
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyHorizontalGrid
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties
import coil.compose.AsyncImage
import coil.request.ImageRequest
import compose.icons.TablerIcons
import compose.icons.tablericons.Backspace
import compose.icons.tablericons.Bulb
import compose.icons.tablericons.Flag
import compose.icons.tablericons.Hash
import compose.icons.tablericons.History
import compose.icons.tablericons.Keyboard
import compose.icons.tablericons.Leaf
import compose.icons.tablericons.MoodSmile
import compose.icons.tablericons.Pizza
import compose.icons.tablericons.Plane
import compose.icons.tablericons.Search
import compose.icons.tablericons.Trophy
import compose.icons.tablericons.User
import compose.icons.tablericons.X
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.astermail.android.design.AsterSpacing
import org.astermail.android.design.SquircleShape
import org.astermail.android.design.aster_reduce_motion
import org.astermail.android.design.components.remember_press_scale
import org.astermail.android.design.local_aster_colors
import org.astermail.messages.sms.R
import org.astermail.messages.sms.emoji.emoji_catalog
import org.astermail.messages.sms.emoji.emoji_entry
import org.astermail.messages.sms.emoji.emoji_group
import org.astermail.messages.sms.emoji.recent_emoji
import org.astermail.messages.sms.ui.composer.load_recent_gifs
import org.astermail.messages.sms.ui.composer.remember_composer_media_import
import org.astermail.android.design.aster_elevation
import org.astermail.android.design.aster_shadow
import org.astermail.android.design.components.aster_menu_border_color
import org.astermail.android.design.components.aster_menu_surface_color

private val default_panel_height = 300.dp
val thread_emoji_default_height: Dp get() = default_panel_height
val thread_emoji_compact_height: Dp get() = compact_panel_height
private val compact_panel_height = 148.dp
private val compact_cell_width = 48.dp
private const val compact_rows = 2
private const val compact_suggestion_count = 48
private val min_keyboard_height = 160.dp
private val emoji_cell_size = 44.dp
private val emoji_glyph_size = 28.sp
private const val grid_columns = 8
private const val gif_columns = 3
private val section_title_height = 28.dp
private val key_size = 44.dp
private val tab_size = 36.dp
private val tab_dot = 32.dp
private val tone_cell_size = 44.dp
private val bar_height = 48.dp
private const val search_debounce_ms = 60L
private const val backspace_initial_delay_ms = 350L
private const val backspace_repeat_ms = 45L
private const val gif_guard_ms = 800L
private const val gif_request_px = 320
private const val cell_press_scale = 0.8f
private const val panel_prefs = "aster_emoji_panel"
private const val key_keyboard_height = "keyboard_height_px"
private const val gif_tab_key = "gif"

private enum class panel_category(val label_res: Int, val icon: ImageVector, val group: emoji_group?) {
    recent(R.string.thread_emoji_recent, TablerIcons.History, null),
    smileys(R.string.thread_emoji_smileys, TablerIcons.MoodSmile, emoji_group.smileys),
    people(R.string.thread_emoji_people, TablerIcons.User, emoji_group.people),
    animals(R.string.thread_emoji_animals, TablerIcons.Leaf, emoji_group.animals),
    food(R.string.thread_emoji_food, TablerIcons.Pizza, emoji_group.food),
    travel(R.string.thread_emoji_travel, TablerIcons.Plane, emoji_group.travel),
    activities(R.string.thread_emoji_activities, TablerIcons.Trophy, emoji_group.activities),
    objects(R.string.thread_emoji_objects, TablerIcons.Bulb, emoji_group.objects),
    symbols(R.string.thread_emoji_symbols, TablerIcons.Hash, emoji_group.symbols),
    flags(R.string.thread_emoji_flags, TablerIcons.Flag, emoji_group.flags),
}

private enum class panel_mode { browse, search, gif }

private sealed interface grid_entry {
    val key: String
    val content_type: String
}

private class header_entry(val category: panel_category) : grid_entry {
    override val key = "header:" + category.name
    override val content_type = "header"
}

private class emoji_cell_entry(val entry: emoji_entry, prefix: String) : grid_entry {
    override val key = prefix + entry.glyph
    override val content_type = "emoji"
}

private object recent_empty_entry : grid_entry {
    override val key = "recent_empty"
    override val content_type = "recent_empty"
}

private class browse_model(val entries: List<grid_entry>, val header_index: IntArray, val categories: List<panel_category>) {
    fun category_at(item_index: Int): Int {
        var found = 0
        for (n in header_index.indices) {
            if (header_index[n] <= item_index) found = n else break
        }
        return found
    }
}

private fun build_browse_model(catalog: emoji_catalog, recent: List<String>): browse_model {
    val entries = ArrayList<grid_entry>(recent.size + 2048)
    val headers = ArrayList<Int>()
    val categories = ArrayList<panel_category>()
    headers.add(0)
    categories.add(panel_category.recent)
    entries.add(header_entry(panel_category.recent))
    if (recent.isEmpty()) {
        entries.add(recent_empty_entry)
    } else {
        recent.forEach { glyph ->
            val entry = catalog.find(glyph) ?: emoji_entry(glyph, "", "", emptyList())
            entries.add(emoji_cell_entry(entry, "recent:"))
        }
    }
    for (category in panel_category.entries) {
        val section = catalog.sections.firstOrNull { it.group == category.group } ?: continue
        headers.add(entries.size)
        categories.add(category)
        entries.add(header_entry(category))
        section.entries.forEach { entries.add(emoji_cell_entry(it, "")) }
    }
    return browse_model(entries, headers.toIntArray(), categories)
}

@Composable
fun remember_keyboard_height(): Dp? {
    val context = LocalContext.current
    val density = LocalDensity.current
    val ime_bottom = WindowInsets.ime.getBottom(density)
    val nav_bottom = WindowInsets.navigationBars.getBottom(density)
    val prefs = remember(context) { context.applicationContext.getSharedPreferences(panel_prefs, Context.MODE_PRIVATE) }
    var stored_px by remember(prefs) { mutableIntStateOf(prefs.getInt(key_keyboard_height, 0)) }
    val visible_px = ime_bottom - nav_bottom
    val min_px = with(density) { min_keyboard_height.roundToPx() }
    LaunchedEffect(visible_px) {
        if (visible_px < min_px || visible_px == stored_px) return@LaunchedEffect
        delay(250)
        stored_px = visible_px
        prefs.edit().putInt(key_keyboard_height, visible_px).apply()
    }
    return if (stored_px >= min_px) with(density) { stored_px.toDp() } else null
}

@OptIn(FlowPreview::class, ExperimentalCoroutinesApi::class)
@Composable
fun thread_emoji_panel(
    on_pick: (String) -> Unit,
    on_backspace: () -> Unit,
    backspace_label: String,
    modifier: Modifier = Modifier,
    on_keyboard: (() -> Unit)? = null,
    on_gif: ((String) -> Unit)? = null,
    height: Dp? = null,
    compact: Boolean = false,
) {
    val colors = local_aster_colors.current
    val context = LocalContext.current
    val reduce_motion = aster_reduce_motion()
    val remembered_height = remember_keyboard_height()
    val panel_height = if (compact) compact_panel_height else height ?: remembered_height ?: default_panel_height
    val catalog by produceState(initialValue = emoji_catalog.peek(), context) { value = emoji_catalog.load(context) }
    val recent_store = remember(context) { recent_emoji.get(context) }
    val recent by recent_store.entries.collectAsState()
    var query by rememberSaveable { mutableStateOf("") }
    var results by remember { mutableStateOf<List<emoji_entry>?>(null) }
    var gif_open by rememberSaveable { mutableStateOf(false) }
    val show_gif = gif_open && on_gif != null
    val current_pick by rememberUpdatedState(on_pick)
    val pick: (String) -> Unit = remember(recent_store) {
        { glyph ->
            current_pick(glyph)
            recent_store.record(glyph)
        }
    }
    val model = remember(catalog, recent) { catalog?.let { build_browse_model(it, recent) } }
    val grid_state = rememberLazyGridState()
    val scope = rememberCoroutineScope()
    var pinned by remember { mutableStateOf<Int?>(null) }
    val scrolled_category by remember(model) {
        derivedStateOf { model?.category_at(grid_state.firstVisibleItemIndex) ?: 0 }
    }
    val current_category = pinned ?: scrolled_category

    LaunchedEffect(catalog) {
        val loaded = catalog ?: return@LaunchedEffect
        snapshotFlow { query.trim() }
            .debounce(search_debounce_ms)
            .mapLatest { q -> if (q.isEmpty()) null else withContext(Dispatchers.Default) { loaded.search(q) } }
            .collect { results = it }
    }
    LaunchedEffect(grid_state) {
        grid_state.interactionSource.interactions.collect { if (it is DragInteraction.Start) pinned = null }
    }

    val mode = when {
        show_gif -> panel_mode.gif
        results != null -> panel_mode.search
        else -> panel_mode.browse
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .height(panel_height)
            .background(colors.bg_primary),
    ) {
        if (!show_gif) emoji_search_field(query = query, on_change = { query = it })
        if (compact && !show_gif) {
            emoji_compact_results(
                results = results,
                model = model,
                on_pick = pick,
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
            )
        } else {
            AnimatedContent(
                targetState = mode,
                transitionSpec = {
                    if (reduce_motion) {
                        fadeIn(snap()) togetherWith fadeOut(snap())
                    } else {
                        fadeIn(thread_motion.enter<Float>()) togetherWith fadeOut(thread_motion.exit<Float>())
                    }
                },
                label = "emoji_panel_mode",
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
            ) { target ->
                when (target) {
                    panel_mode.browse -> if (model != null) emoji_grid(model = model, grid_state = grid_state, on_pick = pick)
                    panel_mode.search -> emoji_search_results(results = results.orEmpty(), on_pick = pick)
                    panel_mode.gif -> if (on_gif != null) emoji_gif_grid(on_gif = on_gif)
                }
            }
            emoji_bottom_bar(
                categories = model?.categories ?: panel_category.entries,
                selected = if (show_gif || results != null) -1 else current_category,
                gif_available = on_gif != null,
                gif_selected = show_gif,
                on_select = { index ->
                    gif_open = false
                    query = ""
                    val target = model ?: return@emoji_bottom_bar
                    pinned = index
                    scope.launch { grid_state.scrollToItem(target.header_index[index].coerceAtMost(target.entries.lastIndex)) }
                },
                on_gif = { gif_open = true },
                on_keyboard = on_keyboard,
                on_backspace = on_backspace,
                backspace_label = backspace_label,
                reduce_motion = reduce_motion,
            )
        }
    }
}

@Composable
private fun emoji_search_field(query: String, on_change: (String) -> Unit) {
    val colors = local_aster_colors.current
    val resources = LocalResources.current
    val focus_manager = LocalFocusManager.current
    val hint = resources.getString(R.string.thread_emoji_search_hint)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = AsterSpacing.md, end = AsterSpacing.md, top = AsterSpacing.sm, bottom = AsterSpacing.xs)
            .heightIn(min = 36.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(colors.bg_secondary)
            .padding(start = AsterSpacing.md, end = AsterSpacing.xs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(imageVector = TablerIcons.Search, contentDescription = null, tint = colors.text_tertiary, modifier = Modifier.size(16.dp))
        Spacer(Modifier.width(AsterSpacing.sm))
        Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
            if (query.isEmpty()) {
                Text(text = hint, color = colors.text_muted, fontSize = 15.sp, maxLines = 1)
            }
            BasicTextField(
                value = query,
                onValueChange = on_change,
                singleLine = true,
                textStyle = LocalTextStyle.current.copy(color = colors.text_primary, fontSize = 15.sp),
                cursorBrush = SolidColor(colors.accent_blue),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { focus_manager.clearFocus() }),
                modifier = Modifier
                    .fillMaxWidth()
                    .semantics { contentDescription = hint },
            )
        }
        if (query.isNotEmpty()) {
            Box(
                modifier = Modifier
                    .size(32.dp)
                    .clip(CircleShape)
                    .clickable(role = Role.Button, onClick = { on_change("") }),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = TablerIcons.X,
                    contentDescription = resources.getString(R.string.thread_emoji_search_clear),
                    tint = colors.text_secondary,
                    modifier = Modifier.size(16.dp),
                )
            }
        }
    }
}

@Composable
private fun section_title(text: String) {
    val colors = local_aster_colors.current
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(section_title_height)
            .padding(horizontal = AsterSpacing.sm),
        contentAlignment = Alignment.BottomStart,
    ) {
        Text(
            text = text,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            color = colors.text_tertiary,
            maxLines = 1,
            modifier = Modifier.padding(bottom = 4.dp),
        )
    }
}

@Composable
private fun emoji_grid(model: browse_model, grid_state: LazyGridState, on_pick: (String) -> Unit) {
    val colors = local_aster_colors.current
    val resources = LocalResources.current
    LazyVerticalGrid(
        columns = GridCells.Fixed(grid_columns),
        state = grid_state,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = AsterSpacing.sm, vertical = AsterSpacing.xs),
    ) {
        items(
            items = model.entries,
            key = { it.key },
            contentType = { it.content_type },
            span = { if (it is emoji_cell_entry) GridItemSpan(1) else GridItemSpan(maxLineSpan) },
        ) { item ->
            when (item) {
                is emoji_cell_entry -> emoji_cell(entry = item.entry, on_pick = on_pick)
                is header_entry -> section_title(text = resources.getString(item.category.label_res))
                recent_empty_entry -> Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(emoji_cell_size)
                        .padding(horizontal = AsterSpacing.sm),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    Text(text = resources.getString(R.string.thread_emoji_recent_empty), fontSize = 13.sp, color = colors.text_muted)
                }
            }
        }
    }
}

@Composable
private fun emoji_search_results(results: List<emoji_entry>, on_pick: (String) -> Unit) {
    val colors = local_aster_colors.current
    val resources = LocalResources.current
    if (results.isEmpty()) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text(text = resources.getString(R.string.thread_emoji_no_results), fontSize = 14.sp, color = colors.text_secondary)
        }
        return
    }
    val grid_state = rememberLazyGridState()
    LaunchedEffect(results) { grid_state.scrollToItem(0) }
    LazyVerticalGrid(
        columns = GridCells.Fixed(grid_columns),
        state = grid_state,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = AsterSpacing.sm, vertical = AsterSpacing.xs),
    ) {
        items(items = results, key = { it.glyph }, contentType = { "emoji" }) { entry ->
            emoji_cell(entry = entry, on_pick = on_pick)
        }
    }
}

@Composable
private fun emoji_compact_results(results: List<emoji_entry>?, model: browse_model?, on_pick: (String) -> Unit, modifier: Modifier) {
    val colors = local_aster_colors.current
    val resources = LocalResources.current
    if (results != null && results.isEmpty()) {
        Box(modifier = modifier, contentAlignment = Alignment.Center) {
            Text(text = resources.getString(R.string.thread_emoji_no_results), fontSize = 14.sp, color = colors.text_secondary, maxLines = 1)
        }
        return
    }
    val shown = remember(results, model) {
        results ?: model?.entries.orEmpty()
            .asSequence()
            .filterIsInstance<emoji_cell_entry>()
            .map { it.entry }
            .distinctBy { it.glyph }
            .take(compact_suggestion_count)
            .toList()
    }
    val grid_state = rememberLazyGridState()
    LaunchedEffect(shown) { grid_state.scrollToItem(0) }
    LazyHorizontalGrid(
        rows = GridCells.Fixed(compact_rows),
        state = grid_state,
        modifier = modifier,
        contentPadding = PaddingValues(horizontal = AsterSpacing.sm, vertical = AsterSpacing.xs),
    ) {
        items(items = shown, key = { it.glyph }, contentType = { "emoji" }) { entry ->
            Box(modifier = Modifier.width(compact_cell_width), contentAlignment = Alignment.Center) {
                emoji_cell(entry = entry, on_pick = on_pick)
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun emoji_cell(entry: emoji_entry, on_pick: (String) -> Unit) {
    var show_tones by remember { mutableStateOf(false) }
    val haptics = LocalHapticFeedback.current
    val interaction = remember { MutableInteractionSource() }
    val press = remember_press_scale(interaction, cell_press_scale)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(emoji_cell_size)
            .combinedClickable(
                interactionSource = interaction,
                indication = null,
                role = Role.Button,
                onClick = { on_pick(entry.glyph) },
                onLongClick = if (entry.tones.isEmpty()) {
                    null
                } else {
                    {
                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        show_tones = true
                    }
                },
                hapticFeedbackEnabled = false,
            )
            .semantics { if (entry.name.isNotEmpty()) contentDescription = entry.name },
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = entry.glyph,
            fontSize = emoji_glyph_size,
            textAlign = TextAlign.Center,
            maxLines = 1,
            modifier = Modifier.graphicsLayer {
                scaleX = press.value
                scaleY = press.value
            },
        )
        if (show_tones) {
            tone_popup(
                entry = entry,
                on_pick = { variant ->
                    show_tones = false
                    on_pick(variant)
                },
                on_dismiss = { show_tones = false },
            )
        }
    }
}

private val tone_popup_rise = 6.dp

private class above_anchor_position(private val gap: Int) : PopupPositionProvider {
    override fun calculatePosition(anchorBounds: IntRect, windowSize: IntSize, layoutDirection: LayoutDirection, popupContentSize: IntSize): IntOffset {
        val max_x = (windowSize.width - popupContentSize.width).coerceAtLeast(0)
        val x = (anchorBounds.left + (anchorBounds.width - popupContentSize.width) / 2).coerceIn(0, max_x)
        val above = anchorBounds.top - popupContentSize.height - gap
        val y = if (above >= 0) above else anchorBounds.bottom + gap
        return IntOffset(x, y)
    }
}

@Composable
private fun tone_popup(entry: emoji_entry, on_pick: (String) -> Unit, on_dismiss: () -> Unit) {
    val colors = local_aster_colors.current
    val resources = LocalResources.current
    val density = LocalDensity.current
    val reduce_motion = aster_reduce_motion()
    val provider = remember(density) { above_anchor_position(with(density) { 6.dp.roundToPx() }) }
    val description = resources.getString(R.string.thread_emoji_skin_tones, entry.name)
    val visible = remember { MutableTransitionState(false).apply { targetState = true } }
    val transition = rememberTransition(visible, label = "tone_popup")
    val shown by transition.animateFloat(
        transitionSpec = { if (reduce_motion) snap() else thread_motion.enter() },
        label = "tone_popup_scale",
    ) { if (it) 1f else 0f }
    val shape = RoundedCornerShape(16.dp)
    Popup(
        popupPositionProvider = provider,
        onDismissRequest = on_dismiss,
        properties = PopupProperties(focusable = true),
    ) {
        Row(
            modifier = Modifier
                .graphicsLayer {
                    translationY = if (reduce_motion) 0f else (1f - shown) * tone_popup_rise.toPx()
                    alpha = shown.coerceIn(0f, 1f)
                }
                .aster_shadow(aster_elevation.floating, shape)
                .background(aster_menu_surface_color(), shape)
                .border(0.5.dp, aster_menu_border_color(), shape)
                .padding(4.dp)
                .semantics { contentDescription = description },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            (listOf(entry.glyph) + entry.tones).forEach { variant ->
                val interaction = remember { MutableInteractionSource() }
                val press = remember_press_scale(interaction, cell_press_scale)
                Box(
                    modifier = Modifier
                        .size(tone_cell_size)
                        .clip(SquircleShape(12.dp))
                        .clickable(interactionSource = interaction, indication = null, role = Role.Button, onClick = { on_pick(variant) }),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = variant,
                        fontSize = emoji_glyph_size,
                        textAlign = TextAlign.Center,
                        maxLines = 1,
                        modifier = Modifier.graphicsLayer {
                            scaleX = press.value
                            scaleY = press.value
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun emoji_gif_grid(on_gif: (String) -> Unit) {
    val colors = local_aster_colors.current
    val context = LocalContext.current
    val resources = LocalResources.current
    val gifs by produceState<List<String>?>(initialValue = null, context) {
        value = withContext(Dispatchers.IO) { load_recent_gifs(context.applicationContext) }
    }
    val import = remember_composer_media_import(on_gif)
    val guard = remember { LongArray(1) }
    val loader = remember_sms_image_loader()
    val send_label = resources.getString(R.string.composer_gif_send)
    Column(modifier = Modifier.fillMaxSize()) {
        Text(
            text = resources.getString(R.string.composer_gif_hint),
            fontSize = 13.sp,
            lineHeight = 18.sp,
            color = colors.text_tertiary,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = AsterSpacing.lg, vertical = AsterSpacing.sm),
        )
        val list = gifs
        when {
            list == null -> Spacer(Modifier.fillMaxSize())
            list.isEmpty() -> Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(
                    text = resources.getString(R.string.composer_gif_empty),
                    fontSize = 14.sp,
                    color = colors.text_secondary,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(horizontal = AsterSpacing.lg),
                )
            }
            else -> LazyVerticalGrid(
                columns = GridCells.Fixed(gif_columns),
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = AsterSpacing.sm, vertical = AsterSpacing.xs),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                items(items = list, key = { it }, contentType = { "gif" }) { uri ->
                    val interaction = remember { MutableInteractionSource() }
                    val press = remember_press_scale(interaction, 0.94f)
                    val request = remember(uri) {
                        ImageRequest.Builder(context).data(uri).size(gif_request_px).crossfade(true).build()
                    }
                    Box(
                        modifier = Modifier
                            .aspectRatio(1f)
                            .graphicsLayer {
                                scaleX = press.value
                                scaleY = press.value
                            }
                            .clip(RoundedCornerShape(10.dp))
                            .background(colors.bg_secondary)
                            .clickable(interactionSource = interaction, indication = null, role = Role.Button) {
                                val now = SystemClock.elapsedRealtime()
                                if (now - guard[0] > gif_guard_ms) {
                                    guard[0] = now
                                    import(Uri.parse(uri), "image/gif")
                                }
                            }
                            .semantics { contentDescription = send_label },
                    ) {
                        AsyncImage(
                            model = request,
                            imageLoader = loader,
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun emoji_bottom_bar(
    categories: List<panel_category>,
    selected: Int,
    gif_available: Boolean,
    gif_selected: Boolean,
    on_select: (Int) -> Unit,
    on_gif: () -> Unit,
    on_keyboard: (() -> Unit)?,
    on_backspace: () -> Unit,
    backspace_label: String,
    reduce_motion: Boolean,
) {
    val resources = LocalResources.current
    val strip_state = rememberLazyListState()
    val tab_count = categories.size + if (gif_available) 1 else 0
    val focus_index = if (gif_selected) categories.size else selected
    LaunchedEffect(focus_index, tab_count) {
        if (focus_index < 0 || focus_index >= tab_count) return@LaunchedEffect
        val info = strip_state.layoutInfo
        val fully_visible = info.visibleItemsInfo.any {
            it.index == focus_index && it.offset >= info.viewportStartOffset && it.offset + it.size <= info.viewportEndOffset
        }
        if (fully_visible) return@LaunchedEffect
        if (reduce_motion) strip_state.scrollToItem(focus_index) else strip_state.animateScrollToItem(focus_index)
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(bar_height)
            .padding(horizontal = AsterSpacing.xs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (on_keyboard != null) {
            panel_key(icon = TablerIcons.Keyboard, label = resources.getString(R.string.thread_keyboard), on_click = on_keyboard)
        }
        LazyRow(
            state = strip_state,
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(horizontal = AsterSpacing.xs),
            horizontalArrangement = Arrangement.spacedBy(2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            itemsIndexed(categories, key = { _, category -> category.name }) { index, category ->
                category_tab(
                    selected = index == selected,
                    label = resources.getString(category.label_res),
                    reduce_motion = reduce_motion,
                    on_click = { on_select(index) },
                ) { tint ->
                    Icon(imageVector = category.icon, contentDescription = null, tint = tint, modifier = Modifier.size(20.dp))
                }
            }
            if (gif_available) {
                item(key = gif_tab_key) {
                    category_tab(
                        selected = gif_selected,
                        label = resources.getString(R.string.composer_gif_tab),
                        reduce_motion = reduce_motion,
                        on_click = on_gif,
                    ) { tint ->
                        Box(
                            modifier = Modifier
                                .border(1.5.dp, tint, RoundedCornerShape(4.dp))
                                .padding(horizontal = 3.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = resources.getString(R.string.composer_gif),
                                color = tint,
                                fontSize = 9.sp,
                                lineHeight = 12.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                            )
                        }
                    }
                }
            }
        }
        backspace_key(on_backspace = on_backspace, label = backspace_label)
    }
}

@Composable
private fun category_tab(
    selected: Boolean,
    label: String,
    reduce_motion: Boolean,
    on_click: () -> Unit,
    glyph: @Composable (androidx.compose.ui.graphics.Color) -> Unit,
) {
    val colors = local_aster_colors.current
    val interaction = remember { MutableInteractionSource() }
    val press = remember_press_scale(interaction, 0.88f)
    val dot by animateColorAsState(
        targetValue = if (selected) colors.bg_selected else colors.bg_selected.copy(alpha = 0f),
        animationSpec = if (reduce_motion) snap() else thread_motion.swap(),
        label = "emoji_tab_dot",
    )
    val tint by animateColorAsState(
        targetValue = if (selected) colors.text_primary else colors.text_tertiary,
        animationSpec = if (reduce_motion) snap() else thread_motion.swap(),
        label = "emoji_tab_tint",
    )
    Box(
        modifier = Modifier
            .size(tab_size, key_size)
            .selectable(
                selected = selected,
                interactionSource = interaction,
                indication = null,
                role = Role.Tab,
                onClick = on_click,
            )
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .size(tab_dot)
                .graphicsLayer {
                    scaleX = press.value
                    scaleY = press.value
                }
                .background(dot, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            glyph(tint)
        }
    }
}

@Composable
private fun panel_key(icon: ImageVector, label: String, on_click: () -> Unit) {
    val colors = local_aster_colors.current
    val interaction = remember { MutableInteractionSource() }
    val press = remember_press_scale(interaction, 0.88f)
    Box(
        modifier = Modifier
            .size(key_size)
            .clickable(interactionSource = interaction, indication = null, role = Role.Button, onClick = on_click)
            .graphicsLayer {
                scaleX = press.value
                scaleY = press.value
            },
        contentAlignment = Alignment.Center,
    ) {
        Icon(imageVector = icon, contentDescription = label, tint = colors.text_secondary, modifier = Modifier.size(22.dp))
    }
}

@Composable
private fun backspace_key(on_backspace: () -> Unit, label: String) {
    val colors = local_aster_colors.current
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current
    val current_backspace by rememberUpdatedState(on_backspace)
    var pressed by remember { mutableStateOf(false) }
    Box(
        modifier = Modifier
            .size(key_size)
            .semantics {
                role = Role.Button
                contentDescription = label
                onClick {
                    current_backspace()
                    true
                }
            }
            .pointerInput(Unit) {
                detectTapGestures(
                    onPress = {
                        pressed = true
                        current_backspace()
                        val repeat = scope.launch {
                            delay(backspace_initial_delay_ms)
                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                            while (isActive) {
                                current_backspace()
                                delay(backspace_repeat_ms)
                            }
                        }
                        tryAwaitRelease()
                        repeat.cancel()
                        pressed = false
                    },
                )
            },
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = TablerIcons.Backspace,
            contentDescription = null,
            tint = if (pressed) colors.text_primary else colors.text_secondary,
            modifier = Modifier
                .size(22.dp)
                .graphicsLayer {
                    val s = if (pressed) 0.88f else 1f
                    scaleX = s
                    scaleY = s
                },
        )
    }
}
