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

import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import compose.icons.TablerIcons
import compose.icons.tablericons.Logout
import compose.icons.tablericons.Plus
import compose.icons.tablericons.Power
import compose.icons.tablericons.X
import kotlinx.coroutines.launch
import org.astermail.android.design.AsterMaterial
import org.astermail.android.design.AsterRadius
import org.astermail.android.design.aster_sheet_container_color
import org.astermail.android.design.components.AsterAlertDialog
import org.astermail.android.design.components.AsterBottomSheet
import org.astermail.android.design.components.AsterPlanTag
import org.astermail.android.design.components.DialogConfirmStyle
import org.astermail.android.design.components.aster_plan_kind
import org.astermail.android.design.components.aster_plan_kind_of
import org.astermail.android.design.components.remember_press_scale
import org.astermail.messages.account.AccountProfile
import org.astermail.messages.account.AccountRepository
import org.astermail.messages.account.AccountState
import org.astermail.messages.account.R
import org.astermail.messages.account.StoredAccount
import java.util.Calendar

private val header_avatar_size = 34.dp
private val header_ringed_avatar_size = 28.dp
private const val header_pressed_scale = 0.92f
private const val tile_pressed_scale = 0.98f
private val switcher_gap = 8.dp
private val switcher_card_shape = RoundedCornerShape(AsterRadius.island)
private val switcher_pill_shape = RoundedCornerShape(999.dp)
private val switcher_profile_avatar = 48.dp
private val switcher_row_avatar = 32.dp
private val switcher_row_height = 60.dp
private val switcher_tile_height = 56.dp
private val switcher_tile_padding = 14.dp
private val switcher_icon_box = 30.dp
private val switcher_icon_size = 20.dp
private val switcher_power_tile_width = 54.dp
private val switcher_remove_touch = 40.dp

private sealed interface switcher_dialog {
    data object add : switcher_dialog
    data object limit : switcher_dialog
    data object sign_out : switcher_dialog
    data object sign_out_all : switcher_dialog
    data class remove(val account: StoredAccount) : switcher_dialog
}

@Composable
fun account_plan_label(plan_code: String?): String? = when (aster_plan_kind_of(plan_code)) {
    aster_plan_kind.star -> stringResource(R.string.account_plan_star)
    aster_plan_kind.nova -> stringResource(R.string.account_plan_nova)
    aster_plan_kind.supernova -> stringResource(R.string.account_plan_supernova)
    null -> null
}

@Composable
fun AccountHeaderAvatar(
    repo: AccountRepository,
    on_open_settings: () -> Unit,
    on_add_account: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val state by repo.state.collectAsStateWithLifecycle()
    val account = state as? AccountState.signed_in ?: return
    val snapshot by repo.snapshot.collectAsStateWithLifecycle()
    var open by remember { mutableStateOf(false) }
    val interaction = remember { MutableInteractionSource() }
    val press_scale = remember_press_scale(interaction, header_pressed_scale)
    val ringed = snapshot.loaded && snapshot.is_paid
    val label = stringResource(R.string.account_switcher_open)
    Box(
        modifier = modifier
            .graphicsLayer {
                scaleX = press_scale.value
                scaleY = press_scale.value
            }
            .clip(CircleShape)
            .clickable(
                interactionSource = interaction,
                indication = null,
                role = Role.Button,
                onClick = { open = true },
            )
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        val avatar_size = if (ringed) header_ringed_avatar_size else header_avatar_size
        plan_ring(size = avatar_size, enabled = ringed) {
            AccountProfileAvatar(
                profile = snapshot.profile,
                email = account.email_display,
                size = avatar_size,
                loading = !snapshot.loaded,
            )
        }
    }
    if (open) {
        account_switcher_sheet(
            repo = repo,
            account = account,
            on_dismiss = { open = false },
            on_open_settings = {
                open = false
                on_open_settings()
            },
            on_add_account = {
                open = false
                on_add_account()
            },
        )
    }
}

@Composable
private fun account_switcher_sheet(
    repo: AccountRepository,
    account: AccountState.signed_in,
    on_dismiss: () -> Unit,
    on_open_settings: () -> Unit,
    on_add_account: () -> Unit,
) {
    val colors = AsterMaterial.colors
    val scope = rememberCoroutineScope()
    val snapshot by repo.snapshot.collectAsStateWithLifecycle()
    val card = lerp(aster_sheet_container_color(colors), colors.text_primary, 0.07f)
    var dialog by remember { mutableStateOf<switcher_dialog?>(null) }
    var busy by remember { mutableStateOf(false) }
    val others = snapshot.others
    val account_count = others.size + 1

    fun run(action: suspend () -> Unit, close_sheet: Boolean) {
        if (busy) return
        busy = true
        scope.launch {
            try {
                action()
            } finally {
                busy = false
                dialog = null
                if (close_sheet) on_dismiss()
            }
        }
    }

    AsterBottomSheet(on_dismiss = { if (!busy) on_dismiss() }) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = switcher_gap),
            verticalArrangement = Arrangement.spacedBy(switcher_gap),
        ) {
            profile_card(
                profile = snapshot.profile,
                email = account.email_display,
                plan_code = snapshot.plan_code,
                is_paid = snapshot.is_paid,
                loading = !snapshot.loaded,
                card = card,
                on_open_settings = on_open_settings,
            )
            others.forEach { other ->
                other_account_row(
                    account = other,
                    card = card,
                    enabled = !busy,
                    on_switch = { run({ repo.switch_account(other.id) }, close_sheet = true) },
                    on_remove = { dialog = switcher_dialog.remove(other) },
                )
            }
            switcher_tile(
                label = stringResource(R.string.account_switcher_add),
                icon = TablerIcons.Plus,
                card = card,
                enabled = !busy,
                meta = stringResource(R.string.account_switcher_count, account_count, AccountRepository.max_accounts),
                on_click = {
                    dialog = if (account_count >= AccountRepository.max_accounts) switcher_dialog.limit else switcher_dialog.add
                },
            )
            Row(horizontalArrangement = Arrangement.spacedBy(switcher_gap)) {
                switcher_tile(
                    label = stringResource(R.string.account_action_sign_out),
                    icon = TablerIcons.Logout,
                    card = card,
                    enabled = !busy,
                    destructive = true,
                    modifier = Modifier.weight(1f),
                    on_click = { dialog = switcher_dialog.sign_out },
                )
                if (others.isNotEmpty()) {
                    val sign_out_all_label = stringResource(R.string.account_switcher_sign_out_all)
                    Box(
                        modifier = Modifier
                            .width(switcher_power_tile_width)
                            .height(switcher_tile_height)
                            .clip(switcher_card_shape)
                            .background(card)
                            .clickable(enabled = !busy, role = Role.Button) { dialog = switcher_dialog.sign_out_all }
                            .semantics { contentDescription = sign_out_all_label },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = TablerIcons.Power,
                            contentDescription = null,
                            tint = colors.danger,
                            modifier = Modifier.size(switcher_icon_size),
                        )
                    }
                }
            }
        }
    }

    when (val current = dialog) {
        switcher_dialog.add -> AsterAlertDialog(
            on_dismiss = { dialog = null },
            title = stringResource(R.string.account_add_confirm_title),
            message = stringResource(R.string.account_add_confirm_body, account.email_display),
            confirm_label = stringResource(R.string.account_action_continue),
            cancel_label = stringResource(R.string.account_action_cancel),
            on_confirm = {
                dialog = null
                on_add_account()
            },
        )
        switcher_dialog.limit -> AsterAlertDialog(
            on_dismiss = { dialog = null },
            title = stringResource(R.string.account_limit_title),
            message = stringResource(R.string.account_limit_body, AccountRepository.max_accounts),
            confirm_label = stringResource(R.string.account_action_ok),
            on_confirm = { dialog = null },
        )
        switcher_dialog.sign_out -> AsterAlertDialog(
            on_dismiss = { if (!busy) dialog = null },
            title = stringResource(R.string.account_sign_out_confirm_title),
            message = others.firstOrNull()?.let {
                stringResource(R.string.account_sign_out_switch_body, account.email_display, it.email)
            } ?: stringResource(R.string.account_sign_out_confirm_body),
            confirm_label = stringResource(R.string.account_action_sign_out),
            cancel_label = stringResource(R.string.account_action_cancel),
            on_confirm = { run({ repo.sign_out() }, close_sheet = true) },
            confirm_style = DialogConfirmStyle.destructive,
            confirm_enabled = !busy,
            is_busy = busy,
            dismiss_on_confirm = false,
        )
        switcher_dialog.sign_out_all -> AsterAlertDialog(
            on_dismiss = { if (!busy) dialog = null },
            title = stringResource(R.string.account_sign_out_all_confirm_title),
            message = stringResource(R.string.account_sign_out_confirm_body),
            confirm_label = stringResource(R.string.account_switcher_sign_out_all),
            cancel_label = stringResource(R.string.account_action_cancel),
            on_confirm = { run({ repo.sign_out_all() }, close_sheet = true) },
            confirm_style = DialogConfirmStyle.destructive,
            confirm_enabled = !busy,
            is_busy = busy,
            dismiss_on_confirm = false,
        )
        is switcher_dialog.remove -> AsterAlertDialog(
            on_dismiss = { if (!busy) dialog = null },
            title = stringResource(R.string.account_remove_confirm_title),
            message = stringResource(R.string.account_remove_confirm_body, current.account.email),
            confirm_label = stringResource(R.string.account_action_remove),
            cancel_label = stringResource(R.string.account_action_cancel),
            on_confirm = { run({ repo.remove_account(current.account.id) }, close_sheet = false) },
            confirm_style = DialogConfirmStyle.destructive,
            confirm_enabled = !busy,
            is_busy = busy,
            dismiss_on_confirm = false,
        )
        null -> Unit
    }
}

@Composable
private fun greeting(): String {
    val hour = remember { Calendar.getInstance().get(Calendar.HOUR_OF_DAY) }
    return stringResource(
        when {
            hour < 5 -> R.string.account_greeting_night
            hour < 12 -> R.string.account_greeting_morning
            hour < 18 -> R.string.account_greeting_afternoon
            else -> R.string.account_greeting_evening
        },
    )
}

@Composable
private fun profile_card(
    profile: AccountProfile?,
    email: String,
    plan_code: String?,
    is_paid: Boolean,
    loading: Boolean,
    card: Color,
    on_open_settings: () -> Unit,
) {
    val colors = AsterMaterial.colors
    val plan_label = if (is_paid) account_plan_label(plan_code) else null
    val name = account_display_name(profile, email)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(switcher_card_shape)
            .background(card)
            .padding(switcher_tile_padding),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            plan_ring(size = switcher_profile_avatar, enabled = is_paid) {
                AccountProfileAvatar(profile = profile, email = email, size = switcher_profile_avatar, loading = loading)
            }
            Spacer(Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(text = greeting(), color = colors.text_secondary, fontSize = 13.sp, maxLines = 1)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = name,
                        color = colors.text_primary,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    if (plan_label != null) {
                        Spacer(Modifier.width(6.dp))
                        AsterPlanTag(text = plan_label, plan = aster_plan_kind_of(plan_code))
                    }
                }
                if (name != email) {
                    Text(
                        text = email,
                        color = colors.text_secondary,
                        fontSize = 13.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
        Spacer(Modifier.height(14.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(36.dp)
                .clip(switcher_pill_shape)
                .background(lerp(card, colors.text_primary, 0.10f))
                .clickable(role = Role.Button, onClick = on_open_settings),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = stringResource(R.string.account_switcher_settings),
                color = colors.text_primary,
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
            )
        }
    }
}

@Composable
private fun other_account_row(
    account: StoredAccount,
    card: Color,
    enabled: Boolean,
    on_switch: () -> Unit,
    on_remove: () -> Unit,
) {
    val colors = AsterMaterial.colors
    val name = account_display_name(account.profile, account.email)
    val switch_label = stringResource(R.string.account_switcher_switch_to, account.email)
    val remove_label = stringResource(R.string.account_switcher_remove, account.email)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = switcher_row_height)
            .clip(switcher_card_shape)
            .background(card)
            .clickable(enabled = enabled, role = Role.Button, onClickLabel = switch_label, onClick = on_switch)
            .padding(start = switcher_tile_padding, end = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        plan_ring(size = switcher_row_avatar, enabled = account.is_paid) {
            AccountProfileAvatar(profile = account.profile, email = account.email, size = switcher_row_avatar)
        }
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = name,
                color = colors.text_primary,
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (name != account.email) {
                Text(
                    text = account.email,
                    color = colors.text_secondary,
                    fontSize = 13.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Box(
            modifier = Modifier
                .size(switcher_remove_touch)
                .clip(CircleShape)
                .clickable(enabled = enabled, role = Role.Button, onClick = on_remove)
                .semantics { contentDescription = remove_label },
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = TablerIcons.X,
                contentDescription = null,
                tint = colors.text_tertiary,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

@Composable
private fun switcher_tile(
    label: String,
    icon: ImageVector,
    card: Color,
    enabled: Boolean,
    on_click: () -> Unit,
    modifier: Modifier = Modifier,
    meta: String? = null,
    destructive: Boolean = false,
) {
    val colors = AsterMaterial.colors
    val interaction = remember { MutableInteractionSource() }
    val press_scale = remember_press_scale(interaction, tile_pressed_scale)
    val tint = if (destructive) colors.danger else colors.text_primary
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(switcher_tile_height)
            .graphicsLayer {
                scaleX = press_scale.value
                scaleY = press_scale.value
            }
            .clip(switcher_card_shape)
            .background(card)
            .clickable(
                interactionSource = interaction,
                indication = LocalIndication.current,
                enabled = enabled,
                role = Role.Button,
                onClick = on_click,
            )
            .padding(horizontal = switcher_tile_padding),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(modifier = Modifier.size(switcher_icon_box), contentAlignment = Alignment.Center) {
            Icon(imageVector = icon, contentDescription = null, tint = tint, modifier = Modifier.size(switcher_icon_size))
        }
        Spacer(Modifier.width(12.dp))
        Text(
            text = label,
            color = tint,
            fontSize = 15.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        if (meta != null) {
            Text(text = meta, color = colors.text_secondary, fontSize = 13.sp, maxLines = 1)
        }
    }
}
