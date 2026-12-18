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


package org.astermail.messages.sms.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import compose.icons.TablerIcons
import compose.icons.tablericons.Eye
import compose.icons.tablericons.EyeOff
import org.astermail.android.design.AsterSpacing
import org.astermail.android.design.components.AsterAlertDialog
import org.astermail.android.design.components.AsterIconButton
import org.astermail.android.design.components.AsterTextField
import org.astermail.android.design.components.DialogConfirmStyle
import org.astermail.messages.sms.R
import org.astermail.messages.sms.backup.BackupCrypto

@Composable
fun backup_create_passphrase_dialog(
    on_dismiss: () -> Unit,
    on_confirm: (CharArray) -> Unit,
) {
    var passphrase by remember { mutableStateOf("") }
    var confirm by remember { mutableStateOf("") }
    var visible by rememberSaveable { mutableStateOf(false) }
    var attempted by rememberSaveable { mutableStateOf(false) }
    val too_short = passphrase.length < BackupCrypto.min_passphrase_length
    val mismatch = confirm != passphrase
    AsterAlertDialog(
        on_dismiss = on_dismiss,
        title = stringResource(R.string.backup_passphrase_create_title),
        message = stringResource(R.string.backup_passphrase_create_body),
        confirm_label = stringResource(R.string.backup_passphrase_create_confirm),
        cancel_label = stringResource(R.string.action_cancel),
        confirm_enabled = !too_short && !mismatch,
        secure = true,
        on_confirm = { on_confirm(passphrase.toCharArray()) },
        extra_content = {
            Column(Modifier.fillMaxWidth()) {
                passphrase_field(
                    value = passphrase,
                    on_change = {
                        passphrase = it
                        attempted = true
                    },
                    label = stringResource(R.string.backup_passphrase_label),
                    visible = visible,
                    on_toggle_visible = { visible = !visible },
                    error = if (attempted && too_short) {
                        stringResource(R.string.backup_passphrase_too_short, BackupCrypto.min_passphrase_length)
                    } else {
                        null
                    },
                    ime_action = ImeAction.Next,
                )
                Spacer(Modifier.height(AsterSpacing.md))
                passphrase_field(
                    value = confirm,
                    on_change = { confirm = it },
                    label = stringResource(R.string.backup_passphrase_confirm_label),
                    visible = visible,
                    on_toggle_visible = { visible = !visible },
                    error = if (confirm.isNotEmpty() && mismatch) stringResource(R.string.backup_passphrase_mismatch) else null,
                    ime_action = ImeAction.Done,
                )
            }
        },
    )
}

@Composable
fun backup_enter_passphrase_dialog(
    wrong: Boolean,
    on_dismiss: () -> Unit,
    on_confirm: (CharArray) -> Unit,
) {
    var passphrase by remember { mutableStateOf("") }
    var visible by rememberSaveable { mutableStateOf(false) }
    AsterAlertDialog(
        on_dismiss = on_dismiss,
        title = stringResource(R.string.backup_passphrase_enter_title),
        message = stringResource(R.string.backup_passphrase_enter_body),
        confirm_label = stringResource(R.string.backup_passphrase_enter_confirm),
        cancel_label = stringResource(R.string.action_cancel),
        confirm_enabled = passphrase.isNotEmpty(),
        secure = true,
        on_confirm = { on_confirm(passphrase.toCharArray()) },
        extra_content = {
            passphrase_field(
                value = passphrase,
                on_change = { passphrase = it },
                label = stringResource(R.string.backup_passphrase_label),
                visible = visible,
                on_toggle_visible = { visible = !visible },
                error = if (wrong) stringResource(R.string.backup_passphrase_wrong) else null,
                ime_action = ImeAction.Done,
            )
        },
    )
}

@Composable
fun backup_plain_export_dialog(
    on_dismiss: () -> Unit,
    on_confirm: () -> Unit,
) {
    AsterAlertDialog(
        on_dismiss = on_dismiss,
        title = stringResource(R.string.backup_plain_title),
        message = stringResource(R.string.backup_plain_body),
        confirm_label = stringResource(R.string.backup_plain_confirm),
        cancel_label = stringResource(R.string.action_cancel),
        confirm_style = DialogConfirmStyle.destructive,
        on_confirm = on_confirm,
    )
}

@Composable
private fun passphrase_field(
    value: String,
    on_change: (String) -> Unit,
    label: String,
    visible: Boolean,
    on_toggle_visible: () -> Unit,
    error: String?,
    ime_action: ImeAction,
) {
    AsterTextField(
        value = value,
        onValueChange = on_change,
        label = label,
        error_text = error,
        visual_transformation = if (visible) VisualTransformation.None else PasswordVisualTransformation(),
        keyboard_options = KeyboardOptions(
            keyboardType = KeyboardType.Password,
            imeAction = ime_action,
        ),
        trailing_icon = {
            AsterIconButton(
                icon = if (visible) TablerIcons.EyeOff else TablerIcons.Eye,
                content_description = stringResource(
                    if (visible) R.string.backup_passphrase_hide else R.string.backup_passphrase_show,
                ),
                onClick = on_toggle_visible,
            )
        },
        modifier = Modifier.fillMaxWidth(),
    )
}
