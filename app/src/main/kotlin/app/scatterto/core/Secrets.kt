package app.scatterto.core

/**
 * Säubert einen eingefügten API-Token: Beim Kopieren aus Webseiten oder Chats rutschen gern
 * unsichtbare Zeichen mit (Nullbreite-Leerzeichen, geschützte Leerzeichen, Umbrüche). Ein Token
 * besteht nur aus sichtbarem ASCII, alles andere fliegt raus.
 *
 * Das ist auch ein Sicherheitspunkt: OkHttp lehnt solche Header-Werte ab und schreibt bei
 * unbekannten Header-Namen den **kompletten Wert** in die Fehlermeldung.
 */
fun cleanToken(raw: String): String = raw.filter { it in '!'..'~' }

private val SECRETS = listOf(
    Regex("""\bBearer\s+\S+"""),
    Regex("""\bsk-\S{6,}"""), // Anthropic, OpenAI, Mammouth
    Regex("""\bAIza\S{6,}"""), // Google
    Regex("""\beyJ\S{10,}"""), // JWT (Bluesky-Session)
    Regex("""\b[a-z0-9]{4}(?:-[a-z0-9]{4}){3}\b"""), // Bluesky-App-Password
)

/**
 * Letztes Netz vor dem Protokoll (§8): Dort soll gar nichts Geheimes ankommen; falls doch einmal
 * ein Fehlertext eins mitbringt, wird es hier unkenntlich. `\S` statt einer Zeichenliste, damit
 * auch der Rest hinter einem unsichtbaren Zeichen verschwindet.
 */
fun redactSecrets(text: String): String =
    SECRETS.fold(text) { current, pattern -> pattern.replace(current, "***") }
