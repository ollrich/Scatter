package app.scatterto.ui.theme

import androidx.compose.ui.graphics.Color

// Designsprache wie 1radioe (design/DESIGN.md): Navy und Weiß als Basis, Blau für Bedienung,
// Mint für „gesendet". Werte und Kontraste sind in ColorContrastTest festgeschrieben.

/** Navy aus dem App-Icon: Text im Hellen, Grund im Dunkeln, Aktionsleiste im Hellen. */
internal val Navy = Color(0xFF0B1328)

/** Weiß der Familie (nicht reines #FFF, wie in 1radioe). */
internal val OffWhite = Color(0xFFFCFCFD)

/**
 * Markenblau #1A80B6: Flächen der Bedienung (Senden, Schalter, Fortschritt, Auswahlpunkte) und im
 * Hellen auch blauer Text (Links, Textknöpfe). Bewusst ohne abgedunkelten Textton (Entscheidung
 * 2026-11-28); die Kontraste stehen als Ausnahme in ColorContrastTest.
 */
internal val BrandBlue = Color(0xFF1A80B6)

/** Blau für Text im Dunkeln, wie in 1radioe (Entscheidung 2026-11-28): derselbe Farbton, heller. */
internal val BrandBlueLight = Color(0xFF6CB6E0)

/** Mint #9AC7BF: im Dunkeln die gedämpfte Schrift, in beiden Themes die Farbe für „gesendet". */
internal val Mint = Color(0xFF9AC7BF)

/** Mint dunkel: „gesendet" als Text auf hellem Grund (Mint selbst hätte dort nur 1,8:1). */
internal val MintDark = Color(0xFF2E6B62)

// Netzwerk-Markenfarben (§4.2). Sie kennzeichnen nur das Netzwerk (Name, Kante, Logo-Punkte),
// nie eine Aktion, damit Markenblau und Bluesky-Blau nicht verwechselt werden.
val MastodonViolet = Color(0xFF6364FF)
val BlueskyBlue = Color(0xFF0085FF)
