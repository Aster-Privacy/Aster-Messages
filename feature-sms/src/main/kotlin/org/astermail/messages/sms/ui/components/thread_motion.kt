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

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.TweenSpec
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.FiniteAnimationSpec

object thread_motion {
    const val enter_ms = 180
    const val exit_ms = 130
    const val swap_ms = 150
    const val size_ms = 180
    val emphasized_decelerate = CubicBezierEasing(0.05f, 0.7f, 0.1f, 1f)
    val emphasized_accelerate = CubicBezierEasing(0.3f, 0f, 0.8f, 0.15f)
    val standard = CubicBezierEasing(0.2f, 0f, 0f, 1f)

    fun <T> enter(): TweenSpec<T> = tween(enter_ms, easing = emphasized_decelerate)
    fun <T> exit(): TweenSpec<T> = tween(exit_ms, easing = emphasized_accelerate)
    fun <T> swap(): TweenSpec<T> = tween(swap_ms, easing = emphasized_decelerate)
    fun <T> size(): TweenSpec<T> = tween(size_ms, easing = standard)

    fun <T> enter(reduce: Boolean): FiniteAnimationSpec<T> = if (reduce) snap() else enter()
    fun <T> exit(reduce: Boolean): FiniteAnimationSpec<T> = if (reduce) snap() else exit()
    fun <T> swap(reduce: Boolean): FiniteAnimationSpec<T> = if (reduce) snap() else swap()
    fun <T> size(reduce: Boolean): FiniteAnimationSpec<T> = if (reduce) snap() else size()
}
