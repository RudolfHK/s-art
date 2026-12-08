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
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.sart.R
import app.sart.core.Presets
import app.sart.data.SettingsStore
import app.sart.ui.theme.MonoTextStyle
import kotlin.math.roundToInt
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
                is UiEvent.ShareImage -> context.startShare(
                    Intent(Intent.ACTION_SEND)
                        .setType("image/png")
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
                    onCopy = {
                        context.copyToClipboard(art.toText())
                        // Android 13+ confirms clipboard writes itself.
                        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) showMessage(R.string.msg_copied)
                    },
                    onShareText = {
                        context.startShare(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, art.toText()))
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
                ArtPreview(state.art, state.colors, viewModel.font, state.loading, modifier.padding(12.dp))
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
            // The live "columns × rows" readout labels the slider; the name is for screen readers.
            val widthLabel = stringResource(R.string.width)
            Slider(
                value = state.columns.toFloat(),
                onValueChange = { onColumnsChange(it.roundToInt()) },
                valueRange = SettingsStore.MIN_COLUMNS.toFloat()..SettingsStore.MAX_COLUMNS.toFloat(),
                modifier = Modifier.weight(1f).semantics { contentDescription = widthLabel },
            )
            Text(
                text = stringResource(R.string.width_value, state.columns, state.art?.rows ?: 0),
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

@Composable
private fun ExportBar(
    exporting: Boolean,
    onCopy: () -> Unit,
    onShareText: () -> Unit,
    onShareImage: () -> Unit,
    onSaveImage: () -> Unit,
) {
    var shareMenu by remember { mutableStateOf(false) }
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
        },
    )
}

private fun Context.copyToClipboard(text: String) {
    getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText(getString(R.string.app_name), text))
}

private fun Context.startShare(intent: Intent) {
    startActivity(Intent.createChooser(intent, getString(R.string.share_chooser_title)))
}
