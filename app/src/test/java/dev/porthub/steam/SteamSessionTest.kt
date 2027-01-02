package dev.porthub.steam

import org.junit.Assert.*
import org.junit.Test

class SteamSessionTest {
    private val login = SteamSession.Login("test", "dummy refresh", "dummy guard")
    private val session = SteamSession()
    private val writes = mutableListOf<SteamSession.Login>()

    @Test fun sessionOnlySurvivesReconnectWithoutStorage() {
        val epoch = session.start(false)
        repeat(2) {
            assertTrue(session.stage(epoch, login))
            assertSame(login, session.accept { writes.add(it) })
            assertTrue(session.current(epoch))
        }
        assertTrue(writes.isEmpty())
        assertFalse(login.toString().contains("dummy"))
        session.start(false)
        assertFalse(session.current(epoch))
        assertNull(session.active)
    }

    @Test fun rememberOnlyWritesAfterAcceptanceAndOnlyOnce() {
        val epoch = session.start(true)
        assertTrue(session.stage(epoch, login))
        assertTrue(writes.isEmpty())
        session.accept { writes.add(it) }
        session.stage(epoch, login)
        session.accept { writes.add(it) }
        assertEquals(listOf(login), writes)
    }

    @Test fun cancellationDiscardsPendingAndLateResults() {
        val old = session.start(true)
        session.stage(old, login)
        session.start(false)
        assertFalse(session.stage(old, login))
        assertNull(session.accept { writes.add(it) })
        assertTrue(writes.isEmpty())
        assertFalse(session.remember)
    }
}
