package app.sart.ui

import android.graphics.Paint
import android.graphics.RectF
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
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
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.sart.R
import app.sart.render.ArtColors
import app.sart.render.AsciiFont
import app.sart.render.AsciiRenderer
import app.sart.render.PreparedArt
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min

/** Zoom always reaches at least this, and further when needed to read the characters. */
private const val MIN_MAX_ZOOM = 8f
private const val DOUBLE_TAP_ZOOM = 3f

/** At full zoom, and after a double-tap, a character is at least this wide on screen. */
private val READABLE_CELL_WIDTH = 12.dp

/**
 * Characters narrower than this on screen are unreadable noise, and at high detail there can
 * be hundreds of thousands of them. Below it, the preview shows the art's overview instead.
 */
private const val OVERVIEW_BELOW_PX = 3f

/**
 * The art on its "paper", fitted to the available space. Pinch to zoom, drag to pan and
 * double-tap to toggle zoom.
 */
@Composable
fun ArtPreview(
    prepared: PreparedArt?,
    colors: ArtColors,
    font: AsciiFont,
    loading: Boolean,
    modifier: Modifier = Modifier,
) {
    // The art's own colours: right after Invert is toggled, the old art stays on its old paper
    // until the new conversion arrives.
    val paper = prepared?.colors?.paper ?: colors.paper
    Surface(modifier = modifier, shape = MaterialTheme.shapes.large, color = Color(paper)) {
        Box {
            if (prepared != null) ZoomableArt(prepared, font)
            if (loading) LinearProgressIndicator(Modifier.fillMaxWidth().align(Alignment.TopCenter))
        }
    }
}

@Composable
private fun ZoomableArt(prepared: PreparedArt, font: AsciiFont) {
    val art = prepared.art
    var scale by remember { mutableFloatStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }

    // A different grid is a different picture: go back to the fitted view.
    LaunchedEffect(art.columns, art.rows) {
        scale = 1f
        offset = Offset.Zero
    }

    val density = LocalDensity.current
    val padding = with(density) { 12.dp.toPx() }
    val readableCellWidth = with(density) { READABLE_CELL_WIDTH.toPx() }

    BoxWithConstraints(Modifier.fillMaxSize().clipToBounds()) {
        val availableWidth = max(1f, constraints.maxWidth - 2 * padding)
        val availableHeight = max(1f, constraints.maxHeight - 2 * padding)
        val textSize = min(
            availableWidth / (art.columns * font.advanceEm),
            availableHeight / (art.rows * font.lineHeightEm),
        )
        val cellWidth = font.advanceEm * textSize
        val lineHeight = font.lineHeightEm * textSize
        val artSize = Size(art.columns * cellWidth, art.rows * lineHeight)
        // However detailed the art, the user can zoom until the characters are readable.
        val maxZoom = max(MIN_MAX_ZOOM, readableCellWidth / cellWidth)
        val doubleTapZoom = min(maxZoom, max(DOUBLE_TAP_ZOOM, readableCellWidth / cellWidth))

        val currentArtSize by rememberUpdatedState(artSize)
        val currentMaxZoom by rememberUpdatedState(maxZoom)
        val currentDoubleTapZoom by rememberUpdatedState(doubleTapZoom)
        val paint = remember(font, textSize, prepared.colors.ink) { font.newPaint(textSize, prepared.colors.ink) }
        val overviewPaint = remember { Paint(Paint.FILTER_BITMAP_FLAG) }
        val showsOverview by remember(cellWidth) { derivedStateOf { cellWidth * scale < OVERVIEW_BELOW_PX } }

        fun clamp(candidate: Offset, atScale: Float, container: Size): Offset {
            val maxX = max(0f, (currentArtSize.width * atScale - container.width) / 2)
            val maxY = max(0f, (currentArtSize.height * atScale - container.height) / 2)
            return Offset(candidate.x.coerceIn(-maxX, maxX), candidate.y.coerceIn(-maxY, maxY))
        }

        val description = stringResource(R.string.preview_description, art.columns, art.rows)

        Canvas(
            Modifier
                .fillMaxSize()
                .pointerInput(Unit) {
                    detectTransformGestures { centroid, pan, zoom, _ ->
                        val container = Size(size.width.toFloat(), size.height.toFloat())
                        val newScale = (scale * zoom).coerceIn(1f, currentMaxZoom)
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
                            val zoom = currentDoubleTapZoom
                            val fromCenter = tap - Offset(container.width / 2, container.height / 2)
                            scale = zoom
                            offset = clamp(fromCenter * (1 - zoom), zoom, container)
                        }
                    })
                }
                .semantics { contentDescription = description },
        ) {
            // Reading scale and offset here only redraws on zoom and pan; nothing recomposes.
            val s = scale
            val o = offset
            val center = Offset(size.width / 2, size.height / 2)
            // The fitted art is centred; zoom scales it about the centre, then pans by o.
            val origin = Offset((size.width - artSize.width) / 2, (size.height - artSize.height) / 2)
            drawIntoCanvas { composeCanvas ->
                val canvas = composeCanvas.nativeCanvas
                canvas.save()
                canvas.translate(center.x + o.x, center.y + o.y)
                canvas.scale(s, s)
                canvas.translate(origin.x - center.x, origin.y - center.y)
                if (cellWidth * s < OVERVIEW_BELOW_PX) {
                    canvas.drawBitmap(prepared.overview, null, RectF(0f, 0f, artSize.width, artSize.height), overviewPaint)
                } else {
                    // The screen's corners in art coordinates: only those cells are drawn.
                    fun artX(screenX: Float) = (screenX - center.x - o.x) / s + center.x - origin.x
                    fun artY(screenY: Float) = (screenY - center.y - o.y) / s + center.y - origin.y
                    val columns = floor(artX(0f) / cellWidth).toInt()..floor(artX(size.width) / cellWidth).toInt()
                    val rows = floor(artY(0f) / lineHeight).toInt()..floor(artY(size.height) / lineHeight).toInt()
                    AsciiRenderer.draw(canvas, art, font, paint, prepared.cellColors, rows = rows, columns = columns)
                }
                canvas.restore()
            }
        }

        if (showsOverview) {
            Surface(
                modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 20.dp),
                shape = MaterialTheme.shapes.small,
                color = MaterialTheme.colorScheme.inverseSurface.copy(alpha = 0.85f),
                contentColor = MaterialTheme.colorScheme.inverseOnSurface,
            ) {
                Text(
                    stringResource(R.string.zoom_to_read),
                    style = MaterialTheme.typography.labelMedium,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                )
            }
        }
    }
}
