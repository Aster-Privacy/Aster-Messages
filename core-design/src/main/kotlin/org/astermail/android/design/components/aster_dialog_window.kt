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

package org.astermail.android.design.components

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.os.Build
import android.view.View
import android.view.Window
import android.view.WindowManager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowCompat
import org.astermail.android.design.AsterMaterial

@Immutable
data class aster_bar_appearance(val light_status: Boolean, val light_navigation: Boolean)

private fun Context.find_activity(): Activity? {
    var current: Context? = this
    while (current is ContextWrapper) {
        if (current is Activity) return current
        current = current.baseContext
    }
    return null
}

@Composable
fun remember_host_bar_appearance(): aster_bar_appearance {
    val view = LocalView.current
    val fallback = !AsterMaterial.colors.is_dark
    val window = view.context.find_activity()?.window ?: return aster_bar_appearance(fallback, fallback)
    val controller = WindowCompat.getInsetsController(window, window.decorView)
    return aster_bar_appearance(
        light_status = controller.isAppearanceLightStatusBars,
        light_navigation = controller.isAppearanceLightNavigationBars,
    )
}

fun dialog_window_of(view: View): Window? =
    (view as? DialogWindowProvider)?.window ?: (view.parent as? DialogWindowProvider)?.window

@Suppress("DEPRECATION")
fun apply_edge_to_edge_dialog_window(window: Window, appearance: aster_bar_appearance) {
    WindowCompat.setDecorFitsSystemWindows(window, false)
    window.setDimAmount(0f)
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.VANILLA_ICE_CREAM) {
        window.statusBarColor = android.graphics.Color.TRANSPARENT
        window.navigationBarColor = android.graphics.Color.TRANSPARENT
    }
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        if (window.isStatusBarContrastEnforced) window.isStatusBarContrastEnforced = false
        if (window.isNavigationBarContrastEnforced) window.isNavigationBarContrastEnforced = false
    }
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
        val attributes = window.attributes
        if (attributes.layoutInDisplayCutoutMode != WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS) {
            attributes.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
            window.attributes = attributes
        }
    } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
        val attributes = window.attributes
        if (attributes.layoutInDisplayCutoutMode != WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES) {
            attributes.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            window.attributes = attributes
        }
    }
    val controller = WindowCompat.getInsetsController(window, window.decorView)
    if (controller.isAppearanceLightStatusBars != appearance.light_status) {
        controller.isAppearanceLightStatusBars = appearance.light_status
    }
    if (controller.isAppearanceLightNavigationBars != appearance.light_navigation) {
        controller.isAppearanceLightNavigationBars = appearance.light_navigation
    }
}

fun filters_obscured_touches(sdk: Int): Boolean = sdk < Build.VERSION_CODES.S

fun filter_window_touches(window: Window, sdk: Int = Build.VERSION.SDK_INT) {
    if (filters_obscured_touches(sdk)) window.decorView.filterTouchesWhenObscured = true
}

@Composable
fun AsterDialogTouchFilter() {
    val view = LocalView.current
    SideEffect { dialog_window_of(view)?.let { filter_window_touches(it) } }
}

@Composable
fun AsterEdgeToEdgeDialogWindow(appearance: aster_bar_appearance) {
    val view = LocalView.current
    SideEffect {
        val window = dialog_window_of(view) ?: return@SideEffect
        apply_edge_to_edge_dialog_window(window, appearance)
        filter_window_touches(window)
    }
}
