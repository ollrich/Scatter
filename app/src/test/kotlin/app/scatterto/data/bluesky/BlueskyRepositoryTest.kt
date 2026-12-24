package app.scatterto.data.bluesky

import app.scatterto.data.bluesky.BlueskyRepository.Companion.atUriToWebUrl
import app.scatterto.data.net.ApiException
import app.scatterto.testing.FakeAppContainer
import app.scatterto.testing.FakeServer
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.runBlocking
import okhttp3.mockwebserver.MockResponse
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.net.UnknownHostException

class BlueskyRepositoryTest {

    @get:Rule val server = FakeServer()

    private val expired = MockResponse().setResponseCode(400).setBody("""{"error":"ExpiredToken"}""")

    private suspend fun FakeAppContainer.post(card: LinkCard? = null, key: PostKey = PostKey.create()) =
        blueskyRepository.post(credentialStore.loadBluesky()!!, "Text", emptyList(), card, key)

    @Test fun buildsWebUrlFromAtUri() {
        assertEquals(
            "https://bsky.app/profile/alice.bsky.social/post/3kabc",
            atUriToWebUrl("at://did:plc:xyz/app.bsky.feed.post/3kabc", "alice.bsky.social"),
        )
    }

    @Test fun postCarriesItsKeyAndTime() = runBlocking {
        val key = PostKey.create()
        val url = server.container().post(key = key)
        assertEquals("https://bsky.app/profile/h/post/${key.rkey}", url)
        assertTrue(key.createdAt in server.posts.getValue(key.rkey))
    }

    @Test fun rejectedPostStaysRejected() {
        server.override = {
            if (it.path.endsWith("createRecord")) MockResponse().setResponseCode(400).setBody("""{"error":"InvalidRequest"}""") else null
        }
        val e = assertThrows(ApiException::class.java) { runBlocking { server.container().post() } }
        assertEquals("InvalidRequest", e.error.errorName)
        assertEquals(1, server.count("createRecord"))
    }

    /** §6: Lehnt der Server die Karte ab, geht der Post ohne sie raus, mit dem Link im Text. */
    @Test fun rejectedCardFallsBackToLinkInText() = runBlocking {
        server.override = {
            if (it.path.endsWith("createRecord") && "\"embed\"" in it.body) {
                MockResponse().setResponseCode(400).setBody("""{"error":"InvalidRequest"}""")
            } else null
        }
        server.container().post(card = LinkCard("https://x.de/a", "Titel", "Beschreibung"))
        val body = server.posts.values.single()
        assertTrue("https://x.de/a" in body)
        assertFalse("\"embed\"" in body)
    }

    /** Ohne Netz ging nichts raus: klarer Fehler statt „unklar". */
    @Test fun offlineIsNotUnclear() {
        val container = server.container()
        val account = server.account().copy(pdsUrl = "https://gibt-es-nicht.invalid")
        assertThrows(UnknownHostException::class.java) {
            runBlocking { container.blueskyRepository.post(account, "Text", emptyList(), null, PostKey.create()) }
        }
    }

    /** Der refreshJwt gilt nur einmal: Zwei Vorgänge zugleich erneuern die Session trotzdem nur einmal. */
    @Test fun parallelCallsRenewTheSessionOnce() = runBlocking {
        server.override = { if (it.headers["Authorization"] == "Bearer alt" && !it.path.endsWith("refreshSession")) expired else null }
        server.delays["/xrpc/com.atproto.server.refreshSession"] = 100
        val container = server.container()
        coroutineScope { List(2) { async { container.post() } }.awaitAll() }
        assertEquals(1, server.count("refreshSession"))
        assertEquals(2, server.posts.size)
        assertEquals("neu", container.credentialStore.loadBluesky()?.accessJwt)
    }

    /** Eine Sprache, die während der Erneuerung geändert wurde, bleibt erhalten. */
    @Test fun renewedSessionKeepsOtherSettings() {
        val store = server.container().credentialStore
        store.saveBluesky(server.account().copy(postLanguage = "da"))
        store.updateBlueskySession(server.account().copy(accessJwt = "neu", postLanguage = "en"))
        assertEquals("neu", store.loadBluesky()?.accessJwt)
        assertEquals("da", store.loadBluesky()?.postLanguage)

        store.updateBlueskySession(server.account().copy(identifier = "anderes Konto", accessJwt = "fremd"))
        assertEquals("neu", store.loadBluesky()?.accessJwt)
    }
}
