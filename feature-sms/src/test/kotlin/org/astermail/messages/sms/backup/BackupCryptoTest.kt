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


package org.astermail.messages.sms.backup

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.security.SecureRandom
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

class BackupCryptoTest {
    private val kdf = BackupKdf { passphrase, salt, iterations ->
        val chars = String(passphrase, Charsets.UTF_8).toCharArray()
        val spec = PBEKeySpec(chars, salt, iterations * 1000, 256)
        SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
    }

    private val passphrase = "correct horse battery"

    private fun encrypt(plain: ByteArray, secret: String = passphrase): ByteArray {
        val out = ByteArrayOutputStream()
        BackupCrypto.encrypting_stream(out, secret.toCharArray(), kdf, SecureRandom()).use { it.write(plain) }
        return out.toByteArray()
    }

    private fun decrypt(sealed: ByteArray, secret: String = passphrase): ByteArray =
        BackupCrypto.decrypting_stream(ByteArrayInputStream(sealed), secret.toCharArray(), kdf).use { it.readBytes() }

    private fun sample(size: Int): ByteArray = ByteArray(size) { (it * 31 + 7).toByte() }

    @Test
    fun round_trips_across_chunk_boundaries() {
        val sizes = listOf(0, 1, 100, BackupCrypto.chunk_size - 1, BackupCrypto.chunk_size, BackupCrypto.chunk_size + 1, BackupCrypto.chunk_size * 3 + 5)
        for (size in sizes) {
            val plain = sample(size)
            assertArrayEquals("size $size", plain, decrypt(encrypt(plain)))
        }
    }

    @Test
    fun round_trips_byte_by_byte_writes() {
        val plain = "{\"sms\":[],\"mms\":[]}".toByteArray()
        val out = ByteArrayOutputStream()
        BackupCrypto.encrypting_stream(out, passphrase.toCharArray(), kdf).use { stream -> plain.forEach { stream.write(it.toInt()) } }
        assertArrayEquals(plain, decrypt(out.toByteArray()))
    }

    @Test
    fun output_is_marked_and_does_not_contain_plaintext() {
        val plain = "secret message body".toByteArray()
        val sealed = encrypt(plain)
        assertTrue(BackupCrypto.is_encrypted(sealed))
        assertFalse(String(sealed, Charsets.ISO_8859_1).contains("secret message body"))
        assertFalse(BackupCrypto.is_encrypted("{\"sms\":[]}".toByteArray()))
        assertFalse(BackupCrypto.is_encrypted(ByteArray(3)))
    }

    @Test
    fun same_input_encrypts_differently() {
        val plain = sample(500)
        assertFalse(encrypt(plain).contentEquals(encrypt(plain)))
    }

    @Test
    fun wrong_passphrase_is_reported() {
        val sealed = encrypt(sample(1000))
        assertThrows(BackupPassphraseWrong::class.java) { decrypt(sealed, "incorrect passphrase") }
    }

    @Test
    fun short_passphrase_is_rejected() {
        assertThrows(IllegalArgumentException::class.java) { encrypt(sample(10), "short") }
    }

    @Test
    fun truncated_backup_is_corrupt() {
        val sealed = encrypt(sample(BackupCrypto.chunk_size * 2 + 10))
        assertThrows(BackupCorrupt::class.java) { decrypt(sealed.copyOf(sealed.size - 1)) }
        val boundary = header_and_check() + 2 * (4 + BackupCrypto.chunk_size + 16)
        assertThrows(BackupCorrupt::class.java) { decrypt(sealed.copyOf(boundary)) }
        assertThrows(BackupCorrupt::class.java) { decrypt(sealed.copyOf(header_and_check())) }
        assertThrows(BackupCorrupt::class.java) { decrypt(sealed.copyOf(10)) }
    }

    @Test
    fun tampered_chunk_is_corrupt() {
        val sealed = encrypt(sample(300))
        sealed[sealed.size - 20] = (sealed[sealed.size - 20].toInt() xor 1).toByte()
        assertThrows(BackupCorrupt::class.java) { decrypt(sealed) }
    }

    @Test
    fun tampered_header_is_rejected() {
        val sealed = encrypt(sample(300))
        sealed[20] = (sealed[20].toInt() xor 1).toByte()
        assertThrows(BackupPassphraseWrong::class.java) { decrypt(sealed) }
        val cost = encrypt(sample(300))
        ByteBuffer.wrap(cost).putInt(10, 1000)
        assertThrows(BackupCorrupt::class.java) { decrypt(cost) }
    }

    @Test
    fun trailing_data_is_corrupt() {
        val sealed = encrypt(sample(300)) + byteArrayOf(1, 2, 3)
        assertThrows(BackupCorrupt::class.java) { decrypt(sealed) }
    }

    @Test
    fun reordered_chunks_are_corrupt() {
        val plain = sample(BackupCrypto.chunk_size * 2 + 10)
        val sealed = encrypt(plain)
        val start = header_and_check()
        val record = 4 + BackupCrypto.chunk_size + 16
        val swapped = sealed.copyOf()
        System.arraycopy(sealed, start, swapped, start + record, record)
        System.arraycopy(sealed, start + record, swapped, start, record)
        assertThrows(BackupCorrupt::class.java) { decrypt(swapped) }
    }

    @Test
    fun decrypted_size_matches() {
        val plain = sample(12345)
        assertEquals(plain.size, decrypt(encrypt(plain)).size)
    }

    private fun header_and_check(): Int = 8 + 1 + 1 + 4 + 16 + 7 + 16
}
