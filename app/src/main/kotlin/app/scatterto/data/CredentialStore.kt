package app.scatterto.data

import app.scatterto.data.model.AiSettings
import app.scatterto.data.model.BlueskyAccount
import app.scatterto.data.model.MastodonAccount

/** Ablage aller Zugangsdaten (§8). In der App immer [EncryptedCredentialStore]. */
interface CredentialStore {
    fun loadAiSettings(): AiSettings
    fun saveAiSettings(settings: AiSettings)

    fun loadMastodon(): MastodonAccount?
    fun saveMastodon(account: MastodonAccount)
    fun clearMastodon()

    fun loadBluesky(): BlueskyAccount?
    fun saveBluesky(account: BlueskyAccount)
    fun clearBluesky()

    /**
     * Legt eine erneuerte Session ab, aber nur, wenn dasselbe Konto noch verbunden ist. Wer während
     * der Erneuerung trennt, bekäme das Konto sonst zurück. Übernommen werden nur die
     * Session-Felder, damit eine inzwischen geänderte Post-Sprache erhalten bleibt.
     */
    fun updateBlueskySession(renewed: BlueskyAccount) {
        synchronized(this) {
            val stored = loadBluesky()?.takeIf { it.isSameAccountAs(renewed) } ?: return
            saveBluesky(
                stored.copy(
                    did = renewed.did,
                    handle = renewed.handle,
                    accessJwt = renewed.accessJwt,
                    refreshJwt = renewed.refreshJwt,
                ),
            )
        }
    }
}
