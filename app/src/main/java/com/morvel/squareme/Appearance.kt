package com.morvel.squareme

import android.content.Context
import android.content.SharedPreferences
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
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
internal val overlayColorOptions = listOf(
    Color(0xFF000000), Color(0xFF102A56), Color(0xFF482070),
    Color(0xFF075B52), Color(0xFF7A2632), Color(0xFF7A4A08), Color(0xFFFFFFFF)
)

internal enum class UiMode { Classic, Modern }

internal data class BuiltInWallpaper(val key: String, val titleRes: Int, val assetName: String)

internal val builtInWallpapers = listOf(
    BuiltInWallpaper("ocean_blue", R.string.wallpaper_ocean_blue, "Ocean_Blue.webp"),
    BuiltInWallpaper("emerald_forest", R.string.wallpaper_emerald_forest, "Emerald_Forest.webp"),
    BuiltInWallpaper("cosmic_violet", R.string.wallpaper_cosmic_violet, "Cosmic_Violet.webp"),
    BuiltInWallpaper("sunset_glow", R.string.wallpaper_sunset_glow, "Sunset_Glow.webp"),
    BuiltInWallpaper("sakura_dream", R.string.wallpaper_sakura_dream, "Sakura_Dream.webp")
)

private fun readMode(prefs: SharedPreferences): UiMode {
    val saved = prefs.getString("ui_mode", null)
    return if (saved == "modern" || saved == "win10") UiMode.Modern else UiMode.Classic
}

/** Stores the interface mode, tile transparency, and the Modern-mode wallpaper. */
internal class AppearanceState(private val prefs: SharedPreferences) {
    var mode by mutableStateOf(readMode(prefs))
        private set
    /** 0 = fully opaque, 0.3 = 30% transparent. Applied only in Modern mode. */
    var tileTransparency by mutableStateOf(prefs.getFloat("tile_transparency", DEFAULT_TILE_TRANSPARENCY).coerceIn(0f, MAX_TILE_TRANSPARENCY))
        private set
    /** Loaded only in Modern mode; always null in Classic mode. */
    var photo by mutableStateOf<ImageBitmap?>(null)
    var photoVersion by mutableStateOf(0)
        private set
    var wallpaperKey by mutableStateOf(
        prefs.getString("builtin_wallpaper_key", "ocean_blue") ?: "ocean_blue"
    )
        private set
    var overlayColor by mutableStateOf(Color(prefs.getInt("modern_overlay_color", Color(0xFF000000).toArgb())))
        private set
    var overlayOpacity by mutableStateOf(prefs.getFloat("modern_overlay_opacity", 0f).coerceIn(0f, 0.85f))
        private set

    val isModern: Boolean get() = mode == UiMode.Modern

    fun changeMode(newMode: UiMode) {
        mode = newMode
        prefs.edit().putString("ui_mode", if (newMode == UiMode.Modern) "modern" else "classic").apply()
    }

    fun setTileTransparency(value: Float, persist: Boolean) {
        val rounded = ((value.coerceIn(0f, MAX_TILE_TRANSPARENCY)) * 20f).roundToInt() / 20f
        tileTransparency = rounded
        if (persist) prefs.edit().putFloat("tile_transparency", rounded).apply()
    }

    fun reloadPhoto() { photoVersion += 1 }

    fun selectBuiltInWallpaper(key: String) {
        if (builtInWallpapers.none { it.key == key }) return
        wallpaperKey = key
        prefs.edit().putString("builtin_wallpaper_key", key).apply()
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
    if (!appearance.isModern) return background(ink)
    val photo = appearance.photo
    return clipToBounds().drawBehind {
        if (photo != null && drawPhoto) {
            if (panoramic) {
                // One shared panorama spans both launcher pages. At progress 0 the
                // home page shows the left half; at progress 1 the drawer shows right.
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
            drawRect(modernDefaultBackdrop)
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

    private fun file(context: Context) = File(context.filesDir, FILE_NAME)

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

    suspend fun importFrom(context: Context, uri: Uri): Boolean = withContext(Dispatchers.IO) {
        runCatching {
            val resolver = context.contentResolver
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@runCatching false
            val sample = calculateSampleSize(bounds.outWidth, bounds.outHeight, MAX_EDGE)
            val options = BitmapFactory.Options().apply { inSampleSize = sample }
            val decoded = resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, options) } ?: return@runCatching false
            val rotated = rotateByExif(context, uri, decoded)
            val tmp = File(context.filesDir, "$FILE_NAME.tmp")
            tmp.outputStream().use { rotated.compress(Bitmap.CompressFormat.JPEG, 90, it) }
            if (rotated !== decoded) decoded.recycle()
            rotated.recycle()
            tmp.renameTo(file(context))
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

    suspend fun importCropped(context: Context, uri: Uri, left: Float, top: Float, right: Float, bottom: Float): Boolean = withContext(Dispatchers.IO) {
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
            val tmp = File(context.filesDir, "$FILE_NAME.tmp")
            val saved = tmp.outputStream().use { cropped.compress(Bitmap.CompressFormat.JPEG, 92, it) }
            if (cropped !== oriented) cropped.recycle()
            if (oriented !== decoded) oriented.recycle()
            decoded.recycle()
            saved && tmp.renameTo(file(context))
        }.getOrDefault(false)
    }

    fun remove(context: Context) {
        file(context).delete()
    }

    /** Loads a scaled copy sized for the current display. */
    fun hasCustomPhoto(context: Context): Boolean = file(context).exists()

    suspend fun load(context: Context, wallpaperKey: String): ImageBitmap? = withContext(Dispatchers.IO) {
        runCatching {
            val custom = file(context)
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
