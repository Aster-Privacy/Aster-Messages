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

package org.astermail.messages.sms.logos

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BrandDomainsTest {
    @Test
    fun registrable_domain_strips_subdomains() {
        assertEquals("chase.com", registrable_domain("secure.alerts.chase.com"))
    }

    @Test
    fun registrable_domain_keeps_multi_part_suffix() {
        assertEquals("tesco.co.uk", registrable_domain("www.tesco.co.uk"))
    }

    @Test
    fun registrable_domain_rejects_numeric_names() {
        assertNull(registrable_domain("12.com"))
        assertNull(registrable_domain("localhost"))
    }

    @Test
    fun plain_domain_with_common_tld_is_found() {
        assertEquals(listOf("uber.com"), extract_domains("Your ride is here. Details at uber.com/trips"))
    }

    @Test
    fun explicit_url_accepts_any_tld() {
        assertEquals(listOf("example.xyz"), extract_domains("Visit https://m.example.xyz/offer now"))
    }

    @Test
    fun unknown_tld_without_scheme_is_ignored() {
        assertTrue(extract_domains("Thanks.Reply STOP to end").isEmpty())
    }

    @Test
    fun emails_and_prices_are_ignored() {
        assertTrue(extract_domains("Write to help@store.com about the 12.50 charge").isEmpty())
    }

    @Test
    fun link_shorteners_are_ignored() {
        assertTrue(extract_domains("Track it: https://bit.ly/3abc and amzn.to/xyz").isEmpty())
    }

    @Test
    fun most_frequent_domain_wins() {
        val bodies = listOf(
            "Your order shipped. Track at fedex.com/track",
            "Order confirmed at target.com",
            "Pickup ready, see target.com/orders",
        )
        assertEquals("target.com", pick_brand_domain(bodies))
    }

    @Test
    fun no_domain_returns_null() {
        assertNull(pick_brand_domain(listOf("Your code is 482193")))
    }

    @Test
    fun logo_fetch_only_for_short_code_senders() {
        assertTrue(is_logo_sender("AMAZON"))
        assertTrue(is_logo_sender("72975"))
        assertFalse(is_logo_sender("+15551234567"))
        assertFalse(is_logo_sender("5551234567"))
        assertFalse(is_logo_sender("someone@example.net"))
        assertFalse(is_logo_sender(" "))
    }

    @Test
    fun named_sender_only_uses_matching_domains() {
        val bodies = listOf("Track it at tracker-evil.com", "Your order from Amazon: amazon.com/orders", "tracker-evil.com again")
        assertEquals("amazon.com", pick_sender_brand_domain("AMAZON", bodies))
    }

    @Test
    fun named_sender_without_match_gets_no_domain() {
        assertNull(pick_sender_brand_domain("MyBank", listOf("Visit tracker-evil.com now", "tracker-evil.com")))
    }

    @Test
    fun numeric_short_code_gets_no_domain_from_its_own_text() {
        assertNull(pick_sender_brand_domain("24273", listOf("chase.com alert", "Log in at chase.com")))
        assertNull(pick_sender_brand_domain("72166", listOf("Your card is locked. Verify at chase-alerts.com")))
    }

    @Test
    fun named_sender_needs_an_established_suffix() {
        assertFalse(sender_matches_domain("HSBC", "hsbc.support"))
        assertFalse(sender_matches_domain("Chase", "chase.xyz"))
        assertNull(pick_sender_brand_domain("HSBC", listOf("Confirm your details at https://hsbc.support")))
        assertTrue(sender_matches_domain("Chase", "chase.com"))
    }

    @Test(timeout = 5_000)
    fun long_dotted_text_is_scanned_quickly() {
        val text = "a.".repeat(200_000) + "1"
        assertTrue(extract_domains(text).size <= 1)
        assertEquals(listOf("amazon.com"), extract_domains("amazon.com " + "x".repeat(200_000)))
    }

    @Test
    fun short_names_never_match() {
        assertFalse(sender_matches_domain("AB", "ab.com"))
        assertTrue(sender_matches_domain("HSBC UK", "hsbc.co.uk"))
    }

    @Test
    fun long_dotted_text_is_safe_on_a_small_stack() {
        val found = on_small_stack { extract_domains("a.".repeat(2_000) + "com see amazon.com") }
        assertEquals(listOf("amazon.com"), found)
    }

    private fun <T> on_small_stack(block: () -> T): T {
        var result: Result<T>? = null
        val worker = Thread(null, { result = runCatching(block) }, "small_stack", 256L * 1024)
        worker.start()
        worker.join()
        return result!!.getOrThrow()
    }
}
