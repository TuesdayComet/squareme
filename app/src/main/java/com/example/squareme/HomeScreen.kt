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

@Composable
internal fun HomeScreen(
    apps: List<LaunchableApp>,
    tileBackground: TileBackgroundOption,
    weatherLocation: String,
    weatherTemperature: String,
    weatherIcon: String,
    weatherTransparentBackground: Boolean,
    clockWidgetEnabled: Boolean,
    musicWidgetEnabled: Boolean,
    onClockWidgetChanged: (Boolean) -> Unit,
    onMusicWidgetChanged: (Boolean) -> Unit,
    onTileDrag: (Boolean) -> Unit,
    onGridRowsChanged: (Int) -> Unit
) {
    val context = LocalContext.current
    val prefs = remember(context) { context.getSharedPreferences("launcher", 0) }
    val appTiles = prefs.getString("pinned_apps", "").orEmpty().split(",").filter(String::isNotBlank).map { "app:$it" }
    val folderTiles = prefs.getString("folders", "").orEmpty().split(",").filter(String::isNotBlank).map { "folder:$it" }
    LaunchedEffect(Unit) {
        if (prefs.getInt("folder_tile_version", 0) < 1) {
            val upgrade = prefs.edit().putInt("folder_tile_version", 1)
            folderTiles.forEach { folder -> if (prefs.getString("size_$folder", null) == "2x2") upgrade.putString("size_$folder", "4x4") }
            upgrade.apply()
        }
    }
    // The clock and music widgets can be enabled or disabled in Settings.
    val fixedIds = listOfNotNull("weather".takeIf { clockWidgetEnabled }, "music".takeIf { musicWidgetEnabled })
    val tileIds = fixedIds + appTiles + folderTiles
    val initialOrder = remember { val saved = prefs.getString("tile_order", null)?.split(",")?.filter { it in tileIds }.orEmpty(); (saved + tileIds.filterNot { it in saved }).distinct() }
    var tileOrder by remember { mutableStateOf(initialOrder) }
    var tileSizes by remember {
        mutableStateOf(tileIds.associateWith { id -> prefs.getString("size_$id", when { id == "weather" -> "6x3"; id == "music" -> "4x2"; id.startsWith("folder:") -> "1x1"; else -> "1x1" })!! })
    }
    var tilePositions by remember {
        mutableStateOf(initialTilePositions(tileIds, tileSizes, prefs))
    }
    // When a tile is added to the home screen from the app drawer, transfer its saved state
    // to Compose state without restarting the launcher.
    val homeRefreshVersion by HomeTileRefreshSignal.version.collectAsState()
    LaunchedEffect(homeRefreshVersion, clockWidgetEnabled, musicWidgetEnabled) {
        val refreshedApps = prefs.getString("pinned_apps", "").orEmpty()
            .split(",").filter(String::isNotBlank).map { "app:$it" }
        val refreshedFolders = prefs.getString("folders", "").orEmpty()
            .split(",").filter(String::isNotBlank).map { "folder:$it" }
        val refreshedIds = fixedIds + refreshedApps + refreshedFolders
        val refreshedOrder = prefs.getString("tile_order", null)?.split(",")
            ?.filter { it in refreshedIds }.orEmpty()
        val completeOrder = (refreshedOrder + refreshedIds.filterNot { it in refreshedOrder }).distinct()
        val refreshedSizes = refreshedIds.associateWith { id ->
            prefs.getString("size_$id", when {
                id == "weather" -> "6x3"
                id == "music" -> "4x2"
                id.startsWith("folder:") -> "1x1"
                else -> "1x1"
            })!!
        }
        tileOrder = completeOrder
        tileSizes = refreshedSizes
        tilePositions = initialTilePositions(refreshedIds, refreshedSizes, prefs)
    }
    // Remove tile and folder records for uninstalled apps (including in-memory state).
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
    }
    var menuTarget by remember { mutableStateOf<String?>(null) }
    var openFolder by remember { mutableStateOf<String?>(null) }
    var openFolderSourceBounds by remember { mutableStateOf<Rect?>(null) }
    val folderTileBounds = remember { mutableStateMapOf<String, Rect>() }
    var hoveredDropTarget by remember { mutableStateOf<String?>(null) }
    var renameFolder by remember { mutableStateOf<String?>(null) }
    var folderNameDraft by remember { mutableStateOf("") }
    var availableRows by remember { mutableIntStateOf(8) }
    // Apply the starter layout once after the launcher app list has loaded.
    // Existing user-pinned apps and folders are preserved.
    LaunchedEffect(apps, availableRows, clockWidgetEnabled, musicWidgetEnabled) {
        if (apps.isEmpty() || availableRows < 1 || prefs.getBoolean("starter_layout_v3_applied", false)) {
            return@LaunchedEffect
        }

        fun findStarterApp(packageCandidates: List<String>, labelCandidates: List<String>): LaunchableApp? {
            return packageCandidates.firstNotNullOfOrNull { packageName ->
                apps.firstOrNull { it.packageName == packageName }
            } ?: apps.firstOrNull { app ->
                val label = app.label.lowercase(Locale.ROOT)
                labelCandidates.any { candidate -> label == candidate || label.contains(candidate) }
            }
        }

        val phoneApp = findStarterApp(
            listOf(
                "com.google.android.dialer",
                "com.android.dialer",
                "com.samsung.android.dialer",
                "com.sec.android.app.dialertab",
                "com.oneplus.dialer",
                "com.miui.dialer",
                "com.oplus.dialer"
            ),
            listOf("phone", "dialer", "call")
        )
        val messagesApp = findStarterApp(
            listOf(
                "com.google.android.apps.messaging",
                "com.samsung.android.messaging",
                "com.android.messaging",
                "com.android.mms"
            ),
            listOf("messages", "messaging", "text messages")
        )

        val starterApps = listOfNotNull(
            phoneApp,
            messagesApp,
            findStarterApp(
                listOf("com.android.settings", "com.samsung.android.settings"),
                listOf("settings")
            ),
            findStarterApp(listOf("com.android.vending"), listOf("play store", "google play")),
            findStarterApp(listOf("com.android.chrome"), listOf("chrome")),
            findStarterApp(listOf("com.google.android.youtube"), listOf("youtube")),
            findStarterApp(
                listOf(
                    "com.google.android.apps.photos",
                    "com.sec.android.gallery3d",
                    "com.google.android.apps.photosgo",
                    "com.miui.gallery",
                    "com.oplus.gallery",
                    "com.oneplus.gallery"
                ),
                listOf("gallery", "photos", "photo")
            ),
            findStarterApp(
                listOf(
                    "com.google.android.contacts",
                    "com.android.contacts",
                    "com.samsung.android.app.contacts"
                ),
                listOf("contacts", "address book")
            ),
            findStarterApp(
                listOf(
                    "com.android.camera2",
                    "com.sec.android.app.camera",
                    "com.google.android.GoogleCamera",
                    "com.miui.camera",
                    "com.oplus.camera",
                    "com.oneplus.camera"
                ),
                listOf("camera")
            )
        ).distinctBy { it.packageName }

        if (starterApps.isEmpty()) return@LaunchedEffect

        val legacyAutoSearchPackages = setOf(
            "com.google.android.googlequicksearchbox",
            "com.google.android.apps.searchlite"
        )
        val shouldRemoveLegacySearchTile = prefs.getBoolean("starter_layout_v2_applied", false)
        val existingPins = prefs.getString("pinned_apps", "").orEmpty()
            .split(",").filter(String::isNotBlank)
            .filterNot { shouldRemoveLegacySearchTile && it in legacyAutoSearchPackages }
            .distinct()
        val existingFolders = prefs.getString("folders", "").orEmpty()
            .split(",").filter(String::isNotBlank).map { "folder:$it" }
        val existingIds = fixedIds + existingPins.map { "app:$it" } + existingFolders
        val sizes = existingIds.associateWithTo(linkedMapOf()) { id ->
            prefs.getString(
                "size_$id",
                when {
                    id == "weather" -> "6x3"
                    id == "music" -> "4x2"
                    id.startsWith("folder:") -> "1x1"
                    else -> "1x1"
                }
            ) ?: "1x1"
        }
        starterApps.forEach { app ->
            sizes.putIfAbsent("app:${app.packageName}", "1x1")
        }

        // Preserve saved widget/app positions before placing any missing starter apps.
        val positions = initialTilePositions(existingIds, sizes, prefs).toMutableMap()
        val alreadyStored = storedPackages(prefs)

        fun reserveApp(app: LaunchableApp, preferred: TilePosition) {
            val id = "app:${app.packageName}"
            if (app.packageName in alreadyStored || id in positions) return
            findFreePositionWithinRows(id, preferred, sizes, positions, availableRows)
                ?.let { positions[id] = it }
        }

        // Keep Phone at the lower-left and Messages at the lower-right.
        phoneApp?.let { reserveApp(it, TilePosition(0, availableRows - 1)) }
        messagesApp?.let { reserveApp(it, TilePosition(5, availableRows - 1)) }

        starterApps
            .filter { it != phoneApp && it != messagesApp }
            .forEach { app -> reserveApp(app, TilePosition(0, 0)) }

        val newStarterPins = starterApps
            .filter { "app:${it.packageName}" in positions && it.packageName !in existingPins }
            .map { it.packageName }
        val allPins = (existingPins + newStarterPins).distinct()
        val finalIds = fixedIds + allPins.map { "app:$it" } + existingFolders
        val savedOrder = prefs.getString("tile_order", null)?.split(",")
            ?.filter { it in finalIds }.orEmpty()
        val finalOrder = (savedOrder + finalIds.filterNot { it in savedOrder }).distinct()
        val finalSizes = finalIds.associateWith { id -> sizes[id] ?: "1x1" }

        val edit = prefs.edit()
            .putString("pinned_apps", allPins.joinToString(","))
            .putString("tile_order", finalOrder.joinToString(","))
            .putBoolean("starter_layout_v2_applied", true)
            .putBoolean("starter_layout_v3_applied", true)

        if (shouldRemoveLegacySearchTile) {
            legacyAutoSearchPackages.forEach { packageName ->
                val id = "app:$packageName"
                edit.remove("size_$id").remove("position_$id")
            }
        }
        finalSizes.forEach { (id, size) -> edit.putString("size_$id", size) }
        positions.forEach { (id, position) ->
            edit.putString("position_$id", "${position.x},${position.y}")
        }
        edit.apply()

        tileOrder = finalOrder
        tileSizes = finalSizes
        tilePositions = positions
    }
    val musicSnapshot by MediaPlaybackStore.snapshot.collectAsState()
    val hasMediaAccess by MediaPlaybackStore.accessEnabled.collectAsState()
    val notificationCounts by NotificationBadgeStore.counts.collectAsState()
    var now by remember { mutableStateOf(Date()) }
    LaunchedEffect(Unit) { while (true) { now = Date(); delay(30_000) } }
    val time = SimpleDateFormat("HH:mm", Locale.ENGLISH).format(now)
    val date = SimpleDateFormat("d MMMM EEEE", englishLocale).format(now)
    val longDate = SimpleDateFormat("d MMMM yyyy EEEE", englishLocale).format(now)
    Column(Modifier.fillMaxSize().modernOverlay().padding(horizontal = 18.dp, vertical = 28.dp)) {
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val gap = 8.dp
            val cell = (maxWidth - gap * 5) / 6
            val unitStep = cell + gap
            val rowCount = ((maxHeight + gap) / unitStep).toInt().coerceAtLeast(1)
            val boundedPositions = remember(tileOrder, tileSizes, tilePositions, rowCount) {
                placeTilePositionsWithinRows(tileOrder, tileSizes, tilePositions, rowCount)
            }
            LaunchedEffect(rowCount) {
                availableRows = rowCount
                onGridRowsChanged(rowCount)
            }
            LaunchedEffect(boundedPositions) {
                if (boundedPositions != tilePositions) {
                    tilePositions = boundedPositions
                    val edit = prefs.edit()
                    boundedPositions.forEach { (key, pos) -> edit.putString("position_$key", "${pos.x},${pos.y}") }
                    edit.apply()
                }
            }
            val density = androidx.compose.ui.platform.LocalDensity.current
            val unitStepPx = with(density) { unitStep.toPx() }
            val gridOrigin = remember { mutableStateOf(Offset.Zero) }
            val gridBounds = remember { mutableStateOf(Rect.Zero) }
            Box(Modifier.fillMaxSize().clipToBounds().onGloballyPositioned { coords ->
                gridOrigin.value = coords.localToRoot(Offset.Zero)
                val origin = gridOrigin.value
                gridBounds.value = Rect(origin.x, origin.y, origin.x + coords.size.width, origin.y + coords.size.height)
            }) {
                        tileOrder.filter { it in boundedPositions }.forEach { id ->
                            val dims = tileSizes[id] ?: "1x1"
                            val dimensions = dims.split('x')
                            val span = dimensions[0].toIntOrNull() ?: 1
                            val heightUnits = dimensions.getOrNull(1)?.toIntOrNull() ?: 1
                            val width = cell * span + gap * (span - 1)
                            val height = cell * heightUnits + gap * (heightUnits - 1)
                            val appIconSize = minOf(width, height) * 0.42f
                            val position = boundedPositions[id] ?: TilePosition(0, 0)
                            val left = unitStep * position.x
                            val top = unitStep * position.y
                            val pinned = if (id.startsWith("app:")) apps.firstOrNull { it.packageName == id.removePrefix("app:") } else null
                            val folderId = if (id.startsWith("folder:")) id.removePrefix("folder:") else null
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
                                }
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
                                            val (otherSpan, otherHeight) = tileUnits(other, tileSizes)
                                            val left = gridOrigin.value.x + unitStepPx * otherPosition.x
                                            val top = gridOrigin.value.y + unitStepPx * otherPosition.y
                                            val otherWidthPx = with(density) { (cell * otherSpan + gap * (otherSpan - 1)).toPx() }
                                            val otherHeightPx = with(density) { (cell * otherHeight + gap * (otherHeight - 1)).toPx() }
                                            center.x in left..(left + otherWidthPx) && center.y in top..(top + otherHeightPx)
                                        }
                                    }
                                },
                                onTileDrag = onTileDrag,
                                onClick = {
                                if (id == "weather") menuTarget = id
                                else if (folderId != null) {
                                    openFolderSourceBounds = folderTileBounds[folderId]
                                    openFolder = folderId
                                }
                                else pinned?.let { context.packageManager.getLaunchIntentForPackage(it.packageName)?.let { intent -> context.launchSafely(intent) } }
                            },
                                onLongPress = { if (pinned != null || folderId != null || id == "weather" || id == "music") menuTarget = id },
                                onDrop = { target ->
                                val x = ((target.x - gridOrigin.value.x - with(density) { width.toPx() } / 2f) / unitStepPx).roundToInt().coerceIn(0, 6 - span)
                                val y = ((target.y - gridOrigin.value.y - with(density) { height.toPx() } / 2f) / unitStepPx).roundToInt().coerceAtLeast(0)
                                val requested = TilePosition(x, y)
                                val dropTarget = if (id.startsWith("app:")) tileOrder.firstOrNull { other ->
                                    other != id && (other.startsWith("app:") || other.startsWith("folder:")) && boundedPositions[other]?.let { overlaps(requested, tileUnits(id, tileSizes), it, tileUnits(other, tileSizes)) } == true
                                } else null
                                if (dropTarget?.startsWith("folder:") == true) {
                                    val folderKey = dropTarget.removePrefix("folder:")
                                    val memberPackage = id.removePrefix("app:")
                                    val members = (prefs.getString("folder_apps:$folderKey", "").orEmpty().split(",").filter(String::isNotBlank) + memberPackage).distinct()
                                    val nextOrder = tileOrder.filterNot { it == id }
                                    val nextSizes = tileSizes - id
                                    val nextPositions = boundedPositions - id
                                    val pins = prefs.getString("pinned_apps", "").orEmpty().split(",").filter { it.isNotBlank() && it != memberPackage }
                                    prefs.edit().putString("folder_apps:$folderKey", members.joinToString(","))
                                        .putString("pinned_apps", pins.joinToString(",")).putString("tile_order", nextOrder.joinToString(","))
                                        .remove("size_$id").remove("position_$id").apply()
                                    tileOrder = nextOrder
                                    tileSizes = nextSizes
                                    tilePositions = nextPositions
                                } else if (dropTarget != null) {
                                    val newFolder = "folder:${System.currentTimeMillis()}"
                                    val members = listOf(id.removePrefix("app:"), dropTarget.removePrefix("app:"))
                                    val nextOrder = (tileOrder - id - dropTarget) + newFolder
                                    val nextSizes = (tileSizes - id - dropTarget) + (newFolder to "1x1")
                                    val seedPositions = (boundedPositions - id - dropTarget) + (newFolder to (boundedPositions[dropTarget] ?: requested))
                                    val nextPositions = placeTilePositionsWithinRows(nextOrder, nextSizes, seedPositions, rowCount, newFolder, seedPositions.getValue(newFolder))
                                    if (newFolder !in nextPositions) {
                                        Toast.makeText(context, "Not enough space on the home screen for a folder", Toast.LENGTH_SHORT).show()
                                        return@DragReorderTile
                                    }
                                    val pins = prefs.getString("pinned_apps", "").orEmpty().split(",").filter { it.isNotBlank() && it !in members }
                                    val folderKey = newFolder.removePrefix("folder:")
                                    val folders = prefs.getString("folders", "").orEmpty().split(",").filter(String::isNotBlank) + folderKey
                                    val folderEdit = prefs.edit()
                                        .putString("pinned_apps", pins.joinToString(","))
                                        .putString("folders", folders.joinToString(","))
                                        .putString("folder_apps:$folderKey", members.joinToString(","))
                                        .putString("folder_name:$folderKey", "Folder")
                                        .putString("tile_order", nextOrder.joinToString(","))
                                        .putString("size_$newFolder", "1x1")
                                        .remove("size_$id").remove("position_$id")
                                        .remove("size_$dropTarget").remove("position_$dropTarget")
                                    nextPositions.forEach { (key, pos) -> folderEdit.putString("position_$key", "${pos.x},${pos.y}") }
                                    folderEdit.apply()
                                    tileOrder = nextOrder
                                    tileSizes = nextSizes
                                    tilePositions = nextPositions
                                } else {
                                    tilePositions = placeTilePositionsWithinRows(tileOrder, tileSizes, tilePositions, rowCount, id, requested)
                                    val ordered = tileOrder.sortedWith(compareBy<String> { tilePositions[it]?.y ?: 0 }.thenBy { tilePositions[it]?.x ?: 0 })
                                    tileOrder = ordered
                                    val edit = prefs.edit().putString("tile_order", ordered.joinToString(","))
                                    tilePositions.forEach { (key, pos) -> edit.putString("position_$key", "${pos.x},${pos.y}") }
                                    edit.apply()
                                }
                            }) {
                                when (id) {
                                    "weather" -> WeatherClockTile(
                                        time, date, longDate, weatherLocation, weatherTemperature, weatherIcon,
                                        isLarge = dims == "6x3", transparentBackground = weatherTransparentBackground,
                                        tileBackground = tileBackground, modifier = Modifier.fillMaxSize()
                                    )
                                    "music" -> MusicTile(
                                        snapshot = musicSnapshot,
                                        hasAccess = hasMediaAccess,
                                        tileBackground = tileBackground,
                                        transparentBackground = false,
                                        modifier = Modifier.fillMaxSize(),
                                        onEnableAccess = { context.launchSafely(Intent(android.provider.Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS), "Unable to open notification settings") },
                                        onOpenMediaApp = {
                                            val pkg = musicSnapshot.packageName.ifBlank { "com.google.android.apps.youtube.music" }
                                            context.packageManager.getLaunchIntentForPackage(pkg)?.let { intent -> context.launchSafely(intent) }
                                        }
                                    )
                                    else -> if (folderId != null) FolderTile(folderMembers, apps, tileBackground, notificationCounts, Modifier.fillMaxSize()) else if (pinned != null) {
                                        val bitmap = remember(pinned.packageName, pinned.icon) { pinned.icon.toBitmap(96, 96).asImageBitmap() }
                                        Box(Modifier.fillMaxSize().clip(RoundedCornerShape(3.dp)).background(tileBackground.brush), contentAlignment = Alignment.Center) {
                                            androidx.compose.foundation.Image(bitmap, pinned.label, Modifier.size(appIconSize), contentScale = androidx.compose.ui.layout.ContentScale.Fit)
                                            NotificationBadge(notificationCounts[pinned.packageName] ?: 0, Modifier.align(Alignment.TopEnd).padding(4.dp))
                                        }
                                    } else Box(Modifier.fillMaxSize().clip(RoundedCornerShape(3.dp)).background(Color(0xFF111111)))
                                }
                            }
                            DropdownMenu(expanded = menuTarget == id, onDismissRequest = { menuTarget = null }) {
                                (if (folderId != null) listOf("1x1", "2x2", "4x2", "4x4") else if (id == "weather") listOf("1x1", "2x2", "4x2", "6x3") else listOf("1x1", "2x2", "4x2")).forEach { option ->
                                    DropdownMenuItem(text = { Text("▦  Size: $option") }, onClick = {
                                        val updatedSizes = tileSizes + (id to option)
                                        val updatedPositions = placeTilePositionsWithinRows(tileOrder, updatedSizes, tilePositions, rowCount, id, tilePositions[id] ?: TilePosition(0, 0))
                                        if (id !in updatedPositions) {
                                            Toast.makeText(context, "This tile size does not fit on the home screen", Toast.LENGTH_SHORT).show()
                                            menuTarget = null
                                            return@DropdownMenuItem
                                        }
                                        tileSizes = updatedSizes
                                        tilePositions = updatedPositions
                                        prefs.edit().putString("size_$id", option).apply()
                                        val edit = prefs.edit()
                                        tilePositions.forEach { (key, pos) -> edit.putString("position_$key", "${pos.x},${pos.y}") }
                                        edit.apply()
                                        menuTarget = null
                                    })
                                }
                                DropdownMenuItem(text = { Text("−  Remove from Home") }, onClick = {
                                    val members = folderId?.let { prefs.getString("folder_apps:$it", "").orEmpty().split(",").filter(String::isNotBlank) }.orEmpty()
                                    val nextOrder = tileOrder.filterNot { it == id } + members.map { "app:$it" }
                                    val nextSizes = (tileSizes - id) + members.associate { "app:$it" to "2x2" }
                                    val restoredPositions = placeTilePositionsWithinRows(nextOrder, nextSizes, tilePositions, rowCount)
                                    if (restoredPositions.size < nextOrder.size) {
                                        Toast.makeText(context, "Not enough space on the home screen to add the folder's apps", Toast.LENGTH_SHORT).show()
                                        menuTarget = null
                                        return@DropdownMenuItem
                                    }
                                    tileOrder = nextOrder
                                    tileSizes = nextSizes
                                    tilePositions = restoredPositions
                                    val edit = prefs.edit().putString("tile_order", nextOrder.joinToString(","))
                                    if (id == "weather") {
                                        edit.putBoolean("clock_widget_enabled", false)
                                            .remove("size_$id").remove("position_$id")
                                        onClockWidgetChanged(false)
                                    } else if (id == "music") {
                                        edit.putBoolean("music_widget_enabled", false)
                                            .remove("size_$id").remove("position_$id")
                                        onMusicWidgetChanged(false)
                                    } else if (id.startsWith("app:")) {
                                        val remaining = prefs.getString("pinned_apps", "").orEmpty().split(",").filter { it.isNotBlank() && it != id.removePrefix("app:") }
                                        edit.putString("pinned_apps", remaining.joinToString(","))
                                            .remove("size_$id").remove("position_$id")
                                    } else if (folderId != null) {
                                        val folders = prefs.getString("folders", "").orEmpty().split(",").filter { it.isNotBlank() && it != folderId }
                                        val pins = (prefs.getString("pinned_apps", "").orEmpty().split(",").filter(String::isNotBlank) + members).distinct()
                                        edit.putString("folders", folders.joinToString(","))
                                            .putString("pinned_apps", pins.joinToString(","))
                                            .remove("size_$id").remove("position_$id")
                                            .remove("folder_apps:$folderId")
                                            .remove("folder_name:$folderId")
                                            .remove("folder_color:$folderId")
                                            .remove("folder_backdrop_color:$folderId")
                                            .remove("folder_order:$folderId")
                                        prefs.all.keys.filter { it.startsWith("folder_pos:$folderId:") || it.startsWith("folder_size:$folderId:") }
                                            .forEach { edit.remove(it) }
                                        members.forEach { memberPkg -> edit.putString("size_app:$memberPkg", "2x2") }
                                        restoredPositions.forEach { (key, pos) -> edit.putString("position_$key", "${pos.x},${pos.y}") }
                                    }
                                    edit.apply()
                                    menuTarget = null
                                })
                                if (folderId != null) DropdownMenuItem(text = { Text("✎  Rename folder") }, onClick = {
                                    folderNameDraft = prefs.getString("folder_name:$folderId", "Folder") ?: "Folder"
                                    renameFolder = folderId
                                    menuTarget = null
                                })
                                if (pinned != null) {
                                    DropdownMenuItem(text = { Text("ⓘ  App info") }, onClick = {
                                        context.launchSafely(Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${pinned.packageName}")), "Unable to open app info")
                                        menuTarget = null
                                    })
                                    DropdownMenuItem(text = { Text("⊖  Remove app") }, onClick = {
                                        context.launchSafely(Intent(Intent.ACTION_DELETE, Uri.parse("package:${pinned.packageName}")), "Unable to open the uninstall screen")
                                        menuTarget = null
                                    })
                                }
                            }
                            }
                        }
            }
            if (boundedPositions.size < tileOrder.size) {
                Text(
                    "Home screen is full",
                    color = Color.White,
                    fontSize = 12.sp,
                    modifier = Modifier.align(Alignment.BottomCenter).padding(8.dp).clip(RoundedCornerShape(3.dp))
                        .background(Color.Black.copy(alpha = 0.72f)).padding(horizontal = 10.dp, vertical = 6.dp)
                )
            }
        }
        openFolder?.let { folderId ->
            val members = prefs.getString("folder_apps:$folderId", "").orEmpty().split(",").filter(String::isNotBlank)
            FolderDialog(folderId, prefs.getString("folder_name:$folderId", "Folder") ?: "Folder", members, apps, tileBackground.withAlpha(1f), notificationCounts, onDismiss = { openFolder = null; openFolderSourceBounds = null }, sourceBounds = openFolderSourceBounds, onRename = {
                folderNameDraft = prefs.getString("folder_name:$folderId", "Folder") ?: "Folder"
                renameFolder = folderId
            }, onLaunch = { app ->
                // Close the folder before leaving the launcher. This prevents the
                // folder dialog from remaining open when the user returns.
                openFolder = null
                openFolderSourceBounds = null
                context.packageManager.getLaunchIntentForPackage(app.packageName)?.let { intent -> context.launchSafely(intent) }
            }, onMoveToHome = { app ->
                val appId = "app:${app.packageName}"
                val membersNow = prefs.getString("folder_apps:$folderId", "").orEmpty().split(",").filter { it.isNotBlank() && it != app.packageName }
                val nextSizes = tileSizes + (appId to "1x1")
                val nextPos = findFirstFreePositionWithinRows(appId, nextSizes, tilePositions, availableRows)
                if (nextPos == null) {
                    Toast.makeText(context, "The home screen is full. Remove a tile first.", Toast.LENGTH_SHORT).show()
                    return@FolderDialog
                }
                val nextOrder = tileOrder + appId
                tileOrder = nextOrder
                tileSizes = nextSizes
                tilePositions = tilePositions + (appId to nextPos)
                val pins = (prefs.getString("pinned_apps", "").orEmpty().split(",").filter(String::isNotBlank) + app.packageName).distinct()
                prefs.edit().putString("folder_apps:$folderId", membersNow.joinToString(","))
                    .putString("pinned_apps", pins.joinToString(",")).putString("size_$appId", "1x1")
                    .putString("position_$appId", "${nextPos.x},${nextPos.y}").putString("tile_order", nextOrder.joinToString(",")).apply()
            })
        }
        renameFolder?.let { folderId ->
            AlertDialog(
                onDismissRequest = { renameFolder = null },
                containerColor = Color(0xFF1C1C1C),
                titleContentColor = Color.White,
                textContentColor = Color.White,
                shape = RectangleShape,
                title = { Text("Folder name") },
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
                confirmButton = { TextButton(onClick = { prefs.edit().putString("folder_name:$folderId", folderNameDraft.ifBlank { "Folder" }).apply(); renameFolder = null }) { Text("Save") } },
                dismissButton = { TextButton(onClick = { renameFolder = null }) { Text("Cancel") } }
            )
        }
    }
}
