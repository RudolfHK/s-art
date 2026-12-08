package app.sart.ui

import android.app.Application
import android.content.ContentValues
import android.content.res.Configuration
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.annotation.RequiresApi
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
import app.sart.core.Detail
import app.sart.core.ImageSize
import app.sart.core.SourceImage
import app.sart.data.ImageLoader
import app.sart.data.SettingsStore
import app.sart.render.ArtColors
import app.sart.render.AsciiFont
import app.sart.render.AsciiRenderer
import app.sart.render.GlyphInkMeter
import app.sart.render.PreparedArt
import java.io.File
import java.io.IOException
import java.io.OutputStream
import java.io.Writer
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
    /** Characters tinted with the photo's colours (preview and image export; text stays plain). */
    val color: Boolean = false,
    /** The usable characters, sorted light → dense; `null` while there are fewer than two. */
    val ramp: CharRamp? = null,
    /** Typed characters that cannot be drawn on the grid. */
    val rejected: List<String> = emptyList(),
    val hasImage: Boolean = false,
    val loading: Boolean = false,
    val exporting: Boolean = false,
    /** Size of shared and saved images. */
    val imageSize: ImageSize = ImageSize.STANDARD,
    /** The current conversion, ready to draw; stays on screen while the charset is temporarily invalid. */
    val prepared: PreparedArt? = null,
) {
    val colors: ArtColors get() = ArtColors.forInvert(invert)
    val art: AsciiArt? get() = prepared?.art

    /** Too long to copy or share as plain text: see [MAX_INLINE_TEXT_CHARS]. */
    val textTooLong: Boolean get() = art?.let { it.rows.toLong() * (it.columns + 1) > MAX_INLINE_TEXT_CHARS } ?: false
}

/**
 * Clipboard contents and shared text travel through a single binder transaction, which fails
 * above about 1 MB (2 bytes per character). Longer art (for a typical photo, from about 400 to
 * 550 columns) is shared as a text file instead and can't be copied.
 */
const val MAX_INLINE_TEXT_CHARS = 100_000

private data class Status(val loading: Boolean, val exporting: Boolean, val imageSize: ImageSize)

private data class Controls(val columns: Int, val invert: Boolean, val color: Boolean)

sealed interface UiEvent {
    data class Message(@StringRes val text: Int) : UiEvent
    /** Hand [uri] (an image or a text file) to the share sheet. */
    data class ShareFile(val uri: Uri, val mimeType: String) : UiEvent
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
    private val color = MutableStateFlow(settings.color)
    private val image = MutableStateFlow<SourceImage?>(null)
    private val loading = MutableStateFlow(false)
    private val exporting = MutableStateFlow(false)
    private val imageSize = MutableStateFlow(settings.imageSize)

    private val events = Channel<UiEvent>(Channel.BUFFERED)
    val uiEvents: Flow<UiEvent> = events.receiveAsFlow()

    private val parsedRamp: StateFlow<CharRamp.Parsed?> = snapshotFlow { charsetInput }
        .distinctUntilChanged()
        .mapLatest { input -> withContext(Dispatchers.Default) { CharRamp.fromInput(input, inkMeter::coverage) } }
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    private val controls = combine(columns, invert, color, ::Controls)

    /**
     * Re-converts whenever the image or a setting changes, and prepares the result for the
     * preview, all off the main thread. `mapLatest` drops stale work and the converter checks
     * for cancellation on every row, so dragging the slider stays responsive.
     *
     * Photo processing is automatic: outlines are sharpened, and short ramps are dithered.
     */
    private val prepared: StateFlow<PreparedArt?> = combine(
        image.filterNotNull(),
        parsedRamp.mapNotNull { it?.ramp }.distinctUntilChanged(),
        controls,
    ) { img, ramp, ctl ->
        img to AsciiOptions(
            columns = ctl.columns,
            ramp = ramp,
            invert = ctl.invert,
            cellAspect = font.cellAspect,
            sharpen = AsciiOptions.RECOMMENDED_SHARPEN,
            dither = ramp.benefitsFromDithering,
            color = ctl.color,
        )
    }
        .mapLatest { (img, options) ->
            withContext(Dispatchers.Default) {
                val context = currentCoroutineContext()
                val art = AsciiConverter.convert(img, options) { context.ensureActive() }
                context.ensureActive()
                PreparedArt.prepare(art, ArtColors.forInvert(options.invert)) { c -> inkMeter.coverage(c) ?: 0f }
            }
        }
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    val state: StateFlow<UiState> = combine(
        controls,
        parsedRamp,
        image,
        combine(loading, exporting, imageSize, ::Status),
        prepared,
    ) { ctl, parsed, img, status, currentArt ->
        UiState(
            columns = ctl.columns,
            invert = ctl.invert,
            color = ctl.color,
            ramp = parsed?.ramp,
            rejected = parsed?.rejected.orEmpty(),
            hasImage = img != null,
            loading = status.loading,
            exporting = status.exporting,
            imageSize = status.imageSize,
            prepared = currentArt,
        )
    }.stateIn(viewModelScope, SharingStarted.Eagerly, UiState(columns.value, invert.value, color.value, imageSize = imageSize.value))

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
        val clamped = value.coerceIn(Detail.MIN_COLUMNS, Detail.MAX_COLUMNS)
        if (clamped == columns.value) return
        columns.value = clamped
        settings.columns = clamped
    }

    fun setInvert(value: Boolean) {
        invert.value = value
        settings.setInvert(value)
    }

    fun setColor(value: Boolean) {
        color.value = value
        settings.color = value
    }

    fun setImageSize(value: ImageSize) {
        imageSize.value = value
        settings.imageSize = value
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

    /**
     * A fresh content URI for the camera app to write a photo to. It is kept in the saved state:
     * the camera app often causes this activity to be recreated, or this process to be killed,
     * before the photo comes back.
     */
    fun newCameraUri(): Uri {
        val dir = File(app.cacheDir, CAMERA_DIR).apply { mkdirs() }
        dir.listFiles()?.forEach { it.delete() } // only the latest capture is kept
        val uri = FileProvider.getUriForFile(app, fileProviderAuthority, File(dir, "photo-${System.currentTimeMillis()}.jpg"))
        savedState[KEY_PENDING_CAPTURE] = uri
        return uri
    }

    /** The camera app returned; [saved] is `false` when the user backed out. */
    fun onCameraResult(saved: Boolean) {
        val uri = savedState.remove<Uri>(KEY_PENDING_CAPTURE) ?: return
        if (saved) loadImage(uri)
    }

    fun shareImage() = export { art, colors, size ->
        val file = newSharedFile("png")
        file.outputStream().buffered().use { writePng(art, colors, size, it) }
        events.send(UiEvent.ShareFile(FileProvider.getUriForFile(app, fileProviderAuthority, file), "image/png"))
    }

    /**
     * Shares the art as plain text: inline when it is short enough, otherwise as a `.txt` file
     * (see [MAX_INLINE_TEXT_CHARS]). The screen handles the inline case itself.
     */
    fun shareTextFile() = export { art, _, _ ->
        val file = newSharedFile("txt")
        file.bufferedWriter(Charsets.UTF_8).use { writeText(art, it) }
        events.send(UiEvent.ShareFile(FileProvider.getUriForFile(app, fileProviderAuthority, file), "text/plain"))
    }

    /** Android 9: the user picked a destination with the system file picker. */
    fun saveImage(target: Uri) = export { art, colors, size ->
        val stream = app.contentResolver.openOutputStream(target) ?: throw IOException("Cannot write $target")
        stream.buffered().use { writePng(art, colors, size, it) }
        events.send(UiEvent.Message(R.string.msg_saved))
    }

    /**
     * Android 10+: straight into the gallery (Pictures/S-Art). No permission is needed to add
     * the app's own images to MediaStore.
     */
    @RequiresApi(Build.VERSION_CODES.Q)
    fun saveToPhotos() = export { art, colors, size ->
        val resolver = app.contentResolver
        val details = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, "ascii-art-${System.currentTimeMillis()}.png")
            put(MediaStore.Images.Media.MIME_TYPE, "image/png")
            put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/$GALLERY_ALBUM")
            put(MediaStore.Images.Media.IS_PENDING, 1) // hidden from other apps until complete
        }
        val collection = MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        val uri = resolver.insert(collection, details) ?: throw IOException("MediaStore refused the image")
        try {
            val stream = resolver.openOutputStream(uri) ?: throw IOException("Cannot write $uri")
            stream.buffered().use { writePng(art, colors, size, it) }
            resolver.update(uri, ContentValues().apply { put(MediaStore.Images.Media.IS_PENDING, 0) }, null, null)
        } catch (e: Exception) {
            resolver.delete(uri, null, null) // never leave a broken entry in the gallery
            throw e
        }
        events.send(UiEvent.Message(R.string.msg_saved_to_photos))
    }

    private fun export(block: suspend (AsciiArt, ArtColors, ImageSize) -> Unit) {
        val current = state.value
        val prepared = current.prepared ?: return
        if (exporting.value) return
        exporting.value = true
        viewModelScope.launch {
            try {
                withContext(Dispatchers.IO) { block(prepared.art, prepared.colors, current.imageSize) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                events.send(UiEvent.Message(R.string.msg_export_failed))
            } finally {
                exporting.value = false
            }
        }
    }

    private suspend fun writePng(art: AsciiArt, colors: ArtColors, size: ImageSize, out: OutputStream) {
        val context = currentCoroutineContext()
        AsciiRenderer.writePng(art, font, colors, size, out) { context.ensureActive() }
    }

    private fun writeText(art: AsciiArt, out: Writer) {
        art.lines.forEachIndexed { i, line ->
            if (i > 0) out.write("\n")
            out.write(line)
        }
    }

    /** A new file for the share sheet; only the latest export is kept. */
    private fun newSharedFile(extension: String): File {
        val dir = File(app.cacheDir, SHARED_DIR).apply { mkdirs() }
        dir.listFiles()?.forEach { it.delete() }
        return File(dir, "ascii-art-${System.currentTimeMillis()}.$extension")
    }

    private val fileProviderAuthority get() = "${app.packageName}.fileprovider"

    private companion object {
        const val KEY_IMAGE_URI = "image_uri"
        const val KEY_PENDING_CAPTURE = "pending_capture"
        const val GALLERY_ALBUM = "S-Art"
        const val CAMERA_DIR = "camera"
        const val SHARED_DIR = "shared"
        const val MAX_CHARSET_INPUT = 512

        fun isNightMode(app: Application): Boolean =
            (app.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
    }
}
