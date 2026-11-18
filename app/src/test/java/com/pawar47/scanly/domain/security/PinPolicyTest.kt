package com.pawar47.scanly.domain.security

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * PBKDF2 with a deliberately low iteration count so the suite stays fast: the production
 * factor is a constant in `PinHasher`, and these tests check the derivation, not its cost.
 */
class PinPolicyTest {

    private val iterations = 1_000

    @Test
    fun `short, long, non-numeric and guessable PINs are refused`() {
        assertEquals(
            PinPolicy.Problem.TooShort,
            PinPolicy.validate("123").problem,
        )
        assertEquals(
            PinPolicy.Problem.TooLong,
            PinPolicy.validate("123456789").problem,
        )
        assertEquals(
            PinPolicy.Problem.NotDigits,
            PinPolicy.validate("12a4").problem,
        )
        assertEquals(
            PinPolicy.Problem.TooSimple,
            PinPolicy.validate("0000").problem,
        )
        assertEquals(
            PinPolicy.Problem.TooSimple,
            PinPolicy.validate("1234").problem,
        )
        assertEquals(
            PinPolicy.Problem.TooSimple,
            PinPolicy.validate("4321").problem,
        )
        assertEquals(
            PinPolicy.Problem.TooSimple,
            PinPolicy.validate("1212").problem,
        )
        assertTrue(PinPolicy.validate("2580").valid)
        assertTrue(PinPolicy.validate("8057").valid)
    }

    @Test
    fun `runs and repeated blocks are the only patterns refused`() {
        assertTrue(PinPolicy.isTooSimple("5555"))
        assertTrue(PinPolicy.isTooSimple("6789"))
        assertTrue(PinPolicy.isTooSimple("9876"))
        assertTrue(PinPolicy.isTooSimple("123123"))
        assertFalse(PinPolicy.isTooSimple("1268"))
        assertFalse(PinPolicy.isTooSimple("1123"))
    }

    @Test
    fun `the same PIN with the same salt derives the same key`() {
        val salt = PinHasher.newSalt()
        assertEquals(
            PinHasher.hash("2580", salt, iterations).toList(),
            PinHasher.hash("2580", salt, iterations).toList(),
        )
    }

    @Test
    fun `a different salt derives a different key`() {
        val hashA = PinHasher.hash("2580", PinHasher.newSalt(), iterations)
        val hashB = PinHasher.hash("2580", PinHasher.newSalt(), iterations)
        assertFalse(hashA.contentEquals(hashB))
        assertEquals(PinHasher.KEY_BITS / 8, hashA.size)
    }

    @Test
    fun `the iteration count changes the derived key`() {
        val salt = PinHasher.newSalt()
        assertFalse(
            PinHasher.hash("2580", salt, iterations)
                .contentEquals(PinHasher.hash("2580", salt, iterations + 1)),
        )
    }

    @Test
    fun `verification accepts the right PIN and rejects the wrong one`() {
        val salt = PinHasher.newSalt()
        val expected = PinHasher.hash("2580", salt, iterations)
        assertTrue(PinHasher.matches("2580", salt, iterations, expected))
        assertFalse(PinHasher.matches("2581", salt, iterations, expected))
        assertFalse(PinHasher.matches("2580", salt, iterations + 1, expected))
    }

    @Test
    fun `a short salt is refused instead of weakening the derivation`() {
        var refused = false
        try {
            PinHasher.hash("2580", ByteArray(4), iterations)
        } catch (error: IllegalArgumentException) {
            refused = true
        }
        assertTrue(refused)
    }
}
