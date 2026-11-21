package com.sabbeh.data.asr

import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class IdleCloseCacheTest {
    @Test
    fun `the same key loads once and is shared`() = runTest {
        val cache = IdleCloseCache<FakeCloseable>(scope = this)
        var loads = 0

        val first = cache.acquire("model") {
            loads += 1
            FakeCloseable()
        }
        val second = cache.acquire("model") {
            loads += 1
            FakeCloseable()
        }

        assertEquals(1, loads)
        assertSame(first, second)
    }

    @Test
    fun `a value stays warm until the idle timeout after the last release`() = runTest {
        val cache = IdleCloseCache<FakeCloseable>(idleTimeoutMillis = 5_000, scope = this)
        val value = cache.acquire("model") { FakeCloseable() }

        cache.release("model")
        advanceTimeBy(4_999)
        runCurrent()
        assertFalse(value.closed)

        advanceTimeBy(2)
        runCurrent()
        assertTrue(value.closed)
        assertEquals(0, cache.cachedCount())
    }

    @Test
    fun `releasing while another reference is held does not schedule a close`() = runTest {
        val cache = IdleCloseCache<FakeCloseable>(idleTimeoutMillis = 1_000, scope = this)
        val value = cache.acquire("model") { FakeCloseable() }
        cache.acquire("model") { error("must reuse") }

        cache.release("model")
        advanceTimeBy(10_000)
        runCurrent()

        assertFalse(value.closed)
        cache.release("model")
        advanceTimeBy(1_001)
        runCurrent()
        assertTrue(value.closed)
    }

    @Test
    fun `reacquiring cancels a pending idle close`() = runTest {
        val cache = IdleCloseCache<FakeCloseable>(idleTimeoutMillis = 1_000, scope = this)
        val value = cache.acquire("model") { FakeCloseable() }
        cache.release("model")
        advanceTimeBy(900)

        assertSame(value, cache.acquire("model") { error("must reuse") })
        advanceTimeBy(10_000)
        runCurrent()

        assertFalse(value.closed)
    }

    @Test
    fun `shutdown closes everything and rejects new acquisitions`() = runTest {
        val cache = IdleCloseCache<FakeCloseable>(scope = this)
        val value = cache.acquire("model") { FakeCloseable() }

        cache.shutdown()

        assertTrue(value.closed)
        assertThrows(IllegalStateException::class.java) {
            kotlinx.coroutines.runBlocking {
                cache.acquire("other") { FakeCloseable() }
            }
        }
    }

    private class FakeCloseable : AutoCloseable {
        var closed: Boolean = false
            private set

        override fun close() {
            closed = true
        }
    }
}
