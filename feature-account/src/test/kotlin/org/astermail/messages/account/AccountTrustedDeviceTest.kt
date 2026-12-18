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

package org.astermail.messages.account

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AccountTrustedDeviceTest {
    @Test
    fun token_from_a_second_factor_sign_in_is_kept_only_when_the_user_chose_trust() {
        assertTrue(should_store_trusted_device_token(verifying = true, trust_device = true, presented_token = false))
        assertFalse(should_store_trusted_device_token(verifying = true, trust_device = false, presented_token = false))
        assertFalse(should_store_trusted_device_token(verifying = true, trust_device = false, presented_token = true))
    }

    @Test
    fun token_from_a_password_or_approval_sign_in_is_kept_only_as_a_renewal() {
        assertFalse(should_store_trusted_device_token(verifying = false, trust_device = false, presented_token = false))
        assertTrue(should_store_trusted_device_token(verifying = false, trust_device = false, presented_token = true))
    }

    @Test
    fun sign_out_clears_the_token_of_the_same_account_only() {
        assertTrue(trusted_device_belongs_to("alex@astermail.org", "alex@astermail.org"))
        assertTrue(trusted_device_belongs_to("alex@astermail.org", " Alex@AsterMail.org "))
        assertFalse(trusted_device_belongs_to("alex@astermail.org", "sam@astermail.org"))
        assertFalse(trusted_device_belongs_to(null, "alex@astermail.org"))
        assertFalse(trusted_device_belongs_to("alex@astermail.org", null))
    }
}
