package com.example.squareme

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

internal data class TileBackgroundOption(val key: String, val name: String, val colors: List<Color>, val alpha: Float = 1f) {
    val brush: Brush get() {
        val shown = colors.map { it.copy(alpha = it.alpha * alpha) }
        return Brush.linearGradient(if (shown.size == 1) listOf(shown.first(), shown.first()) else shown)
    }

    /** A version of the same color with the background at [value] opacity (0..1). Icons and text are unaffected. */
    fun withAlpha(value: Float): TileBackgroundOption = copy(alpha = value.coerceIn(0f, 1f))
}

internal val tileBackgroundOptions = listOf(
    TileBackgroundOption("blue", "Blue", listOf(Color(0xFF0878C9))),
    TileBackgroundOption("purple", "Purple", listOf(Color(0xFF7434C8))),
    TileBackgroundOption("green", "Green", listOf(Color(0xFF008577))),
    TileBackgroundOption("red", "Red", listOf(Color(0xFFD52C3A))),
    TileBackgroundOption("orange", "Orange", listOf(Color(0xFFE36C09))),
    TileBackgroundOption("teal", "Teal", listOf(Color(0xFF168A9B))),
    TileBackgroundOption("black", "Black", listOf(Color(0xFF202020))),
    TileBackgroundOption("pink", "Pink", listOf(Color(0xFFCC2C8F))),
    TileBackgroundOption("cobalt", "Cobalt", listOf(Color(0xFF0050EF))),
    TileBackgroundOption("cyan", "Sky Blue", listOf(Color(0xFF1BA1E2))),
    TileBackgroundOption("navy", "Navy", listOf(Color(0xFF14284B))),
    TileBackgroundOption("indigo", "Indigo", listOf(Color(0xFF6A00FF))),
    TileBackgroundOption("violet", "Violet", listOf(Color(0xFFAA00FF))),
    TileBackgroundOption("magenta", "Magenta", listOf(Color(0xFFD80073))),
    TileBackgroundOption("crimson", "Crimson", listOf(Color(0xFFA20025))),
    TileBackgroundOption("coral", "Coral", listOf(Color(0xFFE5533D))),
    TileBackgroundOption("amber", "Amber", listOf(Color(0xFFF0A30A))),
    TileBackgroundOption("lime", "Lime", listOf(Color(0xFFA4C400))),
    TileBackgroundOption("leaf", "Leaf", listOf(Color(0xFF60A917))),
    TileBackgroundOption("emerald", "Emerald", listOf(Color(0xFF008A00))),
    TileBackgroundOption("olive", "Olive", listOf(Color(0xFF6D8764))),
    TileBackgroundOption("khaki", "Khaki", listOf(Color(0xFF87794E))),
    TileBackgroundOption("brown", "Brown", listOf(Color(0xFF825A2C))),
    TileBackgroundOption("sienna", "Terracotta", listOf(Color(0xFF7A3B3F))),
    TileBackgroundOption("mauve", "Mauve", listOf(Color(0xFF76608A))),
    TileBackgroundOption("steel", "Steel", listOf(Color(0xFF647687))),
    TileBackgroundOption("gradient_sky", "Sky", listOf(Color(0xFF00C2FF), Color(0xFF305CDE))),
    TileBackgroundOption("gradient_sunset", "Sunset", listOf(Color(0xFFFF7A18), Color(0xFFFF2D95))),
    TileBackgroundOption("gradient_aurora", "Aurora", listOf(Color(0xFF00E676), Color(0xFF00A6FF), Color(0xFF7C3AED))),
    TileBackgroundOption("gradient_candy", "Candy", listOf(Color(0xFFFF4FC3), Color(0xFF8A3FFC))),
    TileBackgroundOption("gradient_ocean", "Ocean", listOf(Color(0xFF00B4DB), Color(0xFF0A4F8F))),
    TileBackgroundOption("gradient_forest", "Forest", listOf(Color(0xFF11998E), Color(0xFF38EF7D))),
    TileBackgroundOption("gradient_fire", "Fire", listOf(Color(0xFFF12711), Color(0xFFF5AF19))),
    TileBackgroundOption("gradient_berry", "Berry", listOf(Color(0xFF8E2DE2), Color(0xFF4A00E0))),
    TileBackgroundOption("gradient_rose", "Rose", listOf(Color(0xFFEE0979), Color(0xFFFF6A00))),
    TileBackgroundOption("gradient_lagoon", "Lagoon", listOf(Color(0xFF43CEA2), Color(0xFF185A9D))),
    TileBackgroundOption("gradient_peach", "Peach", listOf(Color(0xFFFF9966), Color(0xFFFF5E62))),
    TileBackgroundOption("gradient_lemon", "Lemonade", listOf(Color(0xFFFDC830), Color(0xFFF37335))),
    TileBackgroundOption("gradient_royal", "Royal", listOf(Color(0xFF141E30), Color(0xFF3A5F9A))),
    TileBackgroundOption("gradient_midnight", "Midnight", listOf(Color(0xFF232526), Color(0xFF5B6168))),
    // Blue → turquoise → blue: bright in the center and darker at the edges, giving the tile a rounded, glass-like 3D appearance.
    TileBackgroundOption("gradient_blue_turquoise", "Blue Turquoise", listOf(Color(0xFF1F6FEB), Color(0xFF18D2C4), Color(0xFF1F6FEB))),
    TileBackgroundOption("gradient_glass_blue", "Glass Blue", listOf(Color(0xFF0B4FB3), Color(0xFF3FD0E8), Color(0xFF0B4FB3))),
    TileBackgroundOption("gradient_ice_sphere", "Ice Sphere", listOf(Color(0xFF8BE0FF), Color(0xFF2D8CFF), Color(0xFF0A3F94))),
    TileBackgroundOption("gradient_turquoise_sphere", "Turquoise Sphere", listOf(Color(0xFF8FF5E8), Color(0xFF14B8B0), Color(0xFF07625F))),
    TileBackgroundOption("gradient_deep_ocean", "Deep Ocean", listOf(Color(0xFF2AA8FF), Color(0xFF0A63C9), Color(0xFF052E66))),
    TileBackgroundOption("gradient_lagoon_shine", "Lagoon Glow", listOf(Color(0xFF0E5CC7), Color(0xFF22E0CF), Color(0xFF0B6B8E))),
    TileBackgroundOption("gradient_night_turquoise", "Night Turquoise", listOf(Color(0xFF072C66), Color(0xFF12A5A8), Color(0xFF072C66)))
)

internal fun initialTileBackground(prefs: android.content.SharedPreferences): TileBackgroundOption {
    prefs.getString("tile_background_key", null)?.let { key -> tileBackgroundOptions.firstOrNull { it.key == key }?.let { return it } }
    val oldColor = Color(prefs.getInt("tile_color", metroBlue.toArgb()))
    when (oldColor) {
        Color(0xFF00C2FF) -> return tileBackgroundOptions.first { it.key == "gradient_sky" }
        Color(0xFFB026FF) -> return tileBackgroundOptions.first { it.key == "gradient_candy" }
        Color(0xFF00E676) -> return tileBackgroundOptions.first { it.key == "gradient_aurora" }
        Color(0xFFFF2D95) -> return tileBackgroundOptions.first { it.key == "gradient_sunset" }
    }
    return tileBackgroundOptions.firstOrNull { it.colors.size == 1 && it.colors.first() == oldColor } ?: tileBackgroundOptions.first()
}
