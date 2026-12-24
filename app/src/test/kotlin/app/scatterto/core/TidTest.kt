package app.scatterto.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

class TidTest {
    private val format = Regex("^[234567abcdefghij][234567abcdefghijklmnopqrstuvwxyz]{12}$") // aus der atproto-Spezifikation

    private fun micros(tid: String): Long =
        tid.fold(0L) { acc, c -> (acc shl 5) or "234567abcdefghijklmnopqrstuvwxyz".indexOf(c).toLong() } ushr 10

    @Test fun matchesTheSpecifiedFormat() {
        repeat(200) { assertTrue(format.matches(Tid.next())) }
        assertEquals("2222222222222", Tid.encode(micros = 0, clockId = 0))
    }

    /** Gegenprobe mit einem echten Post von bsky.app: Schlüssel und createdAt gehören zusammen. */
    @Test fun agreesWithARealPost() {
        val createdAt = Instant.parse("2024-10-17T07:06:51.491Z").toEpochMilli()
        val inKey = micros("3l6oveex3ii2l") / 1000
        assertTrue("Abstand ${inKey - createdAt} ms", inKey - createdAt in -5_000..60_000)
    }

    @Test fun carriesTheTimeAndSortsByIt() {
        val now = 1_798_000_000_000L
        assertEquals(now, micros(Tid.next(now)) / 1000)
        assertTrue(Tid.next(now) < Tid.next(now + 1))
    }
}
