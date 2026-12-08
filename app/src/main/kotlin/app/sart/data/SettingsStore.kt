package app.sart.data

import android.content.Context
import androidx.core.content.edit
import app.sart.core.Detail
import app.sart.core.ImageSize
import app.sart.core.Presets

/** Remembers the last used settings between launches. */
class SettingsStore(context: Context) {

    private val prefs = context.getSharedPreferences("settings", Context.MODE_PRIVATE)

    var charset: String
        get() = prefs.getString(KEY_CHARSET, null) ?: Presets.CLASSIC
        set(value) = prefs.edit { putString(KEY_CHARSET, value) }

    /** The detail setting: characters across, [Detail.MIN_COLUMNS]..[Detail.MAX_COLUMNS]. */
    var columns: Int
        get() = prefs.getInt(KEY_COLUMNS, Detail.DEFAULT_COLUMNS).coerceIn(Detail.MIN_COLUMNS, Detail.MAX_COLUMNS)
        set(value) = prefs.edit { putInt(KEY_COLUMNS, value) }

    /** Until the user picks, invert follows the system theme so the preview matches the app. */
    fun invert(default: Boolean): Boolean = prefs.getBoolean(KEY_INVERT, default)

    fun setInvert(value: Boolean) = prefs.edit { putBoolean(KEY_INVERT, value) }

    var color: Boolean
        get() = prefs.getBoolean(KEY_COLOR, false)
        set(value) = prefs.edit { putBoolean(KEY_COLOR, value) }

    /** Size of shared and saved images. */
    var imageSize: ImageSize
        get() = ImageSize.entries.firstOrNull { it.name == prefs.getString(KEY_IMAGE_SIZE, null) } ?: ImageSize.STANDARD
        set(value) = prefs.edit { putString(KEY_IMAGE_SIZE, value.name) }

    private companion object {
        const val KEY_CHARSET = "charset"
        const val KEY_COLUMNS = "columns"
        const val KEY_INVERT = "invert"
        const val KEY_COLOR = "color"
        const val KEY_IMAGE_SIZE = "image_size"
    }
}
