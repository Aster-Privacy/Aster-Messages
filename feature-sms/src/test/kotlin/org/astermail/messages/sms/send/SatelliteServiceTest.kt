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

import android.telephony.NetworkRegistrationInfo.SERVICE_TYPE_DATA
import android.telephony.NetworkRegistrationInfo.SERVICE_TYPE_EMERGENCY
import android.telephony.NetworkRegistrationInfo.SERVICE_TYPE_MMS
import android.telephony.NetworkRegistrationInfo.SERVICE_TYPE_SMS
import android.telephony.ServiceState
import org.astermail.messages.sms.data.SmsRepository
import org.junit.Assert.assertEquals
import org.junit.Test

class SatelliteServiceTest {
    private val app = "org.astermail.messages"

    @Test
    fun satellite_sms_can_resume_retry_without_voice_service() {
        assertEquals(true, ServiceAvailability.can_send(false, SatelliteSmsState.available, ServiceState.STATE_OUT_OF_SERVICE))
        assertEquals(false, ServiceAvailability.can_send(false, SatelliteSmsState.restricted, ServiceState.STATE_IN_SERVICE))
        assertEquals(false, ServiceAvailability.can_send(true, SatelliteSmsState.available, ServiceState.STATE_IN_SERVICE))
        assertEquals(false, ServiceAvailability.can_send(false, SatelliteSmsState.available, ServiceState.STATE_POWER_OFF))
        assertEquals(false, ServiceAvailability.can_send(false, SatelliteSmsState.available, ServiceState.STATE_EMERGENCY_ONLY))
    }

    @Test
    fun missing_satellite_information_preserves_normal_network_decisions() {
        assertEquals(true, ServiceAvailability.can_send(false, SatelliteSmsState.unknown, ServiceState.STATE_IN_SERVICE))
        assertEquals(false, ServiceAvailability.can_send(false, SatelliteSmsState.unknown, ServiceState.STATE_OUT_OF_SERVICE))
        assertEquals(null, ServiceAvailability.can_send(false, SatelliteSmsState.unknown, null))
    }

    @Test
    fun satellite_grace_period_is_bounded_to_the_current_send() {
        val start = 10_000_000L
        val cutoff = start + SmsRepository.satellite_wait_ms
        assertEquals(true, SmsRepository.is_pending_satellite_send(start - 10, start, cutoff - 1))
        assertEquals(false, SmsRepository.is_pending_satellite_send(start - 10, start, cutoff))
        assertEquals(false, SmsRepository.is_pending_satellite_send(start + 1, start, start + 5))
        assertEquals(false, SmsRepository.is_pending_satellite_send(start, 0, start))
        assertEquals(false, SmsRepository.is_pending_satellite_send(start, start, start - 1))
    }

    private fun state(
        connected: Boolean = true,
        emergency_only: Boolean = false,
        services: List<Int> = listOf(SERVICE_TYPE_SMS),
        apps: Array<String>? = null,
    ) = satellite_sms_capability(connected, emergency_only, services, apps, app)

    @Test
    fun terrestrial_sms_does_not_indicate_satellite_coverage() {
        assertEquals(SatelliteSmsState.unknown, state(connected = false))
        assertEquals(SatelliteSmsState.unknown, state(connected = false, apps = emptyArray()))
    }

    @Test
    fun connected_sms_requires_no_allowlist_on_older_devices() {
        assertEquals(SatelliteSmsState.available, state())
        assertEquals(SatelliteSmsState.available, state(services = listOf(SERVICE_TYPE_DATA, SERVICE_TYPE_SMS)))
    }

    @Test
    fun carrier_eligibility_checks_the_exact_installed_package() {
        assertEquals(SatelliteSmsState.available, state(apps = arrayOf("other", app)))
        assertEquals(SatelliteSmsState.restricted, state(apps = arrayOf("$app.debug")))
        assertEquals(SatelliteSmsState.restricted, state(apps = emptyArray()))
    }

    @Test
    fun emergency_coverage_does_not_imply_personal_texting() {
        assertEquals(SatelliteSmsState.restricted, state(emergency_only = true))
        assertEquals(SatelliteSmsState.restricted, state(services = listOf(SERVICE_TYPE_EMERGENCY)))
    }

    @Test
    fun missing_service_details_do_not_override_the_normal_route() {
        assertEquals(SatelliteSmsState.unknown, state(services = emptyList()))
        assertEquals(SatelliteSmsState.restricted, state(services = listOf(SERVICE_TYPE_MMS, SERVICE_TYPE_DATA)))
    }
}
