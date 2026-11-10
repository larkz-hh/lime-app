package xyz.larkzhh.lime.data.local

import com.tencent.mmkv.MMKV
import io.mockk.*
import org.junit.Assert.*
import org.junit.Test

class TokenStorageTest {
    private fun storage(): Pair<TokenStorage, MMKV> {
        val mmkv = mockk<MMKV>()
        every { mmkv.decodeLong(TokenStorage.KEY_CURRENT_USER_ID, -1L) } returns 123L
        every { mmkv.containsKey(TokenStorage.KEY_REFRESH_TOKEN) } returns true
        return TokenStorage(mmkv) to mmkv
    }

    @Test fun oldRefreshCannotWriteOrClearNewAccountsCredentials() {
        val (tokens, mmkv) = storage()
        val old = tokens.sessions.capture()
        tokens.sessions.changeUser(456)
        assertFalse(tokens.saveTokensIfCurrent(old, "old-access", "old-refresh", 3600))
        assertFalse(tokens.clearTokensIfCurrent(old))
        verify(exactly = 0) { mmkv.encode(TokenStorage.KEY_ACCESS_TOKEN, any<String>()) }
        verify(exactly = 0) { mmkv.removeValueForKey(any()) }
        assertEquals(456L, tokens.currentUserId)
    }

    @Test fun oldSessionCannotOverwriteSameAccountAfterRelogin() {
        val (tokens, mmkv) = storage()
        val old = tokens.sessions.capture()
        tokens.sessions.changeUser(null)
        tokens.sessions.changeUser(123)
        assertFalse(tokens.saveTokensIfCurrent(old, "old-access", "old-refresh", 3600))
        assertFalse(tokens.clearTokensIfCurrent(old))
        verify(exactly = 0) { mmkv.removeValueForKey(any()) }
    }
}
