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
    musicTransparentBackground: Boolean,
    homeVersion: Int,
    onTileDrag: (Boolean) -> Unit,
    onGridRowsChanged: (Int) -> Unit
) {
    val context = LocalContext.current
    val prefs = context.getSharedPreferences("launcher", 0)
    var defaultsApplied by remember { mutableIntStateOf(0) }
    var availableRows by remember { mutableIntStateOf(8) }
    val appTiles = prefs.getString("pinned_apps", "").orEmpty().split(",").filter(String::isNotBlank).map { "app:$it" }
    val folderTiles = prefs.getString("folders", "").orEmpty().split(",").filter(String::isNotBlank).map { "folder:$it" }
    if (prefs.getInt("folder_tile_version", 0) < 1) {
        val upgrade = prefs.edit().putInt("folder_tile_version", 1)
        folderTiles.forEach { folder -> if (prefs.getString("size_$folder", null) == "2x2") upgrade.putString("size_$folder", "4x4") }
        upgrade.apply()
    }
    val clockWidgetEnabled = prefs.getBoolean("clock_widget_enabled", true)
    val tileIds = (if (clockWidgetEnabled) listOf("weather") else emptyList()) + (if (prefs.getBoolean("music_tile_enabled", true)) listOf("music") else emptyList()) + appTiles + folderTiles
    val initialOrder = remember(homeVersion, tileIds, defaultsApplied) { val saved = prefs.getString("tile_order", null)?.split(",")?.filter { it in tileIds }.orEmpty(); (saved + tileIds.filterNot { it in saved }).distinct() }
    var tileOrder by remember(homeVersion, tileIds, defaultsApplied) { mutableStateOf(initialOrder) }
    var tileSizes by remember(homeVersion, tileIds, defaultsApplied) {
        mutableStateOf(tileIds.associateWith { id -> when (id) { "weather" -> prefs.getString("size_$id", "6x3")!!; "music" -> "4x2"; else -> prefs.getString("size_$id", if (id.startsWith("folder:")) "1x1" else "1x1")!! } })
    }
    var tilePositions by remember(homeVersion, tileIds, defaultsApplied) {
        mutableStateOf(initialTilePositions(tileIds, tileSizes, prefs))
    }
    // Apply the starter layout once, after the installed launcher apps have loaded.
    LaunchedEffect(apps, availableRows) {
        if (apps.isEmpty() || availableRows < 1 || prefs.getBoolean("starter_layout_applied", false)) return@LaunchedEffect
        fun findApp(packageCandidates: List<String>, labelCandidates: List<String>): LaunchableApp? {
            return packageCandidates.firstNotNullOfOrNull { pkg -> apps.firstOrNull { it.packageName == pkg } }
                ?: apps.firstOrNull { app ->
                    val label = app.label.lowercase(Locale.ROOT)
                    labelCandidates.any { label == it || label.contains(it) }
                }
        }
        val starterApps = listOfNotNull(
            findApp(listOf("com.google.android.dialer", "com.android.dialer", "com.samsung.android.dialer"), listOf("phone", "telefon", "dialer", "arama")),
            findApp(listOf("com.google.android.apps.messaging", "com.android.messaging", "com.android.mms"), listOf("messages", "messaging", "mesajlar")),
            findApp(listOf("com.android.settings"), listOf("settings", "ayarlar")),
            findApp(listOf("com.android.vending"), listOf("play store", "google play")),
            findApp(listOf("com.android.chrome"), listOf("chrome")),
            findApp(listOf("com.google.android.youtube"), listOf("youtube")),
            findApp(listOf("com.google.android.apps.photos", "com.sec.android.gallery3d", "com.google.android.apps.photosgo"), listOf("photos", "gallery", "galeri", "fotoğraflar")),
            findApp(listOf("com.google.android.contacts", "com.android.contacts"), listOf("contacts", "kişiler", "rehber")),
            findApp(listOf("com.android.camera2", "com.sec.android.app.camera", "com.google.android.GoogleCamera"), listOf("camera", "kamera"))
        ).distinctBy { it.packageName }
        if (starterApps.isNotEmpty()) {
            val phone = starterApps.firstOrNull { app -> app.label.lowercase(Locale.ROOT).let { it.contains("phone") || it.contains("telefon") || it.contains("dialer") || it.contains("arama") } }
            val messages = starterApps.firstOrNull { app -> app.label.lowercase(Locale.ROOT).let { it.contains("message") || it.contains("mesaj") } }
            val pins = starterApps.map { it.packageName }
            val sizes = linkedMapOf<String, String>()
            if (clockWidgetEnabled) sizes["weather"] = "6x3"
            if (prefs.getBoolean("music_tile_enabled", true)) sizes["music"] = "4x2"
            pins.forEach { sizes["app:$it"] = "1x1" }
            val positions = linkedMapOf<String, TilePosition>()
            if (clockWidgetEnabled) positions["weather"] = TilePosition(0, 0)
            if (prefs.getBoolean("music_tile_enabled", true)) positions["music"] = TilePosition(0, if (clockWidgetEnabled) 3 else 0)
            val occupied = linkedMapOf<String, TilePosition>()
            val orderedIds = buildList {
                if (clockWidgetEnabled) add("weather")
                if (prefs.getBoolean("music_tile_enabled", true)) add("music")
            }
            orderedIds.forEach { id -> positions[id]?.let { occupied[id] = it } }
            fun reserveApp(app: LaunchableApp, preferred: TilePosition) {
                val id = "app:${app.packageName}"
                findFreePositionWithinRows(id, preferred, sizes, occupied, availableRows)?.let { pos ->
                    positions[id] = pos
                    occupied[id] = pos
                }
            }
            phone?.let { reserveApp(it, TilePosition(0, availableRows - 1)) }
            messages?.let { reserveApp(it, TilePosition(5, availableRows - 1)) }
            starterApps.filter { it != phone && it != messages }.shuffled(kotlin.random.Random(System.currentTimeMillis())).forEach { reserveApp(it, TilePosition(0, 0)) }
            val order = orderedIds + starterApps.map { "app:${it.packageName}" }
            val edit = prefs.edit().putString("pinned_apps", pins.joinToString(","))
                .putString("tile_order", order.joinToString(","))
                .putBoolean("starter_layout_applied", true)
                .putString("size_music", "4x2")
            if (clockWidgetEnabled) edit.putString("size_weather", "6x3")
            positions.forEach { (id, pos) -> edit.putString("position_$id", "${pos.x},${pos.y}") }
            edit.apply()
            defaultsApplied++
        } else {
            // Do not mark setup complete until at least one supported app can be pinned.
        }
    }
    LaunchedEffect(Unit) { prefs.edit().putString("size_music", "4x2").apply() }
    // Clean up tile and folder records for uninstalled apps, including in-memory state.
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
    val musicSnapshot by MediaPlaybackStore.snapshot.collectAsState()
    val hasMediaAccess by MediaPlaybackStore.accessEnabled.collectAsState()
    val musicProviderName = MediaPlaybackStore.selectedProviderLabel(context)
    val notificationCounts by NotificationBadgeStore.counts.collectAsState()
    var now by remember { mutableStateOf(Date()) }
    LaunchedEffect(Unit) { while (true) { now = Date(); delay(30_000) } }
    val time = SimpleDateFormat("HH:mm", Locale.getDefault()).format(now)
    val date = SimpleDateFormat("d MMMM EEEE", Locale("tr")).format(now)
    val longDate = SimpleDateFormat("d MMMM yyyy EEEE", Locale("tr")).format(now)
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
                                else pinned?.let { context.packageManager.getLaunchIntentForPackage(it.packageName)?.let(context::startActivity) }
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
                                    val folders = prefs.getString("folders", "").orEmpty().split(",").filter(String::isNotBlank) + newFolder.removePrefix("folder:")
                                    prefs.edit().putString("pinned_apps", pins.joinToString(",")).putString("folders", folders.joinToString(","))
                                        .putString("folder_apps:${newFolder.removePrefix("folder:")}", members.joinToString(","))
                                        .putString("folder_name:${newFolder.removePrefix("folder:")}", "Folder")
                                        .putString("tile_order", nextOrder.joinToString(",")).putString("size_$newFolder", "1x1").apply()
                                    val folderEdit = prefs.edit()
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
                                        providerName = musicProviderName,
                                        tileBackground = tileBackground,
                                        transparentBackground = musicTransparentBackground,
                                        modifier = Modifier.fillMaxSize(),
                                        onEnableAccess = { context.startActivity(Intent(android.provider.Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)) },
                                        onOpenMusicProvider = {
                                            MediaPlaybackStore.openSelectedProvider(context)
                                        }
                                    )
                                    else -> if (folderId != null) FolderTile(folderMembers, apps, tileBackground, notificationCounts, Modifier.fillMaxSize()) else if (pinned != null) {
                                        val bitmap = remember(pinned.packageName) { pinned.icon.toBitmap(96, 96).asImageBitmap() }
                                        Box(Modifier.fillMaxSize().clip(RoundedCornerShape(3.dp)).background(tileBackground.brush), contentAlignment = Alignment.Center) {
                                            androidx.compose.foundation.Image(bitmap, pinned.label, Modifier.size(appIconSize), contentScale = androidx.compose.ui.layout.ContentScale.Fit)
                                            NotificationBadge(notificationCounts[pinned.packageName] ?: 0, Modifier.align(Alignment.TopEnd).padding(4.dp))
                                        }
                                    } else Box(Modifier.fillMaxSize().clip(RoundedCornerShape(3.dp)).background(Color(0xFF111111)))
                                }
                            }
                            DropdownMenu(expanded = menuTarget == id, onDismissRequest = { menuTarget = null }) {
                                (if (id == "music") emptyList() else if (folderId != null) listOf("1x1", "2x2", "4x2", "4x4") else if (id == "weather") listOf("1x1", "2x2", "4x2", "6x3") else listOf("1x1", "2x2", "4x2")).forEach { option ->
                                    DropdownMenuItem(text = { Text("▦  Size: $option") }, onClick = {
                                        val updatedSizes = tileSizes + (id to option)
                                        val updatedPositions = placeTilePositionsWithinRows(tileOrder, updatedSizes, tilePositions, rowCount, id, tilePositions[id] ?: TilePosition(0, 0))
                                        if (id !in updatedPositions) {
                                            Toast.makeText(context, "This tile size does not fit on the home screen.", Toast.LENGTH_SHORT).show()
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
                                DropdownMenuItem(text = { Text("−  Remove from home screen") }, onClick = {
                                    val members = folderId?.let { prefs.getString("folder_apps:$it", "").orEmpty().split(",").filter(String::isNotBlank) }.orEmpty()
                                    val nextOrder = tileOrder.filterNot { it == id } + members.map { "app:$it" }
                                    val nextSizes = (tileSizes - id) + members.associate { "app:$it" to "2x2" }
                                    val restoredPositions = placeTilePositionsWithinRows(nextOrder, nextSizes, tilePositions, rowCount)
                                    if (restoredPositions.size < nextOrder.size) {
                                        Toast.makeText(context, "Not enough space on the home screen to add the folder apps", Toast.LENGTH_SHORT).show()
                                        menuTarget = null
                                        return@DropdownMenuItem
                                    }
                                    tileOrder = nextOrder
                                    tileSizes = nextSizes
                                    tilePositions = restoredPositions
                                    if (id.startsWith("app:")) {
                                        val remaining = prefs.getString("pinned_apps", "").orEmpty().split(",").filter { it.isNotBlank() && it != id.removePrefix("app:") }
                                        prefs.edit().putString("pinned_apps", remaining.joinToString(",")).apply()
                                    }
                                    if (folderId != null) {
                                        val folders = prefs.getString("folders", "").orEmpty().split(",").filter { it.isNotBlank() && it != folderId }
                                        prefs.edit().putString("folders", folders.joinToString(",")).remove("folder_apps:$folderId").remove("folder_name:$folderId").remove("folder_color:$folderId").remove("folder_backdrop_color:$folderId").apply()
                                        val pins = (prefs.getString("pinned_apps", "").orEmpty().split(",").filter(String::isNotBlank) + members).distinct()
                                        prefs.edit().putString("pinned_apps", pins.joinToString(",")).apply()
                                    }
                                    prefs.edit().putString("tile_order", nextOrder.joinToString(",")).apply()
                                    menuTarget = null
                                })
                                if (folderId != null) DropdownMenuItem(text = { Text("✎  Rename folder") }, onClick = {
                                    folderNameDraft = prefs.getString("folder_name:$folderId", "Folder") ?: "Folder"
                                    renameFolder = folderId
                                    menuTarget = null
                                })
                                if (pinned != null) {
                                    DropdownMenuItem(text = { Text("ⓘ  App info") }, onClick = {
                                        context.startActivity(Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${pinned.packageName}")))
                                        menuTarget = null
                                    })
                                    DropdownMenuItem(text = { Text("⊖  Uninstall app") }, onClick = {
                                        context.startActivity(Intent(Intent.ACTION_DELETE, Uri.parse("package:${pinned.packageName}")))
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
                context.packageManager.getLaunchIntentForPackage(app.packageName)?.let(context::startActivity)
            }, onMoveToHome = { app ->
                val appId = "app:${app.packageName}"
                val membersNow = prefs.getString("folder_apps:$folderId", "").orEmpty().split(",").filter { it.isNotBlank() && it != app.packageName }
                val nextSizes = tileSizes + (appId to "1x1")
                val nextPos = findFirstFreePositionWithinRows(appId, nextSizes, tilePositions, availableRows)
                if (nextPos == null) {
                    Toast.makeText(context, "Home screen is full. Remove a tile first.", Toast.LENGTH_SHORT).show()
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
            AlertDialog(onDismissRequest = { renameFolder = null }, title = { Text("Folder name") },
                text = { androidx.compose.foundation.text.BasicTextField(folderNameDraft, { folderNameDraft = it }, textStyle = androidx.compose.ui.text.TextStyle(color = Color.White, fontSize = 18.sp)) },
                confirmButton = { TextButton(onClick = { prefs.edit().putString("folder_name:$folderId", folderNameDraft.ifBlank { "Folder" }).apply(); renameFolder = null }) { Text("Save") } },
                dismissButton = { TextButton(onClick = { renameFolder = null }) { Text("Discard") } })
        }
    }
}
