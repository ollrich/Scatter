package app.scatterto.ui.theme

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat

/*
 * Farbschemata nach der Designsprache von 1radioe (design/DESIGN.md). Feste Palette, keine
 * dynamischen Farben: Material You würde genau das überschreiben, woran man die App-Familie
 * erkennt (Entscheidung 2026-11-28).
 *
 * Rollen, die Scatter nutzt:
 * - primary: blauer TEXT (Links, Textknöpfe, Fokus). Im Hellen das Markenblau #1A80B6 selbst
 *   (3,6 bis 4,3:1, bewusste Ausnahme), im Dunkeln das hellere #6CB6E0 (mindestens 4,5:1).
 *   Blaue FLÄCHEN tragen ScatterColors.brand.
 * - onSurfaceVariant: gedämpfte Schrift. Im Dunkeln Mint, wie in 1radioe.
 * - tertiary: „gesendet" als Text (Mint dunkel bzw. Mint).
 * - secondaryContainer: Auswahl (gewählte Chips, Balken-Grund, Hinweise).
 * - surfaceContainer: Karten.
 * - outline: Feldränder, mindestens 3:1 auch auf Karten. outlineVariant: feine Linien.
 *
 * Alle Container-Stufen sind gesetzt: Ungesetzt fielen sie auf die violett getönte
 * Material-Baseline zurück.
 */
internal val LightColors = lightColorScheme(
    primary = BrandBlue,
    onPrimary = OffWhite,
    primaryContainer = Color(0xFFDCEBF3),
    onPrimaryContainer = Navy,
    inversePrimary = BrandBlueLight,
    secondary = Color(0xFF3D4A66),
    onSecondary = OffWhite,
    secondaryContainer = Color(0xFFDCEBF3),
    onSecondaryContainer = Navy,
    tertiary = MintDark,
    onTertiary = OffWhite,
    tertiaryContainer = Mint,
    onTertiaryContainer = Navy,
    background = OffWhite,
    onBackground = Navy,
    surface = OffWhite,
    onSurface = Navy,
    surfaceVariant = Color(0xFFEEF2F6),
    onSurfaceVariant = Color(0xFF3D4A66),
    surfaceTint = BrandBlue,
    inverseSurface = Navy,
    inverseOnSurface = OffWhite,
    error = Color(0xFFB3261E),
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFF9DEDC),
    onErrorContainer = Color(0xFF410E0B),
    outline = Color(0xFF737B8C),
    outlineVariant = Color(0xFFD1D3D8),
    scrim = Color(0xFF000000),
    surfaceBright = OffWhite,
    surfaceDim = Color(0xFFDCE1E8),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFF5F7FA),
    surfaceContainer = Color(0xFFEEF2F6),
    surfaceContainerHigh = Color(0xFFE8EDF2),
    surfaceContainerHighest = Color(0xFFE1E7EE),
)

/** Dunkel ist Navy wie Icon und 1radioe, kein neutrales Grau. */
internal val DarkColors = darkColorScheme(
    primary = BrandBlueLight,
    onPrimary = Navy,
    primaryContainer = Color(0xFF103453),
    onPrimaryContainer = OffWhite,
    inversePrimary = BrandBlue,
    secondary = Mint,
    onSecondary = Navy,
    secondaryContainer = Color(0xFF103453),
    onSecondaryContainer = OffWhite,
    tertiary = Mint,
    onTertiary = Navy,
    tertiaryContainer = MintDark,
    onTertiaryContainer = OffWhite,
    background = Navy,
    onBackground = OffWhite,
    surface = Navy,
    onSurface = OffWhite,
    surfaceVariant = Color(0xFF13203F),
    onSurfaceVariant = Mint,
    surfaceTint = BrandBlue,
    inverseSurface = OffWhite,
    inverseOnSurface = Navy,
    error = Color(0xFFF2B8B5),
    onError = Color(0xFF601410),
    errorContainer = Color(0xFF8C1D18),
    onErrorContainer = Color(0xFFF9DEDC),
    outline = Color(0xFF767F94),
    outlineVariant = Color(0xFF3C4253),
    scrim = Color(0xFF000000),
    surfaceBright = Color(0xFF22325E),
    surfaceDim = Navy,
    surfaceContainerLowest = Color(0xFF070D1D),
    surfaceContainerLow = Color(0xFF0F1A34),
    surfaceContainer = Color(0xFF13203F),
    surfaceContainerHigh = Color(0xFF17244A),
    surfaceContainerHighest = Color(0xFF1D2C57),
)

/**
 * Farben außerhalb der Material-Rollen.
 * - brand/onBrand: gefüllte Knöpfe, Schalter, Fortschritt, gewählte Radio-Punkte. In beiden
 *   Themes #1A80B6, der Fokus der Marke.
 * - mint: „gesendet" als Fläche (Punkt neben „Gepostet").
 * - panel/onPanel/panelLine: die Aktionsleiste unten. Sie bleibt auch im Hellen Navy, das
 *   Signatur-Element (wie die Player-Leiste in 1radioe).
 */
@Immutable
class ScatterColors(
    val brand: Color,
    val onBrand: Color,
    val mint: Color,
    val panel: Color,
    val onPanel: Color,
    val panelLine: Color,
)

internal val LightScatterColors = ScatterColors(
    brand = BrandBlue,
    onBrand = OffWhite,
    mint = Mint,
    panel = Navy,
    onPanel = OffWhite,
    panelLine = Color(0xFF66708A),
)

internal val DarkScatterColors = ScatterColors(
    brand = BrandBlue,
    onBrand = OffWhite,
    mint = Mint,
    panel = Color(0xFF17244A),
    onPanel = OffWhite,
    panelLine = Color(0xFF66708A),
)

private val LocalScatterColors = staticCompositionLocalOf { LightScatterColors }

/** Zugriff auf die Scatter-eigenen Farben, analog zu MaterialTheme.colorScheme. */
object ScatterTheme {
    val colors: ScatterColors
        @Composable
        @ReadOnlyComposable
        get() = LocalScatterColors.current
}

/**
 * Radius-Skala von 1radioe: 10 Chips, 12 Felder und Hinweise, 18 Karten, 24 Aktionsleiste und
 * Dialoge. Knöpfe bleiben Pillen, Nebenaktionen Kreise.
 */
internal val AppShapes = Shapes(
    extraSmall = RoundedCornerShape(12.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(24.dp),
)

/** App-Theme. Hell/Dunkel folgt der Wahl unter „Anzeige", Standard ist das System (§2). */
@Composable
fun ScatterToTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    // Systemleisten-Icons an das App-Theme koppeln (nicht ans System): sonst sind die Statusbar-Icons
    // im erzwungenen Hell-Modus unsichtbar, wenn das Gerät im Dunkel-Modus läuft.
    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as Activity).window
            WindowCompat.getInsetsController(window, view).run {
                isAppearanceLightStatusBars = !darkTheme
                isAppearanceLightNavigationBars = !darkTheme
            }
        }
    }

    CompositionLocalProvider(LocalScatterColors provides if (darkTheme) DarkScatterColors else LightScatterColors) {
        MaterialTheme(
            colorScheme = if (darkTheme) DarkColors else LightColors,
            typography = AppTypography,
            shapes = AppShapes,
            content = content,
        )
    }
}
