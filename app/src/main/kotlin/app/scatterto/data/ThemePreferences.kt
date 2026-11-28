package app.scatterto.data

import android.app.UiModeManager
import android.content.Context
import androidx.core.content.edit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Anzeige-Theme (§2). „System" folgt der Geräteeinstellung, bleibt Standard. */
enum class ThemeMode { SYSTEM, LIGHT, DARK }

/**
 * Persistiert die Theme-Wahl in normalen SharedPreferences — bewusst **nicht** verschlüsselt,
 * da es keine Credentials sind. Wird von der [AppContainer] gehalten und von der MainActivity gelesen.
 */
class ThemePreferences(context: Context) {

    private val appContext = context.applicationContext
    private val prefs = appContext.getSharedPreferences("scatterto_display", Context.MODE_PRIVATE)
    private val uiModeManager: UiModeManager? = appContext.getSystemService(UiModeManager::class.java)

    private val _mode = MutableStateFlow(load())
    val mode: StateFlow<ThemeMode> = _mode.asStateFlow()

    init {
        // Den Schalter „dynamische Farben" gibt es seit 1.1.0 nicht mehr (Designsprache wie 1radioe).
        if (prefs.contains(KEY_DYNAMIC)) prefs.edit { remove(KEY_DYNAMIC) }
        // Bei jedem Start abgleichen: Ist der Wert unverändert, tut das System nichts. Nach
        // „Daten löschen" räumt es eine übrig gebliebene Hell/Dunkel-Vorgabe ab.
        applyToSystem(_mode.value)
    }

    fun setMode(mode: ThemeMode) {
        _mode.value = mode
        prefs.edit { putString(KEY, mode.name) }
        applyToSystem(mode)
    }

    /**
     * Die Wahl auch dem System melden (ab Android 12): Dann startet die App gleich im gewählten
     * Theme, mit passendem Splash, Fensterhintergrund und Systemleisten. Ohne das blitzt bei fest
     * gewähltem Dunkel auf einem hellen Gerät beim Start erst der helle Grund auf.
     */
    private fun applyToSystem(mode: ThemeMode) {
        uiModeManager?.setApplicationNightMode(
            when (mode) {
                ThemeMode.SYSTEM -> UiModeManager.MODE_NIGHT_AUTO
                ThemeMode.LIGHT -> UiModeManager.MODE_NIGHT_NO
                ThemeMode.DARK -> UiModeManager.MODE_NIGHT_YES
            },
        )
    }

    private fun load(): ThemeMode =
        prefs.getString(KEY, null)?.let { runCatching { ThemeMode.valueOf(it) }.getOrNull() }
            ?: ThemeMode.SYSTEM

    private companion object {
        const val KEY = "theme_mode"
        const val KEY_DYNAMIC = "dynamic_color"
    }
}
