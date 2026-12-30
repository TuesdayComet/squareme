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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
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
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.ui.graphics.TransformOrigin
import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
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
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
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

private data class FolderBackdropOption(val nameRes: Int, val color: Color)
private val folderBackdropOptions = listOf(
    FolderBackdropOption(R.string.folder_color_purple, Color(0xFF7434C8)),
    FolderBackdropOption(R.string.folder_color_blue, Color(0xFF0878C9)),
    FolderBackdropOption(R.string.folder_color_green, Color(0xFF008577)),
    FolderBackdropOption(R.string.folder_color_red, Color(0xFFD52C3A)),
    FolderBackdropOption(R.string.folder_color_black, Color(0xFF171717)),
    FolderBackdropOption(R.string.folder_color_dark_gray, Color(0xFF424242)),
    FolderBackdropOption(R.string.folder_color_turquoise, Color(0xFF008C95))
)
private val defaultFolderBackdrop = Color(0xFF424242)

private data class FolderIconOption(val id: String, val labelRes: Int, val drawable: Int)
private val folderIconOptions = listOf(
    FolderIconOption("banking", R.string.folder_icon_banking, R.drawable.ic_folder_banking),
    FolderIconOption("games", R.string.folder_icon_games, R.drawable.ic_folder_games),
    FolderIconOption("mail", R.string.folder_icon_mail, R.drawable.ic_folder_mail),
    FolderIconOption("shopping", R.string.folder_icon_shopping, R.drawable.ic_folder_shopping),
    FolderIconOption("social", R.string.folder_icon_social, R.drawable.ic_folder_social),
    FolderIconOption("work", R.string.folder_icon_work, R.drawable.ic_folder_work),
    FolderIconOption("media", R.string.folder_icon_media, R.drawable.ic_folder_media),
    FolderIconOption("browsers", R.string.folder_icon_browsers, R.drawable.ic_folder_browsers),
    FolderIconOption("ai", R.string.folder_icon_ai, R.drawable.ic_folder_ai),
    FolderIconOption("general", R.string.folder_icon_general, R.drawable.ic_folder_latest),
    FolderIconOption("recent", R.string.folder_icon_recent, R.drawable.ic_folder_recent),
    FolderIconOption("shortcuts", R.string.folder_icon_shortcuts, R.drawable.ic_folder_shortcuts)
)

@Composable
internal fun FolderDialog(folderId: String, name: String, members: List<String>, apps: List<LaunchableApp>, tileBackground: TileBackgroundOption, notificationCounts: Map<String, Int>, onDismiss: () -> Unit, sourceBounds: Rect? = null, onRename: () -> Unit, onLaunch: (LaunchableApp) -> Unit, onMoveToHome: (LaunchableApp, Offset?) -> Unit) {
    val context = LocalContext.current
    val prefs = context.getSharedPreferences("launcher", 0)
    val folderRefreshVersion by HomeTileRefreshSignal.version.collectAsState()
    val tileCornerShape = LocalTileCornerShape.current
    val ids = remember(folderId, members) { members.distinct().map { "app:$it" } }
    var order by remember(folderId, members) { mutableStateOf((prefs.getString("folder_order:$folderId", "").orEmpty().split(",").filter { it in ids } + ids).distinct()) }
    var sizes by remember(folderId, members) { mutableStateOf(ids.associateWith { id -> prefs.getString("folder_size:$folderId:$id", "2x2") ?: "2x2" }) }
    // More than six apps switches the entire app grid to compact 1x1 tiles.
    // Stored individual sizes are retained and restored when the folder shrinks again.
    val effectiveSizes = if (ids.size > 6) ids.associateWith { "1x1" } else sizes
    var positions by remember(folderId, members, effectiveSizes) {
        mutableStateOf<Map<String, TilePosition>>(ids.fold(linkedMapOf<String, TilePosition>()) { acc, id ->
            val values = prefs.getString("folder_pos:$folderId:$id", null)?.split(',')?.mapNotNull(String::toIntOrNull)
            val requested = if (values?.size == 2) TilePosition(values[0], values[1]) else TilePosition(0, 0)
            acc[id] = findFreePosition(id, requested, effectiveSizes, acc)
            acc
        })
    }
    var menuTarget by remember(folderId) { mutableStateOf<String?>(null) }
    var folderBackdrop by remember(folderId) {
        mutableStateOf(Color(prefs.getInt("folder_backdrop_color:$folderId", defaultFolderBackdrop.toArgb())))
    }
    var showColorMenu by remember(folderId) { mutableStateOf(false) }
    var folderIcon by remember(folderId) { mutableStateOf(prefs.getString("folder_icon:$folderId", "").orEmpty()) }
    var showIconMenu by remember(folderId) { mutableStateOf(false) }
    var closing by remember(folderId) { mutableStateOf(false) }
    val dismissCallback by rememberUpdatedState(onDismiss)
    val scope = rememberCoroutineScope()
    var dialogBoundsRoot by remember(folderId) { mutableStateOf(Rect.Zero) }
    var dialogOriginRoot by remember(folderId) { mutableStateOf(Offset.Zero) }
    var dialogOriginScreen by remember(folderId) { mutableStateOf(Offset.Zero) }
    var rootOriginRoot by remember(folderId) { mutableStateOf(Offset.Zero) }
    var draggedOutsideApp by remember(folderId) { mutableStateOf<LaunchableApp?>(null) }
    var draggedOutsideCenter by remember(folderId) { mutableStateOf<Offset?>(null) }
    var draggedTileWidth by remember(folderId) { mutableStateOf(56.dp) }
    var draggedTileHeight by remember(folderId) { mutableStateOf(56.dp) }
    var draggingOutside by remember(folderId) { mutableStateOf(false) }
    var keepBackgroundClearWhileClosing by remember(folderId) { mutableStateOf(false) }
    val closeFolder: () -> Unit = {
        if (!closing) {
            closing = true
            scope.launch {
                delay(240)
                dismissCallback()
            }
        }
    }
    Dialog(
        onDismissRequest = closeFolder,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        val dialogWindow = (LocalView.current.parent as? DialogWindowProvider)?.window
        val normalDimAmount = remember(dialogWindow) {
            dialogWindow?.attributes?.dimAmount?.takeIf { it > 0f } ?: 0.32f
        }
        SideEffect {
            dialogWindow?.setDimAmount(
                if (draggingOutside || keepBackgroundClearWhileClosing) 0f else normalDimAmount
            )
        }
        DisposableEffect(dialogWindow, normalDimAmount) {
            onDispose { dialogWindow?.setDimAmount(normalDimAmount) }
        }
        Box(
            Modifier.fillMaxSize().onGloballyPositioned { coords ->
                rootOriginRoot = coords.localToRoot(Offset.Zero)
            }
        ) {
        var targetBounds by remember { mutableStateOf<Rect?>(null) }
        var entered by remember { mutableStateOf(false) }
        val progress by animateFloatAsState(
            targetValue = if (closing) 0f else if (entered) 1f else 0f,
            animationSpec = tween(durationMillis = 280),
            label = "folderOriginExpansion"
        )
        LaunchedEffect(targetBounds) {
            if (targetBounds != null) entered = true
        }
        Column(
            Modifier
                .align(Alignment.Center)
                .fillMaxWidth(0.92f)
                .widthIn(max = 560.dp)
                .heightIn(max = 760.dp)
                .onGloballyPositioned { coords ->
                    val root = coords.localToRoot(Offset.Zero)
                    val screen = coords.localToScreen(Offset.Zero)
                    dialogOriginRoot = root
                    dialogOriginScreen = screen
                    dialogBoundsRoot = Rect(
                        root.x, root.y,
                        root.x + coords.size.width, root.y + coords.size.height
                    )
                    targetBounds = Rect(
                        screen.x, screen.y,
                        screen.x + coords.size.width, screen.y + coords.size.height
                    )
                }
                .graphicsLayer {
                    val target = targetBounds
                    val source = sourceBounds
                    if (target != null && source != null && target.width > 0f && target.height > 0f) {
                        val startScaleX = (source.width / target.width).coerceIn(0.05f, 1f)
                        val startScaleY = (source.height / target.height).coerceIn(0.05f, 1f)
                        scaleX = startScaleX + (1f - startScaleX) * progress
                        scaleY = startScaleY + (1f - startScaleY) * progress
                        translationX = (source.center.x - target.center.x) * (1f - progress)
                        translationY = (source.center.y - target.center.y) * (1f - progress)
                    } else {
                        scaleX = 0.88f + 0.12f * progress
                        scaleY = 0.88f + 0.12f * progress
                    }
                    alpha = progress.coerceIn(0f, 1f)
                }
                .clip(RoundedCornerShape(6.dp))
                .background(folderBackdrop.copy(alpha = 0.40f))
                .padding(20.dp)
                .verticalScroll(rememberScrollState())
        ) {
            Row(Modifier.fillMaxWidth().padding(bottom = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(name.ifBlank { context.getString(R.string.folder_default) }, color = launcherForegroundColor(), fontSize = 30.sp, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
                Box {
                    Text("●", color = folderBackdrop, fontSize = 22.sp, modifier = Modifier.clickable { showColorMenu = true }.padding(8.dp))
                    DropdownMenu(expanded = showColorMenu, onDismissRequest = { showColorMenu = false }) {
                        folderBackdropOptions.forEach { option ->
                            DropdownMenuItem(
                                text = {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Box(Modifier.size(18.dp).clip(RoundedCornerShape(2.dp)).background(option.color))
                                        Spacer(Modifier.width(10.dp))
                                        Text(androidx.compose.ui.res.stringResource(option.nameRes))
                                    }
                                },
                                onClick = {
                                    folderBackdrop = option.color
                                    prefs.edit().putInt("folder_backdrop_color:$folderId", option.color.toArgb()).apply()
                                    showColorMenu = false
                                }
                            )
                        }
                    }
                }
                Box {
                    Text("▣", color = launcherForegroundColor(), fontSize = 22.sp, modifier = Modifier.clickable { showIconMenu = true }.padding(8.dp))
                    DropdownMenu(expanded = showIconMenu, onDismissRequest = { showIconMenu = false }) {
                        DropdownMenuItem(
                            text = { Text(androidx.compose.ui.res.stringResource(R.string.folder_default_preview)) },
                            onClick = {
                                folderIcon = ""
                                prefs.edit().remove("folder_icon:$folderId").apply()
                                showIconMenu = false
                            }
                        )
                        folderIconOptions.forEach { option ->
                            DropdownMenuItem(
                                text = {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        androidx.compose.foundation.Image(
                                            painter = androidx.compose.ui.res.painterResource(option.drawable),
                                            contentDescription = null,
                                            modifier = Modifier.size(22.dp),
                                            colorFilter = androidx.compose.ui.graphics.ColorFilter.tint(tileIconTint(tileBackground))
                                        )
                                        Spacer(Modifier.width(10.dp))
                                        Text(if (folderIcon == option.id) "✓  ${androidx.compose.ui.res.stringResource(option.labelRes)}" else androidx.compose.ui.res.stringResource(option.labelRes))
                                    }
                                },
                                onClick = {
                                    folderIcon = option.id
                                    prefs.edit().putString("folder_icon:$folderId", option.id).apply()
                                    showIconMenu = false
                                }
                            )
                        }
                    }
                }
                Text("✎", color = launcherForegroundColor(), fontSize = 22.sp, modifier = Modifier.clickable(onClick = onRename).padding(8.dp))
            }
            BoxWithConstraints(Modifier.fillMaxWidth()) {
                val gap = 8.dp
                val cell = (maxWidth - gap * 5) / 6
                val step = cell + gap
                val density = androidx.compose.ui.platform.LocalDensity.current
                val unitPx = with(density) { step.toPx() }
                val origin = remember { mutableStateOf(Offset.Zero) }
                val bottom = order.maxOfOrNull { id -> (positions[id]?.y ?: 0) + tileUnits(id, effectiveSizes).second } ?: 1
                Box(Modifier.fillMaxWidth().height(cell * bottom + gap * (bottom - 1)).onGloballyPositioned { origin.value = it.localToRoot(Offset.Zero) }) {
                    order.forEach { id ->
                        val app = apps.firstOrNull { it.packageName == id.removePrefix("app:") } ?: return@forEach
                        val (wide, high) = tileUnits(id, effectiveSizes)
                        val width = cell * wide + gap * (wide - 1)
                        val height = cell * high + gap * (high - 1)
                        val appIconSize = minOf(width, height) * 0.42f
                        val pos = positions[id] ?: TilePosition(0, 0)
                        val icon = remember(app.packageName, app.icon) { app.icon.toBitmap(96, 96).asImageBitmap() }
                        Box(Modifier.offset(step * pos.x, step * pos.y)) {
                            DragReorderTile(
                                id, width, height,
                                onTileDrag = {},
                                onDragPosition = { center ->
                                    if (center == null) {
                                        draggedOutsideApp = null
                                        draggedOutsideCenter = null
                                        draggingOutside = false
                                    } else {
                                        val outside = center.x < dialogBoundsRoot.left ||
                                            center.x > dialogBoundsRoot.right ||
                                            center.y < dialogBoundsRoot.top ||
                                            center.y > dialogBoundsRoot.bottom
                                        draggingOutside = outside
                                        if (outside) {
                                            draggedOutsideApp = app
                                            draggedOutsideCenter = center
                                            // Outside the folder, show a compact 1x1 tile.
                                            // The source tile remains at its saved folder size and
                                            // reappears at that size as soon as the pointer returns.
                                            draggedTileWidth = cell
                                            draggedTileHeight = cell
                                        } else {
                                            draggedOutsideApp = null
                                            draggedOutsideCenter = null
                                            draggedTileWidth = width
                                            draggedTileHeight = height
                                        }
                                    }
                                },
                                onClick = { onLaunch(app) },
                                onLongPress = { menuTarget = id },
                                onDrop = { target ->
                                    val outsideFolder = target.x < dialogBoundsRoot.left ||
                                        target.x > dialogBoundsRoot.right ||
                                        target.y < dialogBoundsRoot.top ||
                                        target.y > dialogBoundsRoot.bottom
                                    if (outsideFolder) {
                                        keepBackgroundClearWhileClosing = true
                                        val screenTarget = dialogOriginScreen + (target - dialogOriginRoot)
                                        onMoveToHome(app, screenTarget)
                                        closeFolder()
                                    } else {
                                        val x = ((target.x - origin.value.x - with(density) { width.toPx() } / 2f) / unitPx).roundToInt().coerceIn(0, 6 - wide)
                                        val y = ((target.y - origin.value.y - with(density) { height.toPx() } / 2f) / unitPx).roundToInt().coerceAtLeast(0)
                                        positions = resolveTilePlacement(id, TilePosition(x, y), order, effectiveSizes, positions)
                                        order = order.sortedWith(compareBy<String> { positions[it]?.y ?: 0 }.thenBy { positions[it]?.x ?: 0 })
                                        val edit = prefs.edit().putString("folder_order:$folderId", order.joinToString(","))
                                        positions.forEach { (key, p) -> edit.putString("folder_pos:$folderId:$key", "${p.x},${p.y}") }
                                        edit.apply()
                                    }
                                }
                            ) {
                                Box(Modifier.fillMaxSize().clip(tileCornerShape).background(tileBackground.brush), contentAlignment = Alignment.Center) {
                                    androidx.compose.foundation.Image(
                                        icon,
                                        contentDescription = app.label,
                                        modifier = Modifier.size(appIconSize),
                                        contentScale = androidx.compose.ui.layout.ContentScale.Fit,
                                        colorFilter = if (app.isLawnicon) androidx.compose.ui.graphics.ColorFilter.tint(tileIconTint(tileBackground)) else null
                                    )
                                    NotificationBadge(notificationCounts[app.packageName] ?: 0, Modifier.align(Alignment.TopEnd).padding(4.dp))
                                }
                            }
                            DropdownMenu(expanded = menuTarget == id, onDismissRequest = { menuTarget = null }) {
                                if (ids.size <= 6) {
                                    listOf("1x1", "2x2", "4x2").forEach { option ->
                                        DropdownMenuItem(text = { Text(androidx.compose.ui.res.stringResource(R.string.tile_size, option)) }, onClick = {
                                            val next = sizes + (id to option)
                                            positions = resolveTilePlacement(id, positions[id] ?: TilePosition(0, 0), order, next, positions)
                                            sizes = next
                                            val edit = prefs.edit().putString("folder_size:$folderId:$id", option)
                                            positions.forEach { (key, p) -> edit.putString("folder_pos:$folderId:$key", "${p.x},${p.y}") }
                                            edit.apply()
                                            menuTarget = null
                                        })
                                    }
                                }
                                DropdownMenuItem(text = { Text(androidx.compose.ui.res.stringResource(R.string.move_to_home)) }, onClick = {
                                    onMoveToHome(app, null)
                                    menuTarget = null
                                    closeFolder()
                                })
                                DropdownMenuItem(text = { Text(androidx.compose.ui.res.stringResource(R.string.app_info_menu)) }, onClick = {
                                    context.launchSafely(Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${app.packageName}")), R.string.app_info_failed)
                                    menuTarget = null
                                })
                                DropdownMenuItem(text = { Text(androidx.compose.ui.res.stringResource(R.string.uninstall_menu)) }, onClick = {
                                    context.launchSafely(Intent(Intent.ACTION_DELETE, Uri.parse("package:${app.packageName}")), R.string.uninstall_screen_failed)
                                    menuTarget = null
                                })
                            }
                        }
                    }
                }
            }
            val folderShortcutIds = remember(folderId, folderRefreshVersion) {
                prefs.getString("folder_shortcut_ids:$folderId", "").orEmpty()
                    .split(',').filter(String::isNotBlank)
            }
            if (folderShortcutIds.isNotEmpty()) {
                Spacer(Modifier.height(12.dp))
                Text(context.getString(R.string.shortcuts_folder), color = launcherForegroundColor(), fontSize = 17.sp, fontWeight = FontWeight.Medium)
                folderShortcutIds.forEach { shortcutId ->
                    val shortcutIcon = remember(shortcutId) {
                        PinnedShortcutStore.iconFile(context, shortcutId)?.let { file ->
                            if (file.exists()) android.graphics.BitmapFactory.decodeFile(file.absolutePath)?.asImageBitmap() else null
                        }
                    }
                    Row(
                        Modifier.fillMaxWidth().padding(vertical = 5.dp)
                            .background(tileBackground.brush)
                            .clickable {
                                closeFolder()
                                PinnedShortcutStore.launch(context, shortcutId)
                            }
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (shortcutIcon != null) {
                            androidx.compose.foundation.Image(shortcutIcon, null, Modifier.size(32.dp))
                        } else {
                            Text("↗", color = launcherForegroundColor(), fontSize = 22.sp, modifier = Modifier.size(32.dp))
                        }
                        Spacer(Modifier.width(12.dp))
                        Text(PinnedShortcutStore.label(context, shortcutId), color = launcherForegroundColor(), modifier = Modifier.weight(1f))
                        Text("×", color = launcherForegroundColor(), fontSize = 22.sp,
                            modifier = Modifier.clickable {
                                PinnedShortcutStore.remove(context, shortcutId)
                                HomeTileRefreshSignal.requestRefresh()
                            }.padding(horizontal = 8.dp))
                    }
                }
            }
        }
        // A dragged tile is painted in this full-window layer once it leaves the
        // scrollable folder panel, so the scroll viewport cannot clip it.
        val previewApp = draggedOutsideApp
        val previewCenter = draggedOutsideCenter
        if (previewApp != null && previewCenter != null) {
            val density = androidx.compose.ui.platform.LocalDensity.current
            val previewBitmap = remember(previewApp.packageName, previewApp.icon) {
                previewApp.icon.toBitmap(96, 96).asImageBitmap()
            }
            val previewWidthPx = with(density) { draggedTileWidth.toPx() }
            val previewHeightPx = with(density) { draggedTileHeight.toPx() }
            val localCenter = previewCenter - rootOriginRoot
            Box(
                Modifier
                    .offset {
                        IntOffset(
                            (localCenter.x - previewWidthPx / 2f).roundToInt(),
                            (localCenter.y - previewHeightPx / 2f).roundToInt()
                        )
                    }
                    .size(draggedTileWidth, draggedTileHeight)
                    .clip(tileCornerShape)
                    .background(tileBackground.brush),
                contentAlignment = Alignment.Center
            ) {
                androidx.compose.foundation.Image(
                    previewBitmap,
                    contentDescription = previewApp.label,
                    modifier = Modifier.size(minOf(draggedTileWidth, draggedTileHeight) * 0.42f),
                    contentScale = androidx.compose.ui.layout.ContentScale.Fit,
                    colorFilter = if (previewApp.isLawnicon) {
                        androidx.compose.ui.graphics.ColorFilter.tint(tileIconTint(tileBackground))
                    } else null
                )
            }
        }
        }
    }
}
