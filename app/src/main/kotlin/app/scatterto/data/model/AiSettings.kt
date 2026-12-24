package app.scatterto.data.model

import app.scatterto.core.cleanToken
import kotlinx.serialization.Serializable

/**
 * Verfügbare KI-Dienste (Reihenfolge = UI-Reihenfolge). Bewusst ohne eingebautes Standardmodell:
 * Die Anbieter schalten Modelle nach gut einem Jahr ab, eine feste ID in der App zeigt dann ins
 * Leere. Ist keins gewählt, nimmt [app.scatterto.data.mammouth.AiRepository] das neueste aus der
 * Live-Liste.
 */
enum class AiService(
    val key: String,
    val displayName: String,
) {
    MAMMOUTH("mammouth", "Mammouth"),
    CLAUDE("claude", "Claude"),
    OPENAI("openai", "OpenAI"),
    GEMINI("gemini", "Gemini");

    companion object {
        fun fromKey(key: String?): AiService = entries.firstOrNull { it.key == key } ?: MAMMOUTH
    }
}

/**
 * KI-Konfiguration (§4.1). Optional abschaltbar; pro Dienst eigener Token und eigenes Modell,
 * damit das Umschalten ohne Neu-Eingabe geht. Ersetzt das frühere MammouthConfig (mit Migration).
 *
 * Standard ist KI AUS: eine frische Installation startet ohne KI (Nutzer schreibt selbst). Wer aus
 * einem alten MammouthConfig migriert, behält KI an (siehe EncryptedCredentialStore.loadAiSettings).
 */
@Serializable
data class AiSettings(
    val enabled: Boolean = false,
    val activeService: String = AiService.MAMMOUTH.key,
    val tokens: Map<String, String> = emptyMap(),
    val models: Map<String, String> = emptyMap(),
    /** Tonalität der Texte (§5.3) — global, nicht je Netzwerk. */
    val tonality: String = Tonality.DEFAULT.key,
) {
    val activeTonality: Tonality get() = Tonality.fromKey(tonality)

    /** Gesäubert auch beim Lesen: Vor 1.1.4 gespeicherte Tokens können Unsichtbares enthalten. */
    fun token(service: AiService): String = cleanToken(tokens[service.key].orEmpty())

    /** Gewähltes Modell oder leer, wenn noch keins gewählt ist. */
    fun model(service: AiService): String = models[service.key].orEmpty().trim()
    val active: AiService get() = AiService.fromKey(activeService)
    val hasActiveToken: Boolean get() = token(active).isNotBlank()
}
