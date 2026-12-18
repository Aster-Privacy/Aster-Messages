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

package org.astermail.messages.sms.ui.media

import android.content.ContentResolver
import android.content.Context
import android.content.Intent
import android.content.UriPermission
import android.content.pm.PackageManager
import android.net.Uri
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import java.io.ByteArrayInputStream
import java.io.File
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MediaSourceTest {
    private fun uri(host: String): Uri = mockk { every { authority } returns host }

    private fun context_with(result: Int): Context = mockk {
        every { checkUriPermission(any<Uri>(), any<Int>(), any<Int>(), Intent.FLAG_GRANT_READ_URI_PERMISSION) } returns result
    }

    @Test
    fun media_store_items_need_access_from_the_sender() {
        val denied = context_with(PackageManager.PERMISSION_DENIED)
        assertFalse(sender_granted_read(denied, uri("media")))
        assertFalse(sender_granted_read(denied, uri("MEDIA")))
        assertFalse(sender_granted_read(denied, uri("10@media")))
        assertTrue(sender_granted_read(context_with(PackageManager.PERMISSION_GRANTED), uri("media")))
    }

    @Test
    fun other_providers_decide_for_themselves() {
        val denied = context_with(PackageManager.PERMISSION_DENIED)
        assertTrue(sender_granted_read(denied, uri("com.example.gallery.provider")))
        assertTrue(sender_granted_read(denied, uri("com.android.externalstorage.documents")))
    }

    @Test
    fun kept_document_access_is_released() {
        val document = uri("com.android.externalstorage.documents")
        val kept = mockk<UriPermission> {
            every { isReadPermission } returns true
            every { uri } returns document
        }
        val resolver = mockk<ContentResolver>(relaxed = true) { every { persistedUriPermissions } returns listOf(kept) }
        val context = mockk<Context> { every { contentResolver } returns resolver }
        release_kept_document_access(context)
        verify(exactly = 1) { resolver.releasePersistableUriPermission(document, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
    }

    @Test
    fun picked_documents_are_not_kept_readable() {
        val screen = File("src/main/kotlin/org/astermail/messages/sms/ui/ThreadScreen.kt").readText()
        assertFalse(screen.contains("takePersistableUriPermission"))
    }

    @Test
    fun pasted_media_is_named_after_its_bytes() {
        val png = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A)
        assertEquals(sniffed_media.png, pasted_media_kind(png))
        assertEquals(sniffed_media.gif, pasted_media_kind("GIF89a".toByteArray()))
        assertNull(pasted_media_kind("<html><script>".toByteArray()))
        assertNull(pasted_media_kind("PK plain data".toByteArray()))
        assertNull(pasted_media_kind(ByteArray(0)))
    }

    @Test
    fun header_is_read_without_losing_short_files() {
        assertArrayEquals(byteArrayOf(1, 2, 3), read_header(ByteArrayInputStream(byteArrayOf(1, 2, 3))))
        assertEquals(sniff_header_bytes, read_header(ByteArrayInputStream(ByteArray(500))).size)
    }
}
