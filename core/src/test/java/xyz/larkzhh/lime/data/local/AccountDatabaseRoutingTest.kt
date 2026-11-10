package xyz.larkzhh.lime.data.local

import android.content.Context
import io.mockk.*
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import org.junit.Assert.*
import org.junit.Test
import xyz.larkzhh.lime.data.local.ai.ChatDao
import xyz.larkzhh.lime.data.local.ai.ChatLocalDataSource
import xyz.larkzhh.lime.data.local.feed.FeedCursorEntity
import xyz.larkzhh.lime.data.local.feed.FeedDao
import xyz.larkzhh.lime.data.local.feed.FeedLocalDataSource

@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
class AccountDatabaseRoutingTest {
    private val sessions = AccountSessions(123)
    private val tokens = mockk<TokenStorage> { every { this@mockk.sessions } returns this@AccountDatabaseRoutingTest.sessions }
    private val databases = spyk(UserDatabases(mockk<Context>(), tokens))
    private val first = mockk<UserDatabase>()
    private val second = mockk<UserDatabase>()

    private fun stubDatabases() {
        every { databases.databaseFor(123) } returns first
        every { databases.databaseFor(456) } returns second
    }

    @Test fun cancelledChatCleanupUpdatesOnlyOriginalAccountsLocalMessage() = runTest {
        stubDatabases()
        val firstDao = mockk<ChatDao>()
        every { first.chatDao() } returns firstDao
        coEvery { firstDao.updateStatus(42, "STOPPED") } just Runs
        val local = ChatLocalDataSource(databases)
        val send = launch {
            sessions.withSession {
                try {
                    awaitCancellation()
                } finally {
                    withContext(NonCancellable) { local.updateStatus(42, "STOPPED") }
                }
            }
        }
        runCurrent()
        sessions.changeUser(456)
        send.join()
        coVerify(exactly = 1) { firstDao.updateStatus(42, "STOPPED") }
        verify(exactly = 0) { second.chatDao() }
    }

    @Test fun oldPagingSourceKeepsItsAccountAfterSwitch() = runTest {
        stubDatabases()
        val firstDao = mockk<FeedDao>()
        every { first.feedDao() } returns firstDao
        coEvery { firstDao.getCursor("discover") } returns FeedCursorEntity("discover", 99)
        val pagingLocal = FeedLocalDataSource(databases).forSession(sessions.capture())
        sessions.changeUser(456)
        assertEquals(99L, pagingLocal.getCursor("discover")?.nextCursor)
        verify(exactly = 0) { second.feedDao() }
    }
}
