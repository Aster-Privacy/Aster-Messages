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

import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import compose.icons.TablerIcons
import compose.icons.tablericons.CalendarTime
import compose.icons.tablericons.Camera
import compose.icons.tablericons.File
import compose.icons.tablericons.MapPin
import compose.icons.tablericons.Microphone
import compose.icons.tablericons.Photo
import compose.icons.tablericons.User
import org.astermail.android.design.AsterMaterial
import org.astermail.android.design.AsterRadius
import org.astermail.android.design.SquircleShape
import org.astermail.android.design.components.AsterBottomSheet
import org.astermail.messages.sms.R

enum class attachment_kind { gallery, camera, files, contact, location, voice, schedule }

private val attachment_row_shape = SquircleShape(AsterRadius.md)
private val attachment_row_height = 52.dp
private val attachment_icon_size = 22.dp
private val attachment_icon_gap = 16.dp

private data class attachment_option(val kind: attachment_kind, val icon: ImageVector, val label: Int)

@Composable
fun attachment_sheet(
    on_dismiss: () -> Unit,
    on_pick: (attachment_kind) -> Unit,
    show_schedule: Boolean = true,
) {
    val options = remember(show_schedule) {
        buildList {
            add(attachment_option(attachment_kind.gallery, TablerIcons.Photo, R.string.ui_attach_gallery))
            add(attachment_option(attachment_kind.camera, TablerIcons.Camera, R.string.ui_attach_camera))
            add(attachment_option(attachment_kind.files, TablerIcons.File, R.string.ui_attach_files))
            add(attachment_option(attachment_kind.voice, TablerIcons.Microphone, R.string.wire_attach_voice))
            add(attachment_option(attachment_kind.location, TablerIcons.MapPin, R.string.ui_attach_location))
            add(attachment_option(attachment_kind.contact, TablerIcons.User, R.string.ui_attach_contact))
            if (show_schedule) add(attachment_option(attachment_kind.schedule, TablerIcons.CalendarTime, R.string.ui_attach_schedule))
        }
    }
    AsterBottomSheet(on_dismiss = on_dismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 8.dp, end = 8.dp, top = 4.dp, bottom = 12.dp),
        ) {
            options.forEach { option ->
                attachment_row(option = option, on_click = { on_pick(option.kind) })
            }
        }
    }
}

@Composable
private fun attachment_row(
    option: attachment_option,
    on_click: () -> Unit,
) {
    val colors = AsterMaterial.colors
    val interaction = remember { MutableInteractionSource() }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(attachment_row_shape)
            .clickable(
                interactionSource = interaction,
                indication = ripple(bounded = true, color = colors.text_secondary),
                role = Role.Button,
                onClick = on_click,
            )
            .heightIn(min = attachment_row_height)
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = option.icon,
            contentDescription = null,
            tint = colors.text_secondary,
            modifier = Modifier.size(attachment_icon_size),
        )
        Spacer(Modifier.width(attachment_icon_gap))
        Text(
            text = stringResource(option.label),
            color = colors.text_primary,
            fontSize = 16.sp,
            lineHeight = 22.sp,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .weight(1f)
                .padding(vertical = 6.dp),
        )
    }
}
