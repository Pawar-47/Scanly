package com.pawar47.scanly.core.common.di

import kotlinx.coroutines.Dispatchers
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertSame
import org.junit.Test

/**
 * The named dispatchers.
 *
 * Two things matter: the defaults are the dispatchers the app actually runs on, and a test can replace
 * one without replacing the rest, which is the whole reason the set is a value rather than four calls to
 * `Dispatchers` scattered through the code.
 */
class AppDispatchersTest {

    @Test
    fun `the defaults are the real dispatchers`() {
        val dispatchers = AppDispatchers.Default

        assertSame(Dispatchers.Default, dispatchers.camera)
        assertSame(Dispatchers.Default, dispatchers.inference)
        assertSame(Dispatchers.Default, dispatchers.image)
        assertSame(Dispatchers.Default, dispatchers.ocr)
        assertSame(Dispatchers.IO, dispatchers.io)
    }

    @Test
    fun `one dispatcher can be replaced without touching the others`() {
        val injected = Dispatchers.Unconfined

        val dispatchers = AppDispatchers(image = injected)

        assertSame(injected, dispatchers.image)
        assertSame(Dispatchers.Default, dispatchers.camera)
        assertSame(Dispatchers.IO, dispatchers.io)
    }

    @Test
    fun `a different set is a different value`() {
        assertNotEquals(AppDispatchers.Default, AppDispatchers(ocr = Dispatchers.Unconfined))
        assertEquals(AppDispatchers.Default, AppDispatchers())
    }
}
