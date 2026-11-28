package app.scatterto.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.pow

/**
 * Hält die Kontraste der Farbschemata fest (WCAG 2.1). Text braucht 4,5:1, Bedienelemente und
 * Feldränder 3:1. Wer eine Farbe in Theme.kt ändert, sieht hier sofort, ob sie noch reicht.
 *
 * Bewusste Ausnahmen der Designsprache stehen in [knownExceptions]: das Markenblau als Schrift im
 * Hellen und weiße Schrift auf Markenblau (beides unter 4,5:1) sowie die Netzwerkfarben
 * (Markenfarben von Mastodon und Bluesky).
 */
class ColorContrastTest {

    // Im Hellen ist blauer Text das Markenblau selbst; das prüft knownExceptions.
    @Test fun lightTextContrast() = checkText(LightColors, LightScatterColors, blueTextIsBrand = true)

    @Test fun darkTextContrast() = checkText(DarkColors, DarkScatterColors, blueTextIsBrand = false)

    @Test fun lightControlContrast() = checkControls(LightColors, LightScatterColors)

    @Test fun darkControlContrast() = checkControls(DarkColors, DarkScatterColors)

    @Test fun knownExceptions() {
        // Markenblau #1A80B6 auch als Schrift im Hellen (Links, Textknöpfe; Entscheidung 2026-11-28,
        // bewusst ohne abgedunkelten Textton): 4,3:1 auf dem Grund, 3,6 bis 3,9:1 auf Karte, Dialog
        // und Auswahl. Die Untergrenze liegt knapp unter dem heutigen Tiefstwert, damit jede
        // Verschlechterung auffällt.
        assertEquals(
            "Blau als Text im Hellen ist nicht mehr das Markenblau: blueTextIsBrand in lightTextContrast auf false setzen",
            LightScatterColors.brand,
            LightColors.primary,
        )
        for ((groundName, ground) in grounds(LightColors) + ("Auswahl" to LightColors.secondaryContainer)) {
            assertAtLeast("primary (Link) auf $groundName, hell", LightColors.primary, ground, 3.5)
        }
        // Weiß auf Markenblau: knapp unter 4,5 (Knopfbeschriftung 14 sp, halbfett). Nicht weiter
        // absinken lassen.
        assertAtLeast("onBrand auf brand", LightScatterColors.onBrand, LightScatterColors.brand, 4.2)
        assertAtLeast("onPrimary auf primary, hell", LightColors.onPrimary, LightColors.primary, 4.2)
        // Netzwerknamen in den Netzwerkfarben, 16 sp halbfett: 3,2 bis 4,4:1.
        for ((scheme, label) in listOf(LightColors to "hell", DarkColors to "dunkel")) {
            assertAtLeast("Mastodon auf Karte ($label)", MastodonViolet, scheme.surfaceContainer, 3.0)
            assertAtLeast("Bluesky auf Karte ($label)", BlueskyBlue, scheme.surfaceContainer, 3.0)
        }
    }

    /** Die Gründe, auf denen Text vorkommt: Seite, Karte, Dialog. */
    private fun grounds(scheme: ColorScheme) = listOf(
        "surface" to scheme.surface,
        "surfaceContainer" to scheme.surfaceContainer,
        "surfaceContainerHigh" to scheme.surfaceContainerHigh,
    )

    /**
     * Jeder Text auf jedem Grund, auf dem er vorkommt. Ist [blueTextIsBrand] gesetzt, ist blauer
     * Text (`primary`) das Markenblau selbst; für ihn gelten dann die Grenzen in [knownExceptions].
     */
    private fun checkText(scheme: ColorScheme, extra: ScatterColors, blueTextIsBrand: Boolean) {
        for ((groundName, ground) in grounds(scheme)) {
            assertAtLeast("onSurface auf $groundName", scheme.onSurface, ground, 7.0)
            assertAtLeast("onSurfaceVariant auf $groundName", scheme.onSurfaceVariant, ground, 4.5)
            assertAtLeast("tertiary (gesendet) auf $groundName", scheme.tertiary, ground, 4.5)
            assertAtLeast("error auf $groundName", scheme.error, ground, 4.5)
            if (!blueTextIsBrand) {
                assertAtLeast("primary (Link) auf $groundName", scheme.primary, ground, 4.5)
            }
        }
        if (!blueTextIsBrand) {
            assertAtLeast("primary auf Auswahl", scheme.primary, scheme.secondaryContainer, 4.5)
            assertAtLeast("onPrimary auf primary", scheme.onPrimary, scheme.primary, 4.5)
        }
        assertAtLeast("onSecondaryContainer", scheme.onSecondaryContainer, scheme.secondaryContainer, 7.0)
        assertAtLeast("onPanel auf panel", extra.onPanel, extra.panel, 7.0)
    }

    private fun checkControls(scheme: ColorScheme, extra: ScatterColors) {
        // surfaceContainerLow ist der Grund des Seitenmenüs (Menü-Symbole in brand).
        val grounds = listOf(
            "surface" to scheme.surface,
            "surfaceContainerLow" to scheme.surfaceContainerLow,
            "surfaceContainer" to scheme.surfaceContainer,
        )
        for ((groundName, ground) in grounds) {
            assertAtLeast("outline (Feldrand) auf $groundName", scheme.outline, ground, 3.0)
            assertAtLeast("brand (Schalter, Knopf, Menü-Symbol) auf $groundName", extra.brand, ground, 3.0)
        }
        assertAtLeast("brand (Senden) auf panel", extra.brand, extra.panel, 3.0)
        assertAtLeast("panelLine auf panel", extra.panelLine, extra.panel, 3.0)
    }

    private fun assertAtLeast(what: String, fg: Color, bg: Color, min: Double) {
        val ratio = contrast(fg, bg)
        assertTrue("$what: %.2f:1, erwartet mindestens %.1f:1".format(ratio, min), ratio >= min)
    }

    private fun contrast(a: Color, b: Color): Double {
        val la = luminance(a)
        val lb = luminance(b)
        return (maxOf(la, lb) + 0.05) / (minOf(la, lb) + 0.05)
    }

    /** Relative Luminanz nach WCAG, direkt aus den sRGB-Werten. */
    private fun luminance(color: Color): Double {
        val argb = color.toArgb()
        fun channel(shift: Int): Double {
            val c = ((argb shr shift) and 0xFF) / 255.0
            return if (c <= 0.04045) c / 12.92 else ((c + 0.055) / 1.055).pow(2.4)
        }
        return 0.2126 * channel(16) + 0.7152 * channel(8) + 0.0722 * channel(0)
    }
}
