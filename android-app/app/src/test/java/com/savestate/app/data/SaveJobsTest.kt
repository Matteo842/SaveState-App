package com.savestate.app.data

import com.savestate.app.data.SaveJobs.Kind
import com.savestate.app.data.SaveJobs.Outcome
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.CountDownLatch
import java.util.concurrent.atomic.AtomicInteger
import kotlin.concurrent.thread

class SaveJobsTest {

    private val jobs = SaveJobs(CoroutineScope(Dispatchers.Unconfined))
    private val done = Outcome(success = true, message = "done")

    @Test
    fun `a second job does not start while one is running`() {
        val end = CompletableDeferred<Unit>()
        var secondRan = false
        assertTrue(jobs.start(Kind.BACKUP, "a") { end.await(); done })
        assertFalse(jobs.start(Kind.BACKUP, "a") { secondRan = true; done })
        assertFalse(jobs.start(Kind.RESTORE, "b") { secondRan = true; done })
        assertEquals(Kind.BACKUP, jobs.state.value.running)

        end.complete(Unit)
        assertFalse(secondRan)
        assertNull(jobs.state.value.running)
        assertTrue(jobs.start(Kind.RESTORE, "b") { done })
    }

    @Test
    fun `only one of many starts at the same moment is accepted`() {
        val jobs = SaveJobs(CoroutineScope(Dispatchers.IO))
        val end = CompletableDeferred<Unit>()
        val go = CountDownLatch(1)
        val accepted = AtomicInteger()
        val threads = List(16) {
            thread {
                go.await()
                if (jobs.start(Kind.BACKUP, "a") { end.await(); done }) accepted.incrementAndGet()
            }
        }
        go.countDown()
        threads.forEach { it.join() }
        assertEquals(1, accepted.get())
        end.complete(Unit)
        runBlocking { jobs.state.first { it.running == null } }
    }

    @Test
    fun `the result waits until somebody has shown it`() {
        jobs.start(Kind.RESTORE, "a") { Outcome(false, "no space") }
        // Nobody was looking when it ended: a new screen finds it.
        assertEquals(SaveJobs.Result(Kind.RESTORE, "a", Outcome(false, "no space")), jobs.state.value.result)
        jobs.resultSeen()
        assertNull(jobs.state.value.result)
    }

    @Test
    fun `an unexpected error is a failed job and does not block the next one`() {
        jobs.start(Kind.BACKUP, "a") { throw IllegalStateException("broken") }
        assertEquals(Outcome(false, "broken"), jobs.state.value.result?.outcome)
        assertTrue(jobs.start(Kind.BACKUP, "a") { done })
    }
}
