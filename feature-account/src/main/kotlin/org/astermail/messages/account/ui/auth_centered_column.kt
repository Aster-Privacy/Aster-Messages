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

package org.astermail.messages.account.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.astermail.android.design.AsterMaterial
import org.astermail.android.design.AsterSpacing
import org.astermail.messages.sms.R as SmsR

internal val auth_logo_height: Dp = 40.dp

@Composable
internal fun auth_centered_column(
    modifier: Modifier = Modifier,
    horizontal_padding: Dp = AsterSpacing.xxl,
    vertical_padding: Dp = AsterSpacing.xl,
    scroll_state: ScrollState = rememberScrollState(),
    horizontal_alignment: Alignment.Horizontal = Alignment.CenterHorizontally,
    vertical_arrangement: Arrangement.Vertical = Arrangement.Center,
    content: @Composable ColumnScope.() -> Unit,
) {
    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val viewport_height = maxHeight
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(scroll_state)
                .heightIn(min = viewport_height)
                .padding(horizontal = horizontal_padding, vertical = vertical_padding),
            horizontalAlignment = horizontal_alignment,
            verticalArrangement = vertical_arrangement,
            content = content,
        )
    }
}

@Composable
internal fun auth_title(
    title: String,
    subtitle: String? = null,
    subtitle_is_error: Boolean = false,
    show_wordmark: Boolean = true,
) {
    val colors = AsterMaterial.colors
    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        if (show_wordmark) {
            Image(
                painter = painterResource(SmsR.drawable.aster_wordmark),
                contentDescription = null,
                modifier = Modifier.height(auth_logo_height),
            )
            Spacer(Modifier.height(AsterSpacing.xxxl))
        }
        Text(
            text = title,
            color = colors.text_primary,
            fontSize = 24.sp,
            lineHeight = 30.sp,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = (-0.3).sp,
            textAlign = TextAlign.Center,
            modifier = Modifier
                .fillMaxWidth()
                .semantics { heading() },
        )
        if (!subtitle.isNullOrBlank()) {
            Spacer(Modifier.height(AsterSpacing.sm))
            Text(
                text = subtitle,
                color = if (subtitle_is_error) colors.danger else colors.text_secondary,
                fontSize = 15.sp,
                lineHeight = 21.sp,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        Spacer(Modifier.height(AsterSpacing.xl))
    }
}

@Composable
internal fun auth_text_link(
    label: String,
    on_click: () -> Unit,
    enabled: Boolean = true,
) {
    Text(
        text = label,
        color = AsterMaterial.colors.text_secondary,
        fontSize = 14.sp,
        fontWeight = FontWeight.Medium,
        textAlign = TextAlign.Center,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = enabled, role = Role.Button, onClick = on_click)
            .padding(vertical = AsterSpacing.md),
    )
}
