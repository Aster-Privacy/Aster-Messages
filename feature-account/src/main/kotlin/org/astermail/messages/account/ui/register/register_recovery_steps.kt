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

package org.astermail.messages.account.ui.register

import org.astermail.android.design.components.app_toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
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
import androidx.compose.ui.autofill.ContentType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import compose.icons.TablerIcons
import compose.icons.tablericons.Mail
import org.astermail.android.design.AsterMaterial
import org.astermail.android.design.AsterShapes
import org.astermail.android.design.AsterSpacing
import org.astermail.android.design.acrylic
import org.astermail.android.design.components.AsterAlertDialog
import org.astermail.android.design.components.AsterButton
import org.astermail.android.design.components.AsterGhostButton
import org.astermail.android.design.components.AsterSecondaryButton
import org.astermail.android.design.components.AsterTextField
import org.astermail.android.design.components.DialogConfirmStyle
import org.astermail.android.design.island_surface_color
import org.astermail.messages.account.R
import org.astermail.messages.account.ui.auth_centered_column
import org.astermail.messages.account.ui.secure_screen

private const val recovery_backup_warning_alpha = 0.12f

@Composable
internal fun register_recovery_step(
    codes: List<String>,
    backup_saved: Boolean,
    is_retrying_backup: Boolean,
    on_retry_backup: () -> Unit,
    on_continue: () -> Unit,
) {
    secure_screen()
    val colors = AsterMaterial.colors
    val context = LocalContext.current
    var has_saved by rememberSaveable { mutableStateOf(false) }
    var show_skip_warning by remember { mutableStateOf(false) }

    auth_centered_column {
        register_step_title(stringResource(R.string.register_recovery_codes_title))
        Spacer(Modifier.height(AsterSpacing.sm))
        Text(
            text = stringResource(R.string.register_recovery_codes_message),
            color = colors.text_tertiary,
            fontSize = 14.sp,
            lineHeight = 20.sp,
            textAlign = TextAlign.Center,
        )

        Spacer(Modifier.height(AsterSpacing.xl))

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .acrylic(colors, AsterShapes.squircle_xl, island_surface_color(colors))
                .padding(horizontal = AsterSpacing.lg, vertical = AsterSpacing.md),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            codes.forEachIndexed { index, code ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = "${index + 1}.",
                        color = colors.text_muted,
                        fontSize = 13.sp,
                        fontFamily = FontFamily.Monospace,
                        modifier = Modifier.width(28.dp),
                    )
                    Text(
                        text = code,
                        color = colors.text_primary,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Medium,
                        fontFamily = FontFamily.Monospace,
                    )
                }
            }
        }

        if (!backup_saved) {
            Spacer(Modifier.height(AsterSpacing.md))
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        color = colors.danger.copy(alpha = recovery_backup_warning_alpha),
                        shape = AsterShapes.squircle_xl,
                    )
                    .padding(horizontal = AsterSpacing.lg, vertical = AsterSpacing.md),
            ) {
                Text(
                    text = stringResource(R.string.register_recovery_backup_not_saved),
                    color = colors.danger,
                    fontSize = 13.sp,
                    lineHeight = 18.sp,
                )
                Spacer(Modifier.height(AsterSpacing.sm))
                AsterSecondaryButton(
                    label = stringResource(R.string.register_retry),
                    onClick = on_retry_backup,
                    enabled = !is_retrying_backup,
                    is_loading = is_retrying_backup,
                )
            }
        }

        Spacer(Modifier.height(AsterSpacing.xl))

        val save_codes_launcher = rememberLauncherForActivityResult(
            ActivityResultContracts.CreateDocument("text/plain"),
        ) { target ->
            if (target == null) return@rememberLauncherForActivityResult
            val saved = write_recovery_codes(context, target, codes)
            if (saved) has_saved = true
            app_toast.show(context, if (saved) R.string.register_saved_codes else R.string.register_failed_to_save)
        }

        AsterButton(
            label = stringResource(R.string.register_copy_to_clipboard),
            onClick = {
                val copied = copy_recovery_codes(context, codes)
                if (copied) has_saved = true
                app_toast.show(context, if (copied) R.string.register_copied_to_clipboard else R.string.register_copy_failed)
            },
        )

        Spacer(Modifier.height(AsterSpacing.sm))

        AsterSecondaryButton(
            label = stringResource(R.string.register_download),
            onClick = {
                if (runCatching { save_codes_launcher.launch(recovery_codes_file_name) }.isFailure) {
                    app_toast.show(context, R.string.register_failed_to_save)
                }
            },
        )

        Spacer(Modifier.height(AsterSpacing.sm))

        AsterSecondaryButton(
            label = stringResource(R.string.register_continue),
            onClick = {
                if (has_saved) on_continue() else show_skip_warning = true
            },
        )
    }

    if (show_skip_warning) {
        AsterAlertDialog(
            on_dismiss = { show_skip_warning = false },
            title = stringResource(R.string.register_are_you_sure),
            message = stringResource(R.string.register_recovery_codes_skip_warning),
            confirm_label = stringResource(R.string.register_continue_anyway),
            cancel_label = stringResource(R.string.register_go_back),
            on_confirm = {
                show_skip_warning = false
                on_continue()
            },
            confirm_style = DialogConfirmStyle.destructive,
        )
    }
}

@Composable
internal fun register_recovery_email_step(
    recovery_email: String,
    on_recovery_email_change: (String) -> Unit,
    is_saving: Boolean,
    error_message: String?,
    can_skip: Boolean,
    on_continue: () -> Unit,
    on_skip: () -> Unit,
) {
    val colors = AsterMaterial.colors
    val can_continue = recovery_email.isNotBlank() && !is_saving

    auth_centered_column {
        register_step_title(stringResource(R.string.register_recovery_email_title))
        Spacer(Modifier.height(AsterSpacing.sm))
        Text(
            text = stringResource(R.string.register_recovery_email_desc),
            color = colors.text_tertiary,
            fontSize = 14.sp,
            lineHeight = 20.sp,
            textAlign = TextAlign.Center,
        )

        Spacer(Modifier.height(AsterSpacing.xl))

        register_step_error(error_message)

        AsterTextField(
            value = recovery_email,
            onValueChange = on_recovery_email_change,
            label = stringResource(R.string.register_recovery_email),
            placeholder = stringResource(R.string.register_recovery_email_placeholder),
            enabled = !is_saving,
            keyboard_options = KeyboardOptions(
                keyboardType = KeyboardType.Email,
                imeAction = ImeAction.Done,
            ),
            keyboard_actions = KeyboardActions(
                onDone = { if (can_continue) on_continue() },
            ),
            leading_icon = {
                Icon(
                    imageVector = TablerIcons.Mail,
                    contentDescription = null,
                    tint = colors.text_muted,
                )
            },
            content_type = ContentType.EmailAddress,
        )

        Spacer(Modifier.height(AsterSpacing.xl))

        AsterButton(
            label = stringResource(R.string.register_continue),
            onClick = on_continue,
            enabled = can_continue,
            is_loading = is_saving,
        )

        if (can_skip) {
            Spacer(Modifier.height(AsterSpacing.xs))
            AsterGhostButton(
                label = stringResource(R.string.register_skip_for_now),
                onClick = on_skip,
                modifier = Modifier.fillMaxWidth(),
                enabled = !is_saving,
            )
        }
    }
}
