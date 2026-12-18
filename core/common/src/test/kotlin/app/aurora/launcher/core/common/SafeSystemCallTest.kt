package app.aurora.launcher.core.common

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class SafeSystemCallTest {

    @Test
    fun `safeSystemCall returns Success on normal completion`() {
        val result = safeSystemCall("queryCount") { 42 }
        assertTrue(result is SystemResult.Success)
        assertEquals(42, result.getOrNull())
        assertEquals(42, result.getOrDefault(0))
    }

    @Test
    fun `safeSystemCall rethrows CancellationException and preserves structured coroutine cancellation`() = runTest {
        val directCancel = CancellationException("cancelled")
        try {
            safeSystemCall("bindWidget") { throw directCancel }
            fail("Expected CancellationException to be rethrown")
        } catch (caught: CancellationException) {
            assertSame(directCancel, caught)
        }

        val gate = CompletableDeferred<Unit>()
        var reachedAfterCall = false
        val job = launch {
            safeSystemCall("awaitCancel") {
                gate.await()
            }
            reachedAfterCall = true
        }
        runCurrent()
        job.cancel(CancellationException("parent cancelled"))
        runCurrent()
        assertTrue(job.isCancelled)
        assertEquals(false, reachedAfterCall)
    }

    @Test
    fun `safeSystemCall maps SecurityException and IllegalStateException to SystemResult Failure`() {
        val secEx = SecurityException("missing permission")
        val secResult: SystemResult<String> = safeSystemCall("readWallpaper") { throw secEx }
        assertNull(secResult.getOrNull())
        assertEquals("fallback", secResult.getOrDefault("fallback"))
        assertTrue(secResult is SystemResult.Failure)
        val secFailure = secResult as SystemResult.Failure
        assertTrue(secFailure.reason.contains("readWallpaper"))
        assertTrue(secFailure.reason.contains("security policy"))
        assertSame(secEx, secFailure.throwable)

        val stateEx = IllegalStateException("service unbound")
        val stateResult: SystemResult<Int> = safeSystemCall("bindService") { throw stateEx }
        assertNull(stateResult.getOrNull())
        assertEquals(-1, stateResult.getOrDefault(-1))
        assertTrue(stateResult is SystemResult.Failure)
        val stateFailure = stateResult as SystemResult.Failure
        assertTrue(stateFailure.reason.contains("bindService"))
        assertTrue(stateFailure.reason.contains("invalid system state"))
        assertSame(stateEx, stateFailure.throwable)
    }
}
