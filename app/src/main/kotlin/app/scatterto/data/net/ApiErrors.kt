package app.scatterto.data.net

import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import retrofit2.HttpException
import java.io.IOException
import kotlin.coroutines.cancellation.CancellationException

/**
 * Strukturierter API-Fehler. Retrofit liefert von sich aus nur „HTTP 400 Bad Request" — die
 * Begründung steckt im Fehler-Body, der sich nur **einmal** lesen lässt. Deshalb wird er hier
 * genau einmal ausgewertet und weitergereicht.
 *
 * Unterstützt beide gängigen Formen:
 *  - Bluesky/atproto: {"error":"ExpiredToken","message":"…"}
 *  - OpenAI-kompatibel (Mammouth): {"error":{"message":"…","type":"…"}}
 */
data class ApiError(val status: Int, val errorName: String?, val detail: String?) {

    val readable: String
        get() {
            val parts = listOfNotNull(errorName, detail).joinToString(": ")
            // Klammern statt Gedankenstrich: nutzersichtbarer Text, App-Regel „keine Gedankenstriche".
            return if (parts.isBlank()) "HTTP $status" else "HTTP $status ($parts)"
        }

    /**
     * true, wenn die Session erneuert werden muss. Achtung: Das AT-Protokoll meldet einen
     * abgelaufenen Access-Token als **400 mit error="ExpiredToken"**, nicht als 401 (§12.1 Nr. 4).
     */
    val isAuthExpired: Boolean
        get() = status == 401 || errorName in AUTH_ERRORS

    private companion object {
        val AUTH_ERRORS = setOf("ExpiredToken", "InvalidToken", "AuthMissing")
    }
}

/** Fehler mit bereits ausgelesener Begründung — der Body ist danach verbraucht. */
class ApiException(val error: ApiError) : Exception(error.readable)

/**
 * Einheitliche Fehlergrenze der Repositories: HTTP-Fehler werden als [ApiException] mit bereits
 * ausgewertetem Body weitergereicht. ViewModels fangen dadurch überall denselben Typ.
 */
suspend fun <T> apiCall(block: suspend () -> T): T = try {
    block()
} catch (e: HttpException) {
    throw ApiException(e.toApiError())
}

/**
 * Wie `runCatching`, lässt aber den Abbruch einer Coroutine durch. Mit `runCatching` liefe ein
 * abgebrochener Vorgang (neuer Artikel geteilt) einfach weiter und schriebe sein Ergebnis über den
 * neuen Stand.
 */
inline fun <T> catching(block: () -> T): Result<T> = try {
    Result.success(block())
} catch (e: CancellationException) {
    throw e
} catch (e: Throwable) {
    Result.failure(e)
}

/** Fehler, dessen Text schon in der App-Sprache formuliert ist und keine fremden Inhalte trägt. */
class UserFacingException(message: String) : Exception(message)

/**
 * Fehlertext, der in Oberfläche und Protokoll darf, sonst null. Bewusst eine Positivliste (§8):
 * OkHttp und kotlinx.serialization zitieren in ihren Meldungen Header-Werte bzw. Stücke der
 * Antwort, da könnten Tokens oder JWTs drinstehen.
 */
fun Throwable.safeMessage(): String? = when (this) {
    is ApiException -> error.readable
    is UserFacingException -> message
    is IOException -> message
    else -> null
}

/** Für das Protokoll: der sichere Text, sonst wenigstens die Art des Fehlers. */
fun Throwable.logMessage(): String = safeMessage() ?: javaClass.simpleName

/** Liest den Fehler-Body genau einmal aus und wertet ihn aus. */
fun HttpException.toApiError(): ApiError {
    val body = runCatching { response()?.errorBody()?.string() }.getOrNull().orEmpty()
    val (name, detail) = parseErrorParts(body)
    return ApiError(code(), name, detail ?: body.trim().take(300).ifBlank { null })
}

/** Reine Extraktion aus dem Body — ohne Netzwerk, daher unit-testbar. */
internal fun parseErrorParts(body: String): Pair<String?, String?> {
    if (body.isBlank()) return null to null
    val root = runCatching { Network.json.parseToJsonElement(body) }.getOrNull() as? JsonObject
        ?: return null to null

    val errorField = root["error"]
    val errorName = (errorField as? JsonPrimitive)?.contentOrNull
    val nestedMessage = (errorField as? JsonObject)?.get("message")
        ?.let { (it as? JsonPrimitive)?.contentOrNull }
    val detail = (root["message"] as? JsonPrimitive)?.contentOrNull ?: nestedMessage

    return errorName to detail
}
