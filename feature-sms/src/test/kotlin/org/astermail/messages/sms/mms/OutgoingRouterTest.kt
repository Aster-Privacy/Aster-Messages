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

import org.junit.Assert.assertEquals
import org.junit.Test

class OutgoingRouterTest {
    @Test
    fun single_recipient_text_goes_as_sms() {
        assertEquals(OutgoingRoute.sms_each, OutgoingRouter.route(1, has_attachments = false, has_subject = false, group_mms = true))
        assertEquals(OutgoingRoute.sms_each, OutgoingRouter.route(1, has_attachments = false, has_subject = false, group_mms = false))
    }

    @Test
    fun group_with_group_mms_enabled_is_one_mms() {
        assertEquals(OutgoingRoute.mms_single, OutgoingRouter.route(2, has_attachments = false, has_subject = false, group_mms = true))
        assertEquals(OutgoingRoute.mms_single, OutgoingRouter.route(5, has_attachments = false, has_subject = false, group_mms = true))
    }

    @Test
    fun group_with_group_mms_disabled_is_individual_sms() {
        assertEquals(OutgoingRoute.sms_each, OutgoingRouter.route(2, has_attachments = false, has_subject = false, group_mms = false))
        assertEquals(OutgoingRoute.sms_each, OutgoingRouter.route(5, has_attachments = false, has_subject = false, group_mms = false))
    }

    @Test
    fun attachments_force_mms_regardless_of_setting() {
        assertEquals(OutgoingRoute.mms_single, OutgoingRouter.route(1, has_attachments = true, has_subject = false, group_mms = false))
        assertEquals(OutgoingRoute.mms_single, OutgoingRouter.route(3, has_attachments = true, has_subject = false, group_mms = true))
    }

    @Test
    fun media_to_several_recipients_with_group_mms_off_goes_one_by_one() {
        assertEquals(OutgoingRoute.mms_each, OutgoingRouter.route(3, has_attachments = true, has_subject = false, group_mms = false))
        assertEquals(OutgoingRoute.mms_each, OutgoingRouter.route(2, has_attachments = false, has_subject = true, group_mms = false))
        assertEquals(OutgoingRoute.mms_each, OutgoingRouter.route(listOf("+15550001111", "+15550002222"), null, 1, null, false))
    }

    @Test
    fun subject_forces_mms() {
        assertEquals(OutgoingRoute.mms_single, OutgoingRouter.route(1, has_attachments = false, has_subject = true, group_mms = false))
    }

    @Test
    fun list_overload_ignores_blank_recipients() {
        assertEquals(OutgoingRoute.sms_each, OutgoingRouter.route(listOf("+15550001111", " ", ""), "hi", 0, null, true))
        assertEquals(OutgoingRoute.mms_single, OutgoingRouter.route(listOf("+15550001111", "+15550002222"), "hi", 0, null, true))
        assertEquals(OutgoingRoute.mms_single, OutgoingRouter.route(listOf("+15550001111"), null, 1, null, false))
        assertEquals(OutgoingRoute.sms_each, OutgoingRouter.route(listOf("+15550001111"), "text", 0, "  ", true))
    }

    @Test
    fun email_recipient_goes_as_mms() {
        assertEquals(OutgoingRoute.mms_single, OutgoingRouter.route(listOf("4321@example.com"), "hi", 0, null, false))
        assertEquals(OutgoingRoute.mms_each, OutgoingRouter.route(listOf("+15550001111", "a@example.com"), "hi", 0, null, false))
    }
}
