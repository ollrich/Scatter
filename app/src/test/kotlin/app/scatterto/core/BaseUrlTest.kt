package app.scatterto.core

import org.junit.Assert.assertEquals
import org.junit.Test

class BaseUrlTest {

    @Test fun addsSchemeAndTrailingSlash() {
        assertEquals("https://mastodon.example/", normalizeBaseUrl("mastodon.example"))
    }

    @Test fun keepsExistingSchemeAndNormalizesSlash() {
        assertEquals("https://bsky.social/", normalizeBaseUrl("https://bsky.social"))
        assertEquals("https://mastodon.example/", normalizeBaseUrl("https://mastodon.example/"))
    }

    @Test fun trimsWhitespace() {
        assertEquals("https://a.social/", normalizeBaseUrl("  a.social  "))
    }

    /** Ein Servername, der mit „http" anfängt, hat noch kein Schema. */
    @Test fun hostStartingWithHttpStillGetsScheme() {
        assertEquals("https://httpbin.example/", normalizeBaseUrl("httpbin.example"))
    }
}
