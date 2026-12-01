package com.tosin.docprocessor.ui.components

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.tosin.docprocessor.core.color.DocumentColorTokens
import com.tosin.docprocessor.core.rendering.DocumentImageLoader
import com.tosin.docprocessor.core.rendering.DocumentImageLoaders
import com.tosin.docprocessor.domain.document.ParseDiagnostic
import com.tosin.docprocessor.domain.document.model.style.FrameStyle
import com.tosin.docprocessor.domain.pagination.ImageFrameLayoutPolicy
import com.tosin.docprocessor.domain.pagination.ImageLayoutConfig
import com.tosin.docprocessor.ui.theme.LocalAppIsDarkTheme
import kotlin.math.roundToInt

/**
 * Convenience overload for callers that hold a source URI. Requests decoding
 * through [DocumentImageLoader] (bounded, cached), applies authored crop, and
 * delegates layout to [DocumentImage].
 *
 * [loader] is optional until DI is wired; callers can pass a singleton loader
 * later without changing this signature. Decode diagnostics are returned to
 * [onDiagnostic] so they can be forwarded to the editor's WF-U2 collector.
 */
@Composable
fun ImageWidget(
    sourceUri: String,
    caption: String?,
    altText: String?,
    modifier: Modifier = Modifier,
    frameStyle: FrameStyle? = null,
    onClick: (() -> Unit)? = null,
    onResize: ((widthPoints: Double, heightPoints: Double) -> Unit)? = null,
    loader: DocumentImageLoader? = null,
    onDiagnostic: ((ParseDiagnostic) -> Unit)? = null
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val fallbackLoader = remember(context) { DocumentImageLoaders.forContext(context) }
    val imageLoader = loader ?: fallbackLoader
    val currentOnDiagnostic by rememberUpdatedState(onDiagnostic)

    val cropLeft = frameStyle?.cropLeft ?: 0.0
    val cropTop = frameStyle?.cropTop ?: 0.0
    val cropRight = frameStyle?.cropRight ?: 0.0
    val cropBottom = frameStyle?.cropBottom ?: 0.0
    val targetWidth = frameStyle?.widthPoints?.takeIf { it > 0 }?.let { (it * density.density).roundToInt() } ?: 0
    val targetHeight = frameStyle?.heightPoints?.takeIf { it > 0 }?.let { (it * density.density).roundToInt() } ?: 0

    val imageBitmap by produceState<ImageBitmap?>(
        initialValue = null,
        sourceUri,
        imageLoader,
        targetWidth,
        targetHeight,
        cropLeft,
        cropTop,
        cropRight,
        cropBottom
    ) {
        val result = imageLoader.load(sourceUri, targetWidth, targetHeight)
        result.diagnostic?.let { currentOnDiagnostic?.invoke(it) }
        value = result.bitmap
            ?.let { cropBitmap(it, frameStyle) }
            ?.asImageBitmap()
    }

    imageBitmap?.let {
        DocumentImage(
            imageBitmap = it,
            caption = caption,
            altText = altText,
            modifier = modifier,
            frameStyle = frameStyle,
            onClick = onClick,
            onResize = onResize
        )
    } ?: ImageUnavailable(caption = caption, altText = altText, modifier = modifier)
}

private fun cropBitmap(source: Bitmap, frame: FrameStyle?): Bitmap {
    if (frame == null) return source
    val left = (frame.cropLeft ?: 0.0).coerceIn(0.0, 0.95)
    val top = (frame.cropTop ?: 0.0).coerceIn(0.0, 0.95)
    val right = (frame.cropRight ?: 0.0).coerceIn(0.0, 0.95)
    val bottom = (frame.cropBottom ?: 0.0).coerceIn(0.0, 0.95)
    if (left + right >= 1.0 || top + bottom >= 1.0) return source
    val x = (source.width * left).roundToInt()
    val y = (source.height * top).roundToInt()
    val width = (source.width * (1.0 - left - right)).roundToInt().coerceAtLeast(1)
    val height = (source.height * (1.0 - top - bottom)).roundToInt().coerceAtLeast(1)
    if (x == 0 && y == 0 && width == source.width && height == source.height) return source
    return runCatching {
        Bitmap.createBitmap(source, x, y, width.coerceAtMost(source.width - x), height.coerceAtMost(source.height - y))
    }.getOrDefault(source)
}

/**
 * Aspect-ratio-correct, undistorted image view.
 *
 * The display size is computed by [ImageFrameLayoutPolicy] from the intrinsic
 * bitmap pixels and the available width, so the image is never upscaled,
 * never stretched and never taller than the configured height cap.
 */
@Composable
fun DocumentImage(
    imageBitmap: ImageBitmap,
    caption: String?,
    altText: String?,
    modifier: Modifier = Modifier,
    config: ImageLayoutConfig = ImageLayoutConfig.Default,
    frameStyle: FrameStyle? = null,
    onClick: (() -> Unit)? = null,
    onResize: ((widthPoints: Double, heightPoints: Double) -> Unit)? = null
) {
    val density = LocalDensity.current
    val tokens = if (LocalAppIsDarkTheme.current) DocumentColorTokens.Dark
    else DocumentColorTokens.Light
    val border = frameStyle?.border
    val pictureModifier = Modifier
        .graphicsLayer {
            rotationZ = frameStyle?.rotationDegrees?.toFloat() ?: 0f
            scaleX = if (frameStyle?.flipHorizontal == true) -1f else 1f
            scaleY = if (frameStyle?.flipVertical == true) -1f else 1f
        }
        .then(
            if (border != null) {
                Modifier.drawBehind {
                    drawRect(
                        color = parseComposeColor(border.color) ?: Color(tokens.secondaryText),
                        style = Stroke(width = with(density) { border.widthPoints.dp.toPx() })
                    )
                }
            } else Modifier
        )

    val interactiveModifier = if (onClick != null) {
        modifier
            .clickable(onClick = onClick)
            .semantics(mergeDescendants = true) {
                contentDescription = altText ?: "Picture"
            }
    } else {
        modifier
    }
    Column(modifier = interactiveModifier.fillMaxWidth()) {
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val availableWidthPx = with(density) { maxWidth.toPx() }
            val maxHeightPx = with(density) { (maxHeight * config.maxHeightFraction).toPx() }
            val displaySize = remember(imageBitmap, maxWidth, maxHeight, density, config, frameStyle) {
                ImageFrameLayoutPolicy.scale(
                    intrinsicWidth = imageBitmap.width.toFloat(),
                    intrinsicHeight = imageBitmap.height.toFloat(),
                    availableWidth = availableWidthPx,
                    maxHeight = maxHeightPx,
                    frameStyle = frameStyle
                )
            }
            val imageWidth = with(density) { displaySize.displayWidth.toDp() }
            val imageHeight = with(density) { displaySize.displayHeight.toDp() }

            Box(
                modifier = Modifier.fillMaxWidth(),
                contentAlignment = Alignment.Center
            ) {
                Image(
                    bitmap = imageBitmap,
                    contentDescription = altText,
                    modifier = pictureModifier
                        .testTag("document-image")
                        .width(imageWidth)
                        .height(imageHeight),
                    contentScale = ContentScale.FillBounds
                )

                if (onResize != null) {
                    val startWidth: Double = frameStyle?.widthPoints
                        ?: (displaySize.displayWidth / density.density).toDouble()
                    val startHeight: Double = frameStyle?.heightPoints
                        ?: (displaySize.displayHeight / density.density).toDouble()
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .offset(x = 6.dp, y = 6.dp)
                            .size(18.dp)
                            .background(MaterialTheme.colorScheme.primary, CircleShape)
                            .pointerInput(startWidth, startHeight) {
                                detectDragGestures { change, dragAmount ->
                                    change.consume()
                                    val pxPerPoint = density.density
                                    onResize(
                                        (startWidth + dragAmount.x / pxPerPoint).coerceAtLeast(12.0),
                                        (startHeight + dragAmount.y / pxPerPoint).coerceAtLeast(12.0)
                                    )
                                }
                            }
                    )
                }
            }
        }

        caption?.takeIf { it.isNotBlank() }?.let {
            Text(
                text = it,
                style = MaterialTheme.typography.labelMedium,
                color = Color(tokens.secondaryText),
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = (config.captionSpacingPt * 4f / 3f).dp)
            )
        }
    }
}

private fun parseComposeColor(value: String?): Color? {
    val raw = value?.trim()?.takeIf { it.isNotEmpty() } ?: return null
    return runCatching {
        val normalized = if (raw.startsWith("#") || raw.startsWith("rgb", ignoreCase = true)) {
            raw
        } else {
            "#$raw"
        }
        Color(android.graphics.Color.parseColor(normalized))
    }.getOrNull()
}

@Composable
private fun ImageUnavailable(
    caption: String?,
    altText: String?,
    modifier: Modifier = Modifier
) {
    val tokens = if (LocalAppIsDarkTheme.current) DocumentColorTokens.Dark
    else DocumentColorTokens.Light
    Text(
        text = caption ?: altText ?: "Image unavailable",
        style = MaterialTheme.typography.bodyMedium,
        color = Color(tokens.secondaryText),
        modifier = modifier.padding(vertical = 8.dp)
    )
}
