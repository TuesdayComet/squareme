package com.morvel.squareme

import com.morvel.squareme.ui.liquiddroid.LiquidGlassScreen
import com.morvel.squareme.ui.liquiddroid.liquidGlassSurface

import android.content.Intent
import android.content.res.Configuration
import android.net.Uri
import android.os.SystemClock
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.RectangleShape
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
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableStateMapOf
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
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalConfiguration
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

private fun localizedFolderName(savedName: String?, context: android.content.Context): String {
    val defaultName = context.getString(R.string.folder_default)
    return if (savedName.isNullOrBlank() || savedName == "Klasör" || savedName == "Folder") defaultName else savedName
}

/** Remove every persisted preference key owned by a folder. Installed apps are untouched. */
private fun removeFolderMetadata(
    prefs: android.content.SharedPreferences,
    edit: android.content.SharedPreferences.Editor,
    folderId: String
) {
    listOf(
        "folder_apps", "folder_name", "folder_color", "folder_backdrop_color",
        "folder_icon", "folder_order", "folder_shortcut_ids"
    ).forEach { key -> edit.remove("$key:$folderId") }
    prefs.all.keys
        .filter { it.startsWith("folder_pos:$folderId:") || it.startsWith("folder_size:$folderId:") || it.startsWith("folder_shortcut_pos:$folderId:") }
        .forEach { edit.remove(it) }
}

@Composable
internal fun HomeScreen(
    apps: List<LaunchableApp>,
    tileBackground: TileBackgroundOption,
    weatherLocation: String,
    weatherTemperature: String,
    weatherIcon: String,
    weatherInfo: WeatherInfo,
    weatherTransparentBackground: Boolean,
    weatherWidgetStyle: String = "classic",
    clockWidgetEnabled: Boolean,
    musicWidgetEnabled: Boolean,
    onClockWidgetChanged: (Boolean) -> Unit,
    onMusicWidgetChanged: (Boolean) -> Unit,
    onTileDrag: (Boolean) -> Unit,
    onGridRowsChanged: (Int) -> Unit,
    layoutLocked: Boolean,
    onDoubleTapEmptySpace: () -> Unit,
    onEmptySpaceLongPress: () -> Unit
) {
    val context = LocalContext.current
    val configuration = LocalConfiguration.current
    val layoutOrientation = homeLayoutOrientation(configuration.orientation == Configuration.ORIENTATION_LANDSCAPE)
    // Landscape uses a wider 12-column grid so both widgets and app tiles remain usable.
    val gridColumns = if (layoutOrientation == HomeLayoutOrientation.LANDSCAPE) 12 else 6
    val prefs = remember(context) { context.getSharedPreferences("launcher", 0) }
    remember(prefs) { migrateLegacyHomeLayout(prefs); true }
    val tileCornerShape = LocalTileCornerShape.current
    val appTiles = prefs.getString("pinned_apps", "").orEmpty().split(",").filter(String::isNotBlank).map { "app:$it" }
    val folderTiles = prefs.getString("folders", "").orEmpty().split(",").filter(String::isNotBlank).map { "folder:$it" }
    // The clock and music tiles can be toggled in Settings; their membership is shared across orientations.
    val fixedIds = listOfNotNull("weather".takeIf { clockWidgetEnabled }, "music".takeIf { musicWidgetEnabled })
    val homeShortcutTiles = prefs.getString("home_shortcut_ids", "").orEmpty().split(",").filter(String::isNotBlank).map { "shortcut:$it" }
    val tileIds = fixedIds + appTiles + folderTiles + homeShortcutTiles
    LaunchedEffect(Unit) {
        if (prefs.getInt("folder_tile_version", 0) < 1) {
            val upgrade = prefs.edit().putInt("folder_tile_version", 1)
            folderTiles.forEach { folder ->
                val key = homeLayoutSizeKey(HomeLayoutOrientation.PORTRAIT, "folder:$folder")
                if (prefs.getString(key, null) == "2x2") upgrade.putString(key, "4x4")
            }
            upgrade.apply()
        }
    }
    var tileOrder by remember(layoutOrientation, tileIds) {
        mutableStateOf(readHomeTileOrder(prefs, layoutOrientation, tileIds))
    }
    var tileSizes by remember(layoutOrientation, tileIds) {
        mutableStateOf(readHomeTileSizes(prefs, layoutOrientation, tileIds))
    }
    var tilePositions by remember(layoutOrientation, tileIds) {
        val initialSizes = readHomeTileSizes(prefs, layoutOrientation, tileIds)
        mutableStateOf(initialTilePositions(tileIds, initialSizes, prefs, layoutOrientation, gridColumns))
    }
    // Apply app-drawer tile additions to Compose state without restarting the launcher.

    val homeRefreshVersion by HomeTileRefreshSignal.version.collectAsState()
    LaunchedEffect(homeRefreshVersion, clockWidgetEnabled, musicWidgetEnabled, layoutOrientation, tileIds) {
        val refreshedApps = prefs.getString("pinned_apps", "").orEmpty()
            .split(",").filter(String::isNotBlank).map { "app:$it" }
        val refreshedFolders = prefs.getString("folders", "").orEmpty()
            .split(",").filter(String::isNotBlank).map { "folder:$it" }
        val refreshedShortcuts = prefs.getString("home_shortcut_ids", "").orEmpty().split(",").filter(String::isNotBlank).map { "shortcut:$it" }
        val refreshedIds = fixedIds + refreshedApps + refreshedFolders + refreshedShortcuts
        val completeOrder = readHomeTileOrder(prefs, layoutOrientation, refreshedIds)
        val refreshedSizes = readHomeTileSizes(prefs, layoutOrientation, refreshedIds)
        tileOrder = completeOrder
        tileSizes = refreshedSizes
        val refreshedPositions = initialTilePositions(refreshedIds, refreshedSizes, prefs, layoutOrientation, gridColumns)
        tilePositions = refreshedPositions
        saveHomeTileLayout(prefs, layoutOrientation, completeOrder, refreshedSizes, refreshedPositions)
    }
    // Remove tile and folder records for uninstalled apps, including in-memory state.
    LaunchedEffect(apps) {
        if (apps.isEmpty()) return@LaunchedEffect
        val installed = apps.mapTo(hashSetOf<String>()) { it.packageName }
        val gone = withContext(Dispatchers.IO) {
            storedPackages(prefs).filter { it !in installed && !isPackageInstalled(context, it) }.toSet()
        }
        if (gone.isEmpty()) return@LaunchedEffect
        pruneRemovedPackages(prefs, gone)
        val goneIds = gone.mapTo(hashSetOf<String>()) { "app:$it" }
        tileOrder = tileOrder.filterNot { it in goneIds }
        tileSizes = tileSizes - goneIds
        tilePositions = tilePositions - goneIds
        HomeTileRefreshSignal.requestRefresh()
    }
    var menuTarget by remember { mutableStateOf<String?>(null) }
    var openFolder by remember { mutableStateOf<String?>(null) }
    var openFolderSourceBounds by remember { mutableStateOf<Rect?>(null) }
    val folderTileBounds = remember { mutableStateMapOf<String, Rect>() }
    var hoveredDropTarget by remember { mutableStateOf<String?>(null) }
    var renameFolder by remember { mutableStateOf<String?>(null) }
    val homeGridOriginScreen = remember { mutableStateOf(Offset.Zero) }
    var homeGridCellPx by remember { mutableFloatStateOf(0f) }
    var homeGridStepPx by remember { mutableFloatStateOf(0f) }
    // Remove empty folders and dissolve ordinary folders with one remaining app.
    // Dedicated Recent Apps / Shortcuts folders retain their special identity.
    LaunchedEffect(openFolder, homeRefreshVersion) {
        if (openFolder != null) return@LaunchedEffect
        val folders = prefs.getString("folders", "").orEmpty().split(",").filter(String::isNotBlank)
        val empty = folders.filter { folder ->
            prefs.getString("folder_apps:$folder", "").orEmpty().split(",").none(String::isNotBlank) &&
                prefs.getString("folder_shortcut_ids:$folder", "").orEmpty().split(",").none(String::isNotBlank)
        }
        val promotions = linkedMapOf<String, String>()
        folders.filterNot { it in empty || it in setOf("latest_apps_auto", "shortcuts_auto") }.forEach { folder ->
            val members = prefs.getString("folder_apps:$folder", "").orEmpty()
                .split(",").filter(String::isNotBlank).distinct()
            val shortcutIds = prefs.getString("folder_shortcut_ids:$folder", "").orEmpty()
                .split(",").filter(String::isNotBlank)
            if (members.size == 1 && shortcutIds.isEmpty()) promotions[folder] = members.single()
        }
        val removedFolders = (empty + promotions.keys).toSet()
        if (removedFolders.isEmpty()) return@LaunchedEffect

        val remainingFolders = folders.filterNot { it in removedFolders }
        val pinned = (prefs.getString("pinned_apps", "").orEmpty().split(",")
            .filter(String::isNotBlank) + promotions.values).distinct()
        val edit = prefs.edit()
            .putString("folders", remainingFolders.joinToString(","))
            .putString("pinned_apps", pinned.joinToString(","))

        HomeLayoutOrientation.values().forEach { orientation ->
            val orderKey = homeLayoutOrderKey(orientation)
            val oldOrder = prefs.getString(orderKey, "").orEmpty().split(",").filter(String::isNotBlank)
            val nextOrder = oldOrder.mapNotNull { id ->
                if (id in empty.map { "folder:$it" }) null
                else {
                    val folderId = id.removePrefix("folder:")
                    promotions[folderId]?.let { "app:$it" } ?: id
                }
            }.distinct()
            edit.putString(orderKey, nextOrder.joinToString(","))
            promotions.forEach { (folder, packageName) ->
                val folderTile = "folder:$folder"
                val appTile = "app:$packageName"
                prefs.getString(homeLayoutPositionKey(orientation, folderTile), null)?.let {
                    edit.putString(homeLayoutPositionKey(orientation, appTile), it)
                }
                edit.putString(homeLayoutSizeKey(orientation, appTile), "1x1")
            }
        }
        removedFolders.forEach { folder ->
            removeFolderMetadata(prefs, edit, folder)
            removeHomeTileLayoutData(edit, "folder:$folder")
        }
        edit.apply()

        val emptyTiles = empty.mapTo(hashSetOf<String>()) { "folder:$it" }
        val nextOrder = tileOrder.mapNotNull { id ->
            if (id in emptyTiles) null
            else {
                val folderId = id.removePrefix("folder:")
                promotions[folderId]?.let { "app:$it" } ?: id
            }
        }.distinct()
        val nextSizes = (tileSizes - removedFolders.map { "folder:$it" }.toSet()) +
            promotions.values.associate { "app:$it" to "1x1" }
        val nextPositions = (tilePositions - removedFolders.map { "folder:$it" }.toSet()).toMutableMap()
        promotions.forEach { (folder, packageName) ->
            val folderTile = "folder:$folder"
            val folderPosition = tilePositions[folderTile]
            if (folderPosition != null) nextPositions["app:$packageName"] = folderPosition
        }
        tileOrder = nextOrder
        tileSizes = nextSizes
        tilePositions = nextPositions
        saveHomeTileLayout(prefs, layoutOrientation, nextOrder, nextSizes, nextPositions)
        HomeTileRefreshSignal.requestRefresh()
    }
    var folderNameDraft by remember { mutableStateOf("") }
    var availableRows by remember(layoutOrientation) { mutableIntStateOf(prefs.getInt("${layoutOrientation.storageKey}_grid_rows", if (layoutOrientation == HomeLayoutOrientation.LANDSCAPE) 4 else 8)) }

    fun moveFolderAppToHome(folderId: String, app: LaunchableApp, dropCenterOnScreen: Offset? = null) {
        val folderTileId = "folder:$folderId"
        val appTileId = "app:${app.packageName}"
        val currentMembers = prefs.getString("folder_apps:$folderId", "").orEmpty()
            .split(",").filter(String::isNotBlank).distinct()
        if (app.packageName !in currentMembers) return

        val remainingMembers = currentMembers - app.packageName
        val shortcutIds = prefs.getString("folder_shortcut_ids:$folderId", "").orEmpty()
            .split(",").filter(String::isNotBlank)
        val dedicatedFolder = folderId == "latest_apps_auto" || folderId == "shortcuts_auto"
        val removeFolder = remainingMembers.isEmpty() && shortcutIds.isEmpty()
        val promoteRemaining = !dedicatedFolder && remainingMembers.size == 1 && shortcutIds.isEmpty()
        val folderPosition = tilePositions[folderTileId]
            ?: prefs.getString(homeLayoutPositionKey(layoutOrientation, folderTileId), null)
                ?.split(",")?.mapNotNull(String::toIntOrNull)
                ?.takeIf { it.size == 2 }?.let { TilePosition(it[0], it[1]) }
            ?: TilePosition(0, 0)

        val nextOrder = tileOrder.toMutableList()
        val folderIndex = nextOrder.indexOf(folderTileId)
        if (removeFolder && folderIndex >= 0) {
            nextOrder[folderIndex] = appTileId
        } else if (promoteRemaining) {
            val promotedId = "app:${remainingMembers.single()}"
            if (folderIndex >= 0) nextOrder[folderIndex] = promotedId
            else if (promotedId !in nextOrder) nextOrder.add(promotedId)
            if (appTileId !in nextOrder) nextOrder.add(appTileId)
        } else if (appTileId !in nextOrder) {
            nextOrder.add(appTileId)
        }

        val baseSizes = if (removeFolder || promoteRemaining) tileSizes - folderTileId else tileSizes
        val nextSizes = (baseSizes + (appTileId to "1x1")).toMutableMap()
        val seedPositions = (
            if (removeFolder || promoteRemaining) tilePositions - folderTileId else tilePositions
        ).toMutableMap()
        if (promoteRemaining) {
            val promotedId = "app:${remainingMembers.single()}"
            seedPositions[promotedId] = folderPosition
            nextSizes[promotedId] = "1x1"
        }

        val requestedPosition = dropCenterOnScreen?.let { screen ->
            if (homeGridCellPx > 0f && homeGridStepPx > 0f) {
                val relative = screen - homeGridOriginScreen.value
                TilePosition(
                    ((relative.x - homeGridCellPx / 2f) / homeGridStepPx).roundToInt()
                        .coerceIn(0, gridColumns - 1),
                    ((relative.y - homeGridCellPx / 2f) / homeGridStepPx).roundToInt().coerceAtLeast(0)
                )
            } else null
        } ?: if (removeFolder) folderPosition else {
            findFirstFreePositionWithinRows(appTileId, nextSizes, seedPositions, availableRows, gridColumns)
        }

        if (requestedPosition == null) {
            Toast.makeText(context, context.getString(R.string.home_full_remove_tile), Toast.LENGTH_SHORT).show()
            return
        }
        val freePosition = findFreePositionWithinRows(
            appTileId, requestedPosition, nextSizes, seedPositions, availableRows, gridColumns
        )
        if (freePosition == null) {
            Toast.makeText(context, context.getString(R.string.home_full_remove_tile), Toast.LENGTH_SHORT).show()
            return
        }
        seedPositions[appTileId] = freePosition
        val nextPositions = placeTilePositionsWithinRows(
            nextOrder, nextSizes, seedPositions, availableRows, columns = gridColumns
        )
        if (nextPositions.size < nextOrder.size) {
            Toast.makeText(context, context.getString(R.string.home_full_remove_tile), Toast.LENGTH_SHORT).show()
            return
        }

        val packagesToPin = listOf(app.packageName) +
            (if (promoteRemaining) listOf(remainingMembers.single()) else emptyList())
        val pins = (prefs.getString("pinned_apps", "").orEmpty().split(",")
            .filter(String::isNotBlank) + packagesToPin).distinct()
        val edit = prefs.edit().putString("pinned_apps", pins.joinToString(","))
        if (removeFolder || promoteRemaining) {
            val folders = prefs.getString("folders", "").orEmpty().split(",")
                .filter { it.isNotBlank() && it != folderId }
            edit.putString("folders", folders.joinToString(","))
            removeFolderMetadata(prefs, edit, folderId)
            removeHomeTileLayoutData(edit, folderTileId)
        } else {
            edit.putString("folder_apps:$folderId", remainingMembers.joinToString(","))
        }
        HomeLayoutOrientation.values().forEach { orientation ->
            edit.putString(homeLayoutSizeKey(orientation, appTileId), "1x1")
            val savedFolderPosition = prefs.getString(homeLayoutPositionKey(orientation, folderTileId), null)
            if (removeFolder && orientation != layoutOrientation && savedFolderPosition != null) {
                edit.putString(homeLayoutPositionKey(orientation, appTileId), savedFolderPosition)
            }
            if (promoteRemaining) {
                val promotedId = "app:${remainingMembers.single()}"
                edit.putString(homeLayoutSizeKey(orientation, promotedId), "1x1")
                if (savedFolderPosition != null) {
                    edit.putString(homeLayoutPositionKey(orientation, promotedId), savedFolderPosition)
                }
            }
        }
        edit.apply()

        tileOrder = nextOrder
        tileSizes = nextSizes
        tilePositions = nextPositions
        saveHomeTileLayout(prefs, layoutOrientation, nextOrder, nextSizes, nextPositions)
        openFolder = null
        openFolderSourceBounds = null
        HomeTileRefreshSignal.requestRefresh()
    }

    fun moveFolderShortcutToHome(folderId: String, shortcutId: String, dropCenterOnScreen: Offset? = null) {
        val currentShortcuts = prefs.getString("folder_shortcut_ids:$folderId", "").orEmpty()
            .split(",").filter(String::isNotBlank).distinct()
        if (shortcutId !in currentShortcuts) return
        val remainingShortcuts = currentShortcuts - shortcutId
        val remainingApps = prefs.getString("folder_apps:$folderId", "").orEmpty()
            .split(",").filter(String::isNotBlank).distinct()
        val folderTileId = "folder:$folderId"
        val shortcutTileId = "shortcut:$shortcutId"
        val dedicatedFolder = folderId == "latest_apps_auto" || folderId == "shortcuts_auto"
        val removeFolder = !dedicatedFolder && remainingApps.isEmpty() && remainingShortcuts.isEmpty()
        val nextOrder = tileOrder.toMutableList()
        if (removeFolder) nextOrder.remove(folderTileId)
        if (shortcutTileId !in nextOrder) nextOrder.add(shortcutTileId)
        val nextSizes = (if (removeFolder) tileSizes - folderTileId else tileSizes) + (shortcutTileId to "1x1")
        val seedPositions = (if (removeFolder) tilePositions - folderTileId else tilePositions).toMutableMap()
        val requested = dropCenterOnScreen?.let { screen ->
            if (homeGridCellPx > 0f && homeGridStepPx > 0f) {
                val relative = screen - homeGridOriginScreen.value
                TilePosition(
                    ((relative.x - homeGridCellPx / 2f) / homeGridStepPx).roundToInt().coerceIn(0, gridColumns - 1),
                    ((relative.y - homeGridCellPx / 2f) / homeGridStepPx).roundToInt().coerceAtLeast(0)
                )
            } else null
        } ?: findFirstFreePositionWithinRows(shortcutTileId, nextSizes, seedPositions, availableRows, gridColumns)
        if (requested == null) {
            Toast.makeText(context, context.getString(R.string.home_full_remove_tile), Toast.LENGTH_SHORT).show()
            return
        }
        val free = findFreePositionWithinRows(shortcutTileId, requested, nextSizes, seedPositions, availableRows, gridColumns)
        if (free == null) {
            Toast.makeText(context, context.getString(R.string.home_full_remove_tile), Toast.LENGTH_SHORT).show()
            return
        }
        seedPositions[shortcutTileId] = free
        val nextPositions = placeTilePositionsWithinRows(nextOrder, nextSizes, seedPositions, availableRows, columns = gridColumns)
        if (nextPositions.size < nextOrder.size) {
            Toast.makeText(context, context.getString(R.string.home_full_remove_tile), Toast.LENGTH_SHORT).show()
            return
        }
        val homeShortcutIds = (prefs.getString("home_shortcut_ids", "").orEmpty().split(",").filter(String::isNotBlank) + shortcutId).distinct()
        val edit = prefs.edit().putString("folder_shortcut_ids:$folderId", remainingShortcuts.joinToString(","))
            .putString("home_shortcut_ids", homeShortcutIds.joinToString(","))
            .remove("folder_shortcut_pos:$folderId:$shortcutId")
        if (removeFolder) {
            val folders = prefs.getString("folders", "").orEmpty().split(",").filter { it.isNotBlank() && it != folderId }
            edit.putString("folders", folders.joinToString(","))
            removeFolderMetadata(prefs, edit, folderId)
            removeHomeTileLayoutData(edit, folderTileId)
        }
        HomeLayoutOrientation.values().forEach { orientation ->
            edit.putString(homeLayoutSizeKey(orientation, shortcutTileId), "1x1")
            val savedFolderPosition = prefs.getString(homeLayoutPositionKey(orientation, folderTileId), null)
            if (removeFolder && orientation != layoutOrientation && savedFolderPosition != null) {
                edit.putString(homeLayoutPositionKey(orientation, shortcutTileId), savedFolderPosition)
            }
        }
        edit.apply()
        tileOrder = nextOrder
        tileSizes = nextSizes
        tilePositions = nextPositions
        saveHomeTileLayout(prefs, layoutOrientation, nextOrder, nextSizes, nextPositions)
        openFolder = null
        openFolderSourceBounds = null
        HomeTileRefreshSignal.requestRefresh()
    }

    // First-install starter layout. Existing user layouts are never overwritten.
    LaunchedEffect(apps, availableRows, clockWidgetEnabled, musicWidgetEnabled) {
        if (apps.isEmpty()) return@LaunchedEffect
        if (prefs.getBoolean("starter_layout_v1_applied", false)) return@LaunchedEffect
        val existingPins = prefs.getString("pinned_apps", "").orEmpty().split(",").filter(String::isNotBlank)
        val existingFolders = prefs.getString("folders", "").orEmpty().split(",").filter(String::isNotBlank)
        if (existingPins.isNotEmpty() || existingFolders.isNotEmpty()) {
            prefs.edit().putBoolean("starter_layout_v1_applied", true).apply()
            return@LaunchedEffect
        }

        fun findApp(packages: List<String>, labelHints: List<String>): LaunchableApp? {
            return apps.firstOrNull { it.packageName in packages }
                ?: apps.firstOrNull { app ->
                    val label = app.label.lowercase(appLocale)
                    labelHints.any { hint -> label.contains(hint.lowercase(appLocale)) }
                }
        }

        val phone = findApp(
            listOf("com.google.android.dialer", "com.android.dialer", "com.samsung.android.dialer",
                "com.sec.android.app.dialertab", "com.oneplus.dialer", "com.miui.dialer", "com.oplus.dialer"),
            listOf("telefon", "phone", "dialer")
        )
        val messages = findApp(
            listOf("com.google.android.apps.messaging", "com.samsung.android.messaging",
                "com.android.messaging", "com.android.mms"),
            listOf("mesajlar", "messages", "messaging")
        )
        val settings = findApp(listOf("com.android.settings", "com.google.android.settings.intelligence"), listOf("ayarlar", "settings"))
        val camera = findApp(
            listOf("com.android.camera", "com.android.camera2", "com.sec.android.app.camera",
                "com.google.android.GoogleCamera", "com.miui.camera", "com.oplus.camera"),
            listOf("kamera", "camera")
        )
        val contacts = findApp(
            listOf("com.google.android.contacts", "com.android.contacts", "com.samsung.android.contacts"),
            listOf("kişiler", "contacts")
        )
        val playStore = findApp(listOf("com.android.vending"), listOf("play store"))
        val gallery = findApp(
            listOf("com.google.android.apps.photos", "com.sec.android.gallery3d", "com.miui.gallery",
                "com.android.gallery3d", "com.oneplus.gallery"),
            listOf("fotoğraflar", "photos", "galeri", "gallery")
        )
        val chrome = findApp(listOf("com.android.chrome"), listOf("chrome"))
        val youtube = findApp(listOf("com.google.android.youtube"), listOf("youtube"))

        // Requested bottom row, left to right: Phone, Messages, Settings,
        // Camera, Contacts, Play Store. Each app tile is 1x1.
        val bottomApps = listOf(phone, messages, settings, camera, contacts, playStore).filterNotNull().distinctBy { it.packageName }
        val upperApps = listOf(gallery, chrome, youtube).filterNotNull().distinctBy { it.packageName }
            .filterNot { app -> bottomApps.any { it.packageName == app.packageName } }

        val appIds = (bottomApps + upperApps).map { "app:${it.packageName}" }
        if (appIds.isEmpty()) {
            prefs.edit().putBoolean("starter_layout_v1_applied", true).apply()
            return@LaunchedEffect
        }

        val fixedIds = listOfNotNull("weather".takeIf { clockWidgetEnabled }, "music".takeIf { musicWidgetEnabled })
        val allIds = fixedIds + appIds
        val sizes = allIds.associateWith { id ->
            prefs.getString(homeLayoutSizeKey(layoutOrientation, id), defaultHomeTileSize(id))!!
        }
        val positions = linkedMapOf<String, TilePosition>()
        // Keep enabled widgets at their existing saved locations.
        val widgetPositions = initialTilePositions(fixedIds, sizes, prefs, layoutOrientation, gridColumns)
        positions.putAll(widgetPositions)

        val bottomStart = ((gridColumns - bottomApps.size) / 2).coerceAtLeast(0)
        bottomApps.forEachIndexed { index, app ->
            positions["app:${app.packageName}"] = TilePosition(bottomStart + index, (availableRows - 1).coerceAtLeast(0))
        }
        upperApps.forEach { app ->
            val id = "app:${app.packageName}"
            val next = findFirstFreePositionWithinRows(id, sizes, positions, availableRows, gridColumns)
            if (next != null) positions[id] = next
        }

        val finalIds = fixedIds + (bottomApps + upperApps).map { "app:${it.packageName}" }
        val finalPositions = placeTilePositionsWithinRows(finalIds, sizes, positions, availableRows, columns = gridColumns)
        prefs.edit()
            .putString("pinned_apps", (bottomApps + upperApps).joinToString(",") { it.packageName })
            .putBoolean("starter_layout_v1_applied", true)
            .apply()
        tileOrder = finalIds
        tileSizes = sizes
        tilePositions = finalPositions
        saveHomeTileLayout(prefs, layoutOrientation, finalIds, sizes, finalPositions)
        HomeTileRefreshSignal.requestRefresh()
    }

    val musicSnapshot by MediaPlaybackStore.snapshot.collectAsState()
    val hasMediaAccess by MediaPlaybackStore.accessEnabled.collectAsState()
    val notificationCounts by NotificationBadgeStore.counts.collectAsState()
    val notificationTileFeeds by NotificationTileStore.feeds.collectAsState()
    var now by remember { mutableStateOf(Date()) }
    LaunchedEffect(Unit) { while (true) { now = Date(); delay(30_000) } }
    val time = SimpleDateFormat("HH:mm", Locale.getDefault()).format(now)
    val date = SimpleDateFormat("d MMMM EEEE", appLocale).format(now)
    val longDate = SimpleDateFormat("d MMMM yyyy EEEE", appLocale).format(now)
    TurnstileEffect()
    LiquidGlassScreen(drawWallpaper = false) {
    androidx.compose.runtime.CompositionLocalProvider(
        LocalLauncherForegroundColor provides liquidGlassForegroundColor(LocalAppearance.current.photo)
    ) {
    Column(Modifier.fillMaxSize().modernOverlay().padding(horizontal = 18.dp, vertical = 28.dp)) {
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val gap = 8.dp
            val cell = (maxWidth - gap * (gridColumns - 1)) / gridColumns
            val unitStep = cell + gap
            val rowCount = ((maxHeight + gap) / unitStep).toInt().coerceAtLeast(1)
            val boundedPositions = remember(tileOrder, tileSizes, tilePositions, rowCount, layoutOrientation, gridColumns) {
                placeTilePositionsWithinRows(tileOrder, tileSizes, tilePositions, rowCount, columns = gridColumns)
            }
            LaunchedEffect(rowCount, layoutOrientation) {
                availableRows = rowCount
                prefs.edit().putInt("${layoutOrientation.storageKey}_grid_rows", rowCount).apply()
                onGridRowsChanged(rowCount)
            }
            LaunchedEffect(boundedPositions, layoutOrientation) {
                if (boundedPositions != tilePositions) {
                    tilePositions = boundedPositions
                    saveHomeTileLayout(prefs, layoutOrientation, tileOrder, tileSizes, boundedPositions)
                }
            }
            val density = androidx.compose.ui.platform.LocalDensity.current
            val unitStepPx = with(density) { unitStep.toPx() }
            val gridOrigin = remember { mutableStateOf(Offset.Zero) }
            val gridBounds = remember { mutableStateOf(Rect.Zero) }
            val isTileAt: (Offset) -> Boolean = { point ->
                tileOrder.any { id ->
                    val position = boundedPositions[id] ?: return@any false
                    val (span, heightUnits) = tileUnits(id, tileSizes, gridColumns)
                    val left = unitStep * position.x
                    val top = unitStep * position.y
                    val tileWidth = cell * span + gap * (span - 1)
                    val tileHeight = cell * heightUnits + gap * (heightUnits - 1)
                    val leftPx = with(density) { left.toPx() }
                    val topPx = with(density) { top.toPx() }
                    val rightPx = with(density) { (left + tileWidth).toPx() }
                    val bottomPx = with(density) { (top + tileHeight).toPx() }
                    point.x in leftPx..rightPx && point.y in topPx..bottomPx
                }
            }
            Box(
                Modifier.fillMaxSize()
                    // Don't clip tiles at the edges while they animate.
                    .graphicsLayer { clip = Turnstile.phase == TurnstilePhase.IDLE }
                    .pointerInput(tileOrder, tileSizes, boundedPositions, onDoubleTapEmptySpace) {
                        detectTapGestures(onDoubleTap = { tap ->
                            if (!isTileAt(tap)) onDoubleTapEmptySpace()
                        })
                    }
                    .pointerInput(tileOrder, tileSizes, boundedPositions, onEmptySpaceLongPress) {
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false)
                            var moved = false
                            var released = false
                            val completed = withTimeoutOrNull(1_000L) {
                                while (true) {
                                    val event = awaitPointerEvent()
                                    val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                    if (!change.pressed) {
                                        released = true
                                        return@withTimeoutOrNull false
                                    }
                                    if ((change.position - down.position).getDistance() > viewConfiguration.touchSlop) {
                                        moved = true
                                        return@withTimeoutOrNull false
                                    }
                                }
                                false
                            }
                            if (completed == null && !released && !moved && !isTileAt(down.position)) {
                                onEmptySpaceLongPress()
                            }
                        }
                    }
                    .onGloballyPositioned { coords ->
                        gridOrigin.value = coords.localToRoot(Offset.Zero)
                        homeGridOriginScreen.value = coords.localToScreen(Offset.Zero)
                        homeGridCellPx = with(density) { cell.toPx() }
                        homeGridStepPx = with(density) { unitStep.toPx() }
                        val origin = gridOrigin.value
                        gridBounds.value = Rect(origin.x, origin.y, origin.x + coords.size.width, origin.y + coords.size.height)
                    }
            ) {
                        tileOrder.filter { it in boundedPositions }.forEach { id ->
                            val dims = tileSizes[id] ?: "2x2"
                            val dimensions = dims.split('x')
                            val span = dimensions[0].toIntOrNull() ?: 2
                            val heightUnits = dimensions.getOrNull(1)?.toIntOrNull() ?: 2
                            val width = cell * span + gap * (span - 1)
                            val height = cell * heightUnits + gap * (heightUnits - 1)
                            val appIconSize = minOf(width, height) * 0.42f
                            val position = boundedPositions[id] ?: TilePosition(0, 0)
                            val left = unitStep * position.x
                            val top = unitStep * position.y
                            val pinned = if (id.startsWith("app:")) apps.firstOrNull { it.packageName == id.removePrefix("app:") } else null
                            val folderId = if (id.startsWith("folder:")) id.removePrefix("folder:") else null
                            val shortcutId = if (id.startsWith("shortcut:")) id.removePrefix("shortcut:") else null
                            val folderMembers = folderId?.let { prefs.getString("folder_apps:$it", "").orEmpty().split(",").filter(String::isNotBlank) }.orEmpty()
                            Box(
                                Modifier.offset(x = left, y = top).onGloballyPositioned { coords ->
                                    if (folderId != null) {
                                        val screenTopLeft = coords.localToScreen(Offset.Zero)
                                        folderTileBounds[folderId] = Rect(
                                            screenTopLeft.x,
                                            screenTopLeft.y,
                                            screenTopLeft.x + coords.size.width,
                                            screenTopLeft.y + coords.size.height
                                        )
                                    }
                                }.turnstile(id)
                            ) {
                            DragReorderTile(
                                id,
                                width,
                                height,
                                dragBounds = gridBounds.value,
                                isDropTarget = hoveredDropTarget == id,
                                onDragPosition = { center ->
                                    if (center == null || !id.startsWith("app:")) {
                                        hoveredDropTarget = null
                                    } else {
                                        hoveredDropTarget = tileOrder.firstOrNull { other ->
                                            if (other == id || (!other.startsWith("app:") && !other.startsWith("folder:"))) return@firstOrNull false
                                            val otherPosition = boundedPositions[other] ?: return@firstOrNull false
                                            val (otherSpan, otherHeight) = tileUnits(other, tileSizes, gridColumns)
                                            val left = gridOrigin.value.x + unitStepPx * otherPosition.x
                                            val top = gridOrigin.value.y + unitStepPx * otherPosition.y
                                            val otherWidthPx = with(density) { (cell * otherSpan + gap * (otherSpan - 1)).toPx() }
                                            val otherHeightPx = with(density) { (cell * otherHeight + gap * (otherHeight - 1)).toPx() }
                                            center.x in left..(left + otherWidthPx) && center.y in top..(top + otherHeightPx)
                                        }
                                    }
                                },
                                onTileDrag = onTileDrag,
                                layoutLocked = layoutLocked,
                                onClick = {
                                if (id == "weather" && !layoutLocked) menuTarget = id
                                else if (folderId != null) {
                                    openFolderSourceBounds = folderTileBounds[folderId]
                                    openFolder = folderId
                                }
                                else if (shortcutId != null) {
                                    if (!PinnedShortcutStore.launch(context, shortcutId)) {
                                        Toast.makeText(context, context.getString(R.string.shortcut_launch_failed), Toast.LENGTH_SHORT).show()
                                    }
                                }
                                else pinned?.let { context.packageManager.getLaunchIntentForPackage(it.packageName)?.let { intent -> Turnstile.open(id, intent) } }
                            },
                                onLongPress = { if (pinned != null || shortcutId != null || folderId != null || id == "weather" || id == "music") menuTarget = id },
                                onDrop = { target ->
                                val x = ((target.x - gridOrigin.value.x - with(density) { width.toPx() } / 2f) / unitStepPx).roundToInt().coerceIn(0, gridColumns - span)
                                val y = ((target.y - gridOrigin.value.y - with(density) { height.toPx() } / 2f) / unitStepPx).roundToInt().coerceAtLeast(0)
                                val requested = TilePosition(x, y)
                                val dropTarget = if (id.startsWith("app:")) tileOrder.firstOrNull { other ->
                                    other != id && (other.startsWith("app:") || other.startsWith("folder:")) && boundedPositions[other]?.let { overlaps(requested, tileUnits(id, tileSizes, gridColumns), it, tileUnits(other, tileSizes, gridColumns)) } == true
                                } else null
                                if (dropTarget?.startsWith("folder:") == true) {
                                    val folderKey = dropTarget.removePrefix("folder:")
                                    val memberPackage = id.removePrefix("app:")
                                    val members = (prefs.getString("folder_apps:$folderKey", "").orEmpty().split(",").filter(String::isNotBlank) + memberPackage).distinct()
                                    val nextOrder = tileOrder.filterNot { it == id }
                                    val nextSizes = tileSizes - id
                                    val nextPositions = boundedPositions - id
                                    val pins = prefs.getString("pinned_apps", "").orEmpty().split(",").filter { it.isNotBlank() && it != memberPackage }
                                    val edit = prefs.edit().putString("folder_apps:$folderKey", members.joinToString(","))
                                        .putString("pinned_apps", pins.joinToString(","))
                                    removeHomeTileLayoutData(edit, id)
                                    edit.apply()
                                    tileOrder = nextOrder
                                    tileSizes = nextSizes
                                    tilePositions = nextPositions
                                    saveHomeTileLayout(prefs, layoutOrientation, nextOrder, nextSizes, nextPositions)
                                    HomeTileRefreshSignal.requestRefresh()
                                } else if (dropTarget != null) {
                                    val newFolder = "folder:${System.currentTimeMillis()}"
                                    val members = listOf(id.removePrefix("app:"), dropTarget.removePrefix("app:"))
                                    val nextOrder = (tileOrder - id - dropTarget) + newFolder
                                    val nextSizes = (tileSizes - id - dropTarget) + (newFolder to "1x1")
                                    val seedPositions = (boundedPositions - id - dropTarget) + (newFolder to (boundedPositions[dropTarget] ?: requested))
                                    val nextPositions = placeTilePositionsWithinRows(nextOrder, nextSizes, seedPositions, rowCount, newFolder, seedPositions.getValue(newFolder), gridColumns)
                                    if (newFolder !in nextPositions) {
                                        Toast.makeText(context, context.getString(R.string.home_no_space_folder), Toast.LENGTH_SHORT).show()
                                        return@DragReorderTile
                                    }
                                    val pins = prefs.getString("pinned_apps", "").orEmpty().split(",").filter { it.isNotBlank() && it !in members }
                                    val folderKey = newFolder.removePrefix("folder:")
                                    val folders = prefs.getString("folders", "").orEmpty().split(",").filter(String::isNotBlank) + folderKey
                                    val folderEdit = prefs.edit()
                                        .putString("pinned_apps", pins.joinToString(","))
                                        .putString("folders", folders.joinToString(","))
                                        .putString("folder_apps:$folderKey", members.joinToString(","))
                                        .putString("folder_name:$folderKey", context.getString(R.string.folder_default))
                                    removeHomeTileLayoutData(folderEdit, id)
                                    removeHomeTileLayoutData(folderEdit, dropTarget)
                                    folderEdit.apply()
                                    tileOrder = nextOrder
                                    tileSizes = nextSizes
                                    tilePositions = nextPositions
                                    saveHomeTileLayout(prefs, layoutOrientation, nextOrder, nextSizes, nextPositions)
                                    HomeTileRefreshSignal.requestRefresh()
                                } else {
                                    tilePositions = placeTilePositionsWithinRows(tileOrder, tileSizes, tilePositions, rowCount, id, requested, gridColumns)
                                    val ordered = tileOrder.sortedWith(compareBy<String> { tilePositions[it]?.y ?: 0 }.thenBy { tilePositions[it]?.x ?: 0 })
                                    tileOrder = ordered
                                    saveHomeTileLayout(prefs, layoutOrientation, ordered, tileSizes, tilePositions)
                                }
                            }) {
                                when (id) {
                                    "weather" -> WeatherClockTile(
                                        time, date, longDate, weatherLocation, weatherTemperature, weatherIcon, weatherInfo,
                                        isLarge = layoutOrientation == HomeLayoutOrientation.PORTRAIT && dims == "6x3", transparentBackground = weatherTransparentBackground,
                                        style = weatherWidgetStyle,
                                        tileBackground = tileBackground, modifier = Modifier.fillMaxSize()
                                    )
                                    "music" -> MusicTile(
                                        snapshot = musicSnapshot,
                                        hasAccess = hasMediaAccess,
                                        tileBackground = tileBackground,
                                        transparentBackground = false,
                                        isCompact = dims == "2x2",
                                        modifier = Modifier.fillMaxSize(),
                                        onEnableAccess = { context.launchSafely(Intent(android.provider.Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS), R.string.notification_settings_open_failed) },
                                        onOpenMediaApp = {
                                            val pkg = musicSnapshot.packageName.ifBlank { "com.google.android.apps.youtube.music" }
                                            context.packageManager.getLaunchIntentForPackage(pkg)?.let { intent -> Turnstile.open(id, intent) }
                                        }
                                    )
                                    else -> if (folderId != null) FolderTile(
                                            folderMembers,
                                            apps,
                                            tileBackground,
                                            notificationCounts,
                                            folderIcon = folderId?.let { prefs.getString("folder_icon:$it", "") }.orEmpty(),
                                            modifier = Modifier.fillMaxSize()
                                        ) else if (shortcutId != null) {
                                        val iconFile = PinnedShortcutStore.iconFile(context, shortcutId)
                                        val shortcutBitmap = remember(shortcutId, iconFile?.lastModified()) {
                                            iconFile?.let { android.graphics.BitmapFactory.decodeFile(it.absolutePath)?.asImageBitmap() }
                                        }
                                        val (_, shortcutTint) = glassIconTint(tileBackground)
                                        Box(
                                            Modifier.fillMaxSize().liquidGlassSurface(
                                                shape = tileCornerShape,
                                                normalBrush = tileBackground.brush,
                                                tint = tileBackground.colors.firstOrNull() ?: Color.Transparent
                                            ).clip(tileCornerShape),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            if (shortcutBitmap != null) androidx.compose.foundation.Image(
                                                shortcutBitmap,
                                                PinnedShortcutStore.label(context, shortcutId),
                                                Modifier.size(appIconSize),
                                                contentScale = androidx.compose.ui.layout.ContentScale.Fit
                                            ) else Text("↗", color = shortcutTint, fontSize = (appIconSize.value * 0.65f).sp)
                                        }
                                    } else if (pinned != null) {
                                        val bitmap = remember(pinned.packageName, pinned.icon) { pinned.icon.toBitmap(96, 96).asImageBitmap() }
                                        val (tintPosition, iconTint) = glassIconTint(tileBackground)
                                        val frontContent: @Composable () -> Unit = {
                                            Box(
                                                Modifier.fillMaxSize().then(tintPosition).liquidGlassSurface(
                                                    shape = tileCornerShape,
                                                    normalBrush = tileBackground.brush,
                                                    tint = tileBackground.colors.firstOrNull() ?: Color.Transparent
                                                ).clip(tileCornerShape),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                androidx.compose.foundation.Image(
                                                    bitmap,
                                                    pinned.label,
                                                    Modifier.size(appIconSize),
                                                    contentScale = androidx.compose.ui.layout.ContentScale.Fit,
                                                    colorFilter = if (pinned.isLawnicon) androidx.compose.ui.graphics.ColorFilter.tint(iconTint) else null
                                                )
                                                NotificationBadge(notificationCounts[pinned.packageName] ?: 0, Modifier.align(Alignment.CenterEnd).padding(4.dp))
                                            }
                                        }
                                        val liveFeed = notificationTileFeeds[pinned.packageName]
                                        if ((dims == "2x2" || dims == "4x2") && liveFeed != null && liveFeed.items.isNotEmpty()) {
                                            NotificationFlipTile(
                                                packageName = pinned.packageName,
                                                appName = pinned.label,
                                                feed = liveFeed,
                                                tileBackground = tileBackground,
                                                shape = tileCornerShape,
                                                modifier = Modifier.fillMaxSize(),
                                                isWide = dims == "4x2",
                                                frontContent = frontContent
                                            )
                                        } else {
                                            frontContent()
                                        }
                                    } else Box(Modifier.fillMaxSize().clip(tileCornerShape).background(Color(0xFF111111)))
                                }
                            }
                            DropdownMenu(expanded = menuTarget == id, onDismissRequest = { menuTarget = null }) {
                                (if (folderId != null) listOf("1x1", "2x2", "4x2", "4x4") else if (id == "weather") {
                                    if (layoutOrientation == HomeLayoutOrientation.LANDSCAPE) listOf("1x1", "2x2", "4x2") else listOf("1x1", "2x2", "4x2", "6x3")
                                } else listOf("1x1", "2x2", "4x2")).forEach { option ->
                                    DropdownMenuItem(text = { Text(androidx.compose.ui.res.stringResource(R.string.tile_size_menu, option)) }, onClick = {
                                        val updatedSizes = tileSizes + (id to option)
                                        val updatedPositions = placeTilePositionsWithinRows(tileOrder, updatedSizes, tilePositions, rowCount, id, tilePositions[id] ?: TilePosition(0, 0), gridColumns)
                                        if (id !in updatedPositions) {
                                            Toast.makeText(context, context.getString(R.string.tile_size_does_not_fit), Toast.LENGTH_SHORT).show()
                                            menuTarget = null
                                            return@DropdownMenuItem
                                        }
                                        tileSizes = updatedSizes
                                        tilePositions = updatedPositions
                                        prefs.edit().putString(homeLayoutSizeKey(layoutOrientation, id), option).apply()
                                        val edit = prefs.edit()
                                        tilePositions.forEach { (key, pos) -> edit.putString(homeLayoutPositionKey(layoutOrientation, key), "${pos.x},${pos.y}") }
                                        edit.apply()
                                        menuTarget = null
                                    })
                                }
                                DropdownMenuItem(text = { Text(androidx.compose.ui.res.stringResource(R.string.remove_from_home)) }, onClick = {
                                    val folderMembersToRemove = folderId?.let {
                                        prefs.getString("folder_apps:$it", "").orEmpty().split(",").filter(String::isNotBlank).toSet()
                                    }.orEmpty()
                                    val childTileIds = folderMembersToRemove.mapTo(hashSetOf()) { "app:$it" }
                                    val removedTileIds = childTileIds + id
                                    val nextOrder = tileOrder.filterNot { it in removedTileIds }
                                    val nextSizes = tileSizes - removedTileIds
                                    val restoredPositions = placeTilePositionsWithinRows(
                                        nextOrder, nextSizes, tilePositions - removedTileIds, rowCount, columns = gridColumns
                                    )
                                    if (restoredPositions.size < nextOrder.size) {
                                        Toast.makeText(context, context.getString(R.string.folder_restore_no_space), Toast.LENGTH_SHORT).show()
                                        menuTarget = null
                                        return@DropdownMenuItem
                                    }
                                    val edit = prefs.edit().putString(homeLayoutOrderKey(layoutOrientation), nextOrder.joinToString(","))
                                    if (id == "weather") {
                                        edit.putBoolean("clock_widget_enabled", false)
                                        removeHomeTileLayoutData(edit, id)
                                        onClockWidgetChanged(false)
                                    } else if (id == "music") {
                                        edit.putBoolean("music_widget_enabled", false)
                                        removeHomeTileLayoutData(edit, id)
                                        onMusicWidgetChanged(false)
                                    } else if (id.startsWith("app:")) {
                                        val remaining = prefs.getString("pinned_apps", "").orEmpty().split(",")
                                            .filter { it.isNotBlank() && it != id.removePrefix("app:") }
                                        edit.putString("pinned_apps", remaining.joinToString(","))
                                        removeHomeTileLayoutData(edit, id)
                                    } else if (shortcutId != null) {
                                        PinnedShortcutStore.remove(context, shortcutId)
                                        removeHomeTileLayoutData(edit, id)
                                    } else if (folderId != null) {
                                        val folders = prefs.getString("folders", "").orEmpty().split(",")
                                            .filter { it.isNotBlank() && it != folderId }
                                        val shortcutIds = prefs.getString("folder_shortcut_ids:$folderId", "").orEmpty()
                                            .split(",").filter(String::isNotBlank)
                                        shortcutIds.forEach { PinnedShortcutStore.remove(context, it) }
                                        val remainingPins = prefs.getString("pinned_apps", "").orEmpty().split(",")
                                            .filter { it.isNotBlank() && it !in folderMembersToRemove }
                                        edit.putString("folders", folders.joinToString(","))
                                            .putString("pinned_apps", remainingPins.joinToString(","))
                                        removeFolderMetadata(prefs, edit, folderId)
                                        removeHomeTileLayoutData(edit, id)
                                        childTileIds.forEach { removeHomeTileLayoutData(edit, it) }
                                    }
                                    restoredPositions.forEach { (key, pos) ->
                                        edit.putString(homeLayoutPositionKey(layoutOrientation, key), "${pos.x},${pos.y}")
                                    }
                                    edit.apply()
                                    tileOrder = nextOrder
                                    tileSizes = nextSizes
                                    tilePositions = restoredPositions
                                    if (id.startsWith("app:") || id.startsWith("shortcut:") || folderId != null || id == "weather" || id == "music") {
                                        HomeTileRefreshSignal.requestRefresh()
                                    }
                                    menuTarget = null
                                })
                                if (folderId != null) DropdownMenuItem(text = { Text(androidx.compose.ui.res.stringResource(R.string.rename_folder)) }, onClick = {
                                    folderNameDraft = localizedFolderName(prefs.getString("folder_name:$folderId", null), context)
                                    renameFolder = folderId
                                    menuTarget = null
                                })
                                if (pinned != null) {
                                    DropdownMenuItem(text = { Text(androidx.compose.ui.res.stringResource(R.string.app_info_menu)) }, onClick = {
                                        context.launchSafely(Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${pinned.packageName}")), R.string.app_info_failed)
                                        menuTarget = null
                                    })
                                    DropdownMenuItem(text = { Text(androidx.compose.ui.res.stringResource(R.string.remove_app)) }, onClick = {
                                        context.launchSafely(Intent(Intent.ACTION_DELETE, Uri.parse("package:${pinned.packageName}")), R.string.uninstall_screen_failed)
                                        menuTarget = null
                                    })
                                }
                            }
                            }
                        }
            }
            if (boundedPositions.size < tileOrder.size) {
                Text(
                    androidx.compose.ui.res.stringResource(R.string.home_space_full),
                    color = launcherForegroundColor(),
                    fontSize = 12.sp,
                    modifier = Modifier.align(Alignment.BottomCenter).padding(8.dp).clip(RoundedCornerShape(3.dp))
                        .background(Color.Black.copy(alpha = 0.72f)).padding(horizontal = 10.dp, vertical = 6.dp)
                )
            }
        }
        openFolder?.let { folderId ->
            val members = prefs.getString("folder_apps:$folderId", "").orEmpty().split(",").filter(String::isNotBlank)
            FolderDialog(folderId, localizedFolderName(prefs.getString("folder_name:$folderId", null), context), members, apps, tileBackground.withAlpha(1f), notificationCounts, onDismiss = { openFolder = null; openFolderSourceBounds = null }, sourceBounds = openFolderSourceBounds, onRename = {
                folderNameDraft = localizedFolderName(prefs.getString("folder_name:$folderId", null), context)
                renameFolder = folderId
            }, onLaunch = { app ->
                // Close the folder before leaving the launcher. This prevents the
                // folder dialog from remaining open when the user returns.
                openFolder = null
                openFolderSourceBounds = null
                context.packageManager.getLaunchIntentForPackage(app.packageName)?.let { intent -> Turnstile.open("folder:$folderId", intent) }
            }, onMoveToHome = { app, dropCenterOnScreen ->
                moveFolderAppToHome(folderId, app, dropCenterOnScreen)
            }, onMoveShortcutToHome = { shortcutId, dropCenterOnScreen ->
                moveFolderShortcutToHome(folderId, shortcutId, dropCenterOnScreen)
            })
        }
        renameFolder?.let { folderId ->
            AlertDialog(
                onDismissRequest = { renameFolder = null },
                containerColor = Color(0xFF1C1C1C),
                titleContentColor = Color.White,
                textContentColor = Color.White,
                shape = RectangleShape,
                title = { Text(androidx.compose.ui.res.stringResource(R.string.folder_name_title)) },
                text = {
                    BasicTextField(
                        value = folderNameDraft,
                        onValueChange = { folderNameDraft = it },
                        singleLine = true,
                        cursorBrush = SolidColor(Color.White),
                        textStyle = androidx.compose.ui.text.TextStyle(color = Color.White, fontSize = 18.sp),
                        modifier = Modifier.fillMaxWidth()
                            .background(Color(0xFF2A2A2A))
                            .border(1.dp, Color.White.copy(alpha = 0.2f))
                            .padding(horizontal = 12.dp, vertical = 10.dp)
                    )
                },
                confirmButton = { TextButton(onClick = { prefs.edit().putString("folder_name:$folderId", folderNameDraft.ifBlank { context.getString(R.string.folder_default) }).apply(); renameFolder = null }) { Text(androidx.compose.ui.res.stringResource(R.string.folder_save)) } },
                dismissButton = { TextButton(onClick = { renameFolder = null }) { Text(androidx.compose.ui.res.stringResource(R.string.folder_cancel)) } }
            )
        }
    }
    }
    }
}
