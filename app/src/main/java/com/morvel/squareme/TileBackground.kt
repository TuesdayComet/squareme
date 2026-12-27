package com.morvel.squareme

import android.content.Intent
import android.net.Uri
import android.os.SystemClock
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.offset
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Text
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.TextButton
import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.toArgb
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.drawable.toBitmap
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.withContext
import kotlinx.coroutines.Dispatchers
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

internal data class TileBackgroundOption(val key: String, val nameRes: Int, val colors: List<Color>, val alpha: Float = 1f) {
    val brush: Brush get() {
        val shown = colors.map { it.copy(alpha = it.alpha * alpha) }
        return Brush.linearGradient(if (shown.size == 1) listOf(shown.first(), shown.first()) else shown)
    }

    /** Returns this color with the requested background alpha; icons and text are unaffected. */
    fun withAlpha(value: Float): TileBackgroundOption = copy(alpha = value.coerceIn(0f, 1f))
}

internal val tileBackgroundOptions = listOf(
    TileBackgroundOption("blue", R.string.color_blue, listOf(Color(0xFF0878C9))),
    TileBackgroundOption("purple", R.string.color_purple, listOf(Color(0xFF7434C8))),
    TileBackgroundOption("green", R.string.color_green, listOf(Color(0xFF008577))),
    TileBackgroundOption("red", R.string.color_red, listOf(Color(0xFFD52C3A))),
    TileBackgroundOption("orange", R.string.color_orange, listOf(Color(0xFFE36C09))),
    TileBackgroundOption("teal", R.string.color_teal, listOf(Color(0xFF168A9B))),
    TileBackgroundOption("black", R.string.color_black, listOf(Color(0xFF202020))),
    TileBackgroundOption("pink", R.string.color_pink, listOf(Color(0xFFCC2C8F))),
    TileBackgroundOption("cobalt", R.string.color_cobalt, listOf(Color(0xFF0050EF))),
    TileBackgroundOption("cyan", R.string.color_cyan, listOf(Color(0xFF1BA1E2))),
    TileBackgroundOption("navy", R.string.color_navy, listOf(Color(0xFF14284B))),
    TileBackgroundOption("indigo", R.string.color_indigo, listOf(Color(0xFF6A00FF))),
    TileBackgroundOption("violet", R.string.color_violet, listOf(Color(0xFFAA00FF))),
    TileBackgroundOption("magenta", R.string.color_magenta, listOf(Color(0xFFD80073))),
    TileBackgroundOption("crimson", R.string.color_crimson, listOf(Color(0xFFA20025))),
    TileBackgroundOption("coral", R.string.color_coral, listOf(Color(0xFFE5533D))),
    TileBackgroundOption("amber", R.string.color_amber, listOf(Color(0xFFF0A30A))),
    TileBackgroundOption("lime", R.string.color_lime, listOf(Color(0xFFA4C400))),
    TileBackgroundOption("leaf", R.string.color_leaf, listOf(Color(0xFF60A917))),
    TileBackgroundOption("emerald", R.string.color_emerald, listOf(Color(0xFF008A00))),
    TileBackgroundOption("olive", R.string.color_olive, listOf(Color(0xFF6D8764))),
    TileBackgroundOption("khaki", R.string.color_khaki, listOf(Color(0xFF87794E))),
    TileBackgroundOption("brown", R.string.color_brown, listOf(Color(0xFF825A2C))),
    TileBackgroundOption("sienna", R.string.color_sienna, listOf(Color(0xFF7A3B3F))),
    TileBackgroundOption("mauve", R.string.color_mauve, listOf(Color(0xFF76608A))),
    TileBackgroundOption("steel", R.string.color_steel, listOf(Color(0xFF647687))),
    TileBackgroundOption("gradient_sky", R.string.gradient_sky, listOf(Color(0xFF00C2FF), Color(0xFF305CDE))),
    TileBackgroundOption("gradient_sunset", R.string.gradient_sunset, listOf(Color(0xFFFF7A18), Color(0xFFFF2D95))),
    TileBackgroundOption("gradient_aurora", R.string.gradient_aurora, listOf(Color(0xFF00E676), Color(0xFF00A6FF), Color(0xFF7C3AED))),
    TileBackgroundOption("gradient_candy", R.string.gradient_candy, listOf(Color(0xFFFF4FC3), Color(0xFF8A3FFC))),
    TileBackgroundOption("gradient_ocean", R.string.gradient_ocean, listOf(Color(0xFF00B4DB), Color(0xFF0A4F8F))),
    TileBackgroundOption("gradient_forest", R.string.gradient_forest, listOf(Color(0xFF11998E), Color(0xFF38EF7D))),
    TileBackgroundOption("gradient_fire", R.string.gradient_fire, listOf(Color(0xFFF12711), Color(0xFFF5AF19))),
    TileBackgroundOption("gradient_berry", R.string.gradient_berry, listOf(Color(0xFF8E2DE2), Color(0xFF4A00E0))),
    TileBackgroundOption("gradient_rose", R.string.gradient_rose, listOf(Color(0xFFEE0979), Color(0xFFFF6A00))),
    TileBackgroundOption("gradient_lagoon", R.string.gradient_lagoon, listOf(Color(0xFF43CEA2), Color(0xFF185A9D))),
    TileBackgroundOption("gradient_peach", R.string.gradient_peach, listOf(Color(0xFFFF9966), Color(0xFFFF5E62))),
    TileBackgroundOption("gradient_lemon", R.string.gradient_lemon, listOf(Color(0xFFFDC830), Color(0xFFF37335))),
    TileBackgroundOption("gradient_royal", R.string.gradient_royal, listOf(Color(0xFF141E30), Color(0xFF3A5F9A))),
    TileBackgroundOption("gradient_midnight", R.string.gradient_midnight, listOf(Color(0xFF232526), Color(0xFF5B6168))),
    // Blue-to-turquoise gradient with a bright center and darker edges for a subtle glass-like depth.
    TileBackgroundOption("gradient_blue_turquoise", R.string.gradient_blue_turquoise, listOf(Color(0xFF1F6FEB), Color(0xFF18D2C4), Color(0xFF1F6FEB))),
    TileBackgroundOption("gradient_glass_blue", R.string.gradient_glass_blue, listOf(Color(0xFF0B4FB3), Color(0xFF3FD0E8), Color(0xFF0B4FB3))),
    TileBackgroundOption("gradient_ice_sphere", R.string.gradient_ice_sphere, listOf(Color(0xFF8BE0FF), Color(0xFF2D8CFF), Color(0xFF0A3F94))),
    TileBackgroundOption("gradient_turquoise_sphere", R.string.gradient_turquoise_sphere, listOf(Color(0xFF8FF5E8), Color(0xFF14B8B0), Color(0xFF07625F))),
    TileBackgroundOption("gradient_deep_ocean", R.string.gradient_deep_ocean, listOf(Color(0xFF2AA8FF), Color(0xFF0A63C9), Color(0xFF052E66))),
    TileBackgroundOption("gradient_lagoon_shine", R.string.gradient_lagoon_shine, listOf(Color(0xFF0E5CC7), Color(0xFF22E0CF), Color(0xFF0B6B8E))),
    TileBackgroundOption("gradient_night_turquoise", R.string.gradient_night_turquoise, listOf(Color(0xFF072C66), Color(0xFF12A5A8), Color(0xFF072C66)))
)

internal val liquidGlassColorOptions = listOf(
    // Fully clear surface: leaves only the Liquid Glass backdrop/blur visible.
    TileBackgroundOption("glass_clear", R.string.transparency, listOf(Color.Transparent)),
    TileBackgroundOption("glass_blush", R.string.color_pink, listOf(Color(0xFFF4BFD0), Color(0xFFFFE2EA))),
    TileBackgroundOption("glass_lavender", R.string.color_violet, listOf(Color(0xFFCDBDF5), Color(0xFFE9E0FF))),
    TileBackgroundOption("glass_mint", R.string.color_emerald, listOf(Color(0xFFB7E8D4), Color(0xFFE0F7EC))),
    TileBackgroundOption("glass_sky", R.string.color_cyan, listOf(Color(0xFFB9DFF8), Color(0xFFE1F2FF))),
    TileBackgroundOption("glass_peach", R.string.color_orange, listOf(Color(0xFFFFD1B8), Color(0xFFFFEBDD))),
    TileBackgroundOption("glass_ice", R.string.color_teal, listOf(Color(0xFFBCE8E9), Color(0xFFE4FAFA)))
)

internal fun tileBackgroundPreferenceKey(mode: UiMode): String = when (mode) {
    UiMode.Classic -> "tile_background_key_classic"
    UiMode.Modern -> "tile_background_key_modern"
    UiMode.LiquidGlass -> "tile_background_key_liquid_glass"
}

/** Each Metro theme exposes only the color style intended for that theme. */
internal fun tileBackgroundOptionsForMode(mode: UiMode): List<TileBackgroundOption> =
    when (mode) {
        UiMode.Classic -> tileBackgroundOptions.filter { it.colors.size == 1 }
        UiMode.Modern -> tileBackgroundOptions.filter { it.colors.size > 1 }
        UiMode.LiquidGlass -> liquidGlassColorOptions
    }

internal fun initialTileBackground(
    prefs: android.content.SharedPreferences,
    mode: UiMode = UiMode.Classic
): TileBackgroundOption {
    val allowedOptions = tileBackgroundOptionsForMode(mode)
    val modeKey = tileBackgroundPreferenceKey(mode)
    prefs.getString(modeKey, null)?.let { key ->
        allowedOptions.firstOrNull { it.key == key }?.let { return it }
    }

    // Migrate the former single selection only when it belongs to this theme's palette.
    if (mode == UiMode.Classic) {
        prefs.getString("tile_background_key", null)?.let { key ->
            allowedOptions.firstOrNull { it.key == key }?.let { return it }
        }
    }

    val oldColor = Color(prefs.getInt("tile_color", metroBlue.toArgb()))
    if (mode == UiMode.Classic) {
        allowedOptions.firstOrNull { it.colors.first() == oldColor }?.let { return it }
    } else {
        val legacyGradientKey = when (oldColor) {
            Color(0xFF00C2FF) -> "gradient_sky"
            Color(0xFFB026FF) -> "gradient_candy"
            Color(0xFF00E676) -> "gradient_aurora"
            Color(0xFFFF2D95) -> "gradient_sunset"
            else -> null
        }
        legacyGradientKey?.let { key ->
            allowedOptions.firstOrNull { it.key == key }?.let { return it }
        }
    }
    return allowedOptions.first()
}
