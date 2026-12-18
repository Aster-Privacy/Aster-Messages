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

import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AccountProfileLimitsTest {
    private fun image_client(body: ByteArray, requested: MutableList<String> = mutableListOf()): OkHttpClient =
        OkHttpClient.Builder().addInterceptor(Interceptor { chain ->
            requested.add(chain.request().url.toString())
            Response.Builder()
                .request(chain.request())
                .protocol(Protocol.HTTP_1_1)
                .code(200)
                .message("ok")
                .body(body.toResponseBody("image/png".toMediaType()))
                .build()
        }).build()

    @Test
    fun oversized_display_names_are_cut_to_the_limit() {
        val name = clean_profile_name("a".repeat(20 * 1024 * 1024))
        assertEquals(profile_name_max_chars, name!!.length)
        assertEquals("Alex", clean_profile_name("  Alex  "))
        assertNull(clean_profile_name("   "))
    }

    @Test
    fun oversized_colors_and_pictures_are_dropped() {
        assertNull(clean_profile_color("#" + "f".repeat(1024)))
        assertEquals("#3366ff", clean_profile_color("#3366ff"))
        assertNull(clean_profile_picture("data:image/png;base64," + "A".repeat(account_picture_max_chars)))
        assertEquals("data:image/png;base64,AAAA", clean_profile_picture("data:image/png;base64,AAAA"))
    }

    @Test
    fun only_aster_hosted_pictures_are_kept() {
        assertEquals("https://app.astermail.org/p.png", clean_profile_picture("https://app.astermail.org/p.png"))
        assertNull(clean_profile_picture("https://tracker.example/u/1.png"))
        assertNull(clean_profile_picture("https://astermail.org.tracker.example/p.png"))
        assertNull(clean_profile_picture("http://app.astermail.org/p.png"))
        assertNull(clean_profile_picture("data:text/html;base64,AAAA"))
    }

    @Test
    fun stored_profiles_with_hostile_values_are_cleaned_on_read() {
        val profile = clean_profile("b".repeat(5_000), "x".repeat(64), "https://tracker.example/a.png")!!
        assertEquals(profile_name_max_chars, profile.display_name!!.length)
        assertNull(profile.profile_color)
        assertNull(profile.profile_picture)
        assertNull(clean_profile(null, "  ", "https://tracker.example/a.png"))
    }

    @Test
    fun picture_downloads_stop_at_the_byte_limit() {
        val small = ByteArray(1024) { 7 }
        assertArrayEquals(small, fetch_account_picture(image_client(small), "https://app.astermail.org/p.png"))
        val huge = ByteArray(2048) { 7 }
        assertNull(fetch_account_picture(image_client(huge), "https://app.astermail.org/p.png", max_bytes = 1024))
    }

    @Test
    fun picture_downloads_never_reach_other_hosts() {
        val requested = mutableListOf<String>()
        assertNull(fetch_account_picture(image_client(ByteArray(8), requested), "https://tracker.example/u/1.png"))
        assertTrue(requested.isEmpty())
    }
}
