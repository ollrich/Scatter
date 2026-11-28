package app.scatterto.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import app.scatterto.R

/*
 * Schrift: Mona Sans von GitHub (SIL Open Font License 1.1, Text in res/raw/mona_sans_license.txt,
 * angezeigt unter „Über"). Eingebunden ist die variable Datei MonaSansVF[opsz,wght].ttf aus
 * github/mona-sans v2.0.27, unverändert. Deshalb darf sie ihren Namen behalten; „Mona" ist ein
 * Reserved Font Name, eine geänderte Fassung (Subset, statische Schnitte) müsste umbenannt werden,
 * wie in 1radioe („R1 Sans").
 *
 * Gleiche Familie wie 1radioe, anderer Ton: 1radioe setzt Titel in 820 und 112 % Breite, Scatter
 * bleibt in normaler Breite und nutzt 400 bis 700.
 */

private val Weights = listOf(FontWeight.Normal, FontWeight.Medium, FontWeight.SemiBold, FontWeight.Bold)

/**
 * Mona Sans für eine Schriftgröße. Die Datei steht im Ruhezustand auf wght 200 und opsz 0, also
 * ExtraLight in der kleinsten optischen Größe: Jeder Schnitt setzt deshalb beide Achsen selbst.
 * opsz folgt der Schriftgröße, wie `font-optical-sizing: auto` im Browser; Compose rechnet die
 * System-Schriftgröße mit ein.
 */
// Font(resId, …, variationSettings) ist in Compose 1.11 noch als experimentell markiert.
@OptIn(ExperimentalTextApi::class)
private fun monaSans(size: TextUnit): FontFamily = FontFamily(
    Weights.map { weight ->
        Font(
            resId = R.font.mona_sans,
            weight = weight,
            variationSettings = FontVariation.Settings(
                FontVariation.weight(weight.weight),
                FontVariation.opticalSizing(size),
            ),
        )
    },
)

/**
 * Material-Stil auf Mona Sans umstellen. Größen und Zeilenhöhen bleiben die von Material 3 (bis auf
 * labelMedium). Die Laufweite geht auf nahe 0, weil die positiven Material-Werte für Roboto
 * gedacht sind und die optische Größe kleine Schrift schon von sich aus öffnet.
 */
private fun TextStyle.mona(
    weight: FontWeight,
    tracking: TextUnit = 0.em,
    size: TextUnit = fontSize,
    leading: TextUnit = lineHeight,
): TextStyle = copy(
    fontFamily = monaSans(size),
    fontWeight = weight,
    fontSize = size,
    lineHeight = leading,
    letterSpacing = tracking,
)

private val M3 = Typography()

internal val AppTypography = Typography(
    displayLarge = M3.displayLarge.mona(FontWeight.Normal, (-0.01).em),
    displayMedium = M3.displayMedium.mona(FontWeight.Normal, (-0.01).em),
    displaySmall = M3.displaySmall.mona(FontWeight.Normal, (-0.005).em),
    headlineLarge = M3.headlineLarge.mona(FontWeight.SemiBold, (-0.01).em),
    headlineMedium = M3.headlineMedium.mona(FontWeight.SemiBold, (-0.01).em),
    headlineSmall = M3.headlineSmall.mona(FontWeight.SemiBold, (-0.005).em),
    // Bildschirmtitel (22 sp) und Abschnittstitel (16 sp) in 600: ruhiger als 1radioe, gleiche Familie.
    titleLarge = M3.titleLarge.mona(FontWeight.SemiBold),
    titleMedium = M3.titleMedium.mona(FontWeight.SemiBold),
    titleSmall = M3.titleSmall.mona(FontWeight.SemiBold),
    bodyLarge = M3.bodyLarge.mona(FontWeight.Normal),
    bodyMedium = M3.bodyMedium.mona(FontWeight.Normal),
    bodySmall = M3.bodySmall.mona(FontWeight.Normal),
    // Knöpfe: 14 sp in 600, wie im Entwurf.
    labelLarge = M3.labelLarge.mona(FontWeight.SemiBold, 0.005.em),
    // Labels („Sendet an", „Netzwerke", Zähler): 13 sp in 500 statt Materials 12 sp.
    labelMedium = M3.labelMedium.mona(FontWeight.Medium, 0.01.em, size = 13.sp, leading = 18.sp),
    labelSmall = M3.labelSmall.mona(FontWeight.Medium, 0.02.em),
)

/** Wortmarke „Scatter": 22 sp in 700, Laufweite leicht enger. */
internal val WordmarkStyle: TextStyle = M3.titleLarge.mona(FontWeight.Bold, (-0.01).em)

/** Gleich breite Ziffern (wie 1radioe), damit Zähler und Beträge beim Ändern nicht springen. */
fun TextStyle.tabular(): TextStyle = copy(fontFeatureSettings = "tnum")

