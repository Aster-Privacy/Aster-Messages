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

package org.astermail.messages.sms.ui.motion

import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.ui.unit.IntOffset

private const val axis_fraction = 0.18f
private const val fade_out_ms = 120
private const val fade_in_ms = 180
private const val reduced_fade_ms = 150
private const val axis_enter_ms = 200
private const val axis_exit_ms = 150

private fun axis_enter_spec() = tween<IntOffset>(axis_enter_ms, easing = LinearOutSlowInEasing)

private fun axis_exit_spec() = tween<IntOffset>(axis_exit_ms, easing = FastOutSlowInEasing)

private fun axis_offset(width: Int, forward: Boolean, rtl: Boolean): Int {
    val shift = (width * axis_fraction).toInt()
    return if (forward != rtl) shift else -shift
}

private fun axis_fade_in(): EnterTransition =
    fadeIn(tween(fade_in_ms, easing = LinearOutSlowInEasing))

private fun axis_fade_out(): ExitTransition =
    fadeOut(tween(fade_out_ms, easing = FastOutLinearInEasing))

private fun hold_opaque_enter(duration_ms: Int): EnterTransition =
    fadeIn(tween(duration_ms), initialAlpha = 1f)

private fun hold_opaque_exit(duration_ms: Int): ExitTransition =
    fadeOut(tween(duration_ms), targetAlpha = 1f)

fun aster_nav_enter(reduce_motion: Boolean, rtl: Boolean = false): EnterTransition =
    if (reduce_motion) {
        fadeIn(tween(reduced_fade_ms))
    } else {
        slideInHorizontally(axis_enter_spec()) { axis_offset(it, forward = true, rtl = rtl) } + axis_fade_in()
    }

fun aster_nav_exit(reduce_motion: Boolean, rtl: Boolean = false): ExitTransition =
    if (reduce_motion) {
        hold_opaque_exit(reduced_fade_ms)
    } else {
        slideOutHorizontally(axis_exit_spec()) { axis_offset(it, forward = false, rtl = rtl) }
    }

fun aster_nav_pop_enter(reduce_motion: Boolean, rtl: Boolean = false): EnterTransition =
    if (reduce_motion) {
        hold_opaque_enter(reduced_fade_ms)
    } else {
        slideInHorizontally(axis_enter_spec()) { axis_offset(it, forward = false, rtl = rtl) }
    }

fun aster_nav_pop_exit(reduce_motion: Boolean, rtl: Boolean = false): ExitTransition =
    if (reduce_motion) {
        fadeOut(tween(reduced_fade_ms))
    } else {
        slideOutHorizontally(axis_exit_spec()) { axis_offset(it, forward = true, rtl = rtl) } + axis_fade_out()
    }
