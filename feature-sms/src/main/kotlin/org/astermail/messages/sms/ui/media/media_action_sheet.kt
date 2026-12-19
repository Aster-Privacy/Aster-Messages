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

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.snap
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import compose.icons.TablerIcons
import compose.icons.tablericons.InfoCircle
import org.astermail.android.design.AsterShapes
import org.astermail.android.design.AsterSpring
import org.astermail.android.design.aster_elevation
import org.astermail.android.design.aster_shadow
import org.astermail.messages.sms.R
import org.astermail.messages.sms.ui.components.thread_font_family

private val sheet_tone = Color(0xFF1C1C1E)
private val sheet_divider = Color(0xFF2C2C2E)
private val sheet_primary = Color.White
private val sheet_secondary = Color(0xFF9A9AA0)
private val sheet_row_height = 44.dp
private val sheet_inset = 4.dp
private val sheet_max_width = 560.dp

@Immutable
class media_action(val key: String, val icon: ImageVector, val label: String, val on_click: () -> Unit)

@Composable
fun BoxScope.media_action_sheet(
    visible: Boolean,
    reduce_motion: Boolean,
    actions: List<media_action>,
    info_key: Any?,
    load_info: suspend () -> List<Pair<String, String>>,
    on_close: () -> Unit,
) {
    val resources = LocalResources.current
    val screen_height = LocalConfiguration.current.screenHeightDp.dp
    var info_open by remember(info_key) { mutableStateOf(false) }
    var info_rows by remember(info_key) { mutableStateOf<List<Pair<String, String>>?>(null) }
    LaunchedEffect(visible) { if (!visible) info_open = false }
    LaunchedEffect(info_open, info_key) { if (info_open && info_rows == null) info_rows = load_info() }
    AnimatedVisibility(
        visible = visible,
        enter = if (reduce_motion) fadeIn(snap()) else fadeIn(AsterSpring.effects()),
        exit = if (reduce_motion) fadeOut(snap()) else fadeOut(AsterSpring.fast_effects()),
        modifier = Modifier.matchParentSize(),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    role = Role.Button,
                    onClickLabel = resources.getString(R.string.media_sheet_close),
                    onClick = on_close,
                ),
        )
    }
    AnimatedVisibility(
        visible = visible,
        enter = if (reduce_motion) fadeIn(snap()) else slideInVertically(AsterSpring.spatial()) { it / 2 } + fadeIn(AsterSpring.effects()),
        exit = if (reduce_motion) fadeOut(snap()) else slideOutVertically(AsterSpring.fast_spatial()) { it / 2 } + fadeOut(AsterSpring.fast_effects()),
        modifier = Modifier.align(Alignment.BottomCenter),
    ) {
        Column(
            modifier = Modifier
                .navigationBarsPadding()
                .padding(horizontal = 12.dp, vertical = 12.dp)
                .widthIn(max = sheet_max_width)
                .fillMaxWidth()
                .heightIn(max = screen_height * 0.8f)
                .aster_shadow(aster_elevation.overlay, AsterShapes.island)
                .clip(AsterShapes.island)
                .background(sheet_tone)
                .border(0.5.dp, sheet_divider, AsterShapes.island)
                .verticalScroll(rememberScrollState())
                .padding(vertical = sheet_inset),
        ) {
            actions.forEach { action ->
                sheet_row(action.icon, action.label) { action.on_click() }
            }
            if (actions.isNotEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = sheet_inset)
                        .height(0.5.dp)
                        .background(sheet_divider),
                )
            }
            sheet_row(TablerIcons.InfoCircle, resources.getString(R.string.media_action_info)) { info_open = !info_open }
            AnimatedVisibility(
                visible = info_open,
                enter = if (reduce_motion) fadeIn(snap()) else expandVertically(AsterSpring.spatial()) + fadeIn(AsterSpring.effects()),
                exit = if (reduce_motion) fadeOut(snap()) else shrinkVertically(AsterSpring.fast_spatial()) + fadeOut(AsterSpring.fast_effects()),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 42.dp, end = 12.dp, bottom = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    info_rows.orEmpty().forEach { (label, value) ->
                        Column(modifier = Modifier.semantics(mergeDescendants = true) { }) {
                            Text(
                                text = label,
                                color = sheet_secondary,
                                fontSize = 12.sp,
                                lineHeight = 16.sp,
                                fontFamily = thread_font_family,
                                fontWeight = FontWeight.Medium,
                            )
                            Text(
                                text = value,
                                color = sheet_primary,
                                fontSize = 15.sp,
                                lineHeight = 20.sp,
                                fontFamily = thread_font_family,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun sheet_row(icon: ImageVector, label: String, on_click: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = sheet_row_height)
            .clickable(role = Role.Button, onClick = on_click)
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(imageVector = icon, contentDescription = null, tint = sheet_secondary, modifier = Modifier.size(18.dp))
        Text(
            text = label,
            color = sheet_primary,
            fontSize = 15.sp,
            lineHeight = 20.sp,
            fontFamily = thread_font_family,
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
fun media_bar_button(icon: ImageVector, label: String, modifier: Modifier = Modifier, on_click: () -> Unit) {
    Box(
        modifier = modifier
            .size(48.dp)
            .clip(RoundedCornerShape(24.dp))
            .clickable(role = Role.Button, onClick = on_click)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        Icon(imageVector = icon, contentDescription = null, tint = sheet_primary, modifier = Modifier.size(24.dp))
    }
}
