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
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Size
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

internal data class TilePosition(val x: Int, val y: Int)

/** Home-screen layouts are stored independently for each device orientation. */
internal enum class HomeLayoutOrientation(val storageKey: String) {
    PORTRAIT("portrait"),
    LANDSCAPE("landscape")
}

internal fun homeLayoutOrientation(isLandscape: Boolean): HomeLayoutOrientation =
    if (isLandscape) HomeLayoutOrientation.LANDSCAPE else HomeLayoutOrientation.PORTRAIT


/** Shared corner style for home-screen tiles and widgets. */
internal enum class TileCornerStyle(val key: String, val labelRes: Int) {
    SQUARE("square", R.string.corner_square),
    SLIGHT("slight", R.string.corner_slight),
    SOFT("soft", R.string.corner_soft),
    ROUND("round", R.string.corner_round),
    FULL("full", R.string.corner_full);

    fun shape(): Shape = when (this) {
        SQUARE -> RoundedCornerShape(0.dp)
        SLIGHT -> RoundedCornerShape(4.dp)
        SOFT -> RoundedCornerShape(9.dp)
        ROUND -> RoundedCornerShape(17.dp)
        // Keep square tiles circular, but prevent wide/tall cards from becoming
        // oversized capsules when the FULL corner option is selected.
        FULL -> AdaptiveFullTileShape
    }

    companion object {
        fun fromKey(key: String?): TileCornerStyle = values().firstOrNull { it.key == key } ?: SLIGHT
    }
}

/**
 * FULL adapts to the component's proportions:
 * square tiles become circles, while rectangular tiles use a capped radius.
 * This keeps system monitor cards and wide widgets from turning into pills.
 */
private object AdaptiveFullTileShape : Shape {
    override fun createOutline(
        size: Size,
        layoutDirection: androidx.compose.ui.unit.LayoutDirection,
        density: androidx.compose.ui.unit.Density
    ): Outline {
        val minDimension = minOf(size.width, size.height)
        val aspectRatio = if (minDimension > 0f) maxOf(size.width, size.height) / minDimension else 1f
        val radius = if (aspectRatio <= 1.18f) {
            minDimension / 2f
        } else {
            minDimension.coerceAtMost(with(density) { 24.dp.toPx() })
        }
        return Outline.Rounded(
            RoundRect(
                left = 0f,
                top = 0f,
                right = size.width,
                bottom = size.height,
                cornerRadius = CornerRadius(radius, radius)
            )
        )
    }
}

internal object TileCornerStyleStore {
    var selected: TileCornerStyle by mutableStateOf(TileCornerStyle.SLIGHT)
        private set

    fun load(prefs: android.content.SharedPreferences) {
        selected = TileCornerStyle.fromKey(prefs.getString("tile_corner_style", TileCornerStyle.SLIGHT.key))
    }

    fun select(prefs: android.content.SharedPreferences, style: TileCornerStyle) {
        prefs.edit().putString("tile_corner_style", style.key).apply()
        selected = style
    }
}

internal val LocalTileCornerShape = staticCompositionLocalOf<Shape> { RoundedCornerShape(4.dp) }

internal fun homeLayoutOrderKey(orientation: HomeLayoutOrientation): String =
    "${orientation.storageKey}_tile_order"

internal fun homeLayoutSizeKey(orientation: HomeLayoutOrientation, id: String): String =
    "${orientation.storageKey}_size_$id"

internal fun homeLayoutPositionKey(orientation: HomeLayoutOrientation, id: String): String =
    "${orientation.storageKey}_position_$id"

/**
 * One-time migration: the previous launcher stored a single layout. Preserve it as
 * the portrait layout so existing users do not lose their carefully arranged home screen.
 */
internal fun migrateLegacyHomeLayout(prefs: android.content.SharedPreferences) {
    if (prefs.getBoolean("home_orientation_layouts_v1", false)) return
    val edit = prefs.edit()
    val legacyOrder = prefs.getString("tile_order", null)
    legacyOrder?.let { edit.putString(homeLayoutOrderKey(HomeLayoutOrientation.PORTRAIT), it) }

    // Preserve the old portrait defaults for tiles that never had an explicit size saved.
    // Newly added apps in either orientation still use the new 1x1 default.
    val legacyIds = linkedSetOf<String>()
    legacyOrder?.split(",")?.filter(String::isNotBlank)?.let(legacyIds::addAll)
    prefs.getString("pinned_apps", "").orEmpty().split(",").filter(String::isNotBlank)
        .forEach { legacyIds += "app:$it" }
    prefs.getString("folders", "").orEmpty().split(",").filter(String::isNotBlank)
        .forEach { legacyIds += "folder:$it" }
    if (prefs.getBoolean("clock_widget_enabled", true)) legacyIds += "weather"
    if (prefs.getBoolean("music_widget_enabled", true)) legacyIds += "music"

    legacyIds.forEach { id ->
        if (prefs.getString("size_$id", null) == null) {
            val oldDefault = when {
                id == "weather" || id == "music" -> "4x2"
                id.startsWith("folder:") -> "1x1"
                else -> "2x2"
            }
            edit.putString(homeLayoutSizeKey(HomeLayoutOrientation.PORTRAIT, id), oldDefault)
        }
    }

    prefs.all.forEach { (key, value) ->
        when {
            key.startsWith("size_") && value is String -> {
                edit.putString("portrait_$key", value)
                edit.remove(key)
            }
            key.startsWith("position_") && value is String -> {
                edit.putString("portrait_$key", value)
                edit.remove(key)
            }
            else -> Unit
        }
    }
    edit.remove("tile_order")
        .putBoolean("home_orientation_layouts_v1", true)
        .commit()
}

internal fun readHomeTileOrder(
    prefs: android.content.SharedPreferences,
    orientation: HomeLayoutOrientation,
    ids: List<String>
): List<String> {
    val saved = prefs.getString(homeLayoutOrderKey(orientation), null)
        ?.split(",")?.filter { it in ids }.orEmpty()
    return (saved + ids.filterNot { it in saved }).distinct()
}

internal fun defaultHomeTileSize(id: String): String = when {
    id == "weather" || id == "music" -> "4x2"
    id.startsWith("folder:") -> "1x1"
    id.startsWith("app:") -> "1x1"
    else -> "2x2"
}

internal fun readHomeTileSizes(
    prefs: android.content.SharedPreferences,
    orientation: HomeLayoutOrientation,
    ids: List<String>
): Map<String, String> = ids.associateWith { id ->
    val stored = prefs.getString(homeLayoutSizeKey(orientation, id), null)
    // The landscape clock deliberately has no 6x3 size: it must remain compact.
    if (orientation == HomeLayoutOrientation.LANDSCAPE && id == "weather" && stored == "6x3") {
        "4x2"
    } else {
        stored ?: defaultHomeTileSize(id)
    }
}

internal fun saveHomeTileLayout(
    prefs: android.content.SharedPreferences,
    orientation: HomeLayoutOrientation,
    order: List<String>,
    sizes: Map<String, String>,
    positions: Map<String, TilePosition>
) {
    val edit = prefs.edit().putString(homeLayoutOrderKey(orientation), order.joinToString(","))
    sizes.forEach { (id, size) -> edit.putString(homeLayoutSizeKey(orientation, id), size) }
    positions.forEach { (id, position) ->
        edit.putString(homeLayoutPositionKey(orientation, id), "${position.x},${position.y}")
    }
    edit.apply()
}

internal fun removeHomeTileLayoutData(edit: android.content.SharedPreferences.Editor, id: String) {
    HomeLayoutOrientation.values().forEach { orientation ->
        edit.remove(homeLayoutSizeKey(orientation, id))
            .remove(homeLayoutPositionKey(orientation, id))
    }
}

internal fun tileUnits(id: String, sizes: Map<String, String>, columns: Int = 6): Pair<Int, Int> {
    val parts = (sizes[id] ?: "2x2").split('x')
    return (parts.getOrNull(0)?.toIntOrNull() ?: 2).coerceIn(1, columns) to
        (parts.getOrNull(1)?.toIntOrNull() ?: 2).coerceAtLeast(1)
}

internal fun overlaps(a: TilePosition, aSize: Pair<Int, Int>, b: TilePosition, bSize: Pair<Int, Int>): Boolean =
    a.x < b.x + bSize.first && a.x + aSize.first > b.x && a.y < b.y + bSize.second && a.y + aSize.second > b.y

internal fun findFreePosition(id: String, preferred: TilePosition, sizes: Map<String, String>, placed: Map<String, TilePosition>, columns: Int = 6): TilePosition {
    val (width, height) = tileUnits(id, sizes, columns)
    val maxY = (placed.maxOfOrNull { (other, pos) -> pos.y + tileUnits(other, sizes, columns).second } ?: 0) + placed.size * columns + 12
    return (0..maxY).flatMap { y -> (0..(columns - width)).map { x -> TilePosition(x, y) } }
        .filter { candidate -> placed.all { (other, pos) -> !overlaps(candidate, width to height, pos, tileUnits(other, sizes, columns)) } }
        .minByOrNull { kotlin.math.abs(it.x - preferred.x) + kotlin.math.abs(it.y - preferred.y) * columns }
        ?: TilePosition(0, maxY + 1)
}

internal fun findFirstFreePosition(id: String, sizes: Map<String, String>, placed: Map<String, TilePosition>, columns: Int = 6): TilePosition {
    val (width, height) = tileUnits(id, sizes, columns)
    val maxY = (placed.maxOfOrNull { (other, pos) -> pos.y + tileUnits(other, sizes, columns).second } ?: 0) + placed.size * columns + 12
    for (y in 0..maxY) {
        for (x in 0..(columns - width)) {
            val candidate = TilePosition(x, y)
            if (placed.all { (other, pos) -> !overlaps(candidate, width to height, pos, tileUnits(other, sizes, columns)) }) return candidate
        }
    }
    return TilePosition(0, maxY + 1)
}

/** Find a non-overlapping position inside a fixed row count; null means the grid is full. */
internal fun findFreePositionWithinRows(
    id: String,
    preferred: TilePosition,
    sizes: Map<String, String>,
    placed: Map<String, TilePosition>,
    rowCount: Int,
    columns: Int = 6
): TilePosition? {
    val (width, height) = tileUnits(id, sizes, columns)
    if (height > rowCount || width > columns) return null
    val candidates = (0..(rowCount - height)).flatMap { y ->
        (0..(columns - width)).map { x -> TilePosition(x, y) }
    }
    return candidates.asSequence()
        .filter { candidate -> placed.all { (other, pos) -> !overlaps(candidate, width to height, pos, tileUnits(other, sizes, columns)) } }
        .minByOrNull { kotlin.math.abs(it.x - preferred.x) + kotlin.math.abs(it.y - preferred.y) * columns }
}

/** Repack stored positions into the visible grid, preserving their approximate locations. */
internal fun placeTilePositionsWithinRows(
    order: List<String>,
    sizes: Map<String, String>,
    current: Map<String, TilePosition>,
    rowCount: Int,
    preferredId: String? = null,
    preferredPosition: TilePosition? = null,
    columns: Int = 6
): Map<String, TilePosition> {
    val placementOrder = if (preferredId != null && preferredId in order) listOf(preferredId) + order.filterNot { it == preferredId } else order
    val placed = linkedMapOf<String, TilePosition>()
    placementOrder.forEach { id ->
        val preferred = if (id == preferredId && preferredPosition != null) preferredPosition else current[id] ?: TilePosition(0, 0)
        findFreePositionWithinRows(id, preferred, sizes, placed, rowCount, columns)?.let { placed[id] = it }
    }
    return placed
}

internal fun findFirstFreePositionWithinRows(
    id: String,
    sizes: Map<String, String>,
    placed: Map<String, TilePosition>,
    rowCount: Int,
    columns: Int = 6
): TilePosition? = findFreePositionWithinRows(id, TilePosition(0, 0), sizes, placed, rowCount, columns)

internal fun initialTilePositions(
    ids: List<String>,
    sizes: Map<String, String>,
    prefs: android.content.SharedPreferences,
    orientation: HomeLayoutOrientation,
    columns: Int = 6
): Map<String, TilePosition> {
    val positions = linkedMapOf<String, TilePosition>()
    ids.forEach { id ->
        val stored = prefs.getString(homeLayoutPositionKey(orientation, id), null)?.split(',')?.mapNotNull(String::toIntOrNull)
        val preferred = if (stored?.size == 2) TilePosition(stored[0].coerceAtLeast(0), stored[1].coerceAtLeast(0)) else TilePosition(0, 0)
        positions[id] = findFreePosition(id, preferred, sizes, positions, columns)
    }
    return positions
}

internal fun resolveTilePlacement(
    id: String,
    requested: TilePosition,
    order: List<String>,
    sizes: Map<String, String>,
    current: Map<String, TilePosition>,
    columns: Int = 6
): Map<String, TilePosition> {
    val tileWidth = tileUnits(id, sizes, columns).first
    val target = TilePosition(requested.x.coerceIn(0, columns - tileWidth), requested.y.coerceAtLeast(0))
    val placed = linkedMapOf<String, TilePosition>()
    val displaced = mutableListOf<String>()
    order.filter { it != id }.forEach { other ->
        val pos = current[other] ?: TilePosition(0, 0)
        if (overlaps(target, tileUnits(id, sizes, columns), pos, tileUnits(other, sizes, columns))) displaced.add(other)
        else placed[other] = pos
    }
    placed[id] = target
    displaced.forEach { other ->
        placed[other] = findFreePosition(other, current[other] ?: TilePosition(0, 0), sizes, placed, columns)
    }
    return placed
}
