package app.scatterto.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

/** Ein beschädigter Zugangsspeicher darf die App nicht bei jedem Start abstürzen lassen. */
class OpenOrResetTest {

    private var attempts = 0
    private var resets = 0

    private fun open(failures: Int): Opened<String> = openOrReset(
        open = { if (attempts++ < failures) error("nicht lesbar") else "offen" },
        reset = { resets++ },
        pause = {},
    )

    @Test fun healthyStoreIsLeftAlone() {
        assertFalse(open(failures = 0).wasReset)
        assertEquals(1, attempts)
        assertEquals(0, resets)
    }

    /** Ein einmaliger Aussetzer des Keystores kostet niemanden seine Zugänge. */
    @Test fun oneHiccupDoesNotReset() {
        assertFalse(open(failures = 1).wasReset)
        assertEquals(0, resets)
    }

    @Test fun damagedStoreIsRecreated() {
        assertTrue(open(failures = 2).wasReset)
        assertEquals(1, resets)
    }

    @Test fun givesUpWhenEvenAFreshStoreFails() {
        assertThrows(IllegalStateException::class.java) { open(failures = 3) }
    }
}
