package app.scatterto.ui.main

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.scatterto.core.composePost
import app.scatterto.core.computeFacets
import app.scatterto.core.extractUrl
import app.scatterto.core.mediumNameFrom
import app.scatterto.core.normalizeHashtag
import app.scatterto.core.stripTrackingParams
import app.scatterto.data.AppContainer
import app.scatterto.data.bluesky.LinkCard
import app.scatterto.data.bluesky.OutcomeUnknownException
import app.scatterto.data.bluesky.PostKey
import app.scatterto.R
import app.scatterto.data.mammouth.AiParseException
import app.scatterto.data.mammouth.GenTarget
import app.scatterto.data.mammouth.PromptBuilder
import app.scatterto.data.metadata.OgMetadataFetcher
import app.scatterto.data.metadata.OgMetadataFetcher.Companion.limitTo
import app.scatterto.data.metadata.PageMetadata
import app.scatterto.data.model.PostLanguages
import app.scatterto.data.model.withSourceLanguageNote
import app.scatterto.data.net.catching
import app.scatterto.data.net.logMessage
import app.scatterto.data.net.safeMessage
import app.scatterto.ui.PostStatus
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import java.net.SocketTimeoutException
import java.util.UUID

/**
 * Orchestriert die Hauptseite (§5) und das getrennte Sende-/Retry-Handling (§7).
 * Der übergebene [savedStateHandle] rettet URL, Metadaten und generierte Inhalte über
 * Process-Death (§12.3 Nr. 4).
 */
class MainViewModel(
    private val container: AppContainer,
    private val savedStateHandle: SavedStateHandle,
) : ViewModel() {

    var uiState by mutableStateOf(MainUiState())
        private set

    // Protokoll für die Diagnose (§8: niemals Credentials hineinschreiben).
    private val log = container.eventLog

    private fun str(id: Int): String = container.text(id)

    // Aus den Seiten-Metadaten gemerkt; Titel/Beschreibung leben editierbar im UI-State.
    private var siteName: String? = null
    private var imageUrl: String? = null
    private var articleLanguage: String? = null

    // Schlüssel gegen Doppelposts (§12.1 Nr. 5): bleiben über alle Versuche desselben Inhalts
    // gleich, auch über einen Prozess-Tod; ein geänderter Inhalt bekommt neue. Der für Bluesky
    // entsteht erst beim Senden, weil er den Zeitpunkt des Posts mitträgt.
    private var mastodonKey: String = UUID.randomUUID().toString()
    private var blueskyKey: PostKey? = null

    /** Laden und Schreiben für den aktuellen Artikel; ein neuer Artikel bricht es ab. */
    private var work: Job? = null

    /**
     * Zählt die Artikel. Ein laufendes Senden wird bei einem neuen Artikel nicht abgebrochen, sein
     * Ergebnis darf aber nicht als Status des neuen erscheinen.
     */
    private var article = 0

    init {
        refreshConnections()
        savedStateHandle.get<String>(KEY_URL)?.let { restore(it) }
    }

    /** Öffentlich, damit die Hauptseite nach Rückkehr aus den Einstellungen neu laden kann. */
    fun refreshConnections() {
        val mastodon = container.credentialStore.loadMastodon()
        val bluesky = container.credentialStore.loadBluesky()
        val ai = container.credentialStore.loadAiSettings()
        uiState = uiState.copy(
            mastodonConnected = mastodon != null,
            blueskyConnected = bluesky != null,
            mastodonHandle = mastodon?.handle,
            blueskyHandle = bluesky?.handle,
            mastodonAvatarUrl = mastodon?.avatarUrl,
            blueskyAvatarUrl = bluesky?.avatarUrl,
            mastodonMaxChars = mastodon?.maxCharacters ?: 500,
            mastodonLanguage = mastodon?.effectiveLanguage ?: "de",
            blueskyLanguage = bluesky?.effectiveLanguage ?: "en",
            aiEnabled = ai.enabled,
            aiTokenMissing = ai.enabled && !ai.hasActiveToken,
        )
    }

    private fun restore(url: String) {
        val metaTitle = savedStateHandle.get<String>(KEY_META_TITLE) ?: ""
        val metaDescription = savedStateHandle.get<String>(KEY_META_DESC) ?: ""
        val mastodon = NetworkPost(
            text = savedStateHandle[KEY_M_TEXT] ?: "",
            extraHashtags = savedStateHandle.get<String>(KEY_M_TAGS)?.toTagList() ?: emptyList(),
            url = savedStateHandle[KEY_M_URL] ?: url,
        )
        val bluesky = NetworkPost(
            text = savedStateHandle[KEY_B_TEXT] ?: "",
            extraHashtags = savedStateHandle.get<String>(KEY_B_TAGS)?.toTagList() ?: emptyList(),
            url = savedStateHandle[KEY_B_URL] ?: url,
        )

        siteName = savedStateHandle[KEY_SITE]
        imageUrl = savedStateHandle[KEY_IMAGE]
        articleLanguage = savedStateHandle[KEY_LANG]

        savedStateHandle.get<String>(KEY_M_KEY)?.let { mastodonKey = it }
        val rkey = savedStateHandle.get<String>(KEY_B_RKEY)
        val createdAt = savedStateHandle.get<String>(KEY_B_CREATED)
        if (rkey != null && createdAt != null) blueskyKey = PostKey(rkey, createdAt)

        // Phasen mit wiederherstellen (§12.3 Nr. 4): Sonst wären die geretteten Texte im State,
        // aber unsichtbar — und der nächste Klick würde den bezahlten KI-Call wiederholen.
        val hasPosts = mastodon.text.isNotBlank() || bluesky.text.isNotBlank()
        val hasMeta = metaTitle.isNotBlank() || metaDescription.isNotBlank()
        // Geladen, aber ohne Ergebnis: dann zählt es nicht, und „Generieren" versucht es erneut.
        val fetchedUrl = savedStateHandle.get<String>(KEY_FETCHED)?.takeIf { hasMeta || hasPosts }

        uiState = uiState.copy(
            urlInput = url,
            fetchedUrl = fetchedUrl,
            metaTitle = metaTitle,
            metaDescription = metaDescription,
            metadataPhase = if (fetchedUrl != null && hasMeta) MetadataPhase.Ready else MetadataPhase.Idle,
            generationPhase = if (hasPosts) GenerationPhase.Done else GenerationPhase.Idle,
            mastodon = mastodon,
            bluesky = bluesky,
            mastodonStatus = PostStatus.fromSaved(savedStateHandle[KEY_M_STATUS], str(R.string.status_uncertain_masto)),
            blueskyStatus = PostStatus.fromSaved(savedStateHandle[KEY_B_STATUS], str(R.string.status_uncertain)),
            // Die Karte kommt fertig aufgelöst aus dem State (inkl. etwaiger Hand-Korrekturen) —
            // hier darf nichts neu abgeleitet werden.
            cardTitle = savedStateHandle[KEY_CARD_TITLE] ?: "",
            cardDescription = savedStateHandle[KEY_CARD_DESC] ?: "",
            cardImageUrl = imageUrl,
            cardEnabled = savedStateHandle[KEY_CARD_ENABLED] ?: true,
        )
    }

    // --- Einsprung ---

    /** Aus dem Share-Intent (§5.1): URL extrahieren, Metadaten laden und automatisch generieren. */
    fun onSharedText(sharedText: String, subject: String?) {
        refreshConnections()
        val url = extractUrl(sharedText)?.let(::stripTrackingParams)
        if (url == null) {
            uiState = uiState.copy(
                generationPhase = GenerationPhase.Error(str(R.string.error_no_link)),
            )
            return
        }
        // Kein Auto-Start: erst Netzwerkauswahl treffen, dann „Generieren" (Nutzer-Entscheidung).
        // Ein neuer Share ersetzt den kompletten Zustand (§12.2 Nr. 8) — sonst blieben die
        // generierten Texte des VORHERIGEN Artikels stehen und wären sendbar.
        beginArticle(url, title = subject.orEmpty().limitTo(OgMetadataFetcher.MAX_TITLE_CHARS))
    }

    /**
     * Setzt alles auf einen neuen Artikel. Läuft für den vorigen noch etwas, wird es abgebrochen:
     * Sein Ergebnis käme sonst später an und stünde mit dem Link des neuen Artikels da, sendbar.
     */
    private fun beginArticle(url: String, title: String) {
        work?.cancel()
        article++
        siteName = null
        imageUrl = null
        articleLanguage = null
        clearCard()
        val empty = NetworkPost()
        uiState = uiState.copy(
            urlInput = url,
            fetchedUrl = null,
            postsEdited = false,
            generatingWith = null,
            metaTitle = title,
            metaDescription = "",
            metadataPhase = MetadataPhase.Idle,
            generationPhase = GenerationPhase.Idle,
            mastodon = empty,
            bluesky = empty,
        )
        setMastodonStatus(PostStatus.Idle)
        setBlueskyStatus(PostStatus.Idle)
        renewMastodonKey()
        setBlueskyKey(null)
        // Ohne URL gibt es nichts wiederherzustellen (siehe init).
        savedStateHandle[KEY_URL] = url.ifBlank { null }
        listOf(KEY_FETCHED, KEY_SITE, KEY_IMAGE, KEY_LANG).forEach { savedStateHandle[it] = null }
        persistMeta()
        persistPosts(empty, empty)
    }

    fun onUrlChange(value: String) {
        uiState = uiState.copy(urlInput = value)
    }

    fun toggleMastodon() {
        // Mindestens ein aktives Ziel muss bleiben.
        if (uiState.mastodonEnabled && !uiState.activeBluesky) return
        uiState = uiState.copy(mastodonEnabled = !uiState.mastodonEnabled)
    }

    fun toggleBluesky() {
        if (uiState.blueskyEnabled && !uiState.activeMastodon) return
        uiState = uiState.copy(blueskyEnabled = !uiState.blueskyEnabled)
    }

    /** „Generieren"-Klick: Metadaten nur laden, wenn die URL neu ist (§5.1). */
    fun onGenerateClick() {
        if (!uiState.canGenerate || uiState.isGenerating) return
        val url = stripTrackingParams(uiState.urlInput.trim())
        val previous = uiState.fetchedUrl
        when {
            url == previous -> startWork { generatePosts(url) }
            else -> {
                // Von Hand eine neue URL eingetragen: Texte und Sende-Status gehören zum vorigen
                // Artikel. Nach einem Share ist schon alles leer, bis auf den mitgeteilten Titel.
                if (previous != null) beginArticle(url, title = "")
                uiState = uiState.copy(urlInput = url)
                savedStateHandle[KEY_URL] = url
                loadMetadataThenGenerate(url)
            }
        }
    }

    /** Erneuter Metadaten-Abruf derselben URL (NeedsManual, z. B. nach Funkloch). */
    fun retryMetadata() {
        if (uiState.isGenerating) return
        // Inzwischen eine andere URL im Feld (Tippfehler korrigiert)? Dann ist es ein neuer Artikel.
        val url = uiState.fetchedUrl?.takeUnless { uiState.urlChanged } ?: return onGenerateClick()
        loadMetadataThenGenerate(url)
    }

    /** Setzt alles für einen neuen Artikel zurück (Abschluss-Aktion nach erfolgreichem Senden). */
    fun startNew() = beginArticle(url = "", title = "")

    /** „Neu generieren": nutzt die vorhandenen (ggf. editierten) Metadaten, ohne erneuten OG-Abruf. */
    fun regenerate() {
        if (!uiState.aiEnabled || !uiState.canGenerate || uiState.isGenerating || uiState.isSending) return
        // Die geladene URL, nicht die im Feld: Dort kann schon die nächste stehen, die Metadaten
        // sind aber noch die dieses Artikels.
        val url = uiState.fetchedUrl ?: uiState.urlInput
        startWork { generatePosts(url) }
    }

    /** Immer nur ein Vorgang zugleich; ein neuer löst den alten ab. */
    private fun startWork(block: suspend CoroutineScope.() -> Unit) {
        work?.cancel()
        work = viewModelScope.launch(block = block)
    }

    fun onMetaTitleChange(value: String) {
        uiState = uiState.copy(metaTitle = value)
        savedStateHandle[KEY_META_TITLE] = value
    }

    fun onMetaDescriptionChange(value: String) {
        uiState = uiState.copy(metaDescription = value)
        savedStateHandle[KEY_META_DESC] = value
    }

    private fun loadMetadataThenGenerate(url: String) {
        uiState = uiState.copy(metadataPhase = MetadataPhase.Loading, generationPhase = GenerationPhase.Idle)
        startWork {
            log.info(R.string.log_meta_loading, url)
            val metadata = catching { container.metadataFetcher.fetch(url) }.getOrNull()
            uiState = uiState.copy(fetchedUrl = url)
            savedStateHandle[KEY_FETCHED] = url
            siteName = metadata?.siteName
            imageUrl = metadata?.imageUrl
            articleLanguage = metadata?.language
            savedStateHandle[KEY_SITE] = siteName
            savedStateHandle[KEY_IMAGE] = imageUrl
            savedStateHandle[KEY_LANG] = articleLanguage

            if (metadata != null && metadata.isUsable) {
                log.info(R.string.log_meta_ok, metadata.siteName ?: str(R.string.log_site_missing))
                uiState = uiState.copy(
                    metadataPhase = MetadataPhase.Ready,
                    metaTitle = metadata.title ?: uiState.metaTitle,
                    metaDescription = metadata.description.orEmpty(),
                )
                persistMeta()
                generatePosts(url)
            } else {
                // Fallback: manuelle Felder anzeigen, NICHT automatisch generieren (§12.2 Nr. 2).
                log.error(R.string.log_meta_unusable)
                uiState = uiState.copy(metadataPhase = MetadataPhase.NeedsManual)
            }
        }
    }

    /**
     * Schreibt die Posts zum Artikel [url]. Die URL kommt als Parameter statt aus dem Eingabefeld:
     * Das ist während der Wartezeit editierbar, der Text gehört aber zu dem, was geladen wurde.
     */
    private suspend fun generatePosts(url: String) {
        val settings = container.credentialStore.loadAiSettings()
        // KI aus: Nutzer schreibt selbst -> leere, editierbare Bereiche anzeigen.
        if (!settings.enabled) {
            enterManualMode(url)
            return
        }
        if (!settings.hasActiveToken) {
            uiState = uiState.copy(
                aiTokenMissing = true,
                generationPhase = GenerationPhase.Error(str(R.string.error_no_ai_token)),
            )
            return
        }

        // Nur Netzwerke, die aktiv sind UND weder gepostet noch unterwegs: Neu-Generieren
        // darf weder einen bereits abgesetzten Post „vergessen" (Doppelpost-Falle) noch den Text
        // eines gerade abgewählten Netzwerks mit der leeren Parser-Antwort überschreiben.
        val wantMastodon = uiState.activeMastodon && !uiState.mastodonStatus.blocksSending
        val wantBluesky = uiState.activeBluesky && !uiState.blueskyStatus.blocksSending
        if (!wantMastodon && !wantBluesky) return

        uiState = uiState.copy(
            generationPhase = GenerationPhase.Generating,
            generatingWith = settings.active.displayName,
        )
        try {
            val metadata = PageMetadata(
                title = uiState.metaTitle.ifBlank { null },
                description = uiState.metaDescription.ifBlank { null },
                imageUrl = imageUrl,
                siteName = siteName,
            )
            val targets = buildList {
                if (wantMastodon) add(
                    GenTarget(
                        key = "mastodon", label = "Mastodon",
                        languageName = PostLanguages.englishName(uiState.mastodonLanguage)
                            .ifBlank { uiState.mastodonLanguage },
                        budget = PromptBuilder.mastodonTextBudget(uiState.mastodonMaxChars),
                        wantsCard = false,
                    ),
                )
                if (wantBluesky) add(
                    GenTarget(
                        key = "bluesky", label = "Bluesky",
                        languageName = PostLanguages.englishName(uiState.blueskyLanguage)
                            .ifBlank { uiState.blueskyLanguage },
                        budget = PromptBuilder.blueskyTextBudget(),
                        wantsCard = true,
                    ),
                )
            }
            val medium = siteName ?: mediumNameFrom(url)
            val posts = container.aiRepository.generate(settings, metadata, medium, targets)
            val mastodon = if (wantMastodon) {
                NetworkPost(posts.mastodon.text, posts.mastodon.extraHashtags, url)
            } else uiState.mastodon
            val bluesky = if (wantBluesky) {
                NetworkPost(posts.bluesky.text, posts.bluesky.extraHashtags, url)
            } else uiState.bluesky
            persistPosts(mastodon, bluesky)
            if (wantMastodon) {
                renewMastodonKey()
                setMastodonStatus(PostStatus.Idle)
            }
            if (wantBluesky) {
                setBlueskyKey(null)
                setBlueskyStatus(PostStatus.Idle)
                setCard(posts.bluesky.cardTitle, posts.bluesky.cardDescription)
            }
            uiState = uiState.copy(
                generationPhase = GenerationPhase.Done,
                generatingWith = null,
                postsEdited = false,
                metadataPhase = resolvedMetadataPhase(),
                mastodon = mastodon,
                bluesky = bluesky,
            )
        } catch (e: CancellationException) {
            throw e // neuer Artikel: hier darf nichts mehr in den Zustand
        } catch (e: AiParseException) {
            // Eigener Zweig: die Meldung kommt als String-Ressource in der App-Sprache,
            // nicht als hartes Deutsch aus der Exception-Message.
            log.error(R.string.log_ai_error, str(e.resId))
            uiState = uiState.copy(generationPhase = GenerationPhase.Error(str(e.resId)), generatingWith = null)
        } catch (e: Exception) {
            // Nur geprüfte Meldungen (§8): OkHttp zitiert bei einem ungültigen Header den Token.
            log.error(R.string.log_ai_error, e.logMessage())
            uiState = uiState.copy(
                generationPhase = GenerationPhase.Error(e.safeMessage() ?: str(R.string.error_generation_failed)),
                generatingWith = null,
            )
        }
    }

    /** Manuell eingegebene Metadaten haben funktioniert -> Warnhinweis auflösen. */
    private fun resolvedMetadataPhase(): MetadataPhase =
        if (uiState.metadataPhase == MetadataPhase.NeedsManual) MetadataPhase.Ready else uiState.metadataPhase

    /** KI aus: leere, editierbare Bereiche zum Selbstschreiben (Metadaten sind bereits geladen). */
    private fun enterManualMode(url: String) {
        // Wie beim Generieren: Was gepostet oder unterwegs ist, bleibt unangetastet.
        val resetMastodon = !uiState.mastodonStatus.blocksSending
        val resetBluesky = !uiState.blueskyStatus.blocksSending
        val mastodon = if (resetMastodon) NetworkPost(url = url) else uiState.mastodon
        val bluesky = if (resetBluesky) NetworkPost(url = url) else uiState.bluesky
        persistPosts(mastodon, bluesky)
        if (resetMastodon) {
            renewMastodonKey()
            setMastodonStatus(PostStatus.Idle)
        }
        if (resetBluesky) {
            setBlueskyKey(null)
            setBlueskyStatus(PostStatus.Idle)
            // Ohne KI trägt die Karte die Metadaten der Seite — sie bleibt editierbar.
            setCard(null, null)
        }
        uiState = uiState.copy(
            generationPhase = GenerationPhase.Done,
            generatingWith = null,
            postsEdited = false,
            metadataPhase = resolvedMetadataPhase(),
            mastodon = mastodon,
            bluesky = bluesky,
        )
    }

    // --- Editieren ---

    fun onMastodonTextChange(value: String) = updateMastodon { it.copy(text = value) }
    fun onMastodonUrlChange(value: String) = updateMastodon { it.copy(url = value) }
    fun addMastodonHashtag(tag: String) = updateMastodon { it.copy(extraHashtags = it.extraHashtags.addTag(tag)) }
    fun removeMastodonHashtag(tag: String) = updateMastodon { it.copy(extraHashtags = it.extraHashtags - tag) }

    fun onBlueskyTextChange(value: String) = updateBluesky { it.copy(text = value) }
    fun onBlueskyUrlChange(value: String) = updateBluesky { it.copy(url = value) }
    fun addBlueskyHashtag(tag: String) = updateBluesky { it.copy(extraHashtags = it.extraHashtags.addTag(tag)) }
    fun removeBlueskyHashtag(tag: String) = updateBluesky { it.copy(extraHashtags = it.extraHashtags - tag) }

    private fun List<String>.addTag(raw: String): List<String> {
        val tag = normalizeHashtag(raw)
        return if (tag.isEmpty() || tag in this) this else this + tag
    }

    // Geänderter Inhalt = neuer Post -> neuer Schlüssel. Nur der Retry DESSELBEN Inhalts (z. B.
    // nach Timeout) behält ihn, sonst käme nach einem Edit der alte Post als vermeintlicher Erfolg
    // zurück (§12.1 Nr. 5).

    private fun updateMastodon(block: (NetworkPost) -> NetworkPost) {
        val updated = block(uiState.mastodon)
        if (updated == uiState.mastodon) return
        renewMastodonKey()
        uiState = uiState.copy(mastodon = updated, postsEdited = true)
        persistPosts(updated, uiState.bluesky)
    }

    private fun updateBluesky(block: (NetworkPost) -> NetworkPost) {
        val updated = block(uiState.bluesky)
        if (updated == uiState.bluesky) return
        setBlueskyKey(null)
        uiState = uiState.copy(bluesky = updated, postsEdited = true)
        persistPosts(uiState.mastodon, updated)
    }

    private fun renewMastodonKey() {
        mastodonKey = UUID.randomUUID().toString()
        savedStateHandle[KEY_M_KEY] = mastodonKey
    }

    private fun setBlueskyKey(key: PostKey?) {
        blueskyKey = key
        savedStateHandle[KEY_B_RKEY] = key?.rkey
        savedStateHandle[KEY_B_CREATED] = key?.createdAt
    }

    // --- Absenden (§5.5, §7) ---

    private fun setMastodonStatus(status: PostStatus) {
        uiState = uiState.copy(mastodonStatus = status)
        savedStateHandle[KEY_M_STATUS] = status.toSaved()
    }

    private fun setBlueskyStatus(status: PostStatus) {
        uiState = uiState.copy(blueskyStatus = status)
        savedStateHandle[KEY_B_STATUS] = status.toSaved()
    }

    /**
     * Beide Netzwerke unabhängig voneinander (§7) und sofort: Jedes liest seinen Inhalt im Moment
     * des Tippens. Nacheinander läse das zweite den Zustand erst, wenn das erste fertig ist, und
     * bis dahin kann schon ein anderer Artikel da sein.
     */
    fun onSendClick() {
        // Nur Netzwerke mit generiertem Text: Ein nach der Generierung aktivierter Chip hat
        // noch keinen Inhalt und darf keinen leeren (Nur-URL-)Post absetzen.
        if (uiState.mastodonSendable) retryMastodon()
        if (uiState.blueskySendable) retryBluesky()
    }

    fun retryMastodon() {
        viewModelScope.launch { sendMastodon() }
    }

    fun retryBluesky() {
        viewModelScope.launch { sendBluesky() }
    }

    private suspend fun sendMastodon() {
        // Direkt vor dem Senden prüfen: Bei zwei schnellen Tipps ist der erste hier schon Pending.
        if (uiState.mastodonStatus.blocksSending || uiState.isGenerating) return
        val account = container.credentialStore.loadMastodon() ?: return
        if (uiState.mastodon.text.isBlank()) return
        val sentFor = article
        setMastodonStatus(PostStatus.Pending)
        log.info(R.string.log_masto_sending)
        val result = try {
            val post = composePost(uiState.mastodon.text, uiState.mastodon.extraHashtags, uiState.mastodon.url)
            val url = container.mastodonRepository.post(account, post, mastodonKey, language = account.effectiveLanguage)
            log.info(R.string.log_masto_posted)
            PostStatus.Success(url)
        } catch (e: CancellationException) {
            throw e
        } catch (e: SocketTimeoutException) {
            // Idempotency-Key macht den Retry sicher (§12.1 Nr. 5).
            log.error(R.string.log_masto_timeout)
            PostStatus.Failed(str(R.string.status_timeout_safe))
        } catch (e: Exception) {
            log.error(R.string.log_masto_error, e.logMessage())
            PostStatus.Failed(e.safeMessage() ?: str(R.string.error_post_failed))
        }
        if (article == sentFor) setMastodonStatus(result)
    }

    private suspend fun sendBluesky() {
        if (uiState.blueskyStatus.blocksSending || uiState.isGenerating) return
        val account = container.credentialStore.loadBluesky() ?: return
        if (uiState.bluesky.text.isBlank()) return
        val sentFor = article
        val key = blueskyKey ?: PostKey.create().also(::setBlueskyKey)
        setBlueskyStatus(PostStatus.Pending)
        log.info(R.string.log_bsky_sending)
        val result = try {
            // Mit Karte bleibt die URL aus dem Text (die Karte trägt den Link, spart ~30–40 %
            // Budget); ohne wirksame Karte (Schalter aus oder leer) wandert sie in den Text —
            // ein Post ganz ohne Link darf nie entstehen.
            val withCard = uiState.effectiveCard
            val post = composePost(
                uiState.bluesky.text, uiState.bluesky.extraHashtags, uiState.bluesky.url, includeUrl = !withCard,
            )
            val facets = computeFacets(post, uiState.bluesky.url)
            val lang = account.effectiveLanguage
            // Link-Vorschau (§6): genau die Werte aus der Vorschau — WYSIWYG, keine Ableitung mehr.
            val card = if (withCard) {
                uiState.bluesky.url.trim().takeIf { it.isNotEmpty() }?.let {
                    LinkCard(
                        uri = it,
                        title = uiState.cardTitle,
                        description = uiState.cardDescription,
                        imageUrl = uiState.cardImageUrl,
                    )
                }
            } else null
            val url = container.blueskyRepository.post(account, post, facets, card, key, langs = listOf(lang))
            log.info(R.string.log_bsky_posted, facets.size)
            PostStatus.Success(url)
        } catch (e: CancellationException) {
            throw e
        } catch (e: OutcomeUnknownException) {
            // Auch auf Nachfrage keine Antwort: nicht automatisch retryen (§12.1 Nr. 5).
            log.error(R.string.log_bsky_timeout)
            PostStatus.Uncertain(str(R.string.status_uncertain))
        } catch (e: SocketTimeoutException) {
            // Der Server sagt, der Post ist nicht da, und der feste Schlüssel sichert den Retry.
            log.error(R.string.log_bsky_error, str(R.string.status_timeout_safe))
            PostStatus.Failed(str(R.string.status_timeout_safe))
        } catch (e: Exception) {
            log.error(R.string.log_bsky_error, e.logMessage())
            PostStatus.Failed(e.safeMessage() ?: str(R.string.error_post_failed))
        }
        if (article == sentFor) setBlueskyStatus(result)
    }

    private fun persistMeta() {
        savedStateHandle[KEY_META_TITLE] = uiState.metaTitle
        savedStateHandle[KEY_META_DESC] = uiState.metaDescription
    }

    /**
     * Setzt die Karte auf das, was gesendet würde: KI-Werte, sonst Metadaten, inklusive
     * Sprachhinweis. Bewusst EINMAL beim Generieren aufgelöst statt beim Senden — nur so sieht der
     * Nutzer die echten Werte und kann sie korrigieren.
     */
    private fun setCard(aiTitle: String?, aiDescription: String?) {
        val title = aiTitle?.ifBlank { null } ?: uiState.metaTitle
        val description = withSourceLanguageNote(
            aiDescription?.ifBlank { null } ?: uiState.metaDescription,
            articleLanguage,
            uiState.blueskyLanguage,
        )
        // Neue Generierung = frische Karte: der Mitsenden-Schalter geht zurück auf an.
        uiState = uiState.copy(
            cardTitle = title, cardDescription = description,
            cardImageUrl = imageUrl, cardEnabled = true,
        )
        savedStateHandle[KEY_CARD_TITLE] = title
        savedStateHandle[KEY_CARD_DESC] = description
        savedStateHandle[KEY_CARD_ENABLED] = true
    }

    /**
     * Leert die Karte komplett (neuer Share, neuer Artikel). Nicht dasselbe wie [setCard] mit null:
     * das würde auf die Metadaten zurückfallen — und beim Share stehen dort noch die des VORIGEN
     * Artikels, weil der Reset vor dem Setzen der neuen läuft.
     */
    private fun clearCard() {
        uiState = uiState.copy(cardTitle = "", cardDescription = "", cardImageUrl = null, cardEnabled = true)
        savedStateHandle[KEY_CARD_TITLE] = null
        savedStateHandle[KEY_CARD_DESC] = null
        savedStateHandle[KEY_CARD_ENABLED] = null
    }

    fun onCardTitleChange(value: String) = updateCard(title = value)
    fun onCardDescriptionChange(value: String) = updateCard(description = value)
    fun onCardEnabledChange(value: Boolean) = updateCard(enabled = value)

    private fun updateCard(
        title: String = uiState.cardTitle,
        description: String = uiState.cardDescription,
        enabled: Boolean = uiState.cardEnabled,
    ) {
        val updated = uiState.copy(cardTitle = title, cardDescription = description, cardEnabled = enabled)
        if (updated == uiState) return
        setBlueskyKey(null) // die Karte ist Teil des Posts: geändert = neuer Inhalt
        uiState = updated
        savedStateHandle[KEY_CARD_TITLE] = title
        savedStateHandle[KEY_CARD_DESC] = description
        savedStateHandle[KEY_CARD_ENABLED] = enabled
    }

    private fun persistPosts(mastodon: NetworkPost, bluesky: NetworkPost) {
        savedStateHandle[KEY_M_TEXT] = mastodon.text
        savedStateHandle[KEY_M_TAGS] = mastodon.extraHashtags.toTagString()
        savedStateHandle[KEY_M_URL] = mastodon.url.ifBlank { null }
        savedStateHandle[KEY_B_TEXT] = bluesky.text
        savedStateHandle[KEY_B_TAGS] = bluesky.extraHashtags.toTagString()
        savedStateHandle[KEY_B_URL] = bluesky.url.ifBlank { null }
    }

    private fun List<String>.toTagString() = joinToString(" ")
    private fun String.toTagList() = split(" ").filter { it.isNotBlank() }

    private companion object {
        const val KEY_URL = "url"
        const val KEY_FETCHED = "fetched_url"
        const val KEY_META_TITLE = "meta_title"
        const val KEY_META_DESC = "meta_desc"
        const val KEY_SITE = "site_name"
        const val KEY_IMAGE = "image_url"
        const val KEY_LANG = "article_lang"
        const val KEY_CARD_TITLE = "card_title"
        const val KEY_CARD_DESC = "card_desc"
        const val KEY_CARD_ENABLED = "card_enabled"
        const val KEY_M_TEXT = "m_text"
        const val KEY_M_TAGS = "m_tags"
        const val KEY_M_URL = "m_url"
        const val KEY_M_KEY = "m_key"
        const val KEY_M_STATUS = "m_status"
        const val KEY_B_TEXT = "b_text"
        const val KEY_B_TAGS = "b_tags"
        const val KEY_B_URL = "b_url"
        const val KEY_B_RKEY = "b_rkey"
        const val KEY_B_CREATED = "b_created"
        const val KEY_B_STATUS = "b_status"
    }
}
