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

import android.provider.Telephony
import org.astermail.messages.sms.model.DeliveryState
import org.astermail.messages.sms.model.MessageBox
import org.junit.Assert.assertEquals
import org.junit.Test
import org.astermail.messages.sms.mms.MmsPdu

class DeliveryReportsTest {
    @Test
    fun single_part_completes_immediately() {
        val decision = SmsDeliveryAggregate.decide(null, 0, 1, Telephony.Sms.STATUS_COMPLETE)
        assertEquals(SmsDeliveryAggregate.Decision.write(Telephony.Sms.STATUS_COMPLETE, null), decision)
    }

    @Test
    fun multipart_waits_for_every_part() {
        val first = SmsDeliveryAggregate.decide(null, 0, 3, Telephony.Sms.STATUS_COMPLETE) as SmsDeliveryAggregate.Decision.track
        val repeat = SmsDeliveryAggregate.decide(first.state, 0, 3, Telephony.Sms.STATUS_COMPLETE) as SmsDeliveryAggregate.Decision.track
        assertEquals(first.state, repeat.state)
        val second = SmsDeliveryAggregate.decide(repeat.state, 2, 3, Telephony.Sms.STATUS_COMPLETE) as SmsDeliveryAggregate.Decision.track
        val last = SmsDeliveryAggregate.decide(second.state, 1, 3, Telephony.Sms.STATUS_COMPLETE)
        assertEquals(SmsDeliveryAggregate.Decision.write(Telephony.Sms.STATUS_COMPLETE, null), last)
    }

    @Test
    fun any_failed_part_fails_the_message() {
        val first = SmsDeliveryAggregate.decide(null, 0, 2, Telephony.Sms.STATUS_COMPLETE) as SmsDeliveryAggregate.Decision.track
        val failed = SmsDeliveryAggregate.decide(first.state, 1, 2, Telephony.Sms.STATUS_FAILED) as SmsDeliveryAggregate.Decision.write
        assertEquals(Telephony.Sms.STATUS_FAILED, failed.status)
        assertEquals(SmsDeliveryAggregate.Decision.keep, SmsDeliveryAggregate.decide(failed.state, 0, 2, Telephony.Sms.STATUS_COMPLETE))
    }

    @Test
    fun mms_status_maps_to_outcome() {
        assertEquals(DeliveryState.delivered, MmsDeliveryAggregate.outcome(MmsDeliveryAggregate.status_retrieved))
        assertEquals(DeliveryState.failed, MmsDeliveryAggregate.outcome(MmsDeliveryAggregate.status_rejected))
        assertEquals(DeliveryState.pending, MmsDeliveryAggregate.outcome(MmsDeliveryAggregate.status_deferred))
    }

    @Test
    fun group_mms_delivered_only_when_everyone_has_it() {
        val partial = mapOf("a" to DeliveryState.delivered)
        assertEquals(DeliveryState.pending, MmsDeliveryAggregate.combine(partial, 2))
        assertEquals(DeliveryState.delivered, MmsDeliveryAggregate.combine(partial + ("b" to DeliveryState.delivered), 2))
        assertEquals(DeliveryState.failed, MmsDeliveryAggregate.combine(partial + ("b" to DeliveryState.failed), 2))
    }

    @Test
    fun mms_without_report_request_never_claims_delivery() {
        assertEquals(DeliveryState.none, MmsDeliveryAggregate.delivery_state(MessageBox.sent, 0x81, MmsDeliveryAggregate.status_retrieved))
        assertEquals(DeliveryState.delivered, MmsDeliveryAggregate.delivery_state(MessageBox.sent, 0x80, MmsDeliveryAggregate.status_retrieved))
        assertEquals(DeliveryState.pending, MmsDeliveryAggregate.delivery_state(MessageBox.outbox, 0x80, 0))
    }

    @Test
    fun recipient_suffix_is_stripped() {
        assertEquals("+15550100", MmsPdu.strip_address("+15550100/TYPE=PLMN"))
    }

    @Test
    fun mms_report_must_name_a_recipient_of_the_message() {
        val recipients = listOf("+15550001111", "+15550002222")
        assertEquals("+15550002222", MmsDeliveryAggregate.recipient_key("+15550002222/TYPE=PLMN", recipients))
        assertEquals(null, MmsDeliveryAggregate.recipient_key("+15559998888", recipients))
        assertEquals(null, MmsDeliveryAggregate.recipient_key(null, recipients))
        assertEquals("+15550001111", MmsDeliveryAggregate.recipient_key(null, listOf("+15550001111")))
        assertEquals(null, MmsDeliveryAggregate.recipient_key("+15550001111", emptyList()))
    }
}
