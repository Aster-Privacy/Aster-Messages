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

package org.astermail.messages.sms.send

import android.content.Context
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.astermail.android.design.AsterSpacing
import org.astermail.android.design.AsterSpring
import org.astermail.android.design.aster_reduce_motion
import org.astermail.android.design.components.AsterBottomSheet
import org.astermail.android.design.local_aster_colors
import org.astermail.messages.sms.R
import java.util.Locale
import kotlin.math.ln

object LocationText {
    fun accuracy(context: Context, fix: LocationFix): String {
        val meters = fix.accuracy_rounded_m ?: return context.getString(R.string.send_location_accuracy_unknown)
        return context.resources.getQuantityString(R.plurals.send_location_accuracy, meters, meters)
    }

    fun coordinates(fix: LocationFix): String =
        String.format(Locale.getDefault(), "%.5f, %.5f", fix.latitude, fix.longitude)

    fun failure(context: Context, result: LocationResult): String = when (result) {
        LocationResult.PermissionDenied -> context.getString(R.string.send_location_permission)
        LocationResult.ProvidersDisabled -> context.getString(R.string.send_location_disabled)
        LocationResult.TimedOut -> context.getString(R.string.send_location_timeout)
        is LocationResult.Fixed -> ""
    }

    fun radius_fraction(accuracy_m: Float?): Float {
        val meters = accuracy_m ?: return 1f
        val scaled = ln(meters.coerceIn(1f, 5000f).toDouble()) / ln(5000.0)
        return (0.18f + 0.82f * scaled.toFloat()).coerceIn(0.18f, 1f)
    }
}

@Composable
fun LocationShareSheet(
    on_send: (LocationFix) -> Unit,
    on_dismiss: () -> Unit,
) {
    val context = LocalContext.current
    val resources = LocalResources.current
    val colors = local_aster_colors.current
    val reduce_motion = aster_reduce_motion()
    var attempt by remember { mutableIntStateOf(0) }
    var result by remember { mutableStateOf<LocationResult?>(null) }
    var sent by remember { mutableStateOf(false) }
    LaunchedEffect(attempt) {
        result = null
        result = LocationShare.current_fix(context)
    }
    AsterBottomSheet(on_dismiss = on_dismiss, title = resources.getString(R.string.send_location_title)) {
        AnimatedContent(
            targetState = result,
            transitionSpec = {
                if (reduce_motion) {
                    fadeIn(snap()) togetherWith fadeOut(snap())
                } else {
                    fadeIn(AsterSpring.effects_default()) togetherWith fadeOut(AsterSpring.effects_fast())
                }
            },
            label = "location_state",
        ) { state ->
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = AsterSpacing.xxl, vertical = AsterSpacing.md)
                    .semantics { liveRegion = LiveRegionMode.Polite },
            ) {
                when (state) {
                    null -> {
                        CircularProgressIndicator(color = colors.accent_blue, modifier = Modifier.size(32.dp))
                        Text(
                            text = resources.getString(R.string.send_location_locating),
                            color = colors.text_secondary,
                            fontSize = 15.sp,
                            modifier = Modifier.padding(top = AsterSpacing.md),
                        )
                    }
                    is LocationResult.Fixed -> {
                        accuracy_circle(state.fix.accuracy_m, reduce_motion)
                        Text(
                            text = LocationText.accuracy(context, state.fix),
                            color = colors.text_primary,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier.padding(top = AsterSpacing.md),
                        )
                        Text(
                            text = LocationText.coordinates(state.fix),
                            color = colors.text_tertiary,
                            fontSize = 13.sp,
                            modifier = Modifier.padding(top = 2.dp),
                        )
                        if (!state.fix.precise) {
                            Text(
                                text = resources.getString(R.string.send_location_approximate),
                                color = colors.warning,
                                fontSize = 13.sp,
                                modifier = Modifier.padding(top = AsterSpacing.sm),
                            )
                        }
                    }
                    else -> Text(
                        text = LocationText.failure(context, state),
                        color = colors.text_secondary,
                        fontSize = 15.sp,
                    )
                }
            }
        }
        Row(
            horizontalArrangement = Arrangement.End,
            modifier = Modifier.fillMaxWidth().padding(horizontal = AsterSpacing.lg, vertical = AsterSpacing.sm),
        ) {
            val current = result
            if (current != null) {
                TextButton(onClick = { attempt++ }, modifier = Modifier.heightIn(min = 48.dp)) {
                    Text(resources.getString(R.string.send_location_refresh))
                }
            }
            TextButton(
                enabled = current is LocationResult.Fixed && !sent,
                onClick = {
                    val fixed = current as? LocationResult.Fixed ?: return@TextButton
                    if (sent) return@TextButton
                    sent = true
                    on_send(fixed.fix)
                },
                modifier = Modifier.heightIn(min = 48.dp),
            ) {
                Text(resources.getString(R.string.send_location_send))
            }
        }
    }
}

@Composable
private fun accuracy_circle(accuracy_m: Float?, reduce_motion: Boolean) {
    val colors = local_aster_colors.current
    val target = LocationText.radius_fraction(accuracy_m)
    val fraction by animateFloatAsState(
        targetValue = target,
        animationSpec = if (reduce_motion) snap() else AsterSpring.spatial_default(),
        label = "accuracy_radius",
    )
    Box(contentAlignment = Alignment.Center, modifier = Modifier.size(128.dp)) {
        Canvas(modifier = Modifier.size(128.dp)) {
            val center = Offset(size.width / 2f, size.height / 2f)
            val radius = size.minDimension / 2f * fraction
            drawCircle(color = colors.accent_blue.copy(alpha = 0.16f), radius = radius, center = center)
            drawCircle(color = colors.accent_blue.copy(alpha = 0.5f), radius = radius, center = center, style = Stroke(width = 1.5.dp.toPx()))
            drawCircle(color = colors.bg_primary, radius = 9.dp.toPx(), center = center)
            drawCircle(color = colors.accent_blue, radius = 6.dp.toPx(), center = center)
        }
    }
}
