package app.scatterto.data.mammouth

import app.scatterto.R
import app.scatterto.data.log.EventLog
import app.scatterto.data.metadata.PageMetadata
import app.scatterto.data.model.AiBudget
import app.scatterto.data.model.AiService
import app.scatterto.data.model.AiSettings
import app.scatterto.data.model.GeneratedPosts
import app.scatterto.data.net.ApiException
import app.scatterto.data.net.Network
import app.scatterto.data.net.UserFacingException
import app.scatterto.data.net.apiCall
import app.scatterto.data.net.catching
import retrofit2.HttpException
import java.util.concurrent.ConcurrentHashMap

/** Basis-URLs der Dienste; nur Tests weichen davon ab. */
data class AiEndpoints(
    val mammouth: String = "https://api.mammouth.ai/v1/",
    val openAi: String = "https://api.openai.com/v1/",
    val anthropic: String = "https://api.anthropic.com/",
    val gemini: String = "https://generativelanguage.googleapis.com/",
)

/**
 * KI-Generierung über den gewählten Dienst (§5.3). Mammouth und OpenAI nutzen dasselbe
 * OpenAI-kompatible Schema, Claude die Anthropic-Messages-API, Gemini die generateContent-API.
 * Prompt-Bau ([PromptBuilder]) und JSON-Parsing ([AiResponseParser]) sind dienstunabhängig.
 */
class AiRepository(private val log: EventLog, private val endpoints: AiEndpoints = AiEndpoints()) {

    private val client by lazy { Network.okHttp(readTimeoutSeconds = READ_TIMEOUT_S) }

    private val mammouthApi by lazy { openAiApi(endpoints.mammouth) }
    private val openAiApi by lazy { openAiApi(endpoints.openAi) }
    private val anthropicApi by lazy {
        Network.retrofit(endpoints.anthropic, client).create(AnthropicApi::class.java)
    }
    private val geminiApi by lazy {
        Network.retrofit(endpoints.gemini, client).create(GeminiApi::class.java)
    }

    private fun openAiApi(baseUrl: String): MammouthApi =
        Network.retrofit(baseUrl, client).create(MammouthApi::class.java)

    private class CachedModels(val ids: List<String>, val at: Long)

    private val modelCache = ConcurrentHashMap<AiService, CachedModels>()

    suspend fun generate(
        settings: AiSettings,
        metadata: PageMetadata,
        medium: String?,
        targets: List<GenTarget>,
    ): GeneratedPosts {
        val service = settings.active
        val token = settings.token(service)
        val model = resolveModel(service, settings.model(service), token)
        log.info(R.string.log_ai_generating, service.displayName, model, medium ?: log.string(R.string.log_unknown))

        val system = PromptBuilder.system(targets, settings.activeTonality)
        val user = PromptBuilder.user(medium, metadata.title, metadata.description, targets)

        val content = try {
            complete(service, token, model, system, user)
        } catch (e: ApiException) {
            // 404 heißt bei allen Diensten: Dieses Modell gibt es nicht (mehr).
            if (e.error.status != 404) throw e
            val ids = catching { availableModels(service, token) }.getOrDefault(emptyList())
            val successor = ModelCatalog.successor(service, model, ids) ?: throw e
            log.info(R.string.log_ai_model_replaced, model, successor)
            complete(service, token, successor, system, user)
        }
        return AiResponseParser.parse(
            content,
            wantMastodon = targets.any { it.key == "mastodon" },
            wantBluesky = targets.any { it.key == "bluesky" },
        )
    }

    private suspend fun complete(
        service: AiService,
        token: String,
        model: String,
        system: String,
        user: String,
    ): String? = when (service) {
        AiService.MAMMOUTH -> openAiComplete(mammouthApi, token, model, system, user)
        AiService.OPENAI -> openAiComplete(openAiApi, token, model, system, user)
        AiService.CLAUDE -> claudeComplete(token, model, system, user)
        AiService.GEMINI -> geminiComplete(token, model, system, user)
    }

    /**
     * Prüft Token und Modell gegen die Live-Liste des Dienstes (§4.1); alle vier verlangen dafür
     * einen gültigen Token. Wirft [ApiException], wenn der Dienst ablehnt, und eine IOException
     * ohne Netz. false heißt: Token gut, aber das gewählte Modell gibt es dort nicht.
     */
    suspend fun validate(settings: AiSettings): Boolean {
        val service = settings.active
        val ids = availableModels(service, settings.token(service))
        val model = settings.model(service)
        // Leer = noch keins gewählt, zählt nicht als Fehler. Mammouth heilt sich in resolveModel.
        return ids.isNotEmpty() && (service == AiService.MAMMOUTH || model.isBlank() || model in ids)
    }

    // --- OpenAI-kompatibel (Mammouth, OpenAI) ---

    private suspend fun openAiComplete(api: MammouthApi, token: String, model: String, system: String, user: String): String? {
        val request = ChatRequest(
            model = model,
            messages = listOf(ChatMessage("system", system), ChatMessage("user", user)),
            responseFormat = ResponseFormat("json_object"),
        )
        // apiCall MUSS außen liegen: sonst ist die HttpException schon zur ApiException geworden und
        // der 400-Fallback (Retry ohne response_format/temperature) griffe nie.
        return apiCall {
            try {
                api.chat(bearer(token), request).firstContent()
            } catch (e: HttpException) {
                if (e.code() == 400) {
                    log.info(R.string.log_ai_retry_400)
                    api.chat(bearer(token), request.copy(responseFormat = null, temperature = null)).firstContent()
                } else {
                    throw e
                }
            }
        }
    }

    // --- Anthropic (Claude) ---

    private suspend fun claudeComplete(token: String, model: String, system: String, user: String): String? {
        val response = apiCall {
            anthropicApi.messages(
                apiKey = token,
                version = ANTHROPIC_VERSION,
                request = AnthropicRequest(
                    model = model,
                    maxTokens = CLAUDE_MAX_TOKENS,
                    system = system,
                    messages = listOf(AnthropicMessage("user", user)),
                ),
            )
        }
        // Ohne diese Unterscheidung stünde dort nur „nicht im erwarteten Format".
        when (response.stopReason) {
            "max_tokens" -> throw AiParseException(R.string.error_ai_truncated)
            "refusal" -> throw AiParseException(R.string.error_ai_refused)
        }
        return response.firstText()
    }

    // --- Google Gemini ---

    private suspend fun geminiComplete(token: String, model: String, system: String, user: String): String? = apiCall {
        geminiApi.generate(
            apiKey = token,
            model = model,
            request = GeminiRequest(
                systemInstruction = GeminiContent(parts = listOf(GeminiPart(system))),
                contents = listOf(GeminiContent(role = "user", parts = listOf(GeminiPart(user)))),
            ),
        ).firstText()
    }

    // --- Guthaben (nur Mammouth) ---

    /**
     * Guthabenstand des Accounts, oder null wenn der Dienst das nicht hergibt bzw. der Abruf
     * scheitert. Bewusst nicht werfend: die Anzeige ist Beiwerk und darf nie das Menü stören —
     * das Schema ist undokumentiert und kann jederzeit brechen.
     *
     * Zwei Calls, weil das Budget am Account hängt und nicht am Key: erst die `user_id` aus
     * `/key/info` holen, dann damit `/user/info` abfragen.
     */
    suspend fun budget(service: AiService, token: String): AiBudget? {
        if (service != AiService.MAMMOUTH || token.isBlank()) return null
        return catching {
            val userId = mammouthApi.keyInfo(bearer(token)).info.userId ?: return null
            val info = mammouthApi.userInfo(bearer(token), userId).userInfo
            val max = info.maxBudget ?: return null // ohne Limit gibt es nichts anzuzeigen
            AiBudget(spent = info.spend, max = max, resetAt = info.budgetResetAt)
        }.getOrNull()
    }

    // --- Modell-Listen (für die Einstellungs-Dropdowns) ---

    /**
     * Rohe Modell-Liste eines Dienstes (ungefiltert — die UI filtert via [ModelCatalog]).
     * Fehler werden durchgereicht, damit das Menü einen Ladefehler anzeigen kann.
     */
    suspend fun availableModels(service: AiService, token: String): List<String> {
        val ids = apiCall {
            when (service) {
                AiService.MAMMOUTH -> mammouthApi.models(bearer(token)).data.map { it.id }
                AiService.OPENAI -> openAiApi.models(bearer(token)).data.map { it.id }
                AiService.CLAUDE -> anthropicApi.models(token, ANTHROPIC_VERSION, MODELS_PAGE_SIZE).data.map { it.id }
                AiService.GEMINI -> geminiApi.models(token, MODELS_PAGE_SIZE).models
                    .filter { "generateContent" in it.supportedGenerationMethods }
                    .map { it.name.removePrefix("models/") }
            }
        }
        if (ids.isNotEmpty()) modelCache[service] = CachedModels(ids, System.currentTimeMillis())
        return ids
    }

    // --- Modellauflösung ---

    private suspend fun resolveModel(service: AiService, stored: String, token: String): String {
        val direct = service != AiService.MAMMOUTH
        if (direct && stored.isNotBlank()) return stored
        // Selbstheilung darf nie blockieren: Mit gewähltem Modell geht es auch ohne Liste weiter.
        val all = catching { cachedModels(service, token) }.getOrElse { if (stored.isBlank()) throw it else return stored }
        val model = if (direct) {
            // Noch keins gewählt: dasselbe, das die KI-Einstellungen vorauswählen.
            ModelCatalog.directModels(service, all).firstOrNull()
        } else {
            // Mammouth: gespeicherte konkrete ID nutzen, solange sie im Katalog steht — sonst das
            // neueste Text-Modell des abgeleiteten Anbieters, falls Mammouth ein Modell entfernt.
            if (stored in all && ModelCatalog.isTextModel(stored)) return stored
            ModelCatalog.mammouthModels(MammouthProvider.ofModel(stored) ?: MammouthProvider.DEFAULT, all).firstOrNull()
        }
        return model ?: stored.ifBlank { throw UserFacingException(log.string(R.string.error_ai_no_model)) }
    }

    private suspend fun cachedModels(service: AiService, token: String): List<String> {
        val cached = modelCache[service]
        if (cached != null && System.currentTimeMillis() - cached.at < CACHE_TTL_MS) return cached.ids
        return availableModels(service, token)
    }

    private fun bearer(token: String) = "Bearer $token"

    private companion object {
        const val CACHE_TTL_MS = 30 * 60 * 1000L
        const val ANTHROPIC_VERSION = "2023-06-01"

        /**
         * Obergrenze, keine Bestellung: Bezahlt wird nur, was wirklich entsteht. Die Claude-Modelle
         * ab 5 denken von sich aus vor dem Schreiben, und das zählt mit. Mit den früheren 1024 blieb
         * für den Text mitunter nichts übrig.
         */
        const val CLAUDE_MAX_TOKENS = 8192

        /** Ohne Streaming kommt die Antwort am Stück, Denkpause inklusive (§12.1 Nr. 6: ≥ 60 s). */
        const val READ_TIMEOUT_S = 150L
    }
}
