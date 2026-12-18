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

package org.astermail.messages.sms.util

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ExternalAttachmentTest {
    @Test
    fun allows_documents_from_content_uris() {
        assertTrue(is_safe_external_attachment("content", "application/pdf", "report.pdf"))
        assertTrue(is_safe_external_attachment("content", "text/x-vcard; charset=utf-8", null))
    }

    @Test
    fun refuses_installable_types() {
        assertFalse(is_safe_external_attachment("content", "application/vnd.android.package-archive", "a.bin"))
        assertFalse(is_safe_external_attachment("content", "Application/VND.Android.Package-Archive", null))
        assertFalse(is_safe_external_attachment("content", "application/octet-stream", "update.APK"))
    }

    @Test
    fun refuses_other_schemes_and_missing_types() {
        assertFalse(is_safe_external_attachment("file", "application/pdf", "report.pdf"))
        assertFalse(is_safe_external_attachment(null, "application/pdf", null))
        assertFalse(is_safe_external_attachment("content", "", null))
        assertFalse(is_safe_external_attachment("content", "pdf", null))
    }

    @Test
    fun refuses_certificates_network_profiles_and_wildcard_types() {
        assertFalse(is_safe_external_attachment("content", "application/x-x509-ca-cert", "a.bin"))
        assertFalse(is_safe_external_attachment("content", "application/x-pkcs12", null))
        assertFalse(is_safe_external_attachment("content", "application/x-wifi-config", null))
        assertFalse(is_safe_external_attachment("content", "application/octet-stream", "root.CRT"))
        assertFalse(is_safe_external_attachment("content", "image/jpeg", "id.pfx"))
        assertFalse(is_safe_external_attachment("content", "*/*", "photo.jpg"))
        assertFalse(is_safe_external_attachment("content", "application/*", "doc"))
    }

    @Test
    fun refuses_standard_certificate_types() {
        assertFalse(is_safe_external_attachment("content", "application/pkix-cert", "document"))
        assertFalse(is_safe_external_attachment("content", "application/pkcs12", null))
        assertFalse(is_safe_external_attachment("content", "application/x-pkcs7-certificates", "a.bin"))
    }
}
