package dev.localsms

import org.junit.Assert.*
import org.junit.Test

class SendProgressTest {
    @Test fun allPartsMustSucceed() {
        val first = SendProgress.record(emptySet(), 0, 3, true)
        assertFalse(first.finished)
        val second = SendProgress.record(first.completed, 2, 3, true)
        assertFalse(second.finished)
        val last = SendProgress.record(second.completed, 1, 3, true)
        assertTrue(last.finished)
        assertFalse(last.failed)
    }
    @Test fun duplicateCallbacksDoNotFinishEarly() {
        val first = SendProgress.record(emptySet(), 0, 2, true)
        val duplicate = SendProgress.record(first.completed, 0, 2, true)
        assertFalse(duplicate.finished)
        assertEquals(1, duplicate.completed.size)
    }
    @Test fun anyFailureFinishesAsFailed() {
        val failed = SendProgress.record(setOf("0"), 1, 3, false)
        assertTrue(failed.finished)
        assertTrue(failed.failed)
    }
    @Test(expected = IllegalArgumentException::class) fun invalidPartRejected() {
        SendProgress.record(emptySet(), 2, 2, true)
    }
}
