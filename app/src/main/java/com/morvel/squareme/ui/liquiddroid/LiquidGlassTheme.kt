package com.morvel.squareme.ui.liquiddroid

import androidx.compose.foundation.background
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Shape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import com.morvel.squareme.LocalAppearance

import android.graphics.Bitmap
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import kotlin.math.max
import kotlin.math.roundToInt

/** Duvar kağıdının bir kez bulanıklaştırılmış hali; tüm cam kutular bunu paylaşır. */
private class Backdrop(val blurred: ImageBitmap?) {
    var size by mutableStateOf(IntSize.Zero)
    val pixels by lazy { blurred?.toPixelMap() }
}

private val LocalLiquidGlassBackdrop = compositionLocalOf<Backdrop?> { null }

/**
 * Returns a function that reads the blurred wallpaper color shown behind a point on screen,
 * or null outside a Liquid Glass screen.
 */
@Composable
internal fun rememberBackdropSampler(): ((Offset) -> Color?)? {
    val backdrop = LocalLiquidGlassBackdrop.current ?: return null
    return remember(backdrop) {
        { point: Offset ->
            val pixels = backdrop.pixels
            val screen = backdrop.size
            if (pixels == null || screen.width <= 0 || point == Offset.Unspecified) null else {
                // Same center-crop mapping that liquidGlassSurface uses to draw the wallpaper.
                val scale = max(screen.width.toFloat() / pixels.width, screen.height.toFloat() / pixels.height)
                val x = ((point.x - (screen.width - pixels.width * scale) / 2f) / scale).toInt().coerceIn(0, pixels.width - 1)
                val y = ((point.y - (screen.height - pixels.height * scale) / 2f) / scale).toInt().coerceIn(0, pixels.height - 1)
                val color = pixels[x, y]
                // Coarse steps avoid recomposing for tiny differences while a tile moves.
                fun step(value: Float) = (value * 16f).roundToInt() / 16f
                Color(step(color.red), step(color.green), step(color.blue))
            }
        }
    }
}

private var cachedSource: ImageBitmap? = null
private var cachedBlur: ImageBitmap? = null

private fun blurredCopy(source: ImageBitmap): ImageBitmap {
    cachedBlur?.let { if (cachedSource === source) return it }
    val w = 120
    val h = (w * source.height / source.width).coerceAtLeast(1)
    val original = source.asAndroidBitmap().copy(Bitmap.Config.ARGB_8888, false)
    val small = Bitmap.createScaledBitmap(original, w, h, true)
    val pixels = IntArray(w * h)
    small.getPixels(pixels, 0, w, 0, 0, w, h)
    val temp = IntArray(w * h)
    repeat(3) {
        boxBlur(pixels, temp, w, h, horizontal = true)
        boxBlur(temp, pixels, w, h, horizontal = false)
    }
    val result = Bitmap.createBitmap(pixels, w, h, Bitmap.Config.ARGB_8888).asImageBitmap()
    cachedSource = source
    cachedBlur = result
    return result
}

private fun boxBlur(src: IntArray, dst: IntArray, w: Int, h: Int, horizontal: Boolean, radius: Int = 3) {
    for (y in 0 until h) for (x in 0 until w) {
        var r = 0; var g = 0; var b = 0
        for (i in -radius..radius) {
            val c = if (horizontal) src[y * w + (x + i).coerceIn(0, w - 1)]
                    else src[(y + i).coerceIn(0, h - 1) * w + x]
            r += (c shr 16) and 255; g += (c shr 8) and 255; b += c and 255
        }
        val n = radius * 2 + 1
        dst[y * w + x] = (255 shl 24) or ((r / n) shl 16) or ((g / n) shl 8) or (b / n)
    }
}

@Composable
internal fun LiquidGlassScreen(drawWallpaper: Boolean = true, content: @Composable BoxScope.() -> Unit) {
    val appearance = LocalAppearance.current
    // Modern also publishes the same wallpaper sampler so tile icons can adapt
    // to the actual wallpaper + translucent tile surface, just like Liquid Glass.
    if (!appearance.isLiquidGlass && !appearance.isModern) {
        Box(Modifier.fillMaxSize(), content = content)
        return
    }

    val wallpaper = appearance.photo
    val backdrop = remember(wallpaper) { Backdrop(wallpaper?.let(::blurredCopy)) }
    val palette = listOf(Color(0xFFF8DDEB), Color(0xFFDDEBFF), Color(0xFFD9F5EA))
    Box(Modifier.fillMaxSize().onGloballyPositioned {
        backdrop.size = it.size
    }) {
        // The Modern wallpaper is drawn by the launcher backdrop. Liquid Glass
        // draws its wallpaper here only when requested.
        if (appearance.isLiquidGlass && drawWallpaper) {
            if (wallpaper != null) {
                Image(wallpaper, contentDescription = null, modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            } else {
                Box(Modifier.fillMaxSize().background(Brush.linearGradient(palette)))
            }
        }
        CompositionLocalProvider(LocalLiquidGlassBackdrop provides backdrop) {
            content()
        }
    }
}

/** Buzlu cam görünümü: canlı bulanıklık yok, hazır bulanık duvar kağıdından ilgili parça çizilir. */
@Composable
internal fun Modifier.liquidGlassSurface(
    shape: Shape,
    normalBrush: Brush,
    tint: Color,
    fallback: Color = Color(0xFFE7E9F3),
    blur: androidx.compose.ui.unit.Dp = 22.dp,
): Modifier {
    val appearance = LocalAppearance.current
    if (!appearance.isLiquidGlass) return this.clip(shape).background(normalBrush)

    val backdrop = LocalLiquidGlassBackdrop.current
    val opacity = (1f - appearance.liquidGlassTransparency).coerceIn(0f, 1f)
    val glassTint = tint.copy(alpha = tint.alpha * opacity)
    val position = remember { mutableStateOf(Offset.Zero) }

    return this
        .onGloballyPositioned { position.value = it.positionInWindow() }
        .clip(shape)
        .drawWithCache {
            val outline = shape.createOutline(size, layoutDirection, this)
            val shine = Brush.linearGradient(
                0f to Color.White.copy(alpha = .38f),
                .36f to Color.White.copy(alpha = .08f),
                .7f to Color.Black.copy(alpha = .055f),
                1f to Color.White.copy(alpha = .22f),
                end = Offset(size.width, size.height),
            )
            val border = Stroke(width = 1.dp.toPx())
            onDrawBehind {
                val image = backdrop?.blurred
                val screen = backdrop?.size ?: IntSize.Zero
                if (image != null && screen.width > 0) {
                    // Duvar kağıdı ekrana sabit: kutunun ekrandaki konumu kadar geri kaydır.
                    val offset = Offset(-position.value.x, -position.value.y)
                    val scale = max(screen.width.toFloat() / image.width, screen.height.toFloat() / image.height)
                    val w = (image.width * scale).roundToInt()
                    val h = (image.height * scale).roundToInt()
                    drawImage(
                        image,
                        dstOffset = IntOffset(
                            (offset.x + (screen.width - w) / 2f).roundToInt(),
                            (offset.y + (screen.height - h) / 2f).roundToInt()
                        ),
                        dstSize = IntSize(w, h)
                    )
                } else {
                    drawRect(fallback)
                }
                drawRect(glassTint)
                drawOutline(outline, brush = shine, style = border)
            }
        }
}
