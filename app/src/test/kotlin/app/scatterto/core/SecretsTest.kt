package app.scatterto.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class SecretsTest {

    @Test fun cleanTokenRemovesEverythingInvisible() {
        assertEquals("sk-ant-api03_aB", cleanToken(" \uFEFFsk-ant\u200B-api03_aB\u00A0\n"))
        assertEquals("", cleanToken(" \u200B\t"))
    }

    @Test fun redactsKnownSecretFormats() {
        val secrets = listOf(
            "sk-ant-api03-GEHEIM", "sk-GEHEIM\u200Brest-GEHEIM", "AIzaGEHEIMGEHEIM",
            "eyJhbGciGEHEIM.abc.def", "Bearer GEHEIM",
        )
        secrets.forEach { assertFalse(it, "GEHEIM" in redactSecrets("Fehler: $it (HTTP 401)")) }
        assertEquals("Passwort *** falsch", redactSecrets("Passwort ab12-cd34-ef56-gh78 falsch"))
    }

    @Test fun leavesOrdinaryLogLinesAlone() {
        val lines = listOf(
            "Metadaten: https://www.beispiel.de/politik/task-force-klima-2026",
            "KI: Claude / claude-opus-5-6, Medium beispiel",
            "Bluesky: HTTP 400 (InvalidRequest: Record/text must not be longer than 300 graphemes)",
        )
        lines.forEach { assertEquals(it, redactSecrets(it)) }
    }
}
