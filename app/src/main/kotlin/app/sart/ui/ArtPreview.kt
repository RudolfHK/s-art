package app.sart.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.sart.R
import app.sart.core.AsciiArt
import app.sart.render.ArtColors
import app.sart.render.AsciiFont
import app.sart.render.AsciiRenderer
import app.sart.render.CellColors
import kotlin.math.max
import kotlin.math.min

private const val MAX_ZOOM = 8f
private const val DOUBLE_TAP_ZOOM = 3f

/**
 * The art on its "paper", fitted to the available space. Pinch to zoom, drag to pan and
 * double-tap to toggle zoom.
 */
@Composable
fun ArtPreview(
    art: AsciiArt?,
    colors: ArtColors,
    font: AsciiFont,
    loading: Boolean,
    modifier: Modifier = Modifier,
) {
    Surface(modifier = modifier, shape = MaterialTheme.shapes.large, color = Color(colors.paper)) {
        Box {
            if (art != null) ZoomableArt(art, colors, font)
            if (loading) LinearProgressIndicator(Modifier.fillMaxWidth().align(Alignment.TopCenter))
        }
    }
}

@Composable
private fun ZoomableArt(art: AsciiArt, colors: ArtColors, font: AsciiFont) {
    var scale by remember { mutableFloatStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }

    // A different grid is a different picture: go back to the fitted view.
    LaunchedEffect(art.columns, art.rows) {
        scale = 1f
        offset = Offset.Zero
    }

    val density = LocalDensity.current
    val padding = with(density) { 12.dp.toPx() }

    BoxWithConstraints(Modifier.fillMaxSize().clipToBounds(), contentAlignment = Alignment.Center) {
        val availableWidth = max(1f, constraints.maxWidth - 2 * padding)
        val availableHeight = max(1f, constraints.maxHeight - 2 * padding)
        val textSize = min(
            availableWidth / (art.columns * font.advanceEm),
            availableHeight / (art.rows * font.lineHeightEm),
        )
        val artSize = Size(art.columns * font.advanceEm * textSize, art.rows * font.lineHeightEm * textSize)
        val currentArtSize by rememberUpdatedState(artSize)
        val paint = remember(font, textSize, colors.ink) { font.newPaint(textSize, colors.ink) }
        val cellColors = remember(art, colors.paper) { CellColors.of(art, colors.paper) }

        fun clamp(candidate: Offset, atScale: Float, container: Size): Offset {
            val maxX = max(0f, (currentArtSize.width * atScale - container.width) / 2)
            val maxY = max(0f, (currentArtSize.height * atScale - container.height) / 2)
            return Offset(candidate.x.coerceIn(-maxX, maxX), candidate.y.coerceIn(-maxY, maxY))
        }

        val description = stringResource(R.string.preview_description, art.columns, art.rows)

        Box(
            Modifier
                .fillMaxSize()
                .pointerInput(Unit) {
                    detectTransformGestures { centroid, pan, zoom, _ ->
                        val container = Size(size.width.toFloat(), size.height.toFloat())
                        val newScale = (scale * zoom).coerceIn(1f, MAX_ZOOM)
                        // Keep the point under the fingers in place while zooming.
                        val fromCenter = centroid - Offset(container.width / 2, container.height / 2)
                        val newOffset = fromCenter + pan - (fromCenter - offset) * (newScale / scale)
                        scale = newScale
                        offset = clamp(newOffset, newScale, container)
                    }
                }
                .pointerInput(Unit) {
                    detectTapGestures(onDoubleTap = { tap ->
                        val container = Size(size.width.toFloat(), size.height.toFloat())
                        if (scale > 1f) {
                            scale = 1f
                            offset = Offset.Zero
                        } else {
                            val fromCenter = tap - Offset(container.width / 2, container.height / 2)
                            scale = DOUBLE_TAP_ZOOM
                            offset = clamp(fromCenter * (1 - DOUBLE_TAP_ZOOM), DOUBLE_TAP_ZOOM, container)
                        }
                    })
                },
            contentAlignment = Alignment.Center,
        ) {
            Canvas(
                Modifier
                    .size(with(density) { artSize.width.toDp() }, with(density) { artSize.height.toDp() })
                    .graphicsLayer {
                        // Text in a scaled layer is re-rasterised at the new size, so it stays sharp.
                        scaleX = scale
                        scaleY = scale
                        translationX = offset.x
                        translationY = offset.y
                    }
                    .semantics { contentDescription = description },
            ) {
                drawIntoCanvas { canvas -> AsciiRenderer.draw(canvas.nativeCanvas, art, font, paint, cellColors) }
            }
        }
    }
}
