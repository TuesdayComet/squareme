package com.morvel.squareme

import android.content.Intent
import android.net.Uri
import android.os.SystemClock
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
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
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.foundation.Canvas
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.toArgb
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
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
import com.morvel.squareme.ui.liquiddroid.liquidGlassSurface

@Composable
internal fun DragReorderTile(id: String, width: androidx.compose.ui.unit.Dp, height: androidx.compose.ui.unit.Dp, dragBounds: Rect = Rect.Zero, isDropTarget: Boolean = false, onDragPosition: (Offset?) -> Unit = {}, onTileDrag: (Boolean) -> Unit, onClick: () -> Unit, onLongPress: () -> Unit, onDrop: (Offset) -> Unit, content: @Composable () -> Unit) {
    var offset by remember(id) { mutableStateOf(Offset.Zero) }
    var center by remember(id) { mutableStateOf(Offset.Zero) }
    var armedVisual by remember(id) { mutableStateOf(false) }
    var pressedVisual by remember(id) { mutableStateOf(false) }
    val density = LocalDensity.current
    val latestOnDrop by rememberUpdatedState(onDrop)
    val latestOnDragPosition by rememberUpdatedState(onDragPosition)
    val targetScale by animateFloatAsState(if (isDropTarget) 1.12f else 1f, spring(dampingRatio = 0.58f, stiffness = 420f), label = "drop-target-scale")
    val pressScale by animateFloatAsState(if (pressedVisual) 0.96f else 1f, tween(90), label = "tile-press-scale")
    val pressTilt by animateFloatAsState(if (pressedVisual) 7f else 0f, tween(90), label = "tile-press-tilt")
    val pressDepth by animateFloatAsState(if (pressedVisual) with(density) { 3.dp.toPx() } else 0f, tween(90), label = "tile-press-depth")
    Box(Modifier.width(width).height(height).onGloballyPositioned { coords -> center = coords.localToRoot(Offset(coords.size.width / 2f, coords.size.height / 2f)) }
        .graphicsLayer {
            translationX = offset.x
            translationY = offset.y + pressDepth
            val scale = targetScale * (if (armedVisual) 1.06f else 1f)
            scaleX = scale
            scaleY = scale * pressScale
            rotationX = pressTilt
            cameraDistance = 12f * density.density
        }
        .pointerInput(id, dragBounds) {
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false)
                pressedVisual = true
                val startCenter = center
                var lastPosition = down.position
                var armPosition = down.position
                var armed = false
                var dragged = false
                var menuOpened = false
                var movedBeforeArm = false
                var distance = Offset.Zero
                fun clampCenter(candidate: Offset): Offset {
                    if (dragBounds.width <= 0f || dragBounds.height <= 0f) return candidate
                    val tileWidth = with(density) { width.toPx() }
                    val tileHeight = with(density) { height.toPx() }
                    val halfWidth = tileWidth / 2f
                    val halfHeight = tileHeight / 2f
                    val minX = dragBounds.left + halfWidth
                    val maxX = dragBounds.right - halfWidth
                    val minY = dragBounds.top + halfHeight
                    val maxY = dragBounds.bottom - halfHeight
                    return if (minX <= maxX && minY <= maxY) {
                        Offset(candidate.x.coerceIn(minX, maxX), candidate.y.coerceIn(minY, maxY))
                    } else Offset((dragBounds.left + dragBounds.right) / 2f, (dragBounds.top + dragBounds.bottom) / 2f)
                }
                try { while (true) {
                    val elapsed = SystemClock.uptimeMillis() - down.uptimeMillis
                    val event = if (dragged) awaitPointerEvent() else {
                        val waitUntil = if (!armed) 450L else 900L
                        withTimeoutOrNull((waitUntil - elapsed).coerceAtLeast(1L)) { awaitPointerEvent() }
                    }
                    if (event == null) {
                        if (dragged) continue
                        if (!armed) {
                            armed = true
                            armedVisual = true
                            armPosition = lastPosition
                            onTileDrag(true)
                        } else {
                            onLongPress()
                            menuOpened = true
                            break
                        }
                        continue
                    }
                    val change = event.changes.firstOrNull { it.id == down.id } ?: break
                    if (!change.pressed) {
                        if (dragged) {
                            val finalCenter = clampCenter(startCenter + distance)
                            latestOnDrop(finalCenter)
                            latestOnDragPosition(null)
                        }
                        else if (!menuOpened && !movedBeforeArm) onClick()
                        break
                    }
                    val eventElapsed = SystemClock.uptimeMillis() - down.uptimeMillis
                    if (!armed && eventElapsed >= 450L) {
                        armed = true
                        armedVisual = true
                        armPosition = lastPosition
                        onTileDrag(true)
                    }
                    if (armed && !dragged && eventElapsed >= 900L) {
                        onLongPress()
                        menuOpened = true
                        break
                    }
                    lastPosition = change.position
                    val movement = change.position - down.position
                    if (!armed && movement.getDistance() > viewConfiguration.touchSlop) movedBeforeArm = true
                    var dragStartedNow = false
                    if (armed && !dragged && (change.position - armPosition).getDistance() > viewConfiguration.touchSlop) {
                        dragged = true
                        distance = change.position - armPosition
                        dragStartedNow = true
                    }
                    if (dragged) {
                        if (!dragStartedNow) distance += change.position - change.previousPosition
                        val dragCenter = clampCenter(startCenter + distance)
                        offset = dragCenter - startCenter
                        latestOnDragPosition(dragCenter)
                        change.consume()
                    }
                } } finally {
                    onTileDrag(false)
                    latestOnDragPosition(null)
                    offset = Offset.Zero
                    armedVisual = false
                    pressedVisual = false
                }
            }
        }) { content() }
}

@Composable
fun MetroTile(text: String, color: Color, modifier: Modifier = Modifier, size: Int = 18) {
    val inset = if (size <= 25) 2.dp else if (size >= 40) 8.dp else 14.dp
    Box(modifier.clip(LocalTileCornerShape.current).background(color).padding(inset), contentAlignment = Alignment.Center) {
        Text(text, color = launcherForegroundColor(), fontSize = size.sp, lineHeight = (size + 5).sp)
    }
}

@Composable
internal fun WeatherClockTile(
    time: String,
    date: String,
    longDate: String,
    location: String,
    temperature: String,
    weatherIcon: String,
    isLarge: Boolean,
    transparentBackground: Boolean,
    tileBackground: TileBackgroundOption,
    modifier: Modifier = Modifier
) {
    val tileShape = LocalTileCornerShape.current
    if (!isLarge) {
        BoxWithConstraints(
            modifier.liquidGlassSurface(
                shape = tileShape,
                normalBrush = if (transparentBackground) Brush.linearGradient(listOf(Color.Transparent, Color.Transparent)) else tileBackground.brush,
                tint = tileBackground.colors.firstOrNull() ?: Color.Transparent
            ).clip(tileShape)
        ) {
            val compactPadding = if (maxWidth < 120.dp) 4.dp else 14.dp
            val clockSize = (maxHeight.value * 0.40f).coerceIn(18f, 42f).sp
            val dateSize = (maxHeight.value * 0.14f).coerceIn(8f, 15f).sp
            val iconSize = (maxHeight.value * 0.28f).coerceIn(14f, 29f).sp

            if (maxWidth < 120.dp) {
                Column(
                    Modifier.fillMaxSize().padding(compactPadding),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Text(time, color = launcherForegroundColor(), fontSize = clockSize, lineHeight = clockSize, maxLines = 1)
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
                        Text(weatherIcon, fontSize = iconSize, lineHeight = iconSize)
                        Spacer(Modifier.width(3.dp))
                        Text(temperature, color = launcherForegroundColor(), fontSize = (clockSize.value * 0.55f).sp, maxLines = 1)
                    }
                }
            } else {
                Row(
                    Modifier.fillMaxSize().padding(horizontal = compactPadding, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.Center) {
                        Text(time, color = launcherForegroundColor(), fontSize = clockSize, lineHeight = clockSize, maxLines = 1)
                        Text(date, color = launcherForegroundColor(), fontSize = dateSize, maxLines = 1)
                    }
                    Spacer(Modifier.width(8.dp))
                    Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.Center) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.End) {
                            Text(weatherIcon, fontSize = iconSize, lineHeight = iconSize)
                            Spacer(Modifier.width(4.dp))
                            Text(temperature, color = launcherForegroundColor(), fontSize = (clockSize.value * 0.58f).sp, maxLines = 1)
                        }
                        Text(location, color = launcherForegroundColor(), fontSize = dateSize, maxLines = 1)
                    }
                }
            }
        }
    } else {
        BoxWithConstraints(
            modifier.liquidGlassSurface(
                shape = tileShape,
                normalBrush = if (transparentBackground) Brush.linearGradient(listOf(Color.Transparent, Color.Transparent)) else tileBackground.brush,
                tint = tileBackground.colors.firstOrNull() ?: Color.Transparent
            ).clip(tileShape)
        ) {
            val clockSize = (maxHeight.value * 0.38f).coerceIn(44f, 72f).sp
            val dateSize = (maxHeight.value * 0.105f).coerceIn(11f, 16f).sp
            Column(Modifier.fillMaxSize().padding(horizontal = 18.dp, vertical = 8.dp)) {
                Box(Modifier.weight(2f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                    Text(time, color = launcherForegroundColor(), fontSize = clockSize, lineHeight = clockSize, maxLines = 1)
                }
                Row(Modifier.weight(1f).fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        longDate,
                        color = launcherForegroundColor().copy(alpha = 0.94f),
                        fontSize = dateSize,
                        lineHeight = (dateSize.value * 1.12f).sp,
                        maxLines = 2,
                        modifier = Modifier.weight(1f).padding(end = 12.dp)
                    )
                    Column(horizontalAlignment = Alignment.End) {
                        Text(location, color = launcherForegroundColor(), fontSize = dateSize, maxLines = 1)
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.End) {
                            Text(weatherIcon, fontSize = (dateSize.value * 1.65f).sp, lineHeight = (dateSize.value * 1.7f).sp)
                            Spacer(Modifier.width(5.dp))
                            Text(
                                temperature,
                                color = launcherForegroundColor(),
                                fontSize = (dateSize.value * 1.45f).sp,
                                lineHeight = (dateSize.value * 1.5f).sp,
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        }
    }

}


@Composable
internal fun MusicTile(snapshot: MusicSnapshot, hasAccess: Boolean, tileBackground: TileBackgroundOption, transparentBackground: Boolean, modifier: Modifier = Modifier, onEnableAccess: () -> Unit, onOpenMediaApp: () -> Unit) {
    Row(modifier.liquidGlassSurface(
        shape = LocalTileCornerShape.current,
        normalBrush = if (transparentBackground) Brush.linearGradient(listOf(Color.Transparent, Color.Transparent)) else tileBackground.brush,
        tint = tileBackground.colors.firstOrNull() ?: Color.Transparent
    ).clip(LocalTileCornerShape.current)) {
        Box(
            Modifier.weight(1f).fillMaxHeight()
                .then(if (transparentBackground) Modifier else Modifier.background(tileBackground.brush))
                .clickable(onClick = if (!hasAccess) onEnableAccess else onOpenMediaApp),
            contentAlignment = Alignment.Center
        ) {
            if (snapshot.artwork != null) {
                androidx.compose.foundation.Image(snapshot.artwork.asImageBitmap(), contentDescription = androidx.compose.ui.res.stringResource(R.string.music_album_art), modifier = Modifier.fillMaxSize(), contentScale = androidx.compose.ui.layout.ContentScale.Crop)
            } else Text("♫", color = launcherForegroundColor().copy(alpha = 0.9f), fontSize = 48.sp)
        }
        BoxWithConstraints(Modifier.weight(1f).fillMaxHeight()) {
            val titleSize = (maxHeight.value * 0.15f).coerceIn(10f, 18f).sp
            val artistSize = (maxHeight.value * 0.112f).coerceIn(9f, 14f).sp
            Column(Modifier.fillMaxSize()) {
            Column(
                Modifier.weight(1f).fillMaxWidth()
                    .then(if (!hasAccess) Modifier.clickable(onClick = onEnableAccess) else Modifier)
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.Center
            ) {
                val heading = when {
                    !hasAccess -> androidx.compose.ui.res.stringResource(R.string.media_access_required)
                    !snapshot.hasSession -> androidx.compose.ui.res.stringResource(R.string.music_not_playing)
                    else -> snapshot.title.ifBlank { androidx.compose.ui.res.stringResource(R.string.unknown_track) }
                }
                val subtitle = when {
                    !hasAccess -> androidx.compose.ui.res.stringResource(R.string.tap_to_grant_access)
                    snapshot.artist.isNotBlank() -> snapshot.artist
                    snapshot.hasSession -> androidx.compose.ui.res.stringResource(R.string.media_player)
                    else -> androidx.compose.ui.res.stringResource(R.string.media_player_tap_to_open)
                }
                Text(heading, color = launcherForegroundColor(), fontSize = titleSize, maxLines = 1, softWrap = false, modifier = Modifier.fillMaxWidth().basicMarquee(iterations = Int.MAX_VALUE, initialDelayMillis = 1_000))
                Text(
                    subtitle,
                    color = launcherForegroundColor().copy(alpha = 0.78f),
                    fontSize = artistSize,
                    maxLines = 1,
                    softWrap = false,
                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                    modifier = Modifier.fillMaxWidth()
                )
            }
            Row(Modifier.weight(1f).fillMaxWidth().padding(horizontal = 8.dp), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
                Text("|◀", color = launcherForegroundColor(), fontSize = 22.sp, modifier = Modifier.clickable { MediaPlaybackStore.previous() })
                Text(if (snapshot.playing) "Ⅱ" else "▶", color = launcherForegroundColor(), fontSize = 27.sp, modifier = Modifier.clickable { MediaPlaybackStore.togglePlayback() })
                Text("▶|", color = launcherForegroundColor(), fontSize = 22.sp, modifier = Modifier.clickable { MediaPlaybackStore.next() })
            }
            }
        }
    }
}

@Composable
internal fun FolderTile(packageNames: List<String>, apps: List<LaunchableApp>, tileBackground: TileBackgroundOption, notificationCounts: Map<String, Int>, folderIcon: String = "", modifier: Modifier = Modifier) {
    BoxWithConstraints(modifier.liquidGlassSurface(
        shape = LocalTileCornerShape.current,
        normalBrush = tileBackground.brush,
        tint = tileBackground.colors.firstOrNull() ?: Color.Transparent
    ).clip(LocalTileCornerShape.current)) {
        val categoryDrawable = when (folderIcon) {
            "banking" -> R.drawable.ic_folder_banking
            "games" -> R.drawable.ic_folder_games
            "mail" -> R.drawable.ic_folder_mail
            "shopping" -> R.drawable.ic_folder_shopping
            "social" -> R.drawable.ic_folder_social
            "work" -> R.drawable.ic_folder_work
            "media" -> R.drawable.ic_folder_media
            "browsers" -> R.drawable.ic_folder_browsers
            "ai" -> R.drawable.ic_folder_ai
            else -> null
        }
        if (categoryDrawable != null) {
            androidx.compose.foundation.Image(
                painter = androidx.compose.ui.res.painterResource(categoryDrawable),
                contentDescription = androidx.compose.ui.res.stringResource(R.string.folder_icon_accessibility, folderIcon),
                modifier = Modifier.align(Alignment.Center).size(minOf(maxWidth, maxHeight) * 0.58f),
                colorFilter = androidx.compose.ui.graphics.ColorFilter.tint(launcherForegroundColor())
            )
            // Circular folder tiles use an upward semicircle; other shapes keep the straight line.
            val isCircularFolder = TileCornerStyleStore.selected == TileCornerStyle.FULL &&
                (maxWidth.value / maxHeight.value.coerceAtLeast(1f)) in 0.84f..1.18f
            if (isCircularFolder) {
                // Resolve the composable color before entering Canvas' non-composable draw scope.
                val folderForegroundColor = launcherForegroundColor()
                Canvas(
                    Modifier
                        .align(Alignment.TopCenter)
                        .padding(horizontal = 8.dp, vertical = 5.dp)
                        .fillMaxWidth()
                        .aspectRatio(2f)
                ) {
                    val strokeWidth = 2.dp.toPx()
                    // Draw the upper half of an ellipse, from left to right.
                    drawArc(
                        color = folderForegroundColor.copy(alpha = 0.55f),
                        startAngle = -180f,
                        sweepAngle = 180f,
                        useCenter = false,
                        topLeft = Offset.Zero,
                        size = androidx.compose.ui.geometry.Size(size.width, size.width),
                        style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
                    )
                }
            } else {
                Box(
                    Modifier
                        .align(Alignment.TopCenter)
                        .padding(horizontal = 8.dp, vertical = 5.dp)
                        .fillMaxWidth()
                        .height(2.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(launcherForegroundColor().copy(alpha = 0.55f))
                )
            }
        } else {
        val iconSize = minOf(maxWidth * 0.24f, maxHeight * 0.24f, 48.dp)
        val halfW = maxWidth / 2
        val halfH = maxHeight / 2
        repeat(4) { index ->
            val packageName = packageNames.getOrNull(index)
            val x = if (index % 2 == 0) 0.dp else halfW
            val y = if (index < 2) 0.dp else halfH
            Box(Modifier.offset(x = x, y = y).width(halfW).height(halfH).background(tileBackground.brush), contentAlignment = Alignment.Center) {
                packageName?.let { name -> apps.firstOrNull { it.packageName == name }?.let { app ->
                    val icon = remember(app.packageName, app.icon) { app.icon.toBitmap(64, 64).asImageBitmap() }
                    androidx.compose.foundation.Image(
                        icon,
                        contentDescription = null,
                        modifier = Modifier.size(iconSize),
                        colorFilter = if (app.isLawnicon) androidx.compose.ui.graphics.ColorFilter.tint(launcherForegroundColor()) else null
                    )
                    NotificationBadge(notificationCounts[app.packageName] ?: 0, Modifier.align(Alignment.TopEnd).padding(2.dp))
                } }
            }
        }
        Box(Modifier.align(Alignment.Center).fillMaxWidth().height(1.dp).background(launcherForegroundColor().copy(alpha = 0.38f)))
        Box(Modifier.align(Alignment.Center).fillMaxHeight().width(1.dp).background(launcherForegroundColor().copy(alpha = 0.38f)))
        }
    }
}

@Composable
internal fun NotificationBadge(count: Int, modifier: Modifier = Modifier) {
    if (count > 0) {
        Box(modifier.size(21.dp).clip(CircleShape).background(Color(0xFFE52235)), contentAlignment = Alignment.Center) {
            Text(if (count > 99) "99+" else count.toString(), color = launcherForegroundColor(), fontSize = if (count > 99) 8.sp else 11.sp, fontWeight = FontWeight.Bold, maxLines = 1)
        }
    }
}
