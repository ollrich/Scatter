package app.scatterto.testing

import app.scatterto.data.AppContainer
import app.scatterto.data.CredentialStore
import app.scatterto.data.ThemePreferences
import app.scatterto.data.bluesky.BlueskyRepository
import app.scatterto.data.log.EventLog
import app.scatterto.data.mammouth.AiEndpoints
import app.scatterto.data.mammouth.AiRepository
import app.scatterto.data.mastodon.MastodonRepository
import app.scatterto.data.metadata.OgMetadataFetcher
import app.scatterto.data.model.AiSettings
import app.scatterto.data.model.BlueskyAccount
import app.scatterto.data.model.MastodonAccount

/** Zugangsdaten im Speicher, statt im Android-Keystore. */
class FakeCredentialStore : CredentialStore {
    @Volatile private var ai = AiSettings()
    @Volatile private var mastodon: MastodonAccount? = null
    @Volatile private var bluesky: BlueskyAccount? = null

    override fun loadAiSettings() = ai
    override fun saveAiSettings(settings: AiSettings) { ai = settings }
    override fun loadMastodon() = mastodon
    override fun saveMastodon(account: MastodonAccount) { mastodon = account }
    override fun clearMastodon() { mastodon = null }
    override fun loadBluesky() = bluesky
    @Synchronized override fun saveBluesky(account: BlueskyAccount) { bluesky = account }
    @Synchronized override fun clearBluesky() { bluesky = null }
}

/**
 * Echte Repositories gegen einen Testserver, nur Speicher und String-Ressourcen sind ersetzt.
 * Strings erscheinen als „res<ID>" plus Argumente, damit ein Token in den Argumenten auffiele.
 */
class FakeAppContainer(baseUrl: String) : AppContainer {
    override fun text(id: Int, vararg args: Any): String = (listOf("res$id") + args).joinToString(" ")

    override val eventLog = EventLog(resolve = { id, args -> text(id, *args) })
    override val themePreferences: ThemePreferences get() = error("im Test nicht gebraucht")
    override val credentialStore = FakeCredentialStore()
    override val metadataFetcher = OgMetadataFetcher()
    override val aiRepository = AiRepository(
        eventLog,
        AiEndpoints(mammouth = "${baseUrl}v1/", openAi = "${baseUrl}v1/", anthropic = baseUrl, gemini = baseUrl),
    )
    override val mastodonRepository = MastodonRepository()
    override val blueskyRepository = BlueskyRepository(credentialStore, eventLog)
}
