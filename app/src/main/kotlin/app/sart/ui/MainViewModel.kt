package app.sart.ui

import android.app.Application
import android.content.res.Configuration
import android.graphics.Bitmap
import android.net.Uri
import androidx.annotation.StringRes
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.core.content.FileProvider
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import app.sart.R
import app.sart.core.AsciiArt
import app.sart.core.AsciiConverter
import app.sart.core.AsciiOptions
import app.sart.core.CharRamp
import app.sart.core.GrayImage
import app.sart.data.ImageLoader
import app.sart.data.SettingsStore
import app.sart.render.ArtColors
import app.sart.render.AsciiFont
import app.sart.render.AsciiRenderer
import app.sart.render.GlyphInkMeter
import java.io.File
import java.io.IOException
import java.io.OutputStream
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.mapNotNull
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Everything the screen draws. */
data class UiState(
    val columns: Int,
    val invert: Boolean,
    /** The usable characters, sorted light → dense; `null` while there are fewer than two. */
    val ramp: CharRamp? = null,
    /** Typed characters that cannot be drawn on the grid. */
    val rejected: List<String> = emptyList(),
    val hasImage: Boolean = false,
    val loading: Boolean = false,
    val exporting: Boolean = false,
    /** The current conversion; stays on screen while the charset is temporarily invalid. */
    val art: AsciiArt? = null,
) {
    val colors: ArtColors get() = ArtColors.forInvert(invert)
}

sealed interface UiEvent {
    data class Message(@StringRes val text: Int) : UiEvent
    data class ShareImage(val uri: Uri) : UiEvent
}

@OptIn(ExperimentalCoroutinesApi::class)
class MainViewModel(
    application: Application,
    private val savedState: SavedStateHandle,
) : AndroidViewModel(application) {

    private val app get() = getApplication<Application>()
    private val settings = SettingsStore(application)
    val font: AsciiFont = AsciiFont.get(application)
    private val inkMeter = GlyphInkMeter(font)

    /** The raw text of the charset field. Snapshot state, so the text field never lags or skips keys. */
    var charsetInput by mutableStateOf(settings.charset)
        private set

    private val columns = MutableStateFlow(settings.columns)
    private val invert = MutableStateFlow(settings.invert(default = isNightMode(application)))
    private val image = MutableStateFlow<GrayImage?>(null)
    private val loading = MutableStateFlow(false)
    private val exporting = MutableStateFlow(false)

    private val events = Channel<UiEvent>(Channel.BUFFERED)
    val uiEvents: Flow<UiEvent> = events.receiveAsFlow()

    private val parsedRamp: StateFlow<CharRamp.Parsed?> = snapshotFlow { charsetInput }
        .distinctUntilChanged()
        .mapLatest { input -> withContext(Dispatchers.Default) { CharRamp.fromInput(input, inkMeter::coverage) } }
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    /**
     * Re-converts whenever the image or a setting changes. `mapLatest` drops stale work and the
     * converter checks for cancellation on every row, so dragging the slider stays responsive.
     */
    private val art: StateFlow<AsciiArt?> = combine(
        image.filterNotNull(),
        parsedRamp.mapNotNull { it?.ramp }.distinctUntilChanged(),
        columns,
        invert,
    ) { img, ramp, cols, inv -> img to AsciiOptions(cols, ramp, inv, font.cellAspect) }
        .mapLatest { (img, options) ->
            withContext(Dispatchers.Default) {
                val context = currentCoroutineContext()
                AsciiConverter.convert(img, options) { context.ensureActive() }
            }
        }
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    val state: StateFlow<UiState> = combine(
        combine(columns, invert, parsedRamp, ::Triple),
        image,
        loading,
        exporting,
        art,
    ) { (cols, inv, parsed), img, isLoading, isExporting, currentArt ->
        UiState(
            columns = cols,
            invert = inv,
            ramp = parsed?.ramp,
            rejected = parsed?.rejected.orEmpty(),
            hasImage = img != null,
            loading = isLoading,
            exporting = isExporting,
            art = currentArt,
        )
    }.stateIn(viewModelScope, SharingStarted.Eagerly, UiState(columns.value, invert.value))

    private var loadJob: Job? = null
    private var loadGeneration = 0

    init {
        // After process death, reopen the last image if its URI is still readable.
        savedState.get<Uri>(KEY_IMAGE_URI)?.let { loadImage(it, reportFailure = false) }
    }

    fun setCharset(value: String) {
        val trimmed = value.take(MAX_CHARSET_INPUT)
        charsetInput = trimmed
        settings.charset = trimmed
    }

    fun setColumns(value: Int) {
        val clamped = value.coerceIn(SettingsStore.MIN_COLUMNS, SettingsStore.MAX_COLUMNS)
        if (clamped == columns.value) return
        columns.value = clamped
        settings.columns = clamped
    }

    fun setInvert(value: Boolean) {
        invert.value = value
        settings.setInvert(value)
    }

    fun loadImage(uri: Uri) = loadImage(uri, reportFailure = true)

    private fun loadImage(uri: Uri, reportFailure: Boolean) {
        val generation = ++loadGeneration
        loadJob?.cancel()
        loadJob = viewModelScope.launch {
            loading.value = true
            try {
                image.value = withContext(Dispatchers.IO) { ImageLoader.load(app, uri) }
                savedState[KEY_IMAGE_URI] = uri
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (reportFailure) events.send(UiEvent.Message(R.string.msg_open_failed))
            } finally {
                if (generation == loadGeneration) loading.value = false
            }
        }
    }

    /** A fresh content URI the camera app can write a photo to. */
    fun newCameraUri(): Uri {
        val file = File(File(app.cacheDir, CAMERA_DIR).apply { mkdirs() }, "photo.jpg")
        return FileProvider.getUriForFile(app, fileProviderAuthority, file)
    }

    fun shareImage() = export { art, colors ->
        val dir = File(app.cacheDir, SHARED_DIR).apply { mkdirs() }
        dir.listFiles()?.forEach { it.delete() } // only the latest export is kept
        val file = File(dir, "ascii-art-${System.currentTimeMillis()}.png")
        file.outputStream().use { writePng(art, colors, it) }
        events.send(UiEvent.ShareImage(FileProvider.getUriForFile(app, fileProviderAuthority, file)))
    }

    fun saveImage(target: Uri) = export { art, colors ->
        val stream = app.contentResolver.openOutputStream(target) ?: throw IOException("Cannot write $target")
        stream.use { writePng(art, colors, it) }
        events.send(UiEvent.Message(R.string.msg_saved))
    }

    private fun export(block: suspend (AsciiArt, ArtColors) -> Unit) {
        val current = state.value
        val art = current.art ?: return
        if (exporting.value) return
        exporting.value = true
        viewModelScope.launch {
            try {
                withContext(Dispatchers.IO) { block(art, current.colors) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                events.send(UiEvent.Message(R.string.msg_export_failed))
            } finally {
                exporting.value = false
            }
        }
    }

    private fun writePng(art: AsciiArt, colors: ArtColors, out: OutputStream) {
        val bitmap = AsciiRenderer.renderBitmap(art, font, colors)
        try {
            if (!bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)) throw IOException("PNG encoding failed")
        } finally {
            bitmap.recycle()
        }
    }

    private val fileProviderAuthority get() = "${app.packageName}.fileprovider"

    private companion object {
        const val KEY_IMAGE_URI = "image_uri"
        const val CAMERA_DIR = "camera"
        const val SHARED_DIR = "shared"
        const val MAX_CHARSET_INPUT = 512

        fun isNightMode(app: Application): Boolean =
            (app.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
    }
}
