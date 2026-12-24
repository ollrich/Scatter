package app.scatterto.ui

/**
 * Sende-Status pro Netzwerk (§7). Wird getrennt getrackt, damit ein Retry nur das fehlgeschlagene
 * Netzwerk erneut bespielt und ein bereits erfolgreiches nicht doppelt postet.
 */
sealed interface PostStatus {
    data object Idle : PostStatus
    data object Pending : PostStatus
    data class Success(val url: String?) : PostStatus
    data class Failed(val reason: String) : PostStatus

    /** Ausgang unklar: nicht automatisch retryen, der Nutzer entscheidet (§12.1 Nr. 5). */
    data class Uncertain(val message: String) : PostStatus

    /** Unterwegs oder schon draußen: Jetzt noch einmal zu senden ergäbe einen zweiten Post. */
    val blocksSending: Boolean get() = this is Pending || this is Success

    /** Für den SavedStateHandle: Ohne den Status sähe ein gesendeter Post nach Prozess-Tod neu aus. */
    fun toSaved(): String? = when (this) {
        Idle -> null
        Pending -> PENDING
        is Success -> SUCCESS + url.orEmpty()
        is Failed -> FAILED + reason
        is Uncertain -> UNCERTAIN + message
    }

    companion object {
        private const val PENDING = "pending"
        private const val SUCCESS = "success:"
        private const val FAILED = "failed:"
        private const val UNCERTAIN = "uncertain:"

        /**
         * [unclear] ist die Meldung für einen Post, der beim Beenden der App noch unterwegs war:
         * Ob er ankam, weiß niemand mehr.
         */
        fun fromSaved(saved: String?, unclear: String): PostStatus = when {
            saved == null -> Idle
            saved == PENDING -> Uncertain(unclear)
            saved.startsWith(SUCCESS) -> Success(saved.removePrefix(SUCCESS).ifEmpty { null })
            saved.startsWith(FAILED) -> Failed(saved.removePrefix(FAILED))
            saved.startsWith(UNCERTAIN) -> Uncertain(saved.removePrefix(UNCERTAIN))
            else -> Idle
        }
    }
}
