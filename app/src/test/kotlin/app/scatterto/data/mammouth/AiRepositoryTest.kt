package app.scatterto.data.mammouth

import app.scatterto.R
import app.scatterto.data.metadata.PageMetadata
import app.scatterto.data.model.AiSettings
import app.scatterto.data.net.ApiException
import app.scatterto.testing.FakeServer
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.mockwebserver.MockResponse
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class AiRepositoryTest {

    @get:Rule val server = FakeServer()

    private val target = listOf(GenTarget("mastodon", "Mastodon", "German", 400, false))

    private fun claude(model: String?) = AiSettings(
        enabled = true, activeService = "claude", tokens = mapOf("claude" to "tok"),
        models = if (model == null) emptyMap() else mapOf("claude" to model),
    )

    private fun generate(settings: AiSettings) = runBlocking {
        server.container(settings).aiRepository.generate(settings, PageMetadata("Artikel A"), null, target)
    }

    private fun usedModels() = server.seen.filter { it.path.endsWith("v1/messages") }
        .map { body(it.body)["model"]!!.jsonPrimitive.content }

    private fun body(text: String) = kotlinx.serialization.json.Json.parseToJsonElement(text).jsonObject

    @Test fun chosenModelIsUsedWithoutDetour() {
        assertEquals("Text zu A", generate(claude("claude-sonnet-5-6")).mastodon.text)
        assertEquals(listOf("claude-sonnet-5-6"), usedModels())
        assertEquals(0, server.count("v1/models"))
    }

    @Test fun withoutChoiceTheNewestFromTheLiveListIsUsed() {
        generate(claude(null))
        assertEquals(listOf("claude-opus-5-6"), usedModels())
    }

    /** Abgeschaltetes Modell: Die Generierung läuft mit dem Nachfolger derselben Stufe weiter. */
    @Test fun retiredModelIsReplacedByItsTier() {
        server.override = {
            if (it.path.endsWith("v1/messages") && "claude-sonnet-4-5" in it.body) {
                MockResponse().setResponseCode(404).setBody("""{"error":{"type":"not_found_error","message":"model: claude-sonnet-4-5"}}""")
            } else null
        }
        assertEquals("Text zu A", generate(claude("claude-sonnet-4-5")).mastodon.text)
        assertEquals(listOf("claude-sonnet-4-5", "claude-sonnet-5-6"), usedModels())
    }

    @Test fun answerHasRoomForThinking() {
        generate(claude("claude-opus-5-6"))
        val request = body(server.seen.single { it.path.endsWith("v1/messages") }.body)
        assertTrue(request["max_tokens"]!!.jsonPrimitive.int >= 8192)
    }

    @Test fun cutOffAndRefusedAnswersSayWhatHappened() {
        for ((reason, message) in listOf("max_tokens" to R.string.error_ai_truncated, "refusal" to R.string.error_ai_refused)) {
            server.override = {
                if (it.path.endsWith("v1/messages")) FakeServer.json(FakeServer.claude("{\"mastodon\":{\"text\":\"Hal", reason)) else null
            }
            val e = assertThrows(AiParseException::class.java) { generate(claude("claude-opus-5-6")) }
            assertEquals(message, e.resId)
        }
    }

    @Test fun validationAsksTheService() = runBlocking {
        val repository = server.container().aiRepository
        assertTrue(repository.validate(claude("claude-opus-5-6")))
        assertTrue(repository.validate(claude(null)))
        assertFalse(repository.validate(claude("claude-sonnet-4-5")))

        server.override = { MockResponse().setResponseCode(401) }
        val e = assertThrows(ApiException::class.java) { runBlocking { repository.validate(claude("claude-opus-5-6")) } }
        assertEquals(401, e.error.status)
    }
}
