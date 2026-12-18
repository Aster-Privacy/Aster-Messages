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

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.autofill.ContentType
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.error
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withLink
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import compose.icons.TablerIcons
import compose.icons.tablericons.At
import compose.icons.tablericons.Check
import compose.icons.tablericons.Eye
import compose.icons.tablericons.EyeOff
import compose.icons.tablericons.Lock
import org.astermail.android.design.AsterMaterial
import org.astermail.android.design.AsterSpacing
import org.astermail.android.design.components.AsterButton
import org.astermail.android.design.components.AsterIconButton
import org.astermail.android.design.components.AsterTextField
import org.astermail.messages.account.R
import org.astermail.messages.account.ui.auth_centered_column
import org.astermail.messages.account.ui.domain_toggle
import org.astermail.messages.account.ui.error_banner
import org.astermail.messages.account.ui.secure_screen
import org.astermail.messages.sms.R as SmsR

private val register_wordmark_height = 40.dp
private const val register_error_enter_ms = 180
private const val register_error_exit_ms = 150
private const val register_password_min_length = 12
private const val register_display_name_max_length = 100
private const val register_strength_rule_count = 4
private val repeated_dots = Regex("\\.{2,}")
private val terms_placeholder = Regex("%([12])\\\$s")

internal fun filter_register_username(input: String): String =
    input.lowercase()
        .filter { it in 'a'..'z' || it in '0'..'9' || it == '.' }
        .replace(repeated_dots, ".")
        .trimStart('.')

internal fun filter_register_display_name(input: String): String =
    input.filter { it != '<' && it != '>' && it.code != 0 }.take(register_display_name_max_length)

internal fun is_register_username_valid(username: String): Boolean =
    username.replace(".", "").length in 3..40

@Composable
internal fun register_step_title(text: String) {
    Text(
        text = text,
        color = AsterMaterial.colors.text_primary,
        fontSize = 30.sp,
        lineHeight = 36.sp,
        fontWeight = FontWeight.ExtraBold,
        letterSpacing = (-0.3).sp,
        textAlign = TextAlign.Center,
        modifier = Modifier.semantics { heading() },
    )
}

@Composable
internal fun register_step_error(message: String?) {
    AnimatedVisibility(
        visible = message != null,
        enter = expandVertically(tween(register_error_enter_ms)) + fadeIn(tween(register_error_enter_ms)),
        exit = shrinkVertically(tween(register_error_exit_ms)) + fadeOut(tween(register_error_exit_ms)),
    ) {
        var last_error by remember { mutableStateOf("") }
        message?.let { last_error = it }
        Column(
            modifier = Modifier.semantics {
                error(last_error)
                liveRegion = LiveRegionMode.Polite
            },
        ) {
            error_banner(message = last_error)
            Spacer(Modifier.height(AsterSpacing.lg))
        }
    }
}

@Composable
private fun register_sign_in_row(enabled: Boolean, on_sign_in: () -> Unit) {
    val colors = AsterMaterial.colors
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
    ) {
        Text(
            text = stringResource(R.string.register_have_account_prompt).trim(),
            color = colors.text_tertiary,
            fontSize = 14.sp,
        )
        Text(
            text = stringResource(R.string.register_sign_in),
            color = colors.accent_blue,
            fontSize = 14.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.clickable(enabled = enabled, role = Role.Button, onClick = on_sign_in),
        )
    }
}

@Composable
internal fun register_username_step(
    username: String,
    on_username_change: (String) -> Unit,
    email_domain: String,
    on_domain_select: (String) -> Unit,
    display_name: String,
    on_display_name_change: (String) -> Unit,
    error_message: String?,
    on_next: () -> Unit,
    on_sign_in: () -> Unit,
) {
    val colors = AsterMaterial.colors
    val display_name_focus = remember { FocusRequester() }
    val can_continue = is_register_username_valid(username)

    auth_centered_column {
        Image(
            painter = painterResource(SmsR.drawable.aster_wordmark),
            contentDescription = null,
            modifier = Modifier.height(register_wordmark_height),
        )

        Spacer(Modifier.height(AsterSpacing.xxl))

        register_step_title(stringResource(R.string.register_title))
        Spacer(Modifier.height(6.dp))
        Text(
            text = stringResource(R.string.register_subtitle),
            color = colors.text_tertiary,
            fontSize = 14.sp,
            textAlign = TextAlign.Center,
        )

        Spacer(Modifier.height(AsterSpacing.xl))

        register_step_error(error_message)

        AsterTextField(
            value = username,
            onValueChange = { on_username_change(filter_register_username(it)) },
            label = stringResource(R.string.account_field_username),
            placeholder = stringResource(R.string.account_field_username_placeholder),
            keyboard_options = KeyboardOptions(
                keyboardType = KeyboardType.Email,
                imeAction = ImeAction.Next,
            ),
            keyboard_actions = KeyboardActions(
                onNext = { display_name_focus.requestFocus() },
            ),
            leading_icon = {
                Icon(
                    imageVector = TablerIcons.At,
                    contentDescription = null,
                    tint = colors.text_muted,
                )
            },
            content_type = ContentType.NewUsername,
        )

        Spacer(Modifier.height(AsterSpacing.md))

        domain_toggle(
            selected = email_domain,
            on_select = on_domain_select,
        )

        Spacer(Modifier.height(AsterSpacing.lg))

        AsterTextField(
            value = display_name,
            onValueChange = { on_display_name_change(filter_register_display_name(it)) },
            placeholder = stringResource(R.string.register_display_name_optional),
            keyboard_options = KeyboardOptions(imeAction = ImeAction.Done),
            keyboard_actions = KeyboardActions(
                onDone = { if (can_continue) on_next() },
            ),
            content_type = ContentType.PersonFullName,
            modifier = Modifier.focusRequester(display_name_focus),
        )

        Spacer(Modifier.height(AsterSpacing.xl))

        AsterButton(
            label = stringResource(R.string.register_next),
            onClick = on_next,
            enabled = can_continue,
        )

        Spacer(Modifier.height(AsterSpacing.lg))

        register_sign_in_row(enabled = true, on_sign_in = on_sign_in)
    }
}

@Composable
private fun register_password_field(
    value: String,
    on_value_change: (String) -> Unit,
    label: String,
    visible: Boolean,
    on_toggle_visible: () -> Unit,
    ime_action: ImeAction,
    keyboard_actions: KeyboardActions,
    modifier: Modifier = Modifier,
) {
    val colors = AsterMaterial.colors
    AsterTextField(
        value = value,
        onValueChange = on_value_change,
        label = label,
        visual_transformation = if (visible) VisualTransformation.None else PasswordVisualTransformation(),
        keyboard_options = KeyboardOptions(
            keyboardType = KeyboardType.Password,
            imeAction = ime_action,
        ),
        keyboard_actions = keyboard_actions,
        leading_icon = {
            Icon(
                imageVector = TablerIcons.Lock,
                contentDescription = null,
                tint = colors.text_muted,
            )
        },
        trailing_icon = {
            AsterIconButton(
                icon = if (visible) TablerIcons.EyeOff else TablerIcons.Eye,
                content_description = stringResource(
                    if (visible) R.string.account_hide_password else R.string.account_show_password,
                ),
                onClick = on_toggle_visible,
                tint = colors.text_muted,
            )
        },
        content_type = ContentType.NewPassword,
        modifier = modifier,
    )
}

@Composable
private fun register_requirement_row(label: String, met: Boolean) {
    val colors = AsterMaterial.colors
    val tint = if (met) colors.success else colors.text_muted
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = TablerIcons.Check,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(16.dp),
        )
        Spacer(Modifier.width(AsterSpacing.sm))
        Text(
            text = label,
            color = if (met) colors.text_secondary else colors.text_tertiary,
            fontSize = 13.sp,
        )
    }
}

@Composable
private fun register_strength_bar(score: Int) {
    val colors = AsterMaterial.colors
    val fraction by animateFloatAsState(
        targetValue = score.toFloat() / register_strength_rule_count,
        animationSpec = tween(220),
        label = "register_strength_fraction",
    )
    val bar_color by animateColorAsState(
        targetValue = when {
            score >= register_strength_rule_count -> colors.success
            score <= 1 -> colors.danger
            else -> colors.warning
        },
        animationSpec = tween(220),
        label = "register_strength_color",
    )
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(4.dp)
            .clip(RoundedCornerShape(2.dp))
            .background(colors.border_secondary),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth(fraction)
                .fillMaxHeight()
                .background(bar_color),
        )
    }
}

@Composable
private fun register_terms_text(on_terms: () -> Unit, on_privacy: () -> Unit) {
    val colors = AsterMaterial.colors
    val template = stringResource(R.string.register_agree_terms)
    val terms_label = stringResource(R.string.register_terms_of_service)
    val privacy_label = stringResource(R.string.register_privacy_policy)
    val link_styles = TextLinkStyles(
        style = SpanStyle(color = colors.accent_blue, fontWeight = FontWeight.Medium),
    )
    val text = buildAnnotatedString {
        var cursor = 0
        for (match in terms_placeholder.findAll(template)) {
            append(template.substring(cursor, match.range.first))
            val is_terms = match.groupValues[1] == "1"
            withLink(
                LinkAnnotation.Clickable(
                    tag = if (is_terms) "terms" else "privacy",
                    styles = link_styles,
                    linkInteractionListener = { if (is_terms) on_terms() else on_privacy() },
                ),
            ) {
                append(if (is_terms) terms_label else privacy_label)
            }
            cursor = match.range.last + 1
        }
        append(template.substring(cursor))
    }
    Text(
        text = text,
        style = TextStyle(
            color = colors.text_tertiary,
            fontSize = 12.sp,
            lineHeight = 17.sp,
            textAlign = TextAlign.Center,
        ),
        modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
internal fun register_password_step(
    password: String,
    on_password_change: (String) -> Unit,
    confirm_password: String,
    on_confirm_password_change: (String) -> Unit,
    captcha_token: String?,
    on_captcha_token: (String?) -> Unit,
    error_message: String?,
    on_next: () -> Unit,
    on_sign_in: () -> Unit,
    on_terms: () -> Unit,
    on_privacy: () -> Unit,
) {
    secure_screen()
    val colors = AsterMaterial.colors
    var password_visible by remember { mutableStateOf(false) }
    var confirm_visible by remember { mutableStateOf(false) }
    var captcha_failed by remember { mutableStateOf(false) }
    var captcha_reset_trigger by remember { mutableIntStateOf(0) }
    val confirm_focus = remember { FocusRequester() }

    val has_length = password.length >= register_password_min_length
    val has_upper = password.any { it.isUpperCase() }
    val has_lower = password.any { it.isLowerCase() }
    val has_digit = password.any { it.isDigit() }
    val score = listOf(has_length, has_upper, has_lower, has_digit).count { it }
    val passwords_match = password == confirm_password
    val captcha_ok = !captcha_token.isNullOrEmpty()
    val can_submit = score == register_strength_rule_count && passwords_match && captcha_ok

    auth_centered_column {
        register_step_title(stringResource(R.string.register_secure_your_account))

        Spacer(Modifier.height(AsterSpacing.xl))

        register_step_error(error_message)

        register_password_field(
            value = password,
            on_value_change = on_password_change,
            label = stringResource(R.string.register_password),
            visible = password_visible,
            on_toggle_visible = { password_visible = !password_visible },
            ime_action = ImeAction.Next,
            keyboard_actions = KeyboardActions(onNext = { confirm_focus.requestFocus() }),
        )

        Spacer(Modifier.height(AsterSpacing.md))

        register_strength_bar(score)

        Spacer(Modifier.height(AsterSpacing.sm))

        register_requirement_row(stringResource(R.string.register_requirement_length), has_length)
        register_requirement_row(stringResource(R.string.register_requirement_uppercase), has_upper)
        register_requirement_row(stringResource(R.string.register_requirement_lowercase), has_lower)
        register_requirement_row(stringResource(R.string.register_requirement_number), has_digit)

        Spacer(Modifier.height(AsterSpacing.md))

        register_password_field(
            value = confirm_password,
            on_value_change = on_confirm_password_change,
            label = stringResource(R.string.register_confirm_password_label),
            visible = confirm_visible,
            on_toggle_visible = { confirm_visible = !confirm_visible },
            ime_action = ImeAction.Done,
            keyboard_actions = KeyboardActions(onDone = { if (can_submit) on_next() }),
            modifier = Modifier.focusRequester(confirm_focus),
        )

        if (confirm_password.isNotEmpty() && !passwords_match) {
            Spacer(Modifier.height(AsterSpacing.xs))
            Text(
                text = stringResource(R.string.register_error_passwords_no_match),
                color = colors.danger,
                fontSize = 12.sp,
                modifier = Modifier.fillMaxWidth(),
            )
        }

        Spacer(Modifier.height(AsterSpacing.md))

        TurnstileWidget(
            on_token = { token ->
                captcha_failed = false
                on_captcha_token(token)
            },
            on_error = {
                on_captcha_token(null)
                captcha_failed = true
            },
            on_expired = {
                on_captcha_token(null)
                captcha_reset_trigger += 1
            },
            reset_trigger = captcha_reset_trigger,
        )
        captcha_status_row(
            failed = captcha_failed,
            pending = !captcha_failed && !captcha_ok,
            on_retry = {
                captcha_failed = false
                captcha_reset_trigger += 1
            },
        )

        Spacer(Modifier.height(AsterSpacing.md))

        register_terms_text(on_terms = on_terms, on_privacy = on_privacy)

        Spacer(Modifier.height(AsterSpacing.lg))

        AsterButton(
            label = stringResource(R.string.register_next),
            onClick = on_next,
            enabled = can_submit,
        )

        Spacer(Modifier.height(AsterSpacing.lg))

        register_sign_in_row(enabled = true, on_sign_in = on_sign_in)
    }
}

@Composable
internal fun register_generating_step() {
    val colors = AsterMaterial.colors
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = AsterSpacing.xxl),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        CircularProgressIndicator(
            color = colors.accent_blue,
            strokeWidth = 3.dp,
            modifier = Modifier.size(40.dp),
        )
        Spacer(Modifier.height(AsterSpacing.xl))
        Text(
            text = stringResource(R.string.register_setting_up_account),
            color = colors.text_primary,
            fontSize = 24.sp,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
            modifier = Modifier.semantics {
                heading()
                liveRegion = LiveRegionMode.Polite
            },
        )
        Spacer(Modifier.height(AsterSpacing.sm))
        Text(
            text = stringResource(R.string.register_creating_encryption_keys),
            color = colors.text_tertiary,
            fontSize = 14.sp,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(AsterSpacing.md))
        Text(
            text = stringResource(R.string.register_encryption_keys_created_on_device),
            color = colors.text_muted,
            fontSize = 12.sp,
            lineHeight = 17.sp,
            textAlign = TextAlign.Center,
        )
    }
}
