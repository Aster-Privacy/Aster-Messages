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

package org.astermail.messages.sms.mms

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.provider.Settings
import android.telephony.SmsManager
import androidx.annotation.StringRes
import org.astermail.messages.sms.R
import org.astermail.messages.sms.sim.SimInfo
import org.astermail.messages.sms.util.SafeLog

enum class MmsFailureReason(
    @StringRes val notification_text: Int,
    @StringRes val conversation_text: Int,
    val settings_action: String?,
    @StringRes val settings_label: Int?,
) {
    mobile_data_off(
        R.string.mms_failure_mobile_data_off_notification,
        R.string.mms_failure_mobile_data_off_conversation,
        Settings.ACTION_NETWORK_OPERATOR_SETTINGS,
        R.string.mms_failure_open_mobile_network_settings,
    ),
    no_mobile_network(
        R.string.mms_failure_no_mobile_network_notification,
        R.string.mms_failure_no_mobile_network_conversation,
        Settings.ACTION_NETWORK_OPERATOR_SETTINGS,
        R.string.mms_failure_open_mobile_network_settings,
    ),
    mms_settings_missing(
        R.string.mms_failure_mms_settings_missing_notification,
        R.string.mms_failure_mms_settings_missing_conversation,
        Settings.ACTION_APN_SETTINGS,
        R.string.mms_failure_open_apn_settings,
    ),
    carrier_unreachable(
        R.string.mms_failure_carrier_unreachable_notification,
        R.string.mms_failure_carrier_unreachable_conversation,
        Settings.ACTION_NETWORK_OPERATOR_SETTINGS,
        R.string.mms_failure_open_mobile_network_settings,
    ),
    carrier_refused(
        R.string.mms_failure_carrier_refused_notification,
        R.string.mms_failure_carrier_refused_conversation,
        null,
        null,
    ),
    message_expired(
        R.string.mms_failure_message_expired_notification,
        R.string.mms_failure_message_expired_conversation,
        null,
        null,
    ),
    sim_unavailable(
        R.string.mms_failure_sim_unavailable_notification,
        R.string.mms_failure_sim_unavailable_conversation,
        null,
        null,
    ),
    network_error(
        R.string.mms_failure_network_error_notification,
        R.string.mms_failure_network_error_conversation,
        null,
        null,
    ),
    unknown(
        R.string.mms_download_failed_notification,
        R.string.mms_download_failed_retry,
        null,
        null,
    ),
}

data class MmsSettingsShortcut(val action: String, @StringRes val label: Int)

fun MmsFailureReason.settings_shortcut(): MmsSettingsShortcut? {
    val action = settings_action ?: return null
    val label = settings_label ?: return null
    return MmsSettingsShortcut(action, label)
}

fun MmsSettingsShortcut.intents(): List<Intent> =
    listOf(action, Settings.ACTION_WIRELESS_SETTINGS).map { Intent(it).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }

fun MmsSettingsShortcut.open(context: Context) {
    for (intent in intents()) {
        try {
            context.startActivity(intent)
            return
        } catch (e: ActivityNotFoundException) {
            SafeLog.w("settings screen missing", e)
        } catch (e: SecurityException) {
            SafeLog.w("settings screen refused", e)
        }
    }
}

fun mms_failure_sim_name(sub_id: Int, sims: List<SimInfo>): String? =
    if (sims.size < 2) null else sims.firstOrNull { it.sub_id == sub_id }?.display_name

fun Context.with_mms_sim_name(text: String, sim_name: String?): String =
    if (sim_name == null) text else text + "\n" + getString(R.string.mms_failure_sim, sim_name)

private const val http_not_found = 404
private const val http_gone = 410
private const val retrieve_transient_first = 0xC0
private const val retrieve_permanent_first = 0xE0
private const val retrieve_permanent_message_not_found = 0xE2
private const val retrieve_limit = 0xFF

fun mms_failure_reason(code: String?): MmsFailureReason {
    if (code.isNullOrEmpty()) return MmsFailureReason.unknown
    val value = code.drop(1).toIntOrNull()
    return when (code.first()) {
        'P' -> platform_reason(value)
        'H' -> http_reason(value)
        'C' -> retrieve_reason(value)
        else -> MmsFailureReason.unknown
    }
}

private fun platform_reason(value: Int?): MmsFailureReason = when (value) {
    SmsManager.MMS_ERROR_DATA_DISABLED -> MmsFailureReason.mobile_data_off
    SmsManager.MMS_ERROR_NO_DATA_NETWORK -> MmsFailureReason.no_mobile_network
    SmsManager.MMS_ERROR_INVALID_APN, SmsManager.MMS_ERROR_CONFIGURATION_ERROR -> MmsFailureReason.mms_settings_missing
    SmsManager.MMS_ERROR_UNABLE_CONNECT_MMS -> MmsFailureReason.carrier_unreachable
    SmsManager.MMS_ERROR_IO_ERROR, SmsManager.MMS_ERROR_RETRY -> MmsFailureReason.network_error
    SmsManager.MMS_ERROR_INVALID_SUBSCRIPTION_ID, SmsManager.MMS_ERROR_INACTIVE_SUBSCRIPTION -> MmsFailureReason.sim_unavailable
    SmsManager.MMS_ERROR_MMS_DISABLED_BY_CARRIER -> MmsFailureReason.carrier_refused
    else -> MmsFailureReason.unknown
}

private fun http_reason(value: Int?): MmsFailureReason = when {
    value == null -> MmsFailureReason.unknown
    value == http_not_found || value == http_gone -> MmsFailureReason.message_expired
    value in 400..499 -> MmsFailureReason.carrier_refused
    value in 500..599 -> MmsFailureReason.carrier_unreachable
    else -> MmsFailureReason.unknown
}

private fun retrieve_reason(value: Int?): MmsFailureReason = when {
    value == null || value > retrieve_limit -> MmsFailureReason.unknown
    value == retrieve_permanent_message_not_found -> MmsFailureReason.message_expired
    value >= retrieve_permanent_first -> MmsFailureReason.carrier_refused
    value >= retrieve_transient_first -> MmsFailureReason.network_error
    else -> MmsFailureReason.unknown
}
