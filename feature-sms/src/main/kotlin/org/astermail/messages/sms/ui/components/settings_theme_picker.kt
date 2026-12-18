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

import androidx.annotation.StringRes
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import compose.icons.TablerIcons
import compose.icons.tablericons.Check
import compose.icons.tablericons.ChevronDown
import compose.icons.tablericons.ChevronUp
import org.astermail.android.design.AsterColorThemes
import org.astermail.android.design.AsterMaterial
import org.astermail.android.design.AsterRadius
import org.astermail.android.design.AsterSpacing
import org.astermail.android.design.ColorThemeId
import org.astermail.android.design.ColorThemePalette
import org.astermail.android.design.SquircleShape
import org.astermail.android.design.dynamic_color_supported
import org.astermail.messages.sms.R
import org.astermail.messages.sms.settings.ThemeModeChoice

private val theme_choice_row_min_height = 54.dp
private val theme_choice_indicator_size = 22.dp
private val theme_choice_indicator_dot = 11.dp
private val theme_choice_indicator_ring = 2.dp
private val theme_swatch_size = 66.dp
private val theme_swatch_inset = 5.dp
private val theme_swatch_ring = 2.dp
private val theme_swatch_check_badge = 23.dp
private val theme_swatch_check_icon = 14.dp
private val theme_swatch_check_offset = 3.dp
private val theme_swatch_label_gap = 8.dp
private val theme_show_all_icon = 16.dp
private const val theme_swatch_columns = 3
private const val theme_swatch_collapsed_count = 6

private val theme_preset_swatch_ids = listOf(
    ColorThemeId.purple, ColorThemeId.green, ColorThemeId.rose, ColorThemeId.orange,
    ColorThemeId.teal, ColorThemeId.indigo, ColorThemeId.amber, ColorThemeId.cyan,
    ColorThemeId.slate, ColorThemeId.lime, ColorThemeId.fuchsia,
    ColorThemeId.emerald, ColorThemeId.pink, ColorThemeId.black,
)

@StringRes
private fun theme_swatch_label_res(id: ColorThemeId): Int = when (id) {
    ColorThemeId.purple -> R.string.settings_color_purple
    ColorThemeId.green -> R.string.settings_color_green
    ColorThemeId.rose -> R.string.settings_color_rose
    ColorThemeId.orange -> R.string.settings_color_orange
    ColorThemeId.teal -> R.string.settings_color_teal
    ColorThemeId.indigo -> R.string.settings_color_indigo
    ColorThemeId.amber -> R.string.settings_color_amber
    ColorThemeId.cyan -> R.string.settings_color_cyan
    ColorThemeId.slate -> R.string.settings_color_slate
    ColorThemeId.lime -> R.string.settings_color_lime
    ColorThemeId.fuchsia -> R.string.settings_color_fuchsia
    ColorThemeId.emerald -> R.string.settings_color_emerald
    ColorThemeId.pink -> R.string.settings_color_pink
    ColorThemeId.black -> R.string.settings_color_black
    ColorThemeId.aster_blue -> R.string.settings_color_aster_blue
    ColorThemeId.dynamic -> R.string.settings_theme_dynamic_title
    ColorThemeId.default, ColorThemeId.custom -> R.string.settings_color_default
}

fun settings_resolve_color_theme(key: String): ColorThemeId =
    if (key.isBlank() && dynamic_color_supported) ColorThemeId.dynamic else ColorThemeId.from_key(key)

@Composable
fun settings_theme_picker(
    theme_mode: ThemeModeChoice,
    color_theme_key: String,
    on_select_mode: (ThemeModeChoice) -> Unit,
    on_select_color_theme: (ColorThemeId) -> Unit,
) {
    val colors = AsterMaterial.colors
    val color_theme = settings_resolve_color_theme(color_theme_key)
    val is_default_colors = color_theme == ColorThemeId.default
    settings_section_label(stringResource(R.string.settings_theme_mode))
    settings_panel(
        rows = buildList<@Composable () -> Unit> {
            add {
                settings_theme_option_row(
                    title = stringResource(R.string.settings_theme_option_system),
                    subtitle = stringResource(R.string.settings_theme_system_subtitle),
                    selected = theme_mode == ThemeModeChoice.system && is_default_colors,
                    on_click = { on_select_mode(ThemeModeChoice.system) },
                )
            }
            add {
                settings_theme_option_row(
                    title = stringResource(R.string.settings_theme_light),
                    subtitle = stringResource(R.string.settings_theme_light_subtitle),
                    selected = theme_mode == ThemeModeChoice.light && is_default_colors,
                    on_click = { on_select_mode(ThemeModeChoice.light) },
                )
            }
            add {
                settings_theme_option_row(
                    title = stringResource(R.string.settings_theme_dark),
                    subtitle = stringResource(R.string.settings_theme_dark_subtitle),
                    selected = theme_mode == ThemeModeChoice.dark && is_default_colors,
                    on_click = { on_select_mode(ThemeModeChoice.dark) },
                )
            }
            add {
                settings_theme_option_row(
                    title = stringResource(R.string.settings_color_aster_blue),
                    subtitle = stringResource(R.string.settings_theme_aster_blue_subtitle),
                    selected = color_theme == ColorThemeId.aster_blue,
                    on_click = { on_select_color_theme(ColorThemeId.aster_blue) },
                )
            }
            if (dynamic_color_supported) {
                add {
                    settings_theme_option_row(
                        title = stringResource(R.string.settings_theme_dynamic_title),
                        subtitle = stringResource(R.string.settings_theme_dynamic_subtitle),
                        selected = color_theme == ColorThemeId.dynamic,
                        on_click = { on_select_color_theme(ColorThemeId.dynamic) },
                    )
                }
            }
        },
    )

    Spacer(Modifier.height(AsterSpacing.xxl))
    settings_section_label(stringResource(R.string.settings_color_theme_section))
    var colors_expanded by rememberSaveable { mutableStateOf(false) }
    val collapsed_swatches = remember { theme_preset_swatch_ids.take(theme_swatch_collapsed_count) }
    val shown_swatches = if (colors_expanded || color_theme !in collapsed_swatches) {
        theme_preset_swatch_ids
    } else {
        collapsed_swatches
    }
    settings_panel(
        rows = listOf<@Composable () -> Unit>(
            {
                Column(modifier = Modifier.padding(AsterSpacing.lg).animateContentSize()) {
                    shown_swatches.chunked(theme_swatch_columns).forEachIndexed { row_index, row ->
                        if (row_index > 0) Spacer(Modifier.height(AsterSpacing.lg))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(AsterSpacing.md),
                        ) {
                            row.forEach { id ->
                                val palette = AsterColorThemes.palette_for(id)
                                if (palette != null) {
                                    settings_theme_swatch(
                                        label = stringResource(theme_swatch_label_res(id)),
                                        palette = palette,
                                        selected = color_theme == id,
                                        on_click = { on_select_color_theme(id) },
                                        modifier = Modifier.weight(1f),
                                    )
                                } else {
                                    Spacer(Modifier.weight(1f))
                                }
                            }
                            repeat(theme_swatch_columns - row.size) { Spacer(Modifier.weight(1f)) }
                        }
                    }
                    if (shown_swatches.size < theme_preset_swatch_ids.size || colors_expanded) {
                        Spacer(Modifier.height(AsterSpacing.lg))
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(SquircleShape(AsterRadius.md))
                                .clickable { colors_expanded = !colors_expanded }
                                .padding(vertical = AsterSpacing.xs),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = stringResource(
                                    if (colors_expanded) R.string.settings_color_show_less else R.string.settings_color_show_all,
                                ),
                                color = colors.accent_blue,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Medium,
                            )
                            Spacer(Modifier.width(AsterSpacing.xs))
                            Icon(
                                imageVector = if (colors_expanded) TablerIcons.ChevronUp else TablerIcons.ChevronDown,
                                contentDescription = null,
                                tint = colors.accent_blue,
                                modifier = Modifier.size(theme_show_all_icon),
                            )
                        }
                    }
                }
            },
        ),
    )
}

@Composable
fun settings_theme_option_row(
    title: String,
    selected: Boolean,
    on_click: () -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    enabled: Boolean = true,
) {
    val colors = AsterMaterial.colors
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RectangleShape)
            .selectable(selected = selected, enabled = enabled, role = Role.RadioButton, onClick = on_click)
            .background(if (selected) colors.bg_selected else Color.Transparent)
            .heightIn(min = theme_choice_row_min_height)
            .padding(horizontal = AsterSpacing.lg, vertical = AsterSpacing.sm),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        settings_theme_choice_indicator(selected = selected, enabled = enabled)
        Spacer(Modifier.width(AsterSpacing.md))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                color = if (enabled) colors.text_primary else colors.text_tertiary,
                fontSize = 15.sp,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    color = colors.text_tertiary,
                    fontSize = 13.sp,
                    modifier = Modifier.padding(top = 2.dp),
                )
            }
        }
    }
}

@Composable
private fun settings_theme_choice_indicator(selected: Boolean, enabled: Boolean) {
    val colors = AsterMaterial.colors
    val accent = if (enabled) colors.accent_blue else colors.accent_blue.copy(alpha = 0.4f)
    val ring = if (enabled) colors.text_tertiary else colors.text_tertiary.copy(alpha = 0.4f)
    Box(
        modifier = Modifier
            .size(theme_choice_indicator_size)
            .clip(CircleShape)
            .border(theme_choice_indicator_ring, if (selected) accent else ring, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        if (selected) {
            Box(modifier = Modifier.size(theme_choice_indicator_dot).background(accent, CircleShape))
        }
    }
}

@Composable
private fun settings_theme_swatch(
    label: String,
    palette: ColorThemePalette,
    selected: Boolean,
    on_click: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = AsterMaterial.colors
    val ring = colors.accent_blue
    Column(
        modifier = modifier.selectable(selected = selected, role = Role.RadioButton, onClick = on_click),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier
                .size(theme_swatch_size)
                .border(
                    width = if (selected) theme_swatch_ring else 0.dp,
                    color = if (selected) ring else Color.Transparent,
                    shape = CircleShape,
                )
                .padding(theme_swatch_inset),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .clip(CircleShape)
                    .background(palette.bg_primary),
            ) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .background(palette.bg_secondary),
                )
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .background(palette.accent_color),
                )
            }
            if (selected) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .offset(x = theme_swatch_check_offset, y = theme_swatch_check_offset)
                        .size(theme_swatch_check_badge)
                        .background(ring, CircleShape)
                        .border(2.dp, colors.bg_card, CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = TablerIcons.Check,
                        contentDescription = null,
                        tint = colors.on_accent,
                        modifier = Modifier.size(theme_swatch_check_icon),
                    )
                }
            }
        }
        Spacer(Modifier.height(theme_swatch_label_gap))
        Text(
            text = label,
            color = if (selected) colors.text_primary else colors.text_secondary,
            fontSize = 12.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
        )
    }
}
