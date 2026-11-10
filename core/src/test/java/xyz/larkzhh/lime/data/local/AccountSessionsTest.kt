package xyz.larkzhh.lime.data.local

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import org.junit.Assert.*
import org.junit.Test

@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
class AccountSessionsTest {
    @Test fun switchingAccountCancelsPendingWorkBeforeItWrites() = runTest {
        val sessions = AccountSessions(123)
        var wrote = false
        val request = CompletableDeferred<Unit>()
        val job = launch {
            sessions.withSession {
                request.await()
                wrote = true
            }
        }
        runCurrent()
        sessions.changeUser(456)
        runCurrent()
        request.complete(Unit)
        job.join()
        assertTrue(job.isCancelled)
        assertFalse(wrote)
    }

    @Test fun cancelledSendCleanupStillBelongsToOriginalAccount() = runTest {
        val sessions = AccountSessions(123)
        var cleanupOwner: Long? = null
        val job = launch {
            sessions.withSession {
                try {
                    awaitCancellation()
                } finally {
                    withContext(NonCancellable) { cleanupOwner = sessions.capture().userId }
                }
            }
        }
        runCurrent()
        sessions.changeUser(456)
        job.join()
        assertEquals(123L, cleanupOwner)
        assertEquals(456L, sessions.capture().userId)
    }

    @Test fun refreshingSameAccountDoesNotCancelWork() = runTest {
        val sessions = AccountSessions(123)
        val before = sessions.current
        sessions.withSession {
            sessions.changeUser(123)
            assertEquals(before, sessions.current)
        }
    }

    @Test fun logoutAndLoginInvalidateOldSessionEvenForSameUser() = runTest {
        val sessions = AccountSessions(123)
        val before = sessions.capture()
        sessions.changeUser(null)
        sessions.changeUser(123)
        assertFalse(sessions.isCurrent(before))
        try {
            sessions.withSession(before) { fail("Old session must not run") }
            fail("Expected cancellation")
        } catch (_: AccountChangedException) { }
    }

    @Test fun pageScopeIsCancelledAndCannotLaunchIntoNextAccount() = runTest {
        val sessions = AccountSessions(123)
        val pageScope = sessions.scope(backgroundScope)
        var owner: Long? = null
        pageScope.launch { owner = sessions.capture().userId }
        runCurrent()
        assertEquals(123L, owner)
        sessions.changeUser(456)
        runCurrent()
        var ran = false
        pageScope.launch { ran = true }
        runCurrent()
        assertFalse(ran)
    }

    @Test fun nestedWorkCannotRebindToNewAccount() = runTest {
        val sessions = AccountSessions(123)
        val job = launch {
            sessions.withSession {
                sessions.changeUser(456)
                try {
                    sessions.withSession { fail("Must not bind old work to account 456") }
                } catch (_: AccountChangedException) { }
                assertEquals(123L, sessions.capture().userId)
            }
        }
        job.join()
        assertTrue(job.isCancelled)
    }
}
