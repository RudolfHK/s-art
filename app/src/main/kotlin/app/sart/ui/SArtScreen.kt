package app.sart.ui

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.BottomAppBar
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalIconToggleButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderState
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.sart.R
import app.sart.core.Detail
import app.sart.core.ImageLayout
import app.sart.core.ImageSize
import app.sart.core.Presets
import app.sart.ui.theme.MonoTextStyle
import java.text.NumberFormat
import kotlinx.coroutines.launch

private class Preset(val nameRes: Int, val chars: String)

private val PRESETS = listOf(
    Preset(R.string.preset_classic, Presets.CLASSIC),
    Preset(R.string.preset_detailed, Presets.DETAILED),
    Preset(R.string.preset_blocks, Presets.BLOCKS),
    Preset(R.string.preset_dots, Presets.DOTS),
    Preset(R.string.preset_binary, Presets.BINARY),
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SArtScreen(viewModel: MainViewModel) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    fun showMessage(text: Int) {
        scope.launch { snackbar.showSnackbar(context.getString(text)) }
    }

    // --- Image input -----------------------------------------------------------------------
    val pickImage = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        uri?.let(viewModel::loadImage)
    }
    val takePhoto = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture(), viewModel::onCameraResult)
    val onPickImage = { pickImage.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }
    val onTakePhoto = {
        try {
            takePhoto.launch(viewModel.newCameraUri())
        } catch (e: ActivityNotFoundException) {
            showMessage(R.string.msg_no_camera)
        }
    }

    // --- Output ----------------------------------------------------------------------------
    // Android 10+ saves straight into the gallery; Android 9 asks where to save instead.
    val saveWithPicker = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("image/png")) { uri ->
        uri?.let(viewModel::saveImage)
    }
    val onSaveImage = {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) viewModel.saveToPhotos() else saveWithPicker.launch("ascii-art.png")
    }

    LaunchedEffect(viewModel) {
        viewModel.uiEvents.collect { event ->
            when (event) {
                is UiEvent.Message -> showMessage(event.text)
                is UiEvent.ShareFile -> context.startShare(
                    Intent(Intent.ACTION_SEND)
                        .setType(event.mimeType)
                        .putExtra(Intent.EXTRA_STREAM, event.uri)
                        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        .apply { clipData = ClipData.newRawUri(null, event.uri) },
                )
            }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.app_name)) },
                actions = {
                    IconButton(onClick = onPickImage) {
                        Icon(painterResource(R.drawable.ic_add_photo), stringResource(R.string.action_pick_image))
                    }
                    IconButton(onClick = onTakePhoto) {
                        Icon(painterResource(R.drawable.ic_camera), stringResource(R.string.action_take_photo))
                    }
                },
            )
        },
        bottomBar = {
            val art = state.art
            if (art != null) {
                ExportBar(
                    exporting = state.exporting,
                    imageSize = state.imageSize,
                    imageSizes = remember(art.columns, art.rows, viewModel.font) {
                        ImageSize.entries.associateWith { size ->
                            ImageLayout.plan(art.columns, art.rows, viewModel.font.advanceEm, viewModel.font.lineHeightEm, size)
                        }
                    },
                    onImageSizeChange = viewModel::setImageSize,
                    onCopy = {
                        if (state.textTooLong) {
                            showMessage(R.string.msg_text_too_long_to_copy)
                        } else {
                            context.copyToClipboard(art.toText())
                            // Android 13+ confirms clipboard writes itself.
                            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) showMessage(R.string.msg_copied)
                        }
                    },
                    onShareText = {
                        if (state.textTooLong) {
                            viewModel.shareTextFile()
                        } else {
                            context.startShare(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, art.toText()))
                        }
                    },
                    onShareImage = viewModel::shareImage,
                    onSaveImage = onSaveImage,
                )
            }
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        BoxWithConstraints(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .consumeWindowInsets(padding)
                .imePadding(),
        ) {
            val preview = @Composable { modifier: Modifier ->
                ArtPreview(state.prepared, state.colors, viewModel.font, state.loading, modifier.padding(12.dp))
            }
            val controls = @Composable { modifier: Modifier ->
                Controls(
                    state = state,
                    charset = viewModel.charsetInput,
                    onCharsetChange = viewModel::setCharset,
                    onColumnsChange = viewModel::setColumns,
                    onInvertChange = viewModel::setInvert,
                    onColorChange = viewModel::setColor,
                    modifier = modifier,
                )
            }

            val wide = maxWidth > maxHeight && maxWidth >= 600.dp
            if (!state.hasImage && !state.loading) {
                EmptyState(onPickImage, onTakePhoto, Modifier.fillMaxSize())
            } else if (wide) {
                Row(Modifier.fillMaxSize()) {
                    preview(Modifier.weight(1f).fillMaxHeight())
                    controls(Modifier.width(360.dp).fillMaxHeight().verticalScroll(rememberScrollState()))
                }
            } else {
                Column(Modifier.fillMaxSize()) {
                    preview(Modifier.weight(1f).fillMaxWidth())
                    controls(Modifier.fillMaxWidth())
                }
            }
        }
    }
}

@Composable
private fun EmptyState(onPickImage: () -> Unit, onTakePhoto: () -> Unit, modifier: Modifier = Modifier) {
    Column(
        modifier.padding(32.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = " .:-=+*#%@",
            style = MonoTextStyle.copy(fontSize = MaterialTheme.typography.headlineMedium.fontSize),
            color = MaterialTheme.colorScheme.primary,
        )
        Spacer(Modifier.height(24.dp))
        Text(
            stringResource(R.string.empty_title),
            style = MaterialTheme.typography.titleLarge,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(8.dp))
        Text(
            stringResource(R.string.empty_body),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(32.dp))
        Button(onClick = onPickImage, modifier = Modifier.widthIn(min = 220.dp)) {
            Icon(painterResource(R.drawable.ic_add_photo), contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text(stringResource(R.string.action_pick_image))
        }
        Spacer(Modifier.height(8.dp))
        OutlinedButton(onClick = onTakePhoto, modifier = Modifier.widthIn(min = 220.dp)) {
            Icon(painterResource(R.drawable.ic_camera), contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text(stringResource(R.string.action_take_photo))
        }
    }
}

@Composable
private fun Controls(
    state: UiState,
    charset: String,
    onCharsetChange: (String) -> Unit,
    onColumnsChange: (Int) -> Unit,
    onInvertChange: (Boolean) -> Unit,
    onColorChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val focusManager = LocalFocusManager.current
    Column(modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for (preset in PRESETS) {
                FilterChip(
                    selected = charset == preset.chars,
                    onClick = { onCharsetChange(preset.chars) },
                    label = { Text(stringResource(preset.nameRes)) },
                )
            }
        }

        val ramp = state.ramp
        OutlinedTextField(
            value = charset,
            onValueChange = onCharsetChange,
            modifier = Modifier.fillMaxWidth(),
            label = { Text(stringResource(R.string.characters)) },
            placeholder = { Text(stringResource(R.string.characters_hint)) },
            textStyle = MonoTextStyle,
            singleLine = true,
            isError = ramp == null,
            trailingIcon = if (charset.isNotEmpty()) {
                {
                    IconButton(onClick = { onCharsetChange("") }) {
                        Icon(painterResource(R.drawable.ic_close), stringResource(R.string.characters_clear))
                    }
                }
            } else {
                null
            },
            supportingText = {
                val text = when {
                    ramp == null -> stringResource(R.string.characters_too_few)
                    state.rejected.isNotEmpty() ->
                        stringResource(R.string.characters_rejected, state.rejected.joinToString(" "))
                    // Show the space explicitly, it is usually the lightest character.
                    else -> stringResource(R.string.characters_order, ramp.chars.replace(' ', '␣'))
                }
                Text(text, maxLines = 2, overflow = TextOverflow.Ellipsis)
            },
            keyboardOptions = KeyboardOptions(
                capitalization = KeyboardCapitalization.None,
                autoCorrectEnabled = false,
                imeAction = ImeAction.Done,
            ),
            keyboardActions = KeyboardActions(onDone = { focusManager.clearFocus() }),
        )

        Row(verticalAlignment = Alignment.CenterVertically) {
            DetailSlider(state.columns, onColumnsChange, Modifier.weight(1f))
            Text(
                text = stringResource(R.string.detail_value, state.columns, state.art?.rows ?: 0),
                style = MonoTextStyle.copy(fontSize = MaterialTheme.typography.labelMedium.fontSize),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.End,
                modifier = Modifier.widthIn(min = 72.dp),
            )
            Spacer(Modifier.width(8.dp))
            FilledTonalIconToggleButton(checked = state.color, onCheckedChange = onColorChange) {
                Icon(painterResource(R.drawable.ic_color), stringResource(R.string.color))
            }
            FilledTonalIconToggleButton(checked = state.invert, onCheckedChange = onInvertChange) {
                Icon(painterResource(R.drawable.ic_invert), stringResource(R.string.invert))
            }
        }
        Spacer(Modifier.height(4.dp))
    }
}

/**
 * Characters across, on a logarithmic scale (see [Detail]): precise at low detail, and still
 * one drag to the top. The live "columns × rows" readout next to it labels it visually.
 */
@Composable
private fun DetailSlider(columns: Int, onColumnsChange: (Int) -> Unit, modifier: Modifier = Modifier) {
    val sliderState = remember { SliderState(value = Detail.positionOf(columns)) }
    // Follow outside changes (restored settings); while dragging, the thumb follows the finger.
    LaunchedEffect(columns, sliderState.isDragging) {
        if (!sliderState.isDragging) sliderState.value = Detail.positionOf(columns)
    }
    val label = stringResource(R.string.detail)
    val value = pluralStringResource(R.plurals.detail_columns, columns, columns)
    Slider(
        state = sliderState,
        onValueChange = { position ->
            sliderState.value = position
            onColumnsChange(Detail.columnsAt(position))
        },
        modifier = modifier.semantics {
            contentDescription = label
            stateDescription = value
        },
    )
}

@Composable
private fun ExportBar(
    exporting: Boolean,
    imageSize: ImageSize,
    imageSizes: Map<ImageSize, ImageLayout>,
    onImageSizeChange: (ImageSize) -> Unit,
    onCopy: () -> Unit,
    onShareText: () -> Unit,
    onShareImage: () -> Unit,
    onSaveImage: () -> Unit,
) {
    var shareMenu by remember { mutableStateOf(false) }
    var sizeMenu by remember { mutableStateOf(false) }
    BottomAppBar(
        actions = {
            IconButton(onClick = onCopy) {
                Icon(painterResource(R.drawable.ic_copy), stringResource(R.string.action_copy))
            }
            Box {
                IconButton(onClick = { shareMenu = true }) {
                    Icon(painterResource(R.drawable.ic_share), stringResource(R.string.action_share))
                }
                DropdownMenu(expanded = shareMenu, onDismissRequest = { shareMenu = false }) {
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.action_share_text)) },
                        onClick = { shareMenu = false; onShareText() },
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.action_share_image)) },
                        enabled = !exporting,
                        onClick = { shareMenu = false; onShareImage() },
                    )
                }
            }
            IconButton(onClick = onSaveImage, enabled = !exporting) {
                Icon(painterResource(R.drawable.ic_save), stringResource(R.string.action_save_image))
            }
            if (exporting) {
                CircularProgressIndicator(Modifier.padding(horizontal = 8.dp).size(20.dp), strokeWidth = 2.dp)
            }
            Spacer(Modifier.weight(1f))

            // Image size: the pixel size of shared and saved images, for this art.
            Box {
                val currentSize = pixelSize(imageSizes.getValue(imageSize))
                val sizeDescription = stringResource(R.string.image_size_description, currentSize)
                TextButton(
                    onClick = { sizeMenu = true },
                    modifier = Modifier.semantics { contentDescription = sizeDescription },
                ) {
                    Text(currentSize, style = MonoTextStyle.copy(fontSize = MaterialTheme.typography.labelMedium.fontSize))
                }
                DropdownMenu(expanded = sizeMenu, onDismissRequest = { sizeMenu = false }) {
                    Text(
                        stringResource(R.string.image_size),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    )
                    for ((size, layout) in imageSizes) {
                        DropdownMenuItem(
                            text = { Text(stringResource(size.label)) },
                            trailingIcon = {
                                Text(pixelSize(layout), style = MonoTextStyle.copy(fontSize = MaterialTheme.typography.labelMedium.fontSize))
                            },
                            leadingIcon = {
                                RadioButton(selected = size == imageSize, onClick = null)
                            },
                            onClick = {
                                sizeMenu = false
                                onImageSizeChange(size)
                            },
                        )
                    }
                }
            }
        },
    )
}

private val ImageSize.label: Int
    get() = when (this) {
        ImageSize.STANDARD -> R.string.image_size_standard
        ImageSize.LARGE -> R.string.image_size_large
        ImageSize.MAXIMUM -> R.string.image_size_maximum
    }

/** "4096 × 2780" in the user's number format. */
@Composable
private fun pixelSize(layout: ImageLayout): String {
    val format = remember { NumberFormat.getIntegerInstance() }
    return stringResource(R.string.image_size_value, format.format(layout.width), format.format(layout.height))
}

private fun Context.copyToClipboard(text: String) {
    getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText(getString(R.string.app_name), text))
}

private fun Context.startShare(intent: Intent) {
    startActivity(Intent.createChooser(intent, getString(R.string.share_chooser_title)))
}
