package app.scatterto.testing

import app.scatterto.data.model.AiSettings
import app.scatterto.data.model.BlueskyAccount
import app.scatterto.data.model.MastodonAccount
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExecutorCoroutineDispatcher
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import org.junit.rules.ExternalResource
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.Executors

data class Seen(val path: String, val query: String, val body: String, val headers: Map<String, String>)

/**
 * Artikelseiten, KI, Mastodon und Bluesky in einem lokalen Server. Bluesky verhält sich wie der
 * echte Server: Ein Schlüssel (rkey) wird nur einmal angenommen, der zweite Versuch endet mit 500.
 */
class FakeServer : ExternalResource() {
    private lateinit var server: MockWebServer
    private lateinit var main: ExecutorCoroutineDispatcher

    val seen = CopyOnWriteArrayList<Seen>()

    /** Bei Bluesky wirklich angelegte Posts: Schlüssel → gesendeter Body. */
    val posts = ConcurrentHashMap<String, String>()

    /** Bei Mastodon angelegte Posts: Idempotency-Key → gesendeter Body. */
    val statuses = ConcurrentHashMap<String, String>()

    /** Wartezeit je Pfad in Millisekunden. */
    val delays = ConcurrentHashMap<String, Long>()

    /** Erlaubt es einem Test, einzelne Antworten zu ersetzen; null = normales Verhalten. */
    @Volatile var override: (Seen) -> MockResponse? = { null }

    /** Wie [override], aber erst nachdem der Post angelegt wurde (Antwort geht verloren). */
    @Volatile var afterCreate: (Seen) -> MockResponse? = { null }

    @Volatile var models = listOf("claude-opus-5-6", "claude-sonnet-5-6")

    @OptIn(ExperimentalCoroutinesApi::class)
    override fun before() {
        main = Executors.newSingleThreadExecutor().asCoroutineDispatcher()
        Dispatchers.setMain(main)
        server = MockWebServer().apply {
            dispatcher = object : Dispatcher() {
                override fun dispatch(request: RecordedRequest) = respond(request)
            }
            start()
        }
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    override fun after() {
        runCatching { server.shutdown() }
        Dispatchers.resetMain()
        main.close()
    }

    fun url(path: String): String = server.url(path).toString()
    fun count(suffix: String): Int = seen.count { it.path.endsWith(suffix) }

    /** Fertig eingerichtet: beide Konten verbunden, Claude mit Token und Modell. */
    fun container(ai: AiSettings = CLAUDE): FakeAppContainer = FakeAppContainer(url("/")).apply {
        credentialStore.saveAiSettings(ai)
        credentialStore.saveMastodon(MastodonAccount(instanceUrl = url("/"), accessToken = "mt", handle = "m"))
        credentialStore.saveBluesky(account())
    }

    fun account() = BlueskyAccount(
        identifier = "h", appPassword = "pw", pdsUrl = url("/"), did = "did:x", handle = "h",
        accessJwt = "alt", refreshJwt = "alt",
    )

    fun <T> onMain(block: suspend () -> T): T = runBlocking(main) { block() }

    fun waitUntil(what: String, condition: () -> Boolean) {
        val end = System.currentTimeMillis() + 8_000
        while (System.currentTimeMillis() < end) {
            if (onMain { condition() }) return
            Thread.sleep(10)
        }
        throw AssertionError("Nicht eingetreten: $what")
    }

    private fun respond(request: RecordedRequest): MockResponse {
        val full = request.path.orEmpty()
        val current = Seen(
            path = full.substringBefore('?'),
            query = full.substringAfter('?', ""),
            body = request.body.readUtf8(),
            headers = request.headers.toMap(),
        )
        seen += current
        delays[current.path]?.let { Thread.sleep(it) }
        override(current)?.let { return it }
        val path = current.path
        return when {
            path == "/A" -> page("Artikel A")
            path == "/B" -> page("Artikel B")
            path.endsWith("v1/messages") -> {
                val text = if ("Artikel A" in current.body) "Text zu A" else "Text zu B"
                json(claude("""{"mastodon":{"text":"$text"},"bluesky":{"text":"$text","card_title":"$text"}}"""))
            }
            path.endsWith("v1/models") -> json(models.joinToString(",", """{"data":[""", "]}") { """{"id":"$it"}""" })
            path.endsWith("api/v1/statuses") -> {
                val key = current.headers["Idempotency-Key"].orEmpty()
                statuses.putIfAbsent(key, current.body)
                json("""{"id":"1","url":"https://m.example/1"}""")
            }
            path.endsWith("createRecord") -> {
                val rkey = Json.parseToJsonElement(current.body).jsonObject["rkey"]?.jsonPrimitive?.content.orEmpty()
                if (posts.putIfAbsent(rkey, current.body) != null) {
                    MockResponse().setResponseCode(500).setBody("""{"error":"InternalServerError","message":"Internal Server Error"}""")
                } else {
                    afterCreate(current) ?: json("""{"uri":"at://did:x/app.bsky.feed.post/$rkey","cid":"c"}""")
                }
            }
            path.endsWith("getRecord") -> {
                val rkey = current.query.substringAfter("rkey=").substringBefore('&')
                if (posts.containsKey(rkey)) {
                    json("""{"uri":"at://did:x/app.bsky.feed.post/$rkey","cid":"c","value":{}}""")
                } else {
                    MockResponse().setResponseCode(400).setBody("""{"error":"RecordNotFound","message":"Could not locate record"}""")
                }
            }
            path.endsWith("getProfile") -> json("""{"did":"did:x","handle":"h"}""")
            path.endsWith("getAuthorFeed") -> json("""{"feed":[]}""")
            path.endsWith("refreshSession") ->
                json("""{"accessJwt":"neu","refreshJwt":"neu","did":"did:x","handle":"h"}""")
            else -> MockResponse().setResponseCode(404)
        }
    }

    companion object {
        val CLAUDE = AiSettings(
            enabled = true, activeService = "claude",
            tokens = mapOf("claude" to "tok"), models = mapOf("claude" to "claude-opus-5-6"),
        )

        fun json(body: String): MockResponse =
            MockResponse().setHeader("Content-Type", "application/json").setBody(body)

        fun page(title: String): MockResponse = MockResponse().setHeader("Content-Type", "text/html")
            .setBody("<html lang=de><head><meta property=og:title content='$title'></head></html>")

        /** Antwort der Messages-API mit [text] als einzigem Textblock. */
        fun claude(text: String, stopReason: String = "end_turn"): String {
            val quoted = Json.encodeToString(text)
            return """{"content":[{"type":"thinking","thinking":""},{"type":"text","text":$quoted}],"stop_reason":"$stopReason"}"""
        }
    }
}
