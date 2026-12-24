package app.scatterto.data

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import app.scatterto.data.model.AiService
import app.scatterto.data.model.AiSettings
import app.scatterto.data.model.BlueskyAccount
import app.scatterto.data.model.MammouthConfig
import app.scatterto.data.model.MastodonAccount
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.security.KeyStore

/**
 * Verschlüsselter Credential-Speicher (§8). Alle Tokens/Passwörter/JWTs liegen ausschließlich hier,
 * nie im Klartext, nie im Log.
 *
 * Nutzt bewusst EncryptedSharedPreferences trotz Deprecation (§12.1 Nr. 1): für einen
 * Ein-Nutzer-Client stabil und risikoarm; eine selbstgebaute Keystore-Lösung wäre fehleranfälliger.
 * Eine spätere Migration (AES/GCM + DataStore) bleibt möglich.
 */
class EncryptedCredentialStore(context: Context) : CredentialStore {

    private val opened = openOrReset(open = { open(context) }, reset = { reset(context) })
    private val prefs: SharedPreferences = opened.value

    /** true, wenn der Speicher beschädigt war und leer neu angelegt werden musste. */
    val wasReset: Boolean = opened.wasReset

    private val json = Json { ignoreUnknownKeys = true; explicitNulls = false }

    /** KI-Einstellungen; migriert bei Bedarf den alten MammouthConfig-Token (kein Datenverlust). */
    override fun loadAiSettings(): AiSettings {
        read<AiSettings>(KEY_AI)?.let { return it }
        val old = read<MammouthConfig>(KEY_MAMMOUTH) ?: return AiSettings()
        return AiSettings(
            enabled = true,
            activeService = AiService.MAMMOUTH.key,
            tokens = mapOf(AiService.MAMMOUTH.key to old.token),
            models = mapOf(AiService.MAMMOUTH.key to (old.provider ?: old.fixedModelId ?: "mistral")),
        )
    }

    override fun saveAiSettings(settings: AiSettings) = write(KEY_AI, settings)

    override fun loadMastodon(): MastodonAccount? = read(KEY_MASTODON)
    override fun saveMastodon(account: MastodonAccount) = write(KEY_MASTODON, account)
    override fun clearMastodon() = remove(KEY_MASTODON)

    override fun loadBluesky(): BlueskyAccount? = read(KEY_BLUESKY)

    // Selbe Sperre wie updateBlueskySession: Trennen darf nicht zwischen dessen Lesen und
    // Schreiben rutschen.
    @Synchronized
    override fun saveBluesky(account: BlueskyAccount) = write(KEY_BLUESKY, account)

    @Synchronized
    override fun clearBluesky() = remove(KEY_BLUESKY)

    // Defensiv: ein korrupter Eintrag (Schema-Drift, beschädigte Prefs) darf die App nicht schon
    // beim Start crashen — er verhält sich wie „nicht vorhanden", der Nutzer verbindet neu. Auch
    // getString steht im runCatching: Es wirft, wenn sich der Wert nicht entschlüsseln lässt.
    private inline fun <reified T> read(key: String): T? = runCatching {
        prefs.getString(key, null)?.let { json.decodeFromString<T>(it) }
    }.getOrNull()

    private inline fun <reified T> write(key: String, value: T) {
        prefs.edit { putString(key, json.encodeToString(value)) }
    }

    private fun remove(key: String) {
        prefs.edit { remove(key) }
    }

    private companion object {
        const val FILE_NAME = "scatterto_credentials"
        const val KEY_MAMMOUTH = "mammouth"
        const val KEY_AI = "ai_settings"
        const val KEY_MASTODON = "mastodon"
        const val KEY_BLUESKY = "bluesky"

        fun open(context: Context): SharedPreferences = EncryptedSharedPreferences.create(
            context,
            FILE_NAME,
            MasterKey.Builder(context).setKeyScheme(MasterKey.KeyScheme.AES256_GCM).build(),
            EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
            EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM,
        )

        /** Datei und Hauptschlüssel weg: Passen sie nicht mehr zusammen, ist beides wertlos. */
        fun reset(context: Context) {
            context.deleteSharedPreferences(FILE_NAME)
            runCatching {
                KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
                    .deleteEntry(MasterKey.DEFAULT_MASTER_KEY_ALIAS)
            }
        }
    }
}

internal class Opened<T>(val value: T, val wasReset: Boolean)

/**
 * Öffnet einen Speicher und legt ihn nur dann neu an, wenn er sich auch beim zweiten Versuch nicht
 * öffnen lässt. Ohne das Zurücksetzen stürzte die App bei jedem Start ab, bis man ihre Daten löscht.
 * Der zweite Versuch ist da, weil der Android-Keystore vereinzelt kurz nicht antwortet; dafür darf
 * niemand seine Zugänge verlieren.
 */
internal fun <T> openOrReset(
    open: () -> T,
    reset: () -> Unit,
    pause: () -> Unit = { Thread.sleep(250) },
): Opened<T> {
    runCatching(open).onSuccess { return Opened(it, wasReset = false) }
    pause()
    runCatching(open).onSuccess { return Opened(it, wasReset = false) }
    reset()
    return Opened(open(), wasReset = true)
}
