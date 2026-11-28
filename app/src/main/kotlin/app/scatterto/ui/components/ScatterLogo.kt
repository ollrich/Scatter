package app.scatterto.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.scatterto.R
import app.scatterto.ui.theme.BlueskyBlue
import app.scatterto.ui.theme.MastodonViolet
import app.scatterto.ui.theme.WordmarkStyle

/**
 * Das Scatter-Motiv ohne Hintergrund für die App selbst (Titelleiste, Menü, Über). Das App-Icon
 * auf dem Homescreen trägt den dunklen Hintergrund; in der App würde der im Dark Theme als dunkle
 * Kachel auf dunkler Fläche stehen.
 *
 * Gezeichnet statt als Bild, weil der Quellpunkt themenabhängig sein muss: im Icon ist er weiß,
 * im hellen Theme verschwände Weiß auf der hellen Fläche. Er nimmt deshalb `onSurface`, die beiden
 * Bahnen tragen die Netzwerk-Originalfarben (dieselben wie Netzwerk-Namen und Sektionskanten).
 *
 * Geometrie 1:1 aus `design/icon-source.svg` (Motiv-Box x 264–890, y 150–776, Kantenlänge 626).
 * Wer das Motiv dort ändert, muss die Kreise hier nachziehen.
 */
@Composable
fun ScatterLogo(modifier: Modifier = Modifier) {
    val source = MaterialTheme.colorScheme.onSurface
    Canvas(modifier) {
        val scale = minOf(size.width, size.height) / BOX
        val dx = (size.width - BOX * scale) / 2
        val dy = (size.height - BOX * scale) / 2
        for ((cx, cy, r, tone) in DOTS) {
            drawCircle(
                color = tone ?: source,
                radius = r * scale,
                center = Offset(dx + (cx - MIN_X) * scale, dy + (cy - MIN_Y) * scale),
            )
        }
    }
}

/**
 * Wortmarke „Scatter" mit dem Punkte-Logo dahinter (Kopfzeile, Menü). Das Logo steht rechts vom
 * Namen, nicht davor: Links sitzt schon der runde Menüknopf, zwei Kreisformen nebeneinander würden
 * konkurrieren; außerdem beginnt der Name so auf derselben Fluchtlinie wie die Titel der
 * Unterseiten. Nicht am rechten Rand, denn dort erwartet man in Material 3 Aktionen.
 *
 * Der große Quellpunkt sitzt auf der Grundlinie der Schrift, wie ein Satzpunkt, aus dem die
 * Bahnen nach rechts oben davonfliegen.
 */
@Composable
fun ScatterWordmark(modifier: Modifier = Modifier) {
    Row(modifier) {
        Text(
            stringResource(R.string.app_name),
            style = WordmarkStyle,
            modifier = Modifier.alignByBaseline(),
        )
        Spacer(Modifier.width(3.dp))
        // Unterkante des Motivs = Unterkante des Quellpunkts (Kreis berührt die Box unten).
        ScatterLogo(
            Modifier
                .size(24.dp)
                .alignBy { it.measuredHeight },
        )
    }
}

private const val MIN_X = 264f
private const val MIN_Y = 150f
private const val BOX = 626f

private data class Dot(val cx: Float, val cy: Float, val r: Float, val tone: Color?)

/** tone = null → Quellpunkt in der Theme-Textfarbe. */
private val DOTS = listOf(
    Dot(380f, 660f, 116f, null),
    Dot(466f, 457f, 64f, MastodonViolet),
    Dot(527f, 314f, 52f, MastodonViolet),
    Dot(579f, 191f, 41f, MastodonViolet),
    Dot(583f, 574f, 64f, BlueskyBlue),
    Dot(726f, 513f, 52f, BlueskyBlue),
    Dot(849f, 461f, 41f, BlueskyBlue),
)
