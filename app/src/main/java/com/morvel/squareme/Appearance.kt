package com.morvel.squareme

import android.content.Context
import android.content.SharedPreferences
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.Uri
import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import com.morvel.squareme.ui.liquiddroid.rememberBackdropSampler
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.max
import kotlin.math.roundToInt

internal const val DEFAULT_TILE_TRANSPARENCY = 0.30f
internal const val MAX_TILE_TRANSPARENCY = 0.90f
internal const val DEFAULT_LIQUID_GLASS_TRANSPARENCY = 0.38f
internal const val MAX_LIQUID_GLASS_TRANSPARENCY = 0.95f
internal val overlayColorOptions = listOf(
    Color(0xFF000000), Color(0xFF102A56), Color(0xFF482070),
    Color(0xFF075B52), Color(0xFF7A2632), Color(0xFF7A4A08), Color(0xFFFFFFFF)
)

internal enum class UiMode { Classic, Modern, LiquidGlass }

internal data class BuiltInWallpaper(val key: String, val titleRes: Int, val assetName: String)

internal val builtInWallpapers = listOf(
    BuiltInWallpaper("ocean_blue", R.string.wallpaper_ocean_blue, "Ocean_Blue.webp"),
    BuiltInWallpaper("emerald_forest", R.string.wallpaper_emerald_forest, "Emerald_Forest.webp"),
    BuiltInWallpaper("cosmic_violet", R.string.wallpaper_cosmic_violet, "Cosmic_Violet.webp"),
    BuiltInWallpaper("sunset_glow", R.string.wallpaper_sunset_glow, "Sunset_Glow.webp"),
    BuiltInWallpaper("sakura_dream", R.string.wallpaper_sakura_dream, "Sakura_Dream.webp"),

    BuiltInWallpaper("pastel_sakura", R.string.wallpaper_pastel_sakura, "Pastel_Sakura.webp"),
    BuiltInWallpaper("mint_breeze", R.string.wallpaper_mint_breeze, "Mint_Breeze.webp"),
    BuiltInWallpaper("peach_cloud", R.string.wallpaper_peach_cloud, "Peach_Cloud.webp"),
    BuiltInWallpaper("lavender_mist", R.string.wallpaper_lavender_mist, "Lavender_Mist.webp"),
    BuiltInWallpaper("sky_pearl", R.string.wallpaper_sky_pearl, "Sky_Pearl.webp"),

    BuiltInWallpaper("manzara_cayir", R.string.wallpaper_manzara_cayir, "Manzara_Cayir.webp"),
    BuiltInWallpaper("manzara_gece", R.string.wallpaper_manzara_gece, "Manzara_Gece.webp"),
    BuiltInWallpaper("manzara_gol", R.string.wallpaper_manzara_gol, "Manzara_Gol.webp"),
    BuiltInWallpaper("manzara_gunbatimi", R.string.wallpaper_manzara_gunbatimi, "Manzara_Gunbatimi.webp"),
    BuiltInWallpaper("manzara_sakura", R.string.wallpaper_manzara_sakura, "Manzara_Sakura.webp"),
    BuiltInWallpaper("aurora_midnight", R.string.wallpaper_aurora_midnight, "Aurora_Midnight.webp"),
    BuiltInWallpaper("cherry_night_moon", R.string.wallpaper_cherry_night_moon, "Cherry_Night_Moon.webp"),
    BuiltInWallpaper("crimson_nebula", R.string.wallpaper_crimson_nebula, "Crimson_Nebula.webp"),
    BuiltInWallpaper("golden_valley", R.string.wallpaper_golden_valley, "Golden_Valley.webp"),
    BuiltInWallpaper("misty_waterfall", R.string.wallpaper_misty_waterfall, "Misty_Waterfall.webp"),
    BuiltInWallpaper("vertical_metropolis", R.string.wallpaper_vertical_metropolis, "Vertical_Metropolis.webp"),
    BuiltInWallpaper("concrete_geometry", R.string.wallpaper_concrete_geometry, "Concrete_Geometry.webp"),
    BuiltInWallpaper("liquid_chrome", R.string.wallpaper_liquid_chrome, "Liquid_Chrome.webp"),
    BuiltInWallpaper("bioluminescence", R.string.wallpaper_bioluminescence, "Bioluminescence.webp"),
    BuiltInWallpaper("geometric_sculpture", R.string.wallpaper_geometric_sculpture, "Geometric_Sculpture.webp"),
    BuiltInWallpaper("clockwork_citadel", R.string.wallpaper_clockwork_citadel, "Clockwork_Citadel.webp"),
    BuiltInWallpaper("floating_isles", R.string.wallpaper_floating_isles, "Floating_Isles.webp"),
    BuiltInWallpaper("sandstone_ruins", R.string.wallpaper_sandstone_ruins, "Sandstone_Ruins.webp"),
    BuiltInWallpaper("glacial_aurora", R.string.wallpaper_glacial_aurora, "Glacial_Aurora.webp"),
    BuiltInWallpaper("enchanted_falls", R.string.wallpaper_enchanted_falls, "Enchanted_Falls.webp"),
    BuiltInWallpaper("astral_peaks", R.string.wallpaper_astral_peaks, "Astral_Peaks.webp"),
    BuiltInWallpaper("amber_horizon", R.string.wallpaper_amber_horizon, "Amber_Horizon.webp")
)

internal fun readMode(prefs: SharedPreferences): UiMode {
    val saved = prefs.getString("ui_mode", null)
    return when (saved) {
        "modern", "win10" -> UiMode.Modern
        "liquid_glass" -> if (Build.VERSION.SDK_INT >= 35) UiMode.LiquidGlass else UiMode.Classic
        else -> UiMode.Classic
    }
}

/** Stores the interface mode, tile transparency, and the Modern-mode wallpaper. */
internal class AppearanceState(private val prefs: SharedPreferences) {
    var mode by mutableStateOf(readMode(prefs))
        private set
    /** 0 = fully opaque, 0.3 = 30% transparent. Applied only in Modern mode. */
    var tileTransparency by mutableStateOf(prefs.getFloat("tile_transparency", DEFAULT_TILE_TRANSPARENCY).coerceIn(0f, MAX_TILE_TRANSPARENCY))
        private set
    /** Independent tile transparency for the Liquid Glass theme. */
    var liquidGlassTransparency by mutableStateOf(
        prefs.getFloat("liquid_glass_tile_transparency", DEFAULT_LIQUID_GLASS_TRANSPARENCY).coerceIn(0f, MAX_LIQUID_GLASS_TRANSPARENCY)
    )
        private set
    /** Loaded only in Modern mode; always null in Classic mode. */
    var photo by mutableStateOf<ImageBitmap?>(null)
    var photoVersion by mutableStateOf(0)
        private set
    var wallpaperKey by mutableStateOf(
        prefs.getString("builtin_wallpaper_key", "ocean_blue") ?: "ocean_blue"
    )
        private set
    var liquidGlassWallpaperKey by mutableStateOf(
        prefs.getString("liquid_glass_wallpaper_key", "sakura_dream") ?: "sakura_dream"
    )
        private set
    var overlayColor by mutableStateOf(Color(prefs.getInt("modern_overlay_color", Color(0xFF000000).toArgb())))
        private set
    var overlayOpacity by mutableStateOf(prefs.getFloat("modern_overlay_opacity", 0f).coerceIn(0f, 0.85f))
        private set

    val isModern: Boolean get() = mode == UiMode.Modern
    val isLiquidGlass: Boolean get() = mode == UiMode.LiquidGlass
    val activeWallpaperKey: String get() = if (isLiquidGlass) liquidGlassWallpaperKey else wallpaperKey

    fun changeMode(newMode: UiMode) {
        val safeMode = if (newMode == UiMode.LiquidGlass && Build.VERSION.SDK_INT < 35) UiMode.Classic else newMode
        mode = safeMode
        prefs.edit().putString("ui_mode", when (safeMode) { UiMode.Modern -> "modern"; UiMode.LiquidGlass -> "liquid_glass"; UiMode.Classic -> "classic" }).apply()
    }

    fun setTileTransparency(value: Float, persist: Boolean) {
        val rounded = ((value.coerceIn(0f, MAX_TILE_TRANSPARENCY)) * 20f).roundToInt() / 20f
        tileTransparency = rounded
        if (persist) prefs.edit().putFloat("tile_transparency", rounded).apply()
    }

    fun setLiquidGlassTransparency(value: Float, persist: Boolean) {
        val rounded = ((value.coerceIn(0f, MAX_LIQUID_GLASS_TRANSPARENCY)) * 20f).roundToInt() / 20f
        liquidGlassTransparency = rounded
        if (persist) prefs.edit().putFloat("liquid_glass_tile_transparency", rounded).apply()
    }

    fun reloadPhoto() { photoVersion += 1 }

    fun selectBuiltInWallpaper(key: String) {
        if (builtInWallpapers.none { it.key == key }) return
        wallpaperKey = key
        prefs.edit().putString("builtin_wallpaper_key", key).apply()
        reloadPhoto()
    }

    fun selectLiquidGlassWallpaper(key: String) {
        if (builtInWallpapers.none { it.key == key }) return
        liquidGlassWallpaperKey = key
        prefs.edit().putString("liquid_glass_wallpaper_key", key).apply()
        reloadPhoto()
    }

    fun updateOverlayColor(color: Color) {
        overlayColor = color
        prefs.edit().putInt("modern_overlay_color", color.toArgb()).apply()
    }

    fun setOverlayOpacity(value: Float, persist: Boolean) {
        overlayOpacity = value.coerceIn(0f, 0.85f)
        if (persist) prefs.edit().putFloat("modern_overlay_opacity", overlayOpacity).apply()
    }
}

internal val LocalAppearance = staticCompositionLocalOf<AppearanceState> { error("AppearanceState was not provided") }

/**
 * Foreground color for Liquid Glass home content. The wallpaper is sampled
 * sparsely so the launcher can choose a readable foreground without a costly
 * full-resolution scan.
 */
internal val LocalLauncherForegroundColor = staticCompositionLocalOf { Color.White }

private var foregroundCache: Pair<ImageBitmap, Color>? = null

internal fun liquidGlassForegroundColor(photo: ImageBitmap?): Color {
    // Fotoğrafın tüm piksellerini okumak pahalı; her fotoğraf için yalnızca bir kez hesapla.
    foregroundCache?.let { if (it.first === photo) return it.second }
    val color = computeForegroundColor(photo)
    if (photo != null) foregroundCache = photo to color
    return color
}

private fun computeForegroundColor(photo: ImageBitmap?): Color {
    if (photo == null || photo.width <= 0 || photo.height <= 0) return Color(0xFF263A35)
    val pixels = photo.toPixelMap()
    var luminanceTotal = 0.0
    var samples = 0
    val xSteps = 12
    val ySteps = 12
    for (yi in 0 until ySteps) {
        val y = ((yi + 0.5f) * photo.height / ySteps).toInt().coerceIn(0, photo.height - 1)
        for (xi in 0 until xSteps) {
            val x = ((xi + 0.5f) * photo.width / xSteps).toInt().coerceIn(0, photo.width - 1)
            val c = pixels[x, y]
            val r = c.red
            val g = c.green
            val b = c.blue
            luminanceTotal += 0.2126 * r + 0.7152 * g + 0.0722 * b
            samples++
        }
    }
    val average = if (samples == 0) 1.0 else luminanceTotal / samples
    return if (average > 0.53) Color(0xFF263A35) else Color(0xFFF7F5F1)
}

@Composable
internal fun launcherForegroundColor(): Color {
    val appearance = LocalAppearance.current
    return if (appearance.isLiquidGlass) liquidGlassForegroundColor(appearance.photo) else Color.White
}

/**
 * Builds a hue-preserving icon tint from the selected tile palette.
 * Light tile colors produce a darker shade of the same hue; dark tile colors
 * produce a lighter shade. Transparent palettes fall back to the wallpaper-aware
 * launcher foreground color.
 */
private fun relativeLuminance(color: Color): Float {
    fun linear(channel: Float): Float = if (channel <= 0.04045f) channel / 12.92f
        else Math.pow(((channel + 0.055f) / 1.055f).toDouble(), 2.4).toFloat()
    return 0.2126f * linear(color.red) + 0.7152f * linear(color.green) + 0.0722f * linear(color.blue)
}

private data class IconHsl(val hue: Float, val saturation: Float, val lightness: Float)

private fun toIconHsl(color: Color): IconHsl {
    val red = color.red
    val green = color.green
    val blue = color.blue
    val maximum = maxOf(red, green, blue)
    val minimum = minOf(red, green, blue)
    val delta = maximum - minimum
    val lightness = (maximum + minimum) / 2f
    if (delta <= 0.00001f) return IconHsl(0f, 0f, lightness)

    val saturation = delta / (1f - kotlin.math.abs(2f * lightness - 1f)).coerceAtLeast(0.00001f)
    val hue = when (maximum) {
        red -> ((green - blue) / delta) % 6f
        green -> (blue - red) / delta + 2f
        else -> (red - green) / delta + 4f
    }.let { (it / 6f + 1f) % 1f }
    return IconHsl(hue, saturation, lightness)
}

private fun fromIconHsl(hue: Float, saturation: Float, lightness: Float): Color {
    val c = (1f - kotlin.math.abs(2f * lightness - 1f)) * saturation
    val hueSector = hue * 6f
    val x = c * (1f - kotlin.math.abs(hueSector % 2f - 1f))
    val (red, green, blue) = when {
        hueSector < 1f -> Triple(c, x, 0f)
        hueSector < 2f -> Triple(x, c, 0f)
        hueSector < 3f -> Triple(0f, c, x)
        hueSector < 4f -> Triple(0f, x, c)
        hueSector < 5f -> Triple(x, 0f, c)
        else -> Triple(c, 0f, x)
    }
    val m = lightness - c / 2f
    return Color(red + m, green + m, blue + m, 1f)
}

private fun iconContrastRatio(first: Color, second: Color): Float {
    val a = relativeLuminance(first)
    val b = relativeLuminance(second)
    return (maxOf(a, b) + 0.05f) / (minOf(a, b) + 0.05f)
}

/**
 * [surface] is the color actually visible behind the icon. When null, the tile is treated
 * as opaque and contrast is measured against the palette itself.
 */
private fun paletteIconColor(tileBackground: TileBackgroundOption, transparentFallback: Color, surface: Color? = null): Color {
    val visibleColors = tileBackground.colors.filter { it.alpha > 0.02f }
    if (visibleColors.isEmpty()) {
        if (surface == null) return transparentFallback
        val dark = Color(0xFF263A35)
        val light = Color(0xFFF7F5F1)
        return if (iconContrastRatio(dark, surface) >= iconContrastRatio(light, surface)) dark else light
    }
    val surfaces = surface?.let { listOf(it) } ?: visibleColors

    // The midpoint gives gradients a stable representative hue and brightness.
    val background = Color(
        red = visibleColors.map { it.red }.average().toFloat(),
        green = visibleColors.map { it.green }.average().toFloat(),
        blue = visibleColors.map { it.blue }.average().toFloat(),
        alpha = 1f
    )
    // Choose the light/dark direction that performs best across every stop in a gradient.
    fun worstContrast(icon: Color): Float = surfaces.minOf { iconContrastRatio(icon, it) }
    val blackContrast = worstContrast(Color.Black)
    val whiteContrast = worstContrast(Color.White)
    val targetLightness = blackContrast >= whiteContrast
    val targetContrast = minOf(4.5f, maxOf(blackContrast, whiteContrast))
    val sourceHsl = toIconHsl(background)
    // Strengthen already-coloured palettes so pastel greens become recognizably
    // dark green rather than gray. Neutral palettes remain neutral.
    val iconSaturation = if (sourceHsl.saturation >= 0.08f) maxOf(sourceHsl.saturation, 0.62f) else 0f

    fun candidateAt(lightness: Float): Color =
        fromIconHsl(sourceHsl.hue, iconSaturation, lightness.coerceIn(0f, 1f))

    // Find the lightest dark-tint or darkest light-tint that reaches the best
    // available contrast across every gradient stop.
    var low = if (targetLightness) 0f else sourceHsl.lightness
    var high = if (targetLightness) sourceHsl.lightness else 1f
    repeat(24) {
        val middle = (low + high) / 2f
        if (worstContrast(candidateAt(middle)) >= targetContrast) {
            if (targetLightness) low = middle else high = middle
        } else {
            if (targetLightness) high = middle else low = middle
        }
    }
    return candidateAt(if (targetLightness) low else high)
}

@Composable
internal fun tileIconTint(tileBackground: TileBackgroundOption): Color {
    val fallback = launcherForegroundColor()
    return remember(tileBackground, fallback) {
        paletteIconColor(tileBackground, fallback)
    }
}


/**
 * Icon color for a home tile. On Liquid Glass tiles the icon keeps the palette hue, but its
 * lightness follows what is really behind it: the wallpaper mixed with the see-through tint.
 * Apply the returned modifier to the element that holds the icon.
 */
@Composable
internal fun glassIconTint(tileBackground: TileBackgroundOption): Pair<Modifier, Color> {
    val appearance = LocalAppearance.current
    val solidTint = tileIconTint(tileBackground)
    val sampler = rememberBackdropSampler()
    val center = remember { mutableStateOf(Offset.Unspecified) }
    val wallpaperColor by remember(sampler) { derivedStateOf { sampler?.invoke(center.value) } }
    // Classic tiles are opaque, so their selected palette is enough.
    // Modern and Liquid Glass tiles are translucent: sample the wallpaper
    // underneath each tile and calculate contrast against the composited surface.
    if (!appearance.isModern && !appearance.isLiquidGlass) return Modifier to solidTint

    val tileOpacity = if (appearance.isLiquidGlass) {
        (1f - appearance.liquidGlassTransparency).coerceIn(0f, 1f)
    } else {
        (1f - appearance.tileTransparency).coerceIn(0f, 1f)
    }
    val color = remember(
        tileBackground,
        wallpaperColor,
        tileOpacity,
        solidTint,
        appearance.overlayColor,
        appearance.overlayOpacity,
        appearance.isModern
    ) {
        wallpaperColor?.let { wallpaper ->
            val tint = tileBackground.colors.firstOrNull() ?: Color.Transparent
            var surface = lerp(wallpaper, tint.copy(alpha = 1f), tint.alpha * tileOpacity)
            if (appearance.isModern && appearance.overlayOpacity > 0f) {
                surface = lerp(surface, appearance.overlayColor, appearance.overlayOpacity)
            }
            paletteIconColor(tileBackground, solidTint, surface)
        } ?: solidTint
    }
    val modifier = Modifier.onGloballyPositioned {
        center.value = it.positionInWindow() + Offset(it.size.width / 2f, it.size.height / 2f)
    }
    return modifier to color
}

private val modernDefaultBackdrop = Brush.verticalGradient(listOf(Color(0xFF0B1F44), Color(0xFF14509A), Color(0xFF1C8BD6)))

/**
 * Classic mode uses a solid black background.
 * Modern mode uses the selected photo (or the default blue gradient) with [dim] dimming.
 */
@Composable
internal fun Modifier.launcherBackdrop(
    dim: Float,
    parallax: () -> Float = { 0f },
    includeOverlay: Boolean = false,
    drawPhoto: Boolean = true,
    panoramic: Boolean = true
): Modifier {
    val appearance = LocalAppearance.current
    if (!appearance.isModern && !appearance.isLiquidGlass) return background(ink)
    val photo = appearance.photo
    return clipToBounds().drawBehind {
        if (photo != null && drawPhoto) {
            if (panoramic) {
                // Optional two-page panorama mode. Fixed-wallpaper launcher screens
                // use panoramic = false so the same crop stays centered while swiping.
                val progress = parallax().coerceIn(0f, 1f)
                val targetWidth = size.width * 2f
                val targetHeight = size.height
                val scale = max(targetWidth / photo.width, targetHeight / photo.height)
                val w = (photo.width * scale).roundToInt()
                val h = (photo.height * scale).roundToInt()
                val excess = (w - size.width).coerceAtLeast(0f)
                drawImage(
                    photo,
                    srcSize = IntSize(photo.width, photo.height),
                    dstOffset = IntOffset((-excess * progress).roundToInt(), ((size.height - h) / 2f).roundToInt()),
                    dstSize = IntSize(w, h),
                    filterQuality = FilterQuality.Medium
                )
            } else {
                val scale = max(size.width / photo.width, size.height / photo.height)
                val w = (photo.width * scale).roundToInt()
                val h = (photo.height * scale).roundToInt()
                drawImage(
                    photo,
                    srcSize = IntSize(photo.width, photo.height),
                    dstOffset = IntOffset(((size.width - w) / 2f).roundToInt(), ((size.height - h) / 2f).roundToInt()),
                    dstSize = IntSize(w, h),
                    filterQuality = FilterQuality.Medium
                )
            }
        } else if (photo == null && drawPhoto) {
            if (appearance.isLiquidGlass) {
                drawRect(Brush.linearGradient(listOf(Color(0xFFF8DDEB), Color(0xFFDDEBFF), Color(0xFFD9F5EA))))
            } else drawRect(modernDefaultBackdrop)
        }
        if (dim > 0f) drawRect(Color.Black.copy(alpha = dim))
        if (includeOverlay && appearance.overlayOpacity > 0f) {
            drawRect(appearance.overlayColor.copy(alpha = appearance.overlayOpacity))
        }
    }
}

@Composable
internal fun Modifier.modernOverlay(): Modifier {
    val appearance = LocalAppearance.current
    if (!appearance.isModern || appearance.overlayOpacity <= 0f) return this
    val color = appearance.overlayColor.copy(alpha = appearance.overlayOpacity)
    return drawBehind { drawRect(color) }
}

/** Stores the selected wallpaper in the app's private directory; no gallery permission is required. */
internal object LauncherPhoto {
    private const val FILE_NAME = "launcher_background.jpg"
    private const val MAX_EDGE = 2560

    private fun file(context: Context, fileName: String = FILE_NAME) = File(context.filesDir, fileName)

    /**
     * Returns a power-of-two sample size that keeps the decoded longest edge
     * at or below maxEdge. The previous loop could decode images up to almost
     * twice the intended size, which is expensive for high-resolution camera photos.
     */
    private fun calculateSampleSize(width: Int, height: Int, maxEdge: Int): Int {
        val longest = max(width, height)
        if (longest <= 0 || maxEdge <= 0) return 1
        var sample = 1
        while (longest / sample > maxEdge) {
            sample *= 2
        }
        return sample
    }

    suspend fun importFrom(context: Context, uri: Uri, fileName: String = FILE_NAME): Boolean = withContext(Dispatchers.IO) {
        runCatching {
            val resolver = context.contentResolver
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@runCatching false
            val sample = calculateSampleSize(bounds.outWidth, bounds.outHeight, MAX_EDGE)
            val options = BitmapFactory.Options().apply { inSampleSize = sample }
            val decoded = resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, options) } ?: return@runCatching false
            val rotated = rotateByExif(context, uri, decoded)
            val tmp = File(context.filesDir, "$fileName.tmp")
            tmp.outputStream().use { rotated.compress(Bitmap.CompressFormat.JPEG, 90, it) }
            if (rotated !== decoded) decoded.recycle()
            rotated.recycle()
            tmp.renameTo(file(context, fileName))
        }.getOrDefault(false)
    }

    suspend fun preview(context: Context, uri: Uri): Bitmap? = withContext(Dispatchers.IO) {
        runCatching {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@runCatching null
            val sample = calculateSampleSize(bounds.outWidth, bounds.outHeight, 1440)
            val decoded = context.contentResolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample })
            } ?: return@runCatching null
            val oriented = rotateByExif(context, uri, decoded)
            if (oriented !== decoded) decoded.recycle()
            oriented
        }.getOrNull()
    }

    suspend fun importCropped(context: Context, uri: Uri, left: Float, top: Float, right: Float, bottom: Float, fileName: String = FILE_NAME): Boolean = withContext(Dispatchers.IO) {
        runCatching {
            val resolver = context.contentResolver
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@runCatching false
            val sample = calculateSampleSize(bounds.outWidth, bounds.outHeight, MAX_EDGE)
            val decoded = resolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample })
            } ?: return@runCatching false
            val oriented = rotateByExif(context, uri, decoded)
            val l = (left.coerceIn(0f, 1f) * oriented.width).roundToInt().coerceIn(0, oriented.width - 1)
            val t = (top.coerceIn(0f, 1f) * oriented.height).roundToInt().coerceIn(0, oriented.height - 1)
            val r = (right.coerceIn(0f, 1f) * oriented.width).roundToInt().coerceIn(l + 1, oriented.width)
            val b = (bottom.coerceIn(0f, 1f) * oriented.height).roundToInt().coerceIn(t + 1, oriented.height)
            val cropped = Bitmap.createBitmap(oriented, l, t, r - l, b - t)
            val tmp = File(context.filesDir, "$fileName.tmp")
            val saved = tmp.outputStream().use { cropped.compress(Bitmap.CompressFormat.JPEG, 92, it) }
            if (cropped !== oriented) cropped.recycle()
            if (oriented !== decoded) oriented.recycle()
            decoded.recycle()
            saved && tmp.renameTo(file(context, fileName))
        }.getOrDefault(false)
    }

    fun remove(context: Context, fileName: String = FILE_NAME) {
        file(context, fileName).delete()
    }

    /** Loads a scaled copy sized for the current display. */
    fun hasCustomPhoto(context: Context, fileName: String = FILE_NAME): Boolean = file(context, fileName).exists()

    suspend fun load(context: Context, wallpaperKey: String, fileName: String = FILE_NAME): ImageBitmap? = withContext(Dispatchers.IO) {
        runCatching {
            val custom = file(context, fileName)
            val metrics = context.resources.displayMetrics
            val target = max(metrics.widthPixels, metrics.heightPixels)
            if (custom.exists()) {
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeFile(custom.path, bounds)
                val sample = calculateSampleSize(bounds.outWidth, bounds.outHeight, target)
                BitmapFactory.decodeFile(custom.path, BitmapFactory.Options().apply { inSampleSize = sample })?.asImageBitmap()
            } else {
                val preset = builtInWallpapers.firstOrNull { it.key == wallpaperKey } ?: builtInWallpapers.first()
                val assetPath = "wallpapers/${preset.assetName}"
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                context.assets.open(assetPath).use { input ->
                    BitmapFactory.decodeStream(input, null, bounds)
                }
                val sample = calculateSampleSize(bounds.outWidth, bounds.outHeight, target)
                val decoded = context.assets.open(assetPath).use { input ->
                    BitmapFactory.decodeStream(input, null, BitmapFactory.Options().apply {
                        inSampleSize = sample
                    })
                }
                decoded?.asImageBitmap()
            }
        }.getOrNull()
    }

    suspend fun loadThumbnail(context: Context, assetName: String, maxEdge: Int = 480): ImageBitmap? = withContext(Dispatchers.IO) {
        runCatching {
            val assetPath = "wallpapers/$assetName"
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.assets.open(assetPath).use { input ->
                BitmapFactory.decodeStream(input, null, bounds)
            }
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@runCatching null
            val sample = calculateSampleSize(bounds.outWidth, bounds.outHeight, maxEdge)
            context.assets.open(assetPath).use { input ->
                BitmapFactory.decodeStream(input, null, BitmapFactory.Options().apply { inSampleSize = sample })
            }?.asImageBitmap()
        }.getOrNull()
    }

    private fun rotateByExif(context: Context, uri: Uri, bitmap: Bitmap): Bitmap {
        val orientation = context.contentResolver.openInputStream(uri)?.use {
            android.media.ExifInterface(it).getAttributeInt(android.media.ExifInterface.TAG_ORIENTATION, android.media.ExifInterface.ORIENTATION_NORMAL)
        } ?: android.media.ExifInterface.ORIENTATION_NORMAL
        val degrees = when (orientation) {
            android.media.ExifInterface.ORIENTATION_ROTATE_90 -> 90f
            android.media.ExifInterface.ORIENTATION_ROTATE_180 -> 180f
            android.media.ExifInterface.ORIENTATION_ROTATE_270 -> 270f
            else -> return bitmap
        }
        val matrix = Matrix().apply { postRotate(degrees) }
        return Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
    }
}
