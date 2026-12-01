package com.tosin.docprocessor.domain.editor

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class AutosaveCoordinatorTest {

    @Test
    fun `scheduleAutosave triggers save after debounce`() = runTest {
        val coordinator = AutosaveCoordinator(this, debounceMs = 1_000)
        var saves = 0
        coordinator.schedule("doc") { saves++ }
        advanceTimeBy(999)
        runCurrent()
        assertEquals(0, saves)
        advanceTimeBy(1)
        runCurrent()
        assertEquals(1, saves)
    }

    @Test
    fun `cancelAutosave prevents save`() = runTest {
        val coordinator = AutosaveCoordinator(this, debounceMs = 1_000)
        var saves = 0
        coordinator.schedule("doc") { saves++ }
        coordinator.cancel("doc")
        advanceTimeBy(5_000)
        runCurrent()
        assertEquals(0, saves)
        assertFalse(coordinator.hasPending("doc"))
    }

    @Test
    fun `flushAutosave saves immediately`() = runTest {
        val coordinator = AutosaveCoordinator(this, debounceMs = 60_000)
        var saves = 0
        coordinator.schedule("doc") { saves++ }
        coordinator.flush("doc")
        runCurrent()
        assertEquals(1, saves)
        // The cancelled debounce must not fire a second save.
        advanceTimeBy(120_000)
        runCurrent()
        assertEquals(1, saves)
    }

    @Test
    fun `multiple schedules coalesce`() = runTest {
        val coordinator = AutosaveCoordinator(this, debounceMs = 1_000)
        var saves = 0
        repeat(5) {
            coordinator.schedule("doc") { saves++ }
            advanceTimeBy(500)
            runCurrent()
        }
        advanceTimeBy(1_000)
        runCurrent()
        assertEquals(1, saves)
    }

    @Test
    fun `flush without pending save is a no-op`() = runTest {
        val coordinator = AutosaveCoordinator(this)
        var saves = 0
        coordinator.flush("missing")
        coordinator.flushAll()
        runCurrent()
        assertEquals(0, saves)
    }

    @Test
    fun `different keys schedule independently`() = runTest {
        val coordinator = AutosaveCoordinator(this, debounceMs = 1_000)
        val saved = mutableListOf<String>()
        coordinator.schedule("a") { saved += "a" }
        coordinator.schedule("b") { saved += "b" }
        advanceTimeBy(1_000)
        runCurrent()
        assertEquals(listOf("a", "b"), saved)
    }
}
