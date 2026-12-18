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

import java.io.BufferedInputStream
import java.io.DataInputStream
import java.io.EOFException
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.nio.ByteBuffer
import java.nio.CharBuffer
import java.security.GeneralSecurityException
import java.security.SecureRandom
import java.util.Arrays
import javax.crypto.AEADBadTagException
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

fun interface BackupKdf {
    fun derive(passphrase: ByteArray, salt: ByteArray, iterations: Int): ByteArray
}

open class BackupCryptoException(message: String, cause: Throwable? = null) : IOException(message, cause)

class BackupPassphraseRequired : BackupCryptoException("backup passphrase required")

class BackupPassphraseWrong(cause: Throwable? = null) : BackupCryptoException("backup passphrase wrong", cause)

class BackupCorrupt(message: String, cause: Throwable? = null) : BackupCryptoException(message, cause)

object BackupCrypto {
    const val min_passphrase_length = 8
    const val default_iterations = 3
    const val chunk_size = 64 * 1024

    private val magic = "ASTERBAK".toByteArray(Charsets.US_ASCII)
    private const val version: Byte = 1
    private const val kdf_argon2id: Byte = 1
    private const val min_iterations = 3
    private const val max_iterations = 10
    private const val salt_length = 16
    private const val prefix_length = 7
    private const val key_length = 32
    private const val tag_bits = 128
    private const val tag_length = tag_bits / 8
    private const val flag_more: Byte = 0
    private const val flag_last: Byte = 1
    private const val flag_check: Byte = 2
    private const val transformation = "AES/GCM/NoPadding"
    private const val header_length = 8 + 1 + 1 + 4 + salt_length + prefix_length

    fun is_encrypted(head: ByteArray, length: Int = head.size): Boolean =
        length >= magic.size && magic.indices.all { head[it] == magic[it] }

    fun encrypting_stream(
        output: OutputStream,
        passphrase: CharArray,
        kdf: BackupKdf,
        random: SecureRandom = SecureRandom(),
        iterations: Int = default_iterations,
    ): OutputStream {
        require(passphrase.size >= min_passphrase_length) { "passphrase too short" }
        require(iterations in min_iterations..max_iterations) { "iterations out of range" }
        val salt = ByteArray(salt_length).also(random::nextBytes)
        val prefix = ByteArray(prefix_length).also(random::nextBytes)
        val header = ByteBuffer.allocate(header_length)
            .put(magic).put(version).put(kdf_argon2id).putInt(iterations).put(salt).put(prefix)
            .array()
        val key = derive_key(passphrase, salt, iterations, kdf)
        try {
            output.write(header)
            output.write(seal(key, prefix, 0, flag_check, header, ByteArray(0), 0))
        } catch (e: Exception) {
            Arrays.fill(key, 0)
            throw e
        }
        return EncryptingStream(output, key, prefix, header)
    }

    fun decrypting_stream(input: InputStream, passphrase: CharArray, kdf: BackupKdf): InputStream {
        val source = DataInputStream(BufferedInputStream(input))
        val header = ByteArray(header_length)
        read_exact(source, header)
        if (!is_encrypted(header)) throw BackupCorrupt("not an encrypted backup")
        val buffer = ByteBuffer.wrap(header, magic.size, header_length - magic.size)
        if (buffer.get() != version) throw BackupCorrupt("unsupported backup version")
        if (buffer.get() != kdf_argon2id) throw BackupCorrupt("unsupported backup kdf")
        val iterations = buffer.int
        if (iterations !in min_iterations..max_iterations) throw BackupCorrupt("unsupported backup kdf cost")
        val salt = ByteArray(salt_length).also { buffer.get(it) }
        val prefix = ByteArray(prefix_length).also { buffer.get(it) }
        val check = ByteArray(tag_length)
        read_exact(source, check)
        val key = derive_key(passphrase, salt, iterations, kdf)
        try {
            cipher(Cipher.DECRYPT_MODE, key, prefix, 0, flag_check, header).doFinal(check)
        } catch (e: GeneralSecurityException) {
            Arrays.fill(key, 0)
            throw BackupPassphraseWrong(e)
        }
        return DecryptingStream(source, key, prefix, header)
    }

    private fun derive_key(passphrase: CharArray, salt: ByteArray, iterations: Int, kdf: BackupKdf): ByteArray {
        val encoded = Charsets.UTF_8.newEncoder().encode(CharBuffer.wrap(passphrase))
        val bytes = ByteArray(encoded.remaining()).also { encoded.get(it) }
        if (encoded.hasArray()) Arrays.fill(encoded.array(), 0)
        try {
            val key = kdf.derive(bytes, salt, iterations)
            if (key.size != key_length) {
                Arrays.fill(key, 0)
                throw BackupCryptoException("backup key derivation failed")
            }
            return key
        } finally {
            Arrays.fill(bytes, 0)
        }
    }

    private fun read_exact(source: DataInputStream, target: ByteArray) {
        try {
            source.readFully(target)
        } catch (e: EOFException) {
            throw BackupCorrupt("backup truncated", e)
        }
    }

    private fun nonce(prefix: ByteArray, counter: Int, flag: Byte): ByteArray =
        ByteBuffer.allocate(prefix_length + 5).put(prefix).putInt(counter).put(flag).array()

    private fun cipher(mode: Int, key: ByteArray, prefix: ByteArray, counter: Int, flag: Byte, header: ByteArray): Cipher =
        Cipher.getInstance(transformation).apply {
            init(mode, SecretKeySpec(key, "AES"), GCMParameterSpec(tag_bits, nonce(prefix, counter, flag)))
            updateAAD(header)
        }

    private fun seal(
        key: ByteArray,
        prefix: ByteArray,
        counter: Int,
        flag: Byte,
        header: ByteArray,
        plain: ByteArray,
        length: Int,
    ): ByteArray = cipher(Cipher.ENCRYPT_MODE, key, prefix, counter, flag, header).doFinal(plain, 0, length)

    private class EncryptingStream(
        private val out: OutputStream,
        private val key: ByteArray,
        private val prefix: ByteArray,
        private val header: ByteArray,
    ) : OutputStream() {
        private val buffer = ByteArray(chunk_size)
        private var filled = 0
        private var counter = 0
        private var closed = false

        override fun write(b: Int) {
            write(byteArrayOf(b.toByte()), 0, 1)
        }

        override fun write(b: ByteArray, off: Int, len: Int) {
            check(!closed) { "stream closed" }
            var offset = off
            var remaining = len
            while (remaining > 0) {
                if (filled == chunk_size) emit(flag_more)
                val n = minOf(remaining, chunk_size - filled)
                System.arraycopy(b, offset, buffer, filled, n)
                filled += n
                offset += n
                remaining -= n
            }
        }

        override fun flush() {
            out.flush()
        }

        override fun close() {
            if (closed) return
            closed = true
            try {
                emit(flag_last)
                out.flush()
            } finally {
                Arrays.fill(buffer, 0)
                Arrays.fill(key, 0)
                out.close()
            }
        }

        private fun emit(flag: Byte) {
            if (counter == Int.MAX_VALUE) throw BackupCryptoException("backup too large")
            val sealed = seal(key, prefix, counter, flag, header, buffer, filled)
            out.write(ByteBuffer.allocate(4).putInt(sealed.size).array())
            out.write(sealed)
            Arrays.fill(buffer, 0, filled, 0)
            filled = 0
            counter++
        }
    }

    private class DecryptingStream(
        private val source: DataInputStream,
        private val key: ByteArray,
        private val prefix: ByteArray,
        private val header: ByteArray,
    ) : InputStream() {
        private var plain = ByteArray(0)
        private var position = 0
        private var counter = 0
        private var finished = false

        override fun read(): Int {
            val one = ByteArray(1)
            return if (read(one, 0, 1) < 0) -1 else one[0].toInt() and 0xff
        }

        override fun read(b: ByteArray, off: Int, len: Int): Int {
            if (len == 0) return 0
            while (position == plain.size) {
                if (finished) return -1
                next_chunk()
            }
            val n = minOf(len, plain.size - position)
            System.arraycopy(plain, position, b, off, n)
            position += n
            return n
        }

        override fun close() {
            Arrays.fill(plain, 0)
            Arrays.fill(key, 0)
            source.close()
        }

        private fun next_chunk() {
            val length = try {
                source.readInt()
            } catch (e: EOFException) {
                throw BackupCorrupt("backup truncated", e)
            }
            if (length < tag_length || length > chunk_size + tag_length) throw BackupCorrupt("backup chunk invalid")
            val sealed = ByteArray(length)
            read_exact(source, sealed)
            val last = length < chunk_size + tag_length || at_end()
            Arrays.fill(plain, 0)
            plain = open(sealed, if (last) flag_last else flag_more)
            position = 0
            counter++
            if (last) {
                if (source.read() != -1) throw BackupCorrupt("backup has trailing data")
                finished = true
            } else if (counter == Int.MAX_VALUE) {
                throw BackupCorrupt("backup too large")
            }
        }

        private fun at_end(): Boolean {
            source.mark(1)
            val next = source.read()
            source.reset()
            return next == -1
        }

        private fun open(sealed: ByteArray, flag: Byte): ByteArray = try {
            cipher(Cipher.DECRYPT_MODE, key, prefix, counter, flag, header).doFinal(sealed)
        } catch (e: AEADBadTagException) {
            throw BackupCorrupt("backup damaged", e)
        } catch (e: GeneralSecurityException) {
            throw BackupCorrupt("backup damaged", e)
        }
    }
}
