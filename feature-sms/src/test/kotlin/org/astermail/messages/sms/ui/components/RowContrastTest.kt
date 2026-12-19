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

import androidx.compose.ui.graphics.Color
import org.astermail.android.design.contrast_ratio
import org.junit.Assert.assertTrue
import org.junit.Test

class RowContrastTest {
    @Test
    fun spam_label_is_readable_on_the_light_card() {
        val card = Color(0xFFF5F5F5)
        val label = row_label_color(Color(0xFFEF4444), card)
        assertTrue(contrast_ratio(label, card) >= 4.5)
    }

    @Test
    fun spam_label_keeps_a_readable_tone_on_the_dark_card() {
        val card = Color(0xFF1C1C1F)
        val tone = Color(0xFFF87171)
        assertTrue(contrast_ratio(row_label_color(tone, card), card) >= 4.5)
    }

    @Test
    fun every_avatar_initial_is_readable() {
        val pairs = (0 until 500).map { avatar_colors_for("seed_$it") }.distinct()
        assertTrue(pairs.size > 1)
        pairs.forEach { assertTrue(contrast_ratio(it.foreground, it.background) >= 4.5) }
    }
}
