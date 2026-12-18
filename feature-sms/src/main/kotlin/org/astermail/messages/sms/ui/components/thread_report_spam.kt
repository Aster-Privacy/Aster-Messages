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
import android.telephony.TelephonyManager
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.toggleable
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
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import compose.icons.TablerIcons
import compose.icons.tablericons.Square
import compose.icons.tablericons.SquareCheck
import java.util.Locale
import org.astermail.android.design.AsterMaterial
import org.astermail.android.design.AsterSpacing
import org.astermail.android.design.AsterSpring
import org.astermail.android.design.aster_reduce_motion
import org.astermail.android.design.components.AsterAlertDialog
import org.astermail.android.design.components.DialogConfirmStyle
import org.astermail.messages.sms.R

private val carrier_report_countries = setOf("US", "CA")

fun carrier_spam_reporting_available(context: Context): Boolean {
    val telephony = context.getSystemService(Context.TELEPHONY_SERVICE) as? TelephonyManager ?: return false
    val iso = try {
        telephony.simCountryIso.orEmpty()
    } catch (e: SecurityException) {
        ""
    }
    return iso.uppercase(Locale.ROOT) in carrier_report_countries
}

@Composable
fun thread_report_spam_dialog(
    on_dismiss: () -> Unit,
    on_confirm: (send_to_carrier: Boolean) -> Unit,
) {
    val context = LocalContext.current
    val resources = LocalResources.current
    val carrier_available = remember(context) { carrier_spam_reporting_available(context) }
    var send_to_carrier by rememberSaveable { mutableStateOf(false) }
    AsterAlertDialog(
        on_dismiss = on_dismiss,
        title = resources.getString(R.string.report_spam_title),
        message = resources.getString(R.string.report_spam_body),
        confirm_label = resources.getString(R.string.wire_report_spam_action),
        cancel_label = resources.getString(R.string.action_cancel),
        confirm_style = DialogConfirmStyle.destructive,
        on_confirm = { on_confirm(carrier_available && send_to_carrier) },
        extra_content = if (carrier_available) {
            { carrier_report_toggle(checked = send_to_carrier, on_change = { send_to_carrier = it }) }
        } else {
            null
        },
    )
}

@Composable
private fun carrier_report_toggle(checked: Boolean, on_change: (Boolean) -> Unit) {
    val colors = AsterMaterial.colors
    val resources = LocalResources.current
    val reduce_motion = aster_reduce_motion()
    val check_alpha by animateFloatAsState(
        targetValue = if (checked) 1f else 0f,
        animationSpec = if (reduce_motion) snap() else AsterSpring.effects_fast(),
        label = "carrier_check",
    )
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .toggleable(value = checked, role = Role.Checkbox, onValueChange = on_change)
            .padding(vertical = AsterSpacing.xs),
        verticalAlignment = Alignment.Top,
    ) {
        androidx.compose.foundation.layout.Box(modifier = Modifier.padding(top = 1.dp).size(22.dp)) {
            Icon(
                imageVector = TablerIcons.Square,
                contentDescription = null,
                tint = colors.text_tertiary,
                modifier = Modifier.size(22.dp).graphicsLayer { alpha = 1f - check_alpha },
            )
            Icon(
                imageVector = TablerIcons.SquareCheck,
                contentDescription = null,
                tint = colors.accent_blue,
                modifier = Modifier.size(22.dp).graphicsLayer { alpha = check_alpha },
            )
        }
        Spacer(Modifier.width(AsterSpacing.md))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = resources.getString(R.string.report_spam_carrier),
                color = colors.text_primary,
                fontSize = 15.sp,
                lineHeight = 20.sp,
            )
            Text(
                text = resources.getString(R.string.report_spam_carrier_body),
                color = colors.text_tertiary,
                fontSize = 13.sp,
                lineHeight = 18.sp,
            )
        }
    }
}
