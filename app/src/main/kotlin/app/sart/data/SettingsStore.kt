package app.sart.data

import android.content.Context
import androidx.core.content.edit
import app.sart.core.Presets

/** Remembers the last used settings between launches. */
class SettingsStore(context: Context) {

    private val prefs = context.getSharedPreferences("settings", Context.MODE_PRIVATE)

    var charset: String
        get() = prefs.getString(KEY_CHARSET, null) ?: Presets.CLASSIC
        set(value) = prefs.edit { putString(KEY_CHARSET, value) }

    var columns: Int
        get() = prefs.getInt(KEY_COLUMNS, DEFAULT_COLUMNS).coerceIn(MIN_COLUMNS, MAX_COLUMNS)
        set(value) = prefs.edit { putInt(KEY_COLUMNS, value) }

    /** Until the user picks, invert follows the system theme so the preview matches the app. */
    fun invert(default: Boolean): Boolean = prefs.getBoolean(KEY_INVERT, default)

    fun setInvert(value: Boolean) = prefs.edit { putBoolean(KEY_INVERT, value) }

    var color: Boolean
        get() = prefs.getBoolean(KEY_COLOR, false)
        set(value) = prefs.edit { putBoolean(KEY_COLOR, value) }

    companion object {
        const val MIN_COLUMNS = 20
        const val MAX_COLUMNS = 300
        const val DEFAULT_COLUMNS = 100

        private const val KEY_CHARSET = "charset"
        private const val KEY_COLUMNS = "columns"
        private const val KEY_INVERT = "invert"
        private const val KEY_COLOR = "color"
    }
}
