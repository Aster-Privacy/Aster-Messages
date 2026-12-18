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

import android.provider.Settings
import org.astermail.messages.sms.R
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MmsFailureReasonTest {
    @Test
    fun platform_codes_map_to_reasons() {
        assertEquals(MmsFailureReason.mobile_data_off, mms_failure_reason("P11"))
        assertEquals(MmsFailureReason.no_mobile_network, mms_failure_reason("P8"))
        assertEquals(MmsFailureReason.mms_settings_missing, mms_failure_reason("P2"))
        assertEquals(MmsFailureReason.mms_settings_missing, mms_failure_reason("P7"))
        assertEquals(MmsFailureReason.carrier_unreachable, mms_failure_reason("P3"))
        assertEquals(MmsFailureReason.network_error, mms_failure_reason("P5"))
        assertEquals(MmsFailureReason.network_error, mms_failure_reason("P6"))
        assertEquals(MmsFailureReason.sim_unavailable, mms_failure_reason("P9"))
        assertEquals(MmsFailureReason.sim_unavailable, mms_failure_reason("P10"))
        assertEquals(MmsFailureReason.carrier_refused, mms_failure_reason("P12"))
        assertEquals(MmsFailureReason.unknown, mms_failure_reason("P1"))
    }

    @Test
    fun http_codes_map_to_reasons() {
        assertEquals(MmsFailureReason.message_expired, mms_failure_reason("H404"))
        assertEquals(MmsFailureReason.message_expired, mms_failure_reason("H410"))
        assertEquals(MmsFailureReason.carrier_refused, mms_failure_reason("H403"))
        assertEquals(MmsFailureReason.carrier_refused, mms_failure_reason("H401"))
        assertEquals(MmsFailureReason.carrier_unreachable, mms_failure_reason("H500"))
        assertEquals(MmsFailureReason.carrier_unreachable, mms_failure_reason("H503"))
        assertEquals(MmsFailureReason.unknown, mms_failure_reason("H302"))
    }

    @Test
    fun retrieve_status_codes_map_to_reasons() {
        assertEquals(MmsFailureReason.network_error, mms_failure_reason("C192"))
        assertEquals(MmsFailureReason.network_error, mms_failure_reason("C194"))
        assertEquals(MmsFailureReason.carrier_refused, mms_failure_reason("C224"))
        assertEquals(MmsFailureReason.carrier_refused, mms_failure_reason("C225"))
        assertEquals(MmsFailureReason.message_expired, mms_failure_reason("C226"))
        assertEquals(MmsFailureReason.carrier_refused, mms_failure_reason("C227"))
    }

    @Test
    fun stored_failure_codes_round_trip_to_reasons() {
        assertEquals(MmsFailureReason.message_expired, mms_failure_reason(MmsDownloadFailures.platform(4, 404).code))
        assertEquals(MmsFailureReason.mobile_data_off, mms_failure_reason(MmsDownloadFailures.platform(11, 0).code))
        assertEquals(MmsFailureReason.message_expired, mms_failure_reason(MmsDownloadFailures.retrieve(0xE2)?.code))
    }

    @Test
    fun local_and_unknown_codes_use_the_generic_text() {
        listOf(null, "", "E", "F", "S", "R", "W", "X", "P", "Pabc", "Q7", "C999", "C12").forEach {
            assertEquals(it.toString(), MmsFailureReason.unknown, mms_failure_reason(it))
        }
        assertEquals(R.string.mms_download_failed_notification, MmsFailureReason.unknown.notification_text)
        assertEquals(R.string.mms_download_failed_retry, MmsFailureReason.unknown.conversation_text)
        assertNull(MmsFailureReason.unknown.settings_shortcut())
    }

    @Test
    fun specific_reasons_have_their_own_text() {
        MmsFailureReason.entries.filter { it != MmsFailureReason.unknown }.forEach {
            assert(it.notification_text != R.string.mms_download_failed_notification) { it.name }
            assert(it.conversation_text != R.string.mms_download_failed_retry) { it.name }
        }
    }

    @Test
    fun settings_reasons_open_the_matching_screen() {
        assertEquals(Settings.ACTION_NETWORK_OPERATOR_SETTINGS, MmsFailureReason.mobile_data_off.settings_shortcut()?.action)
        assertEquals(Settings.ACTION_APN_SETTINGS, MmsFailureReason.mms_settings_missing.settings_shortcut()?.action)
        assertEquals(R.string.mms_failure_open_apn_settings, MmsFailureReason.mms_settings_missing.settings_shortcut()?.label)
        assertNull(MmsFailureReason.message_expired.settings_shortcut())
        assertNull(MmsFailureReason.carrier_refused.settings_shortcut())
    }
}
