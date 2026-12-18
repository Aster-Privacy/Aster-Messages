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

import android.content.ActivityNotFoundException
import org.astermail.android.design.components.app_toast
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.SystemClock
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import compose.icons.TablerIcons
import compose.icons.tablericons.BrandDiscord
import compose.icons.tablericons.ChevronDown
import compose.icons.tablericons.Mail
import org.astermail.android.design.AsterMaterial
import org.astermail.android.design.AsterSpacing
import org.astermail.android.design.AsterSpring
import org.astermail.android.design.aster_reduce_motion
import org.astermail.android.design.components.AsterBottomSheet
import org.astermail.android.design.components.AsterSheetRow
import org.astermail.messages.sms.R
import org.astermail.android.design.hairline

private const val support_address = "support@astermail.org"
private const val community_url = "https://discord.gg/R4XqRUfgWZ"
private const val help_launch_debounce_ms = 800L
private const val help_max_sheet_fraction = 0.8f

private class help_topic(val question: Int, val answer: Int)

private val help_topics = listOf(
    help_topic(R.string.help_topic_not_sent, R.string.help_topic_not_sent_body),
    help_topic(R.string.help_topic_attach, R.string.help_topic_attach_body),
    help_topic(R.string.help_topic_block, R.string.help_topic_block_body),
    help_topic(R.string.help_topic_spam, R.string.help_topic_spam_body),
    help_topic(R.string.help_topic_privacy, R.string.help_topic_privacy_body),
)

@Composable
fun thread_help_sheet(on_dismiss: () -> Unit) {
    val context = LocalContext.current
    val resources = LocalResources.current
    val colors = AsterMaterial.colors
    var expanded by rememberSaveable { mutableIntStateOf(-1) }
    var last_launch by remember { mutableLongStateOf(0L) }
    val max_height = (LocalConfiguration.current.screenHeightDp * help_max_sheet_fraction).dp
    val launch_once: (() -> Unit) -> Unit = { block ->
        val now = SystemClock.elapsedRealtime()
        if (now - last_launch >= help_launch_debounce_ms) {
            last_launch = now
            block()
        }
    }
    AsterBottomSheet(on_dismiss = on_dismiss, title = resources.getString(R.string.thread_help)) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = max_height)
                .verticalScroll(rememberScrollState()),
        ) {
            help_topics.forEachIndexed { index, topic ->
                help_topic_row(
                    question = resources.getString(topic.question),
                    answer = resources.getString(topic.answer),
                    expanded = expanded == index,
                    on_toggle = { expanded = if (expanded == index) -1 else index },
                )
            }
            Spacer(Modifier.height(AsterSpacing.sm))
            Box(
                modifier = Modifier
                    .padding(horizontal = AsterSpacing.xxl)
                    .fillMaxWidth()
                    .height(1.dp)
                    .background(colors.hairline),
            )
            Spacer(Modifier.height(AsterSpacing.sm))
            AsterSheetRow(
                label = resources.getString(R.string.help_contact_support),
                subtitle = support_address,
                icon = TablerIcons.Mail,
                on_click = { launch_once { open_support_email(context, resources.getString(R.string.help_email_subject)) } },
            )
            AsterSheetRow(
                label = resources.getString(R.string.help_join_community),
                subtitle = resources.getString(R.string.help_join_community_body),
                icon = TablerIcons.BrandDiscord,
                on_click = { launch_once { open_community(context) } },
            )
        }
    }
}

@Composable
private fun help_topic_row(question: String, answer: String, expanded: Boolean, on_toggle: () -> Unit) {
    val colors = AsterMaterial.colors
    val resources = LocalResources.current
    val reduce_motion = aster_reduce_motion()
    val rotation by animateFloatAsState(
        targetValue = if (expanded) 180f else 0f,
        animationSpec = if (reduce_motion) snap() else AsterSpring.spatial_default(),
        label = "help_chevron",
    )
    val state_label = resources.getString(if (expanded) R.string.help_topic_expanded else R.string.help_topic_collapsed)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(role = Role.Button, onClick = on_toggle)
            .semantics { stateDescription = state_label }
            .padding(horizontal = AsterSpacing.xxl),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = question,
                color = colors.text_primary,
                fontSize = 16.sp,
                lineHeight = 22.sp,
                modifier = Modifier.weight(1f).padding(vertical = AsterSpacing.sm),
            )
            Spacer(Modifier.width(AsterSpacing.md))
            Icon(
                imageVector = TablerIcons.ChevronDown,
                contentDescription = null,
                tint = colors.text_tertiary,
                modifier = Modifier.size(20.dp).graphicsLayer { rotationZ = rotation },
            )
        }
        AnimatedVisibility(
            visible = expanded,
            enter = if (reduce_motion) fadeIn(snap()) else fadeIn(AsterSpring.effects_default()) + expandVertically(AsterSpring.spatial_default()),
            exit = if (reduce_motion) fadeOut(snap()) else fadeOut(AsterSpring.effects_fast()) + shrinkVertically(AsterSpring.spatial_default()),
        ) {
            Text(
                text = answer,
                color = colors.text_secondary,
                fontSize = 14.sp,
                lineHeight = 20.sp,
                modifier = Modifier.padding(end = AsterSpacing.xxl, bottom = AsterSpacing.md),
            )
        }
    }
}

private fun open_support_email(context: Context, subject: String) {
    val intent = Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:$support_address")).apply {
        putExtra(Intent.EXTRA_EMAIL, arrayOf(support_address))
        putExtra(Intent.EXTRA_SUBJECT, subject)
    }
    try {
        context.startActivity(intent)
    } catch (e: ActivityNotFoundException) {
        app_toast.show(context, context.getString(R.string.help_no_email_app, support_address), long = true)
    } catch (e: SecurityException) {
        app_toast.show(context, context.getString(R.string.help_no_email_app, support_address), long = true)
    }
}

private fun open_community(context: Context) {
    try {
        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(community_url)))
    } catch (e: ActivityNotFoundException) {
        app_toast.show(context, context.getString(R.string.help_no_community_app))
    } catch (e: SecurityException) {
        app_toast.show(context, context.getString(R.string.help_no_community_app))
    }
}
