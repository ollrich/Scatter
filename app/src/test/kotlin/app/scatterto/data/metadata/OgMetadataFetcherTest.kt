package app.scatterto.data.metadata

import app.scatterto.data.metadata.OgMetadataFetcher.Companion.limitTo
import app.scatterto.testing.FakeServer
import kotlinx.coroutines.runBlocking
import okhttp3.mockwebserver.MockResponse
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class OgMetadataFetcherTest {

    @get:Rule val server = FakeServer()

    private fun fetch(contentType: String, body: String): PageMetadata = runBlocking {
        server.override = { MockResponse().setHeader("Content-Type", contentType).setBody(body) }
        OgMetadataFetcher().fetch(server.url("/seite"))
    }

    /** Eine Beschreibung in Buchlänge landet weder im bezahlten KI-Aufruf noch im App-Zustand. */
    @Test fun oversizedMetadataIsCut() {
        val metadata = fetch(
            "text/html",
            "<html><head><title>${"t".repeat(50_000)}</title>" +
                "<meta name=description content='${"a".repeat(1_500_000)}'>" +
                "<meta property=og:image content='https://x.de/${"b".repeat(5_000)}'></head></html>",
        )
        assertEquals(OgMetadataFetcher.MAX_TITLE_CHARS, metadata.title?.length)
        assertEquals(OgMetadataFetcher.MAX_DESCRIPTION_CHARS, metadata.description?.length)
        assertNull(metadata.imageUrl)
    }

    /**
     * CVE-2026-75140: Als XML ausgeliefert, sprengte so eine Seite in v1.1.3 den Speicher. Jetzt gilt
     * immer der HTML-Parser, und die Metadaten kommen ganz normal an.
     */
    @Test(timeout = 20_000) fun xmlContentTypeIsReadAsHtml() {
        val nested = (0 until 12_000).joinToString("") { "<a xmlns:n$it='urn:x:$it'>" }
        val metadata = fetch("application/xml", "<html><head><title>Titel</title></head><body>$nested</body></html>")
        assertEquals("Titel", metadata.title)
    }

    @Test fun limitNeverSplitsAnEmoji() {
        assertEquals("kurz", " kurz ".limitTo(10))
        for (max in 5..9) {
            val cut = "ab😀😀😀😀😀".limitTo(max)
            assertTrue(cut.length <= max)
            assertTrue(cut, cut.endsWith("…") && !cut[cut.length - 2].isHighSurrogate())
        }
    }
}
