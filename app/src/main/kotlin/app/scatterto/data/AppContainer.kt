package app.scatterto.data

import android.content.Context
import androidx.annotation.StringRes
import app.scatterto.R
import app.scatterto.data.bluesky.BlueskyRepository
import app.scatterto.data.log.EventLog
import app.scatterto.data.mammouth.AiRepository
import app.scatterto.data.mastodon.MastodonRepository
import app.scatterto.data.metadata.OgMetadataFetcher

/**
 * Manuelle Dependency-Injection (§12.3 Nr. 2): ein einziger Container, der den Credential-Store,
 * das Protokoll und die Repositories hält. Schnittstelle, damit die ViewModels ohne Gerät testbar
 * sind; in der App ist es immer [AndroidAppContainer].
 */
interface AppContainer {
    val eventLog: EventLog
    val themePreferences: ThemePreferences
    val credentialStore: CredentialStore
    val metadataFetcher: OgMetadataFetcher
    val aiRepository: AiRepository
    val mastodonRepository: MastodonRepository
    val blueskyRepository: BlueskyRepository

    /** Nutzersichtbarer String in der App-Sprache, für ViewModels. */
    fun text(@StringRes id: Int, vararg args: Any): String
}

/** Wird von [app.scatterto.ScatterToApplication] erzeugt. */
class AndroidAppContainer(context: Context) : AppContainer {
    private val appContext: Context = context.applicationContext

    override fun text(@StringRes id: Int, vararg args: Any): String = appContext.getString(id, *args)

    override val eventLog = EventLog(resolve = { id, args -> text(id, *args) })
    override val themePreferences = ThemePreferences(context)
    override val credentialStore = EncryptedCredentialStore(appContext).also {
        // Sonst stünde man ohne Erklärung vor einer scheinbar frischen App.
        if (it.wasReset) eventLog.error(R.string.log_credentials_reset)
    }
    override val metadataFetcher = OgMetadataFetcher()
    override val aiRepository = AiRepository(eventLog)
    override val mastodonRepository = MastodonRepository()
    override val blueskyRepository = BlueskyRepository(credentialStore, eventLog)
}
