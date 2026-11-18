package com.pawar47.scanly.data.security

import android.content.Context
import com.pawar47.scanly.domain.security.PinHasher
import com.pawar47.scanly.domain.security.PinPolicy
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.ByteBuffer

/**
 * Stores the app-lock PIN as a salted PBKDF2 hash, sealed by the Android Keystore.
 *
 * Only the derivation record is written: iterations, salt and hash. No PIN, no plaintext, and
 * nothing that can be verified without the device's keystore key. A corrupt or tampered file
 * fails to decrypt, which is reported as "no PIN" rather than as a crash, so a damaged record
 * can never lock the user out permanently.
 */
class LockStore(context: Context) {

    private val file = File(context.filesDir, "lock.bin")

    fun hasPin(): Boolean = file.exists() && file.length() > 0

    /** Sets or replaces the PIN. Rejects a PIN that [PinPolicy] refuses. */
    fun setPin(pin: String): Boolean {
        if (!PinPolicy.validate(pin).valid) return false

        val salt = PinHasher.newSalt()
        val hash = PinHasher.hash(pin, salt)
        val record = ByteArrayOutputStream().apply {
            write(ByteBuffer.allocate(4).putInt(PinHasher.DEFAULT_ITERATIONS).array())
            write(salt)
            write(hash)
        }.toByteArray()

        val sealed = KeystoreCipher.encrypt(record) ?: return false
        return runCatching { file.writeBytes(sealed) }.isSuccess
    }

    fun verify(pin: String): Boolean {
        val record = record() ?: return false
        val headerBytes = 4 + PinHasher.SALT_BYTES
        if (record.size <= headerBytes) return false

        val buffer = ByteBuffer.wrap(record)
        val iterations = buffer.int
        if (iterations < 1_000) return false
        val salt = ByteArray(PinHasher.SALT_BYTES).also { buffer.get(it) }
        val expected = ByteArray(record.size - headerBytes).also { buffer.get(it) }
        return PinHasher.matches(pin, salt, iterations, expected)
    }

    /** Replaces the PIN only when the current one is correct. */
    fun changePin(current: String, next: String): Boolean = verify(current) && setPin(next)

    /** Removes the PIN; returns false when the current PIN does not match. */
    fun clearWithPin(current: String): Boolean = verify(current) && clear()

    fun clear(): Boolean = runCatching { file.delete() }.getOrDefault(false)

    private fun record(): ByteArray? {
        if (!hasPin()) return null
        val blob = runCatching { file.readBytes() }.getOrNull() ?: return null
        return KeystoreCipher.decrypt(blob)
    }
}
