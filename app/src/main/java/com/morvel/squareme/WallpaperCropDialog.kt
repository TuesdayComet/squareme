package com.morvel.squareme

import android.graphics.Bitmap
import android.net.Uri
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlin.math.min
import kotlin.math.roundToInt

/** Keeps crop centers within valid bounds when floating-point rounding affects a narrow range. */
private fun safeCropCenter(value: Float, halfExtent: Float): Float {
    val lower = halfExtent.coerceIn(0f, 0.5f)
    val upper = 1f - lower
    return if (lower <= upper) value.coerceIn(lower, upper) else 0.5f
}

/** Lets the user position a wallpaper crop before saving it. */
@Composable
internal fun WallpaperCropDialog(
    uri: Uri,
    onDismiss: () -> Unit,
    panoramic: Boolean = true,
    onConfirm: (left: Float, top: Float, right: Float, bottom: Float) -> Unit
) {
    val context = LocalContext.current
    var bitmap by remember(uri) { mutableStateOf<Bitmap?>(null) }
    var loadFailed by remember(uri) { mutableStateOf(false) }
    var centerX by remember(uri) { mutableFloatStateOf(0.5f) }
    var centerY by remember(uri) { mutableFloatStateOf(0.5f) }
    val metrics = context.resources.displayMetrics
    // Metro Modern uses a two-screen panorama; Liquid Glass keeps one fixed image per screen.
    val screenAspect = metrics.widthPixels.toFloat() / metrics.heightPixels.toFloat()
    val cropAspect = ((if (panoramic) 2f else 1f) * screenAspect).coerceIn(0.5f, 3f)

    LaunchedEffect(uri) {
        bitmap = LauncherPhoto.preview(context, uri)
        if (bitmap == null) loadFailed = true
    }
    // Recycling the bitmap before BitmapPainter finishes drawing can crash Compose
    // when the image is drawn again. Drop the reference and let Android/GC manage memory.

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Color(0xFF202020),
        title = { Text(androidx.compose.ui.res.stringResource(R.string.panorama_crop_title), color = Color.White) },
        text = {
            Column {
                Text(androidx.compose.ui.res.stringResource(R.string.panorama_crop_instructions), color = Color.LightGray)
                Spacer(Modifier.height(14.dp))
                val image = bitmap
                if (image != null) {
                    BoxWithConstraints(
                        Modifier.fillMaxWidth().height(360.dp).clip(RoundedCornerShape(6.dp)).background(Color.Black),
                        contentAlignment = Alignment.Center
                    ) {
                        val iw = image.width.toFloat()
                        val ih = image.height.toFloat()
                        val boxW = constraints.maxWidth.toFloat()
                        val boxH = constraints.maxHeight.toFloat()
                        val imageScale = min(boxW / iw, boxH / ih)
                        val displayW = iw * imageScale
                        val displayH = ih * imageScale
                        val frameW = min(displayW, displayH * cropAspect)
                        val frameH = frameW / cropAspect
                        val minCx = (frameW / 2f) / displayW
                        val minCy = (frameH / 2f) / displayH
                        val cx = safeCropCenter(centerX, minCx)
                        val cy = safeCropCenter(centerY, minCy)
                        LaunchedEffect(minCx, minCy) {
                            centerX = cx
                            centerY = cy
                        }
                        val density = context.resources.displayMetrics.density
                        Box(Modifier.offset(
                            x = (((constraints.maxWidth - displayW) / 2f) / density).dp,
                            y = (((constraints.maxHeight - displayH) / 2f) / density).dp
                        ).size((displayW / density).dp, (displayH / density).dp)) {
                            Image(image.asImageBitmap(), contentDescription = androidx.compose.ui.res.stringResource(R.string.wallpaper_preview), modifier = Modifier.fillMaxSize(), contentScale = ContentScale.FillBounds)
                            androidx.compose.foundation.Canvas(
                                Modifier.fillMaxSize().pointerInput(displayW, displayH, frameW, frameH) {
                                    detectDragGestures { change, drag ->
                                        change.consume()
                                        centerX = safeCropCenter(centerX + drag.x / displayW, minCx)
                                        centerY = safeCropCenter(centerY + drag.y / displayH, minCy)
                                    }
                                }
                            ) {
                                val l = cx * size.width - frameW / 2f
                                val t = cy * size.height - frameH / 2f
                                val r = l + frameW
                                val b = t + frameH
                                val shade = Color.Black.copy(alpha = 0.58f)
                                drawRect(shade, topLeft = Offset.Zero, size = androidx.compose.ui.geometry.Size(size.width, t))
                                drawRect(shade, topLeft = Offset(0f, b), size = androidx.compose.ui.geometry.Size(size.width, size.height - b))
                                drawRect(shade, topLeft = Offset(0f, t), size = androidx.compose.ui.geometry.Size(l, frameH))
                                drawRect(shade, topLeft = Offset(r, t), size = androidx.compose.ui.geometry.Size(size.width - r, frameH))
                                drawRect(Color.White, topLeft = Offset(l, t), size = androidx.compose.ui.geometry.Size(frameW, frameH), style = Stroke(width = 2.dp.toPx()))
                                val thirdX1 = l + frameW / 3f
                                val thirdX2 = l + frameW * 2f / 3f
                                val thirdY1 = t + frameH / 3f
                                val thirdY2 = t + frameH * 2f / 3f
                                drawLine(Color.White.copy(alpha = 0.55f), Offset(thirdX1, t), Offset(thirdX1, b), 1.dp.toPx())
                                drawLine(Color.White.copy(alpha = 0.55f), Offset(thirdX2, t), Offset(thirdX2, b), 1.dp.toPx())
                                drawLine(Color.White.copy(alpha = 0.55f), Offset(l, thirdY1), Offset(r, thirdY1), 1.dp.toPx())
                                drawLine(Color.White.copy(alpha = 0.55f), Offset(l, thirdY2), Offset(r, thirdY2), 1.dp.toPx())
                            }
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    Text(androidx.compose.ui.res.stringResource(R.string.panorama_crop_saved), color = Color.Gray)
                } else if (loadFailed) {
                    Text(androidx.compose.ui.res.stringResource(R.string.photo_open_failed), color = Color.White)
                } else {
                    Text(androidx.compose.ui.res.stringResource(R.string.photo_loading), color = Color.White)
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val image = bitmap ?: return@TextButton
                val iw = image.width.toFloat()
                val ih = image.height.toFloat()
                val frameW = min(iw, ih * cropAspect)
                val frameH = frameW / cropAspect
                val minCx = frameW / (2f * iw)
                val minCy = frameH / (2f * ih)
                val cx = safeCropCenter(centerX, minCx)
                val cy = safeCropCenter(centerY, minCy)
                onConfirm(cx - minCx, cy - minCy, cx + minCx, cy + minCy)
            }, enabled = bitmap != null) { Text(androidx.compose.ui.res.stringResource(R.string.use)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(androidx.compose.ui.res.stringResource(R.string.cancel)) } }
    )
}
