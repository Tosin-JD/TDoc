package com.tosin.docprocessor.domain.document

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AtomicWritePolicyTest {

    @Test
    fun `sibling staging is preferred when the provider supports it`() {
        val strategy = AtomicWritePolicy.chooseStrategy(
            siblingStagingSupported = true,
            hasWritableStream = true
        )

        assertEquals(AtomicWritePolicy.Strategy.SIBLING_STAGE_AND_SWAP, strategy)
        assertFalse(AtomicWritePolicy.isBestEffort(strategy))
        assertNull(AtomicWritePolicy.warningFor(strategy))
    }

    @Test
    fun `falls back to in-place when siblings cannot be created`() {
        val strategy = AtomicWritePolicy.chooseStrategy(
            siblingStagingSupported = false,
            hasWritableStream = true
        )

        assertEquals(AtomicWritePolicy.Strategy.TRUNCATE_IN_PLACE, strategy)
        assertTrue(AtomicWritePolicy.isBestEffort(strategy))
        assertNotNull(AtomicWritePolicy.warningFor(strategy))
    }

    @Test
    fun `rejects when neither path is available`() {
        val strategy = AtomicWritePolicy.chooseStrategy(
            siblingStagingSupported = false,
            hasWritableStream = false
        )

        assertEquals(AtomicWritePolicy.Strategy.REJECT, strategy)
        assertNotNull(AtomicWritePolicy.warningFor(strategy))
    }

    @Test
    fun `unsupported provider still saves in place rather than failing`() {
        // Cloud providers that refuse sibling creation must not block saving.
        val strategy = AtomicWritePolicy.chooseStrategy(
            siblingStagingSupported = false,
            hasWritableStream = true
        )

        assertTrue(strategy != AtomicWritePolicy.Strategy.REJECT)
    }
}
