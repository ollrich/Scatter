package app.scatterto.ui.settings

import app.scatterto.data.model.AiSettings
import app.scatterto.testing.FakeAppContainer
import app.scatterto.testing.FakeServer
import okhttp3.mockwebserver.MockResponse
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class SettingsViewModelTest {

    @get:Rule val server = FakeServer()

    private fun viewModel(container: FakeAppContainer) = server.onMain { SettingsViewModel(container) }

    private fun storedModel(container: FakeAppContainer) = container.credentialStore.loadAiSettings().models["claude"]

    private fun settings(model: String) =
        AiSettings(enabled = true, activeService = "claude", tokens = mapOf("claude" to "tok"), models = mapOf("claude" to model))

    /** Nach dem ersten Speichern gilt das angezeigte Modell. */
    @Test fun modelShownAfterFirstSaveIsTheOneStored() {
        val container = server.container(AiSettings(enabled = true, activeService = "claude"))
        val vm = viewModel(container)
        server.onMain { vm.onAiTokenChange(" tok\u200B "); vm.saveAi() }
        server.waitUntil("Modelle da") { vm.uiState.availableModels.isNotEmpty() }

        assertEquals("claude-opus-5-6", vm.uiState.currentModel)
        assertEquals("claude-opus-5-6", storedModel(container))
        assertEquals("tok", container.credentialStore.loadAiSettings().tokens["claude"])
        server.waitUntil("geprüft") { vm.uiState.aiValidation == ValidationState.Valid }
    }

    @Test fun retiredModelIsReplacedInTheStoreToo() {
        val container = server.container(settings("claude-sonnet-4-5"))
        val vm = viewModel(container)
        server.waitUntil("Modelle da") { vm.uiState.availableModels.isNotEmpty() }
        assertEquals(vm.uiState.currentModel, storedModel(container))
        assertTrue(vm.uiState.currentModel in server.models)
    }

    /** Ein älteres, aber noch gültiges Modell bleibt gewählt und sichtbar. */
    @Test fun olderValidModelStaysSelected() {
        server.models = listOf("claude-opus-5-6", "claude-opus-5-5", "claude-opus-5-1")
        val container = server.container(settings("claude-opus-5-1"))
        val vm = viewModel(container)
        server.waitUntil("Modelle da") { vm.uiState.availableModels.isNotEmpty() }
        assertEquals("claude-opus-5-1", vm.uiState.currentModel)
        assertTrue("claude-opus-5-1" in vm.uiState.availableModels)
        assertEquals("claude-opus-5-1", storedModel(container))
    }

    /** Eine Auswahl ohne „Speichern" bleibt ungespeichert. */
    @Test fun unsavedChoiceIsNotPersistedByReload() {
        val container = server.container(settings("claude-opus-5-6"))
        val vm = viewModel(container)
        server.waitUntil("Modelle da") { vm.uiState.availableModels.isNotEmpty() }
        server.onMain { vm.onModelSelect("claude-sonnet-5-6"); vm.refreshModels() }
        server.waitUntil("neu geladen") { server.count("v1/models") >= 2 && !vm.uiState.modelsLoading }
        assertEquals("claude-sonnet-5-6", vm.uiState.currentModel)
        assertEquals("claude-opus-5-6", storedModel(container))
    }

    /** „Token gültig" gibt es nur, wenn der Dienst den Token wirklich angenommen hat. */
    @Test fun wrongTokenIsNotValid() {
        server.override = { MockResponse().setResponseCode(401).setBody("""{"error":{"message":"invalid x-api-key"}}""") }
        val vm = viewModel(server.container(AiSettings(enabled = true, activeService = "claude")))
        server.onMain { vm.onAiTokenChange("falsch"); vm.saveAi() }
        server.waitUntil("geprüft") { vm.uiState.aiValidation is ValidationState.Invalid }
        assertTrue("invalid x-api-key" in (vm.uiState.aiValidation as ValidationState.Invalid).message)
    }

    /** Trennen, während die Session erneuert wird: Das Konto bleibt getrennt. */
    @Test fun disconnectDuringSessionRefreshStaysDisconnected() {
        server.override = {
            if (it.path.endsWith("getProfile") && it.headers["Authorization"] == "Bearer alt") {
                MockResponse().setResponseCode(400).setBody("""{"error":"ExpiredToken"}""")
            } else null
        }
        server.delays["/xrpc/com.atproto.server.refreshSession"] = 300
        val container = server.container()
        val vm = viewModel(container)
        server.onMain { vm.loadAccountInfo() }
        server.waitUntil("Session wird erneuert") { server.count("refreshSession") == 1 }
        server.onMain { vm.disconnectBluesky() }
        server.waitUntil("Info geladen") { !vm.uiState.accountInfoLoading }

        assertEquals(null, container.credentialStore.loadBluesky())
        assertFalse(vm.uiState.blueskyConnected)
        assertEquals(null, vm.uiState.blueskyInfo)
    }
}
