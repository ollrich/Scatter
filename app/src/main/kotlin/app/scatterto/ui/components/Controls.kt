package app.scatterto.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedIconButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import app.scatterto.R
import app.scatterto.ui.theme.ScatterTheme

/*
 * Bausteine der Designsprache (design/DESIGN.md). Sie bündeln die Farbregel „blaue Fläche =
 * Markenblau, blauer Text = primary", damit nicht jede Stelle sie neu herleitet.
 */

/**
 * Runder Umriss-Knopf für Nebenaktionen (Menü, Zurück, Kopieren, „?"): Kreis mit feiner Linie und
 * gedämpftem Symbol, wie in 1radioe. Sichtbar 40 dp, antippbar 48 dp.
 */
@Composable
fun RoundIconButton(
    icon: ImageVector,
    contentDescription: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val line = MaterialTheme.colorScheme.outlineVariant
    OutlinedIconButton(
        onClick = onClick,
        modifier = modifier,
        enabled = enabled,
        border = BorderStroke(1.dp, if (enabled) line else line.copy(alpha = 0.5f)),
        colors = IconButtonDefaults.outlinedIconButtonColors(
            contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
        ),
    ) {
        Icon(icon, contentDescription = contentDescription, modifier = Modifier.size(20.dp))
    }
}

/** Zurück-Knopf der Unterseiten, im selben Stil wie der Menüknopf der Hauptseite. */
@Composable
fun BackButton(onBack: () -> Unit) {
    RoundIconButton(
        icon = Icons.AutoMirrored.Filled.ArrowBack,
        contentDescription = stringResource(R.string.back),
        onClick = onBack,
    )
}

/** Gefüllter Hauptknopf in Markenblau, im Dunkeln wie im Hellen. */
@Composable
fun PrimaryButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    content: @Composable RowScope.() -> Unit,
) {
    Button(
        onClick = onClick,
        modifier = modifier,
        enabled = enabled,
        colors = ButtonDefaults.buttonColors(
            containerColor = ScatterTheme.colors.brand,
            contentColor = ScatterTheme.colors.onBrand,
        ),
        content = content,
    )
}

/** Schalter: an = Markenblau mit weißem Knopf. Aus bleibt Material (Rand in outline, ≥ 3:1). */
@Composable
fun BrandSwitch(
    checked: Boolean,
    onCheckedChange: ((Boolean) -> Unit)?,
    modifier: Modifier = Modifier,
) {
    Switch(
        checked = checked,
        onCheckedChange = onCheckedChange,
        modifier = modifier,
        colors = SwitchDefaults.colors(
            checkedThumbColor = ScatterTheme.colors.onBrand,
            checkedTrackColor = ScatterTheme.colors.brand,
            checkedIconColor = ScatterTheme.colors.brand,
            checkedBorderColor = Color.Transparent,
        ),
    )
}

/** Radio-Punkt in Markenblau, passend zu den Schaltern. */
@Composable
fun BrandRadioButton(selected: Boolean) {
    RadioButton(
        selected = selected,
        // null: Die ganze Zeile ist das Bedienelement (selectable mit Role.RadioButton).
        onClick = null,
        colors = RadioButtonDefaults.colors(selectedColor = ScatterTheme.colors.brand),
    )
}

/** Karte mit 18 dp Radius auf der Karten-Fläche (statt Materials surfaceContainerHighest). */
@Composable
fun ScatterCard(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        content = content,
    )
}

/** Hinweis-Fläche (12 dp, Auswahl-Ton), etwa für „KI-Token fehlt". */
@Composable
fun HintSurface(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.secondaryContainer,
        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
        shape = MaterialTheme.shapes.extraSmall,
        content = content,
    )
}

/**
 * Text-Link in primary, unterstrichen (Farbe allein reicht als Kennzeichen nicht). Die Tippfläche
 * ist mindestens 48 dp hoch, auch wenn der Text kleiner ist.
 */
@Composable
fun LinkText(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    style: TextStyle = MaterialTheme.typography.bodyMedium,
) {
    Text(
        text = text,
        style = style,
        color = MaterialTheme.colorScheme.primary,
        textDecoration = TextDecoration.Underline,
        modifier = modifier
            .minimumInteractiveComponentSize()
            .clickable(role = Role.Button, onClick = onClick),
    )
}
