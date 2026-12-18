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

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TrackingDetectorTest {

    private fun found(text: String): List<Pair<String, Carrier>> =
        find_tracking_numbers(text).map { it.number to it.carrier }

    private fun assert_single(text: String, number: String, carrier: Carrier) {
        assertEquals(listOf(number to carrier), found(text))
    }

    private fun assert_none(text: String) {
        assertEquals(emptyList<Pair<String, Carrier>>(), found(text))
    }

    @Test
    fun ups_1z_without_keyword() {
        assert_single("1Z879E930346834440", "1Z879E930346834440", Carrier.ups)
        assert_single("Order update: 1Z410E7W0392751591 arrives Friday", "1Z410E7W0392751591", Carrier.ups)
        assert_single("Your ups package 1Z5R89390357567127", "1Z5R89390357567127", Carrier.ups)
        assert_single("Sample 1ZXX3150YW44070023 here", "1ZXX3150YW44070023", Carrier.ups)
    }

    @Test
    fun ups_1z_bad_check_digit_rejected() {
        assert_none("Order update: 1Z1111111111111111 arrives Friday")
        assert_none("Order update: 1Z5R89390357567128 arrives Friday")
    }

    @Test
    fun ups_lowercase_rejected() {
        assert_none("Order code 1z5r89390357567127 here")
    }

    @Test
    fun ups_spaced_groups_joined() {
        val matches = find_tracking_numbers("UPS: 1Z 8V9 2A7 03 6720 3024 on the way")
        assertEquals(1, matches.size)
        assertEquals("1Z8V92A70367203024", matches[0].number)
        assertEquals(5..27, matches[0].range)
    }

    @Test
    fun range_and_url_point_at_number() {
        val text = "Your package 1Z5R89390357567127 is out for delivery"
        val match = find_tracking_numbers(text).single()
        assertEquals(13..30, match.range)
        assertEquals("1Z5R89390357567127", text.substring(match.range))
        assertEquals("https://www.ups.com/track?tracknum=1Z5R89390357567127", match.url)
    }

    @Test
    fun amazon_tba_without_keyword() {
        assert_single("Ref TBA000000000000 here", "TBA000000000000", Carrier.amazon)
        assert_single("Delivered TBM502887274000 today", "TBM502887274000", Carrier.amazon)
    }

    @Test
    fun s10_routes_by_country() {
        assert_single("Reference RB123456785GB for your item", "RB123456785GB", Carrier.royal_mail)
        assert_single("Reference RB123456785US for your item", "RB123456785US", Carrier.usps)
        assert_single("Reference RR123456785CA for your item", "RR123456785CA", Carrier.canada_post)
        assert_single("Reference RR123456785AU for your item", "RR123456785AU", Carrier.australia_post)
        assert_single("Reference LZ123456785CN for your item", "LZ123456785CN", Carrier.other_upu)
    }

    @Test
    fun s10_spaced_groups_joined() {
        assert_single("Reference EE 123 456 785 US for your item", "EE123456785US", Carrier.usps)
    }

    @Test
    fun s10_bad_check_or_country_rejected() {
        assert_none("Reference RB123456786US for your item")
        assert_none("Reference RB123456785XX for your item")
    }

    @Test
    fun s10_urls_stay_on_official_sites() {
        val royal = find_tracking_numbers("Reference RB123456785GB").single()
        assertEquals("https://www.royalmail.com/track-your-item#/tracking-results/RB123456785GB", royal.url)
        val other = find_tracking_numbers("Reference LZ123456785CN").single()
        assertEquals("https://tools.usps.com/go/TrackConfirmAction?tLabels=LZ123456785CN", other.url)
    }

    @Test
    fun usps_impb_without_keyword() {
        assert_single("Order 9405803699300124287899 is coming", "9405803699300124287899", Carrier.usps)
        assert_single("Your USPS label 9400111206206406260787 was created", "9400111206206406260787", Carrier.usps)
        assert_single("Scan 92748931507708513018050063 now", "92748931507708513018050063", Carrier.usps)
        assert_single("9400 1112 0620 6406 2607 87", "9400111206206406260787", Carrier.usps)
    }

    @Test
    fun usps_routing_prefix_stripped() {
        val match = find_tracking_numbers("Scan 42010001 9400111206206406260787 now").single()
        assertEquals("9400111206206406260787", match.number)
        assertEquals(5..35, match.range)
    }

    @Test
    fun usps_impb_bad_check_rejected() {
        assert_none("Order 9434611206206407667131 is coming")
    }

    @Test
    fun smartpost_prefers_mentioned_fedex() {
        assert_single("FedEx SmartPost 9261292700768711948021", "9261292700768711948021", Carrier.fedex)
        assert_single("Label 9261292700768711948021", "9261292700768711948021", Carrier.usps)
    }

    @Test
    fun fedex_ground_96() {
        assert_single("FedEx 9611020987654312345672 arrives", "9611020987654312345672", Carrier.fedex)
        assert_none("Order 9600000000000000000001 is coming")
    }

    @Test
    fun fedex_express_12_needs_keyword() {
        assert_single("FedEx tracking 986578788855", "986578788855", Carrier.fedex)
        assert_single("Your shipment 477179081230 is in transit", "477179081230", Carrier.fedex)
        assert_none("Your invoice 986578788855 is ready")
        assert_none("Your shipment 996578788855 is in transit")
    }

    @Test
    fun fedex_ground_15_and_sscc() {
        assert_single("Package 041441760228964 left the facility", "041441760228964", Carrier.fedex)
        assert_single("Parcel 000123450000000027 scanned", "000123450000000027", Carrier.fedex)
        assert_none("Package 568283610012732 left the facility")
    }

    @Test
    fun canada_post_16() {
        assert_single("Canada Post tracking 7035114477138472", "7035114477138472", Carrier.canada_post)
        assert_none("Canada Post tracking 0073938000549292")
    }

    @Test
    fun usps_20_with_and_without_91() {
        assert_single("USPS tracking 71123456789123456787", "71123456789123456787", Carrier.usps)
        assert_single("Tracking 71969010756003077385", "71969010756003077385", Carrier.usps)
        assert_none("Tracking 71969010756003077386")
    }

    @Test
    fun dhl_express_needs_dhl_mention() {
        assert_single("DHL waybill 3318810025 is on its way", "3318810025", Carrier.dhl)
        assert_single("DHL waybill 73891051146 is on its way", "73891051146", Carrier.dhl)
        assert_none("DHL waybill 3318810034 is on its way")
        assert_none("Tracking 3318810025 is on its way")
    }

    @Test
    fun ontrac_needs_keyword() {
        assert_single("OnTrac tracking C11031500001879", "C11031500001879", Carrier.ontrac)
        assert_single("Shipment D10011354453707 delivered", "D10011354453707", Carrier.ontrac)
        assert_none("Shipment C11031500001889 delivered")
        assert_none("Ref C11031500001879 received")
    }

    @Test
    fun lasership_formats() {
        assert_single("LaserShip 1LS717793482164", "1LS717793482164", Carrier.lasership)
        assert_single("Ref 1LSCXVE005BUEFX here", "1LSCXVE005BUEFX", Carrier.lasership)
        assert_single("Shipment LX17635036 delivered", "LX17635036", Carrier.lasership)
        assert_none("Ref LX17635036 seen")
    }

    @Test
    fun dhl_ecommerce_gm() {
        assert_single("Ref GM2951173225174494 seen", "GM2951173225174494", Carrier.dhl_ecommerce)
    }

    @Test
    fun purolator_needs_mention() {
        assert_single("Purolator shipment 320595463938", "320595463938", Carrier.purolator)
        assert_single("Purolator shipment ABC123456789", "ABC123456789", Carrier.purolator)
        assert_none("Purolator shipment 320595463939")
        assert_none("Tracking ABC123456789 today")
    }

    @Test
    fun ups_waybill_needs_ups_mention() {
        assert_single("UPS shipment K1506235620 delivered", "K1506235620", Carrier.ups)
        assert_none("UPS shipment K1506235622 delivered")
        assert_none("Shipment K1506235620 delivered")
    }

    @Test
    fun ambiguous_number_rejected_when_other_carrier_named() {
        assert_none("UPS shipment 986578788855 today")
    }

    @Test
    fun multiple_numbers_in_order() {
        assertEquals(
            listOf("1Z5R89390357567127" to Carrier.ups, "TBA000000000000" to Carrier.amazon),
            found("Two parcels: 1Z5R89390357567127 and TBA000000000000"),
        )
    }

    @Test
    fun numbers_inside_urls_and_emails_ignored() {
        assert_none("Track at https://www.ups.com/track?tracknum=1Z5R89390357567127")
        assert_none("Track at ups.com/track/1Z5R89390357567127 now")
        assert_none("Mail 1Z5R89390357567127@example.com now")
    }

    @Test
    fun phone_numbers_ignored() {
        assert_none("Call our shipping desk at +1 555 123 4567")
        assert_none("Shipping questions? (555) 123-4567")
        assert_none("Delivery driver +44 7911 123456")
        assert_none("Package help: call 18005551234")
        assert_none("DHL delivery, call us at 3318810025")
        assert_single("DHL delivery, number 3318810025", "3318810025", Carrier.dhl)
    }

    @Test
    fun codes_prices_and_dates_ignored() {
        assert_none("Your delivery code is 482913")
        assert_none("Shipping total $1234567890.50")
        assert_none("Delivered on 2026-09-11 at 10:30")
        assert_none("")
        assert_none("short")
    }

    @Test
    fun numbers_glued_to_other_text_ignored() {
        assert_none("Shipment id 986578788855123 today")
        assert_none("Package 1Z5R89390357567127X today")
        assert_none("Package X1Z5R89390357567127 today")
    }

    @Test
    fun tracking_url_encodes_number() {
        assertEquals("https://www.royalmail.com/track-your-item#/tracking-results/A+B%2FC", tracking_url(Carrier.royal_mail, "A B/C"))
        assertEquals("https://www.fedex.com/fedextrack/?trknbr=986578788855", tracking_url(Carrier.fedex, "986578788855"))
    }

    @Test
    fun every_carrier_url_is_https() {
        Carrier.entries.forEach { carrier ->
            assertTrue(tracking_url(carrier, "X1").startsWith("https://"))
        }
    }

    @Test(timeout = 5_000)
    fun long_dotted_run_finishes_quickly() {
        assert_none("a.".repeat(20_000))
        assert_single("track " + "a.b".repeat(2_000) + " 1Z5R89390357567127", "1Z5R89390357567127", Carrier.ups)
    }

    @Test(timeout = 5_000)
    fun many_addresses_finish_quickly() {
        found("Your ups package 1Z5R89390357567127 " + "x@y.zz 1Z5R89390357567127 ".repeat(60_000))
    }

    @Test
    fun number_inside_link_is_still_skipped() {
        assert_none("Track it at https://example.com/t/1Z5R89390357567127 today")
        assert_single("Track 1Z5R89390357567127 or mail help@example.com", "1Z5R89390357567127", Carrier.ups)
    }
}
