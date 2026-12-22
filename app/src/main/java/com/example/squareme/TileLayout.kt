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

internal data class TilePosition(val x: Int, val y: Int)

internal fun tileUnits(id: String, sizes: Map<String, String>): Pair<Int, Int> {
    val parts = (sizes[id] ?: "2x2").split('x')
    return (parts.getOrNull(0)?.toIntOrNull() ?: 2).coerceIn(1, 6) to (parts.getOrNull(1)?.toIntOrNull() ?: 2).coerceAtLeast(1)
}

internal fun overlaps(a: TilePosition, aSize: Pair<Int, Int>, b: TilePosition, bSize: Pair<Int, Int>): Boolean =
    a.x < b.x + bSize.first && a.x + aSize.first > b.x && a.y < b.y + bSize.second && a.y + aSize.second > b.y

internal fun findFreePosition(id: String, preferred: TilePosition, sizes: Map<String, String>, placed: Map<String, TilePosition>): TilePosition {
    val (width, height) = tileUnits(id, sizes)
    val maxY = (placed.maxOfOrNull { (other, pos) -> pos.y + tileUnits(other, sizes).second } ?: 0) + placed.size * 6 + 12
    return (0..maxY).flatMap { y -> (0..(6 - width)).map { x -> TilePosition(x, y) } }
        .filter { candidate -> placed.all { (other, pos) -> !overlaps(candidate, width to height, pos, tileUnits(other, sizes)) } }
        .minByOrNull { kotlin.math.abs(it.x - preferred.x) + kotlin.math.abs(it.y - preferred.y) * 6 }
        ?: TilePosition(0, maxY + 1)
}

internal fun findFirstFreePosition(id: String, sizes: Map<String, String>, placed: Map<String, TilePosition>): TilePosition {
    val (width, height) = tileUnits(id, sizes)
    val maxY = (placed.maxOfOrNull { (other, pos) -> pos.y + tileUnits(other, sizes).second } ?: 0) + placed.size * 6 + 12
    for (y in 0..maxY) {
        for (x in 0..(6 - width)) {
            val candidate = TilePosition(x, y)
            if (placed.all { (other, pos) -> !overlaps(candidate, width to height, pos, tileUnits(other, sizes)) }) return candidate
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
    rowCount: Int
): TilePosition? {
    val (width, height) = tileUnits(id, sizes)
    if (height > rowCount || width > 6) return null
    val candidates = (0..(rowCount - height)).flatMap { y ->
        (0..(6 - width)).map { x -> TilePosition(x, y) }
    }
    return candidates.asSequence()
        .filter { candidate -> placed.all { (other, pos) -> !overlaps(candidate, width to height, pos, tileUnits(other, sizes)) } }
        .minByOrNull { kotlin.math.abs(it.x - preferred.x) + kotlin.math.abs(it.y - preferred.y) * 6 }
}

/** Repack stored positions into the visible grid, preserving their approximate locations. */
internal fun placeTilePositionsWithinRows(
    order: List<String>,
    sizes: Map<String, String>,
    current: Map<String, TilePosition>,
    rowCount: Int,
    preferredId: String? = null,
    preferredPosition: TilePosition? = null
): Map<String, TilePosition> {
    val placementOrder = if (preferredId != null && preferredId in order) listOf(preferredId) + order.filterNot { it == preferredId } else order
    val placed = linkedMapOf<String, TilePosition>()
    placementOrder.forEach { id ->
        val preferred = if (id == preferredId && preferredPosition != null) preferredPosition else current[id] ?: TilePosition(0, 0)
        findFreePositionWithinRows(id, preferred, sizes, placed, rowCount)?.let { placed[id] = it }
    }
    return placed
}

internal fun findFirstFreePositionWithinRows(id: String, sizes: Map<String, String>, placed: Map<String, TilePosition>, rowCount: Int): TilePosition? =
    findFreePositionWithinRows(id, TilePosition(0, 0), sizes, placed, rowCount)

internal fun initialTilePositions(ids: List<String>, sizes: Map<String, String>, prefs: android.content.SharedPreferences): Map<String, TilePosition> {
    val positions = linkedMapOf<String, TilePosition>()
    ids.forEach { id ->
        val stored = prefs.getString("position_$id", null)?.split(',')?.mapNotNull(String::toIntOrNull)
        val preferred = if (stored?.size == 2) TilePosition(stored[0].coerceAtLeast(0), stored[1].coerceAtLeast(0)) else TilePosition(0, 0)
        positions[id] = findFreePosition(id, preferred, sizes, positions)
    }
    return positions
}

internal fun resolveTilePlacement(id: String, requested: TilePosition, order: List<String>, sizes: Map<String, String>, current: Map<String, TilePosition>): Map<String, TilePosition> {
    val tileWidth = tileUnits(id, sizes).first
    val target = TilePosition(requested.x.coerceIn(0, 6 - tileWidth), requested.y.coerceAtLeast(0))
    val placed = linkedMapOf<String, TilePosition>()
    val displaced = mutableListOf<String>()
    order.filter { it != id }.forEach { other ->
        val pos = current[other] ?: TilePosition(0, 0)
        if (overlaps(target, tileUnits(id, sizes), pos, tileUnits(other, sizes))) displaced.add(other)
        else placed[other] = pos
    }
    placed[id] = target
    displaced.forEach { other ->
        placed[other] = findFreePosition(other, current[other] ?: TilePosition(0, 0), sizes, placed)
    }
    return placed
}
