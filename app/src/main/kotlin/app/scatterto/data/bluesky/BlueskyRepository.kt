package app.scatterto.data.bluesky

import app.scatterto.R
import app.scatterto.core.Facet
import app.scatterto.core.Tid
import app.scatterto.core.computeFacets
import app.scatterto.core.domainOf
import app.scatterto.core.normalizeBaseUrl
import app.scatterto.data.CredentialStore
import app.scatterto.data.log.EventLog
import app.scatterto.data.model.AccountInfo
import app.scatterto.data.model.BlueskyAccount
import app.scatterto.data.net.ApiException
import app.scatterto.data.net.Network
import app.scatterto.data.net.UserFacingException
import app.scatterto.data.net.apiCall
import app.scatterto.data.net.catching
import app.scatterto.data.util.DateDisplay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException
import java.net.ConnectException
import java.net.NoRouteToHostException
import java.net.UnknownHostException
import java.net.UnknownServiceException
import java.time.Instant
import java.util.concurrent.ConcurrentHashMap
import javax.net.ssl.SSLHandshakeException
import javax.net.ssl.SSLPeerUnverifiedException

/**
 * Fester Schlüssel und Zeitpunkt eines Bluesky-Posts. Bleibt über alle Versuche desselben Inhalts
 * gleich; der Server nimmt den Schlüssel nur einmal an (§12.1 Nr. 5).
 */
data class PostKey(val rkey: String, val createdAt: String) {
    companion object {
        fun create(): PostKey = PostKey(rkey = Tid.next(), createdAt = Instant.now().toString())
    }
}

/** Der Post ging raus, aber ob er ankam, ließ sich auch auf Nachfrage nicht klären. */
class OutcomeUnknownException(cause: Throwable) : IOException("Outcome unknown", cause)

/**
 * Bluesky-Anbindung (§4.2, §6, §7, §12.1 Nr. 4). Session wird persistiert und bei 401 transparent
 * erneuert; scheitert der Refresh, wird aus dem gespeicherten App-Password eine neue Session erzeugt.
 */
class BlueskyRepository(
    private val credentialStore: CredentialStore,
    private val log: EventLog,
) {

    private val thumbnailer = ImageThumbnailer(Network.okHttp())

    private val apis = ConcurrentHashMap<String, BlueskyApi>()

    /** Immer nur eine Session-Erneuerung zugleich, der refreshJwt gilt nur einmal. */
    private val sessionLock = Mutex()

    private fun api(pdsUrl: String): BlueskyApi =
        apis.getOrPut(normalizeBaseUrl(pdsUrl)) {
            Network.retrofit(normalizeBaseUrl(pdsUrl)).create(BlueskyApi::class.java)
        }

    /** Verbindet den Account: createSession + Profil (Avatar/Handle). */
    suspend fun connect(identifier: String, appPassword: String, pdsUrl: String): BlueskyAccount = apiCall {
        val api = api(pdsUrl)
        val session = api.createSession(CreateSessionRequest(identifier.trim(), appPassword))
        val profile = catching {
            api.getProfile("Bearer ${session.accessJwt}", session.did)
        }.getOrNull()

        BlueskyAccount(
            identifier = identifier.trim(),
            appPassword = appPassword,
            pdsUrl = pdsUrl,
            did = session.did,
            handle = session.handle,
            avatarUrl = profile?.avatar,
            accessJwt = session.accessJwt,
            refreshJwt = session.refreshJwt,
        )
    }

    /**
     * Postet [text] mit [facets] und optionaler Link-Karte [card]. Gibt die Web-URL des Posts zurück.
     * Die Karte darf das Posten nie blockieren (§6): scheitert Bild/Blob, wird ohne Bild gepostet.
     *
     * [key] macht den Aufruf wiederholbar: Mit demselben Schlüssel entsteht nie ein zweiter Post.
     */
    suspend fun post(
        account: BlueskyAccount,
        text: String,
        facets: List<Facet>,
        card: LinkCard?,
        key: PostKey,
        langs: List<String> = listOf("en"), // BCP-47, Vorbereitung Multi-Language
    ): String {
        val session = Session(api(account.pdsUrl), account)
        val did = session.did()

        val thumbBlob = card?.imageUrl?.let { imageUrl ->
            catching {
                val jpeg = thumbnailer.downloadAsJpeg(imageUrl) ?: return@catching null
                val body = jpeg.toRequestBody("image/jpeg".toMediaType())
                session.call { api, auth -> api.uploadBlob(auth, body).blob }
            }.onFailure {
                log.info(R.string.log_bsky_thumb_failed)
            }.getOrNull()
        }

        val embed = card?.let {
            ExternalEmbed(external = ExternalCard(it.uri, it.title, it.description, thumbBlob))
        }

        val record = PostRecord(
            text = text,
            createdAt = key.createdAt,
            langs = langs,
            facets = facets.ifEmpty { null },
            embed = embed,
        )

        val uri = try {
            createOnce(session, did, record, key.rkey)
        } catch (e: ApiException) {
            // §6: Die Link-Karte darf das Posten nie blockieren — lehnt der Server das Embed ab,
            // denselben Post ohne Karte absetzen. Auth-Fehler sind hier bereits behandelt.
            if (e.error.status != 400 || card == null) throw e
            log.error(R.string.log_bsky_embed_rejected, e.error.readable)
            // Die URL steht bei Bluesky NICHT im Text (die Karte trägt sie). Fällt die Karte weg,
            // käme sonst ein Post ganz ohne Link raus — also URL anhängen und die Facets neu
            // berechnen, damit sie klickbar ist.
            val fallback = card.uri.takeIf { it.isNotBlank() && !text.contains(it) }
                ?.let { link ->
                    val withUrl = "$text\n\n$link"
                    record.copy(embed = null, text = withUrl, facets = computeFacets(withUrl, link).ifEmpty { null })
                }
                ?: record.copy(embed = null)
            createOnce(session, did, fallback, key.rkey)
        }
        return atUriToWebUrl(uri, session.account.handle ?: did)
    }

    /**
     * Legt den Post unter [rkey] an und liefert seine at-URI. Schlägt das fehl, ist nicht gesagt,
     * dass nichts ankam: Die Antwort kann verloren gegangen sein, oder ein früherer Versuch war
     * doch erfolgreich (der Server lehnt den zweiten dann ab). Deshalb wird nach jedem Fehler
     * nachgesehen, ob der Post da ist.
     */
    private suspend fun createOnce(session: Session, did: String, record: PostRecord, rkey: String): String {
        val failure = catching {
            session.call { api, auth ->
                api.createRecord(auth, CreateRecordRequest(repo = did, record = record, rkey = rkey))
            }.uri
        }.fold(onSuccess = { return it }, onFailure = { it })
        if (failure.neverLeftDevice) throw failure

        val existing = catching {
            session.call { api, auth -> api.getRecord(auth, did, POST_COLLECTION, rkey) }.uri
        }
        existing.getOrNull()?.let {
            log.info(R.string.log_bsky_already_there)
            return it
        }
        val lookup = existing.exceptionOrNull()
        val notThere = lookup is ApiException && lookup.error.status in NOT_FOUND_STATUS
        // Eine klare Ablehnung (4xx) bleibt eine, auch wenn das Nachsehen scheiterte.
        val rejected = failure is ApiException && failure.error.status in 400..499
        throw if (notThere || rejected) failure else OutcomeUnknownException(failure)
    }

    /** Live-Detailinfos fürs Konten-Menü. Erneuert bei Bedarf die Session (§12.1 Nr. 4). */
    suspend fun accountInfo(account: BlueskyAccount): AccountInfo {
        val session = Session(api(account.pdsUrl), account)
        val did = session.did()
        val profile = session.call { api, auth -> api.getProfile(auth, did) }
        // Letztes Posting best-effort — schlägt es fehl, bleibt das Feld leer.
        val lastPost = catching {
            session.call { api, auth -> api.getAuthorFeed(auth, did, 1) }.feed.firstOrNull()?.post?.indexedAt
        }.getOrNull()

        return AccountInfo(
            server = domainOf(account.pdsUrl) ?: account.pdsUrl,
            profileUrl = "https://bsky.app/profile/${session.account.handle ?: did}",
            followersCount = profile.followersCount,
            memberSince = DateDisplay.monthYear(profile.createdAt),
            lastPost = DateDisplay.date(lastPost),
        )
    }

    /** Ein Konto samt aktuellem Token für die Dauer eines Vorgangs. */
    private inner class Session(private val api: BlueskyApi, account: BlueskyAccount) {
        var account: BlueskyAccount = account
            private set

        // Kann nur bei einem Alt-Account ohne gespeicherte DID fehlen; nutzersichtbar, daher
        // lokalisiert über den Log-Resolver (das Repository hat keinen Context).
        fun did(): String =
            account.did ?: throw UserFacingException(log.string(R.string.error_bsky_no_did))

        /**
         * Authentifizierter Aufruf mit transparentem Session-Refresh. Wichtig: atproto meldet
         * abgelaufene Access-Token als 400/ExpiredToken, nicht als 401 — beides muss den Refresh
         * auslösen (§12.1 Nr. 4).
         */
        suspend fun <T> call(block: suspend (BlueskyApi, String) -> T): T = try {
            apiCall { block(api, "Bearer ${account.accessJwt}") }
        } catch (e: ApiException) {
            if (!e.error.isAuthExpired) throw e
            account = renewSession(api, account)
            apiCall { block(api, "Bearer ${account.accessJwt}") }
        }
    }

    private suspend fun renewSession(api: BlueskyApi, used: BlueskyAccount): BlueskyAccount =
        sessionLock.withLock {
            // Hat ein anderer Vorgang gerade erneuert, dessen Session nehmen statt den schon
            // verbrauchten refreshJwt noch einmal zu schicken.
            val stored = credentialStore.loadBluesky()?.takeIf { it.isSameAccountAs(used) }
            if (stored?.accessJwt != null && stored.accessJwt != used.accessJwt) return@withLock stored
            refreshSession(api, used).also(credentialStore::updateBlueskySession)
        }

    /** Refresh über refreshJwt; scheitert das, neue Session aus dem App-Password (§12.1 Nr. 4). */
    private suspend fun refreshSession(api: BlueskyApi, account: BlueskyAccount): BlueskyAccount {
        log.info(R.string.log_bsky_token_expired)
        val session = catching {
            api.refreshSession("Bearer ${account.refreshJwt}")
        }.getOrElse {
            log.info(R.string.log_bsky_refresh_failed)
            // Auch dieser Pfad meldet HTTP-Fehler einheitlich als ApiException.
            apiCall { api.createSession(CreateSessionRequest(account.identifier, account.appPassword)) }
        }
        return account.copy(
            did = session.did,
            handle = session.handle,
            accessJwt = session.accessJwt,
            refreshJwt = session.refreshJwt,
        )
    }

    companion object {
        /** „Record nicht da" kommt als 400/RecordNotFound, vorsichtshalber zählt auch 404. */
        private val NOT_FOUND_STATUS = setOf(400, 404)

        /** Gescheitert, bevor überhaupt eine Verbindung stand: Es kann nichts angekommen sein. */
        private val Throwable.neverLeftDevice: Boolean
            get() = this is UnknownHostException || this is ConnectException ||
                this is NoRouteToHostException || this is UnknownServiceException ||
                this is SSLHandshakeException || this is SSLPeerUnverifiedException

        /** Wandelt at://did/app.bsky.feed.post/rkey in eine bsky.app-Web-URL um. */
        fun atUriToWebUrl(atUri: String, handleOrDid: String): String {
            val rkey = atUri.substringAfterLast('/')
            return "https://bsky.app/profile/$handleOrDid/post/$rkey"
        }
    }
}
