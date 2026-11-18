package com.pawar47.scanly.domain.security

import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

/**
 * Rules for the app PIN.
 *
 * Kept free of Android types so the rule that decides whether a PIN is acceptable is unit-tested
 * rather than eyeballed. A lock is only as good as the weakest PIN it accepts, so a handful of
 * first-guess patterns are refused outright.
 */
object PinPolicy {

    const val MIN_LENGTH = 4
    const val MAX_LENGTH = 8

    enum class Problem { TooShort, TooLong, NotDigits, TooSimple }

    data class Validation(val valid: Boolean, val problem: Problem? = null)

    fun validate(pin: String): Validation {
        if (pin.length < MIN_LENGTH) return Validation(false, Problem.TooShort)
        if (pin.length > MAX_LENGTH) return Validation(false, Problem.TooLong)
        if (!pin.all { it.isDigit() }) return Validation(false, Problem.NotDigits)
        if (isTooSimple(pin)) return Validation(false, Problem.TooSimple)
        return Validation(true)
    }

    /** Rejects the PINs a stranger tries first: one repeated digit, runs and repeated blocks. */
    fun isTooSimple(pin: String): Boolean {
        if (pin.length < MIN_LENGTH) return true
        if (pin.toSet().size == 1) return true
        if (isRun(pin, 1) || isRun(pin, -1)) return true
        for (size in 1..pin.length / 2) {
            if (pin.length % size != 0) continue
            if (pin.substring(0, size).repeat(pin.length / size) == pin) return true
        }
        return false
    }

    private fun isRun(pin: String, step: Int): Boolean {
        for (index in 1 until pin.length) {
            if (pin[index] - pin[index - 1] != step) return false
        }
        return true
    }
}

/**
 * PIN hashing with PBKDF2-HMAC-SHA256.
 *
 * The PIN itself is never stored: a random salt and a 256-bit derived key are. Verification
 * compares with [MessageDigest.isEqual] so a wrong PIN cannot be found by timing the response.
 * Both the platform keystore's authenticated encryption (in `data/security`) and this derivation
 * would have to fall for the PIN to come back.
 */
object PinHasher {

    const val DEFAULT_ITERATIONS = 120_000
    const val SALT_BYTES = 16
    const val KEY_BITS = 256

    private const val ALGORITHM = "PBKDF2WithHmacSHA256"

    fun newSalt(random: SecureRandom = SecureRandom()): ByteArray =
        ByteArray(SALT_BYTES).also { random.nextBytes(it) }

    fun hash(pin: String, salt: ByteArray, iterations: Int = DEFAULT_ITERATIONS): ByteArray {
        require(salt.size >= SALT_BYTES) { "salt must be at least $SALT_BYTES bytes" }
        require(iterations > 0) { "iterations must be positive" }
        val spec = PBEKeySpec(pin.toCharArray(), salt, iterations, KEY_BITS)
        try {
            return SecretKeyFactory.getInstance(ALGORITHM).generateSecret(spec).encoded
        } finally {
            spec.clearPassword()
        }
    }

    fun matches(
        pin: String,
        salt: ByteArray,
        iterations: Int,
        expected: ByteArray,
    ): Boolean {
        val candidate = hash(pin, salt, iterations)
        return MessageDigest.isEqual(candidate, expected)
    }
}
