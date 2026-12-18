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

package org.astermail.messages.account.passkey

import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialProviderConfigurationException
import androidx.credentials.exceptions.GetCredentialUnsupportedException
import androidx.credentials.exceptions.NoCredentialException
import androidx.credentials.exceptions.domerrors.NotAllowedError
import androidx.credentials.exceptions.domerrors.SecurityError
import androidx.credentials.exceptions.publickeycredential.GetPublicKeyCredentialDomException
import org.junit.Assert.assertTrue
import org.junit.Test

class PasskeyFailureMappingTest {
    @Test
    fun no_credential_on_device_is_unavailable() {
        assertTrue(map_get_credential_failure(NoCredentialException()) is PasskeyUnavailableException)
    }

    @Test
    fun missing_or_unsupported_provider_is_unavailable() {
        assertTrue(map_get_credential_failure(GetCredentialProviderConfigurationException()) is PasskeyUnavailableException)
        assertTrue(map_get_credential_failure(GetCredentialUnsupportedException()) is PasskeyUnavailableException)
    }

    @Test
    fun user_cancel_is_cancelled() {
        assertTrue(map_get_credential_failure(GetCredentialCancellationException()) is PasskeyCancelledException)
    }

    @Test
    fun other_failures_are_failed() {
        assertTrue(map_get_credential_failure(IllegalStateException()) is PasskeyFailedException)
    }

    @Test
    fun app_not_linked_to_the_domain_is_unavailable() {
        assertTrue(map_get_credential_failure(GetPublicKeyCredentialDomException(SecurityError())) is PasskeyUnavailableException)
    }

    @Test
    fun dom_not_allowed_is_cancelled() {
        assertTrue(map_get_credential_failure(GetPublicKeyCredentialDomException(NotAllowedError())) is PasskeyCancelledException)
    }
}
