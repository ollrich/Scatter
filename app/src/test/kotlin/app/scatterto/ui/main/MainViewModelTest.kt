package app.scatterto.ui.main

import androidx.lifecycle.SavedStateHandle
import app.scatterto.R
import app.scatterto.data.AppContainer
import app.scatterto.data.model.AiSettings
import app.scatterto.testing.FakeServer
import app.scatterto.ui.PostStatus
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.SocketPolicy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/** Regressionstests zur Komplettprüfung von v1.1.3: Doppelposts, vertauschte Artikel, Token im Protokoll. */
class MainViewModelTest {

    @get:Rule val server = FakeServer()

    private val state = SavedStateHandle()

    private fun viewModel(container: AppContainer, handle: SavedStateHandle = state) =
        server.onMain { MainViewModel(container, handle) }

    private fun MainViewModel.share(path: String) = server.onMain { onSharedText(server.url(path), null) }

    /** Teilt Artikel A und wartet, bis die Posts dastehen. */
    private fun MainViewModel.readyWithA() {
        share("/A")
        server.onMain { onGenerateClick() }
        server.waitUntil("Posts zu A") { uiState.isDone }
    }

    // --- Doppelposts ---

    @Test fun twoTapsOnSendPostOnce() {
        val vm = viewModel(server.container())
        vm.readyWithA()
        server.delays["/api/v1/statuses"] = 200
        server.delays["/xrpc/com.atproto.repo.createRecord"] = 200

        server.onMain { vm.onSendClick(); vm.onSendClick() }
        server.waitUntil("unterwegs") { vm.uiState.isSending }
        server.onMain { vm.onSendClick() }
        server.waitUntil("alles gesendet") { vm.uiState.allSent }

        assertEquals(1, server.count("createRecord"))
        assertEquals(1, server.count("api/v1/statuses"))
    }

    /** Post kommt an, die Antwort geht verloren: Nachsehen statt noch einmal posten. */
    @Test fun lostAnswerFromBlueskyIsNoSecondPost() {
        val vm = viewModel(server.container())
        vm.readyWithA()
        server.afterCreate = { MockResponse().setSocketPolicy(SocketPolicy.DISCONNECT_AFTER_REQUEST) }

        server.onMain { vm.retryBluesky() }
        server.waitUntil("Bluesky fertig") { vm.uiState.blueskyStatus is PostStatus.Success }

        assertEquals(1, server.posts.size)
        val url = (vm.uiState.blueskyStatus as PostStatus.Success).url
        assertEquals("https://bsky.app/profile/h/post/${server.posts.keys.single()}", url)
    }

    /** Ausgang erst unklar, dann „Trotzdem erneut senden": derselbe Schlüssel, also kein zweiter Post. */
    @Test fun retryAfterUnclearOutcomeIsNoSecondPost() {
        val vm = viewModel(server.container())
        vm.readyWithA()
        server.afterCreate = { MockResponse().setSocketPolicy(SocketPolicy.DISCONNECT_AFTER_REQUEST) }
        server.override = { if (it.path.endsWith("getRecord")) MockResponse().setResponseCode(503) else null }

        server.onMain { vm.retryBluesky() }
        server.waitUntil("unklar") { vm.uiState.blueskyStatus is PostStatus.Uncertain }

        server.override = { null }
        server.onMain { vm.retryBluesky() }
        server.waitUntil("gesendet") { vm.uiState.blueskyStatus is PostStatus.Success }
        assertEquals(1, server.posts.size)
    }

    @Test fun editedTextIsANewPost() {
        val vm = viewModel(server.container())
        vm.readyWithA()
        server.override = { if (it.path.endsWith("createRecord")) MockResponse().setResponseCode(429) else null }
        server.onMain { vm.retryBluesky() }
        server.waitUntil("abgelehnt") { vm.uiState.blueskyStatus is PostStatus.Failed }

        server.override = { null }
        server.onMain { vm.onBlueskyTextChange("Neuer Text"); vm.retryBluesky() }
        server.waitUntil("gesendet") { vm.uiState.blueskyStatus is PostStatus.Success }

        val keys = server.seen.filter { it.path.endsWith("createRecord") }.map { it.body.substringAfter("\"rkey\":\"").take(13) }
        assertEquals(2, keys.toSet().size)
        assertTrue("Neuer Text" in server.posts.values.single())
    }

    // --- Prozess-Tod ---

    @Test fun sentPostStaysSentAfterProcessDeath() {
        val container = server.container()
        val vm = viewModel(container)
        vm.readyWithA()
        server.onMain { vm.onSendClick() }
        server.waitUntil("gesendet") { vm.uiState.allSent }

        val restored = viewModel(container)
        assertTrue(restored.uiState.isDone)
        assertTrue(restored.uiState.allSent)
        assertEquals(vm.uiState.blueskyStatus, restored.uiState.blueskyStatus)
        server.onMain { restored.onSendClick() }
        Thread.sleep(200)
        assertEquals(1, server.count("createRecord"))
        assertEquals(1, server.count("api/v1/statuses"))
    }

    /** App weg, während der Post unterwegs war: unklar anzeigen, und der zweite Versuch verdoppelt nichts. */
    @Test fun postInFlightAtProcessDeathIsUnclearAndSafeToRetry() {
        val container = server.container()
        val vm = viewModel(container)
        vm.readyWithA()
        server.delays["/api/v1/statuses"] = 300
        server.delays["/xrpc/com.atproto.repo.createRecord"] = 300
        server.onMain { vm.onSendClick() }
        server.waitUntil("unterwegs") { vm.uiState.isSending }
        val saved = SavedStateHandle(state.keys().associateWith { state.get<Any?>(it) })
        server.waitUntil("gesendet") { vm.uiState.allSent }

        val restored = viewModel(container, saved)
        assertTrue(restored.uiState.mastodonStatus is PostStatus.Uncertain)
        assertTrue(restored.uiState.blueskyStatus is PostStatus.Uncertain)
        server.onMain { restored.onSendClick() }
        server.waitUntil("erneut gesendet") { restored.uiState.allSent }
        assertEquals(1, server.posts.size)
        assertEquals(1, server.statuses.size)
    }

    @Test fun editedPostUrlSurvivesProcessDeath() {
        val container = server.container()
        val vm = viewModel(container)
        vm.readyWithA()
        server.onMain { vm.onMastodonUrlChange("https://x.de/kurz") }
        assertEquals("https://x.de/kurz", viewModel(container).uiState.mastodon.url)
    }

    // --- Vertauschte Artikel ---

    @Test fun sharingBWhileALoadsShowsOnlyB() {
        val vm = viewModel(server.container())
        server.delays["/A"] = 300
        vm.share("/A")
        server.onMain { vm.onGenerateClick() }
        server.waitUntil("A wird geladen") { server.count("/A") == 1 }
        vm.share("/B")
        Thread.sleep(600)

        assertEquals(server.url("/B"), vm.uiState.urlInput)
        assertFalse(vm.uiState.hasSendableTarget)
        assertFalse(vm.uiState.isGenerating)
        assertEquals("", vm.uiState.metaTitle)
        assertEquals(0, server.count("v1/messages"))

        server.onMain { vm.onGenerateClick() }
        server.waitUntil("Posts zu B") { vm.uiState.isDone }
        assertEquals("Text zu B", vm.uiState.mastodon.text)
        assertEquals(server.url("/B"), vm.uiState.mastodon.url)
    }

    @Test fun sharingBWhileAiWritesShowsOnlyB() {
        val vm = viewModel(server.container())
        server.delays["/v1/messages"] = 300
        vm.share("/A")
        server.onMain { vm.onGenerateClick() }
        server.waitUntil("KI schreibt") { server.count("v1/messages") == 1 }
        vm.share("/B")
        Thread.sleep(600)

        assertEquals("", vm.uiState.mastodon.text)
        assertFalse(vm.uiState.hasSendableTarget)
        assertNull(vm.uiState.generatingWith)
        assertEquals(GenerationPhase.Idle, vm.uiState.generationPhase)
    }

    /** Das Feld ist während des Schreibens editierbar; der Text behält trotzdem seinen Link. */
    @Test fun typingAnotherUrlWhileAiWritesKeepsTheLink() {
        val vm = viewModel(server.container())
        server.delays["/v1/messages"] = 200
        vm.share("/A")
        server.onMain { vm.onGenerateClick() }
        server.waitUntil("KI schreibt") { server.count("v1/messages") == 1 }
        server.onMain { vm.onUrlChange(server.url("/B")) }
        server.waitUntil("Posts zu A") { vm.uiState.isDone }

        assertEquals("Text zu A", vm.uiState.mastodon.text)
        assertEquals(server.url("/A"), vm.uiState.mastodon.url)
        assertEquals(server.url("/A"), vm.uiState.bluesky.url)

        server.onMain { vm.regenerate() }
        server.waitUntil("neu geschrieben") { server.count("v1/messages") == 2 && vm.uiState.isDone }
        assertEquals(server.url("/A"), vm.uiState.mastodon.url)
    }

    /** Ein Ergebnis zu A darf nicht als Status von B erscheinen. */
    @Test fun sharingBWhileASendsDoesNotMarkBAsSent() {
        val vm = viewModel(server.container())
        vm.readyWithA()
        server.delays["/api/v1/statuses"] = 300
        server.delays["/xrpc/com.atproto.repo.createRecord"] = 300
        server.onMain { vm.onSendClick() }
        server.waitUntil("beide unterwegs") { server.count("api/v1/statuses") == 1 && server.count("createRecord") == 1 }
        vm.share("/B")
        server.waitUntil("A angekommen") { server.posts.size == 1 && server.statuses.size == 1 }
        Thread.sleep(300)

        assertEquals(PostStatus.Idle, vm.uiState.mastodonStatus)
        assertEquals(PostStatus.Idle, vm.uiState.blueskyStatus)
    }

    /** Nach einem Ladefehler führt eine korrigierte URL weiter, ohne Titel von Hand. */
    @Test fun correctedUrlAfterFailedLoadWorks() {
        val vm = viewModel(server.container())
        vm.share("/fehlt")
        server.onMain { vm.onGenerateClick() }
        server.waitUntil("Laden gescheitert") { vm.uiState.metadataPhase == MetadataPhase.NeedsManual }
        assertFalse(vm.uiState.canGenerate)

        server.onMain { vm.onUrlChange(server.url("/B")); vm.onGenerateClick() }
        server.waitUntil("Posts zu B") { vm.uiState.isDone }
        assertEquals(server.url("/B"), vm.uiState.mastodon.url)
    }

    @Test fun sharedTitleIsKeptWhenThePageHasNone() {
        val vm = viewModel(server.container())
        server.onMain { vm.onSharedText(server.url("/fehlt"), "Titel aus der App"); vm.onGenerateClick() }
        server.waitUntil("Laden gescheitert") { vm.uiState.metadataPhase == MetadataPhase.NeedsManual }
        assertEquals("Titel aus der App", vm.uiState.metaTitle)
    }

    // --- Token im Protokoll ---

    @Test fun invisibleCharacterInTokenIsRemovedAndNeverShown() {
        for (service in listOf("claude", "gemini", "openai", "mammouth")) {
            val container = server.container(
                AiSettings(enabled = true, activeService = service, tokens = mapOf(service to "sk-GEHEIM\u200B123"), models = mapOf(service to "m")),
            )
            server.override = { if (it.path.startsWith("/v1")) MockResponse().setResponseCode(401) else null }
            val vm = viewModel(container, SavedStateHandle())
            vm.share("/A")
            server.onMain { vm.onGenerateClick() }
            server.waitUntil("Fehler bei $service") { vm.uiState.generationPhase is GenerationPhase.Error }

            assertFalse("Protokoll $service", "GEHEIM" in container.eventLog.formatted())
            assertFalse("Anzeige $service", "GEHEIM" in vm.uiState.generationPhase.toString())
            assertTrue(
                "Header $service",
                server.seen.any { seen -> seen.headers.values.any { it.removePrefix("Bearer ") == "sk-GEHEIM123" } },
            )
        }
    }

    // --- Ohne KI ---

    @Test fun manualModeStartsEmptyWithLinkAndCard() {
        val vm = viewModel(server.container(AiSettings(enabled = false)))
        vm.readyWithA()
        assertEquals("", vm.uiState.mastodon.text)
        assertEquals(server.url("/A"), vm.uiState.bluesky.url)
        assertEquals("Artikel A", vm.uiState.cardTitle)
        assertFalse(vm.uiState.hasSendableTarget)
    }

    @Test fun missingTokenIsReported() {
        val container = server.container(AiSettings(enabled = true, activeService = "claude"))
        val vm = viewModel(container)
        assertTrue(vm.uiState.aiTokenMissing)
        assertFalse(vm.uiState.canGenerate)
        assertEquals("res${R.string.error_no_link}", server.onMain {
            vm.onSharedText("kein Link", null)
            (vm.uiState.generationPhase as GenerationPhase.Error).message
        })
    }
}
