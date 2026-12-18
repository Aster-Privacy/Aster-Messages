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
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class OtpDetectorTest {
    @Test
    fun emulator_gate_message_is_detected() {
        assertEquals("482193", OtpDetector.detect("Your code is 482193"))
    }

    @Test
    fun prefixed_code_is_detected() {
        assertEquals("123456", OtpDetector.detect("G-123456 is your verification code"))
    }

    @Test
    fun spaced_six_digit_code_is_detected() {
        assertEquals("123456", OtpDetector.detect("Your verification code is 123 456"))
    }

    @Test
    fun four_digit_pin_is_detected() {
        assertEquals("4821", OtpDetector.detect("Your PIN is 4821. Do not share it."))
    }

    @Test
    fun year_is_not_a_code() {
        assertNull(OtpDetector.detect("Your code expires in 2026"))
    }

    @Test
    fun plain_conversation_is_not_otp() {
        assertNull(OtpDetector.detect("Hello"))
        assertNull(OtpDetector.detect("See you at 1830 tonight"))
        assertFalse(OtpDetector.is_otp("Call me at 5551234"))
    }

    @Test
    fun localized_keywords_are_detected() {
        assertEquals("739201", OtpDetector.detect("验证码 739201"))
        assertEquals("55123", OtpDetector.detect("Ваш код: 55123"))
    }

    @Test
    fun otp_from_unknown_short_code_is_still_otp() {
        assertTrue(OtpDetector.is_otp("Your code is 482193"))
        assertTrue(OtpDetector.is_otp("18005550199: Your code is 482193"))
    }

    @Test
    fun dashed_and_spaced_groups_are_joined() {
        assertEquals("12345678", OtpDetector.detect("Your verification code is 1234-5678"))
        assertEquals("123456", OtpDetector.detect("123-456 is your Acme code"))
        assertEquals("482913", OtpDetector.detect("Your Acme code: 482 913."))
    }

    @Test
    fun long_numeric_code_next_to_keyword_is_detected() {
        assertEquals("9876543210", OtpDetector.detect("Your verification code is 9876543210"))
    }

    @Test
    fun alphanumeric_codes_are_detected() {
        assertEquals("X7K9P2", OtpDetector.detect("Your code is X7K9P2"))
        assertEquals("A1B2C3", OtpDetector.detect("Use code: A1B2C3 to sign in"))
    }

    @Test
    fun common_english_phrasings_are_detected() {
        assertEquals("004721", OtpDetector.detect("Your one-time passcode: 004721"))
        assertEquals("5829", OtpDetector.detect("Acme OTP is 5829 and is valid for 10 minutes"))
        assertEquals("661204", OtpDetector.detect("Use 661204 to verify your account. It expires in 5 minutes."))
        assertEquals("310448", OtpDetector.detect("Your 2FA code:310448"))
    }

    @Test
    fun more_localized_keywords_are_detected() {
        assertEquals("482193", OtpDetector.detect("Код подтверждения: 482193"))
        assertEquals("381920", OtpDetector.detect("Tu código de verificación es 381920"))
        assertEquals("552311", OtpDetector.detect("Ihr Bestätigungscode lautet 552311"))
        assertEquals("739201", OtpDetector.detect("您的验证码是739201，5分钟内有效。"))
        assertEquals("482913", OtpDetector.detect("認証コード：482913"))
        assertEquals("482913", OtpDetector.detect("인증번호 [482913]"))
        assertEquals("190284", OtpDetector.detect("Votre code de vérification est 190284"))
    }

    @Test
    fun keyword_nearest_code_wins_over_other_numbers() {
        assertEquals("482193", OtpDetector.detect("Order 55512345 update. Your verification code is 482193."))
    }

    @Test
    fun phone_numbers_are_not_codes() {
        assertNull(OtpDetector.detect("Call 555-123-4567 to verify your account"))
        assertNull(OtpDetector.detect("Contact us at +1 800 555 0199 for your code"))
        assertNull(OtpDetector.detect("Your verification code was sent to 9876543210"))
    }

    @Test
    fun amounts_are_not_codes() {
        assertNull(OtpDetector.detect("Your payment of $1250 needs verification"))
        assertNull(OtpDetector.detect("Transfer of 5000 USD needs verification"))
        assertNull(OtpDetector.detect("Verification fee Rs. 1500"))
        assertNull(OtpDetector.detect("Your balance is 15000 after the PIN change"))
    }

    @Test
    fun dates_are_not_codes() {
        assertNull(OtpDetector.detect("Your verification appointment is on 12/05/2026"))
        assertNull(OtpDetector.detect("Verification appointment on 2026-09-11"))
    }

    @Test
    fun order_and_tracking_numbers_are_not_codes() {
        assertNull(OtpDetector.detect("Verify your order 12345678 before it ships"))
        assertNull(OtpDetector.detect("Tracking code 1Z999AA10123456784"))
        assertNull(OtpDetector.detect("Your PIN reset for card ending in 4821 is complete"))
        assertNull(OtpDetector.detect("Your tracking number is 1234567890 and your code was used"))
    }

    @Test
    fun promo_codes_are_not_codes() {
        assertNull(OtpDetector.detect("Use promo code SAVE20 for 20% off"))
    }

    @Test(timeout = 5_000)
    fun many_cues_finish_quickly() {
        assertEquals("123456", OtpDetector.detect("code 123456 " + "code ".repeat(50_000)))
    }

    @Test(timeout = 5_000)
    fun long_space_runs_finish_quickly() {
        OtpDetector.detect("code order" + " ".repeat(3_000) + "(4821) ".repeat(3_000))
        OtpDetector.detect("code " + "(4821) ".repeat(30_000))
        OtpDetector.detect("code " + "4821 x ".repeat(30_000))
    }

    @Test
    fun code_before_long_tail_is_detected() {
        assertEquals("482193", OtpDetector.detect("Your code is 482193. " + "x ".repeat(10_000)))
    }

    @Test
    fun excluded_prefix_still_applies_across_spaces() {
        assertNull(OtpDetector.detect("Your PIN reset for card ending in      4821 is complete"))
    }
}
