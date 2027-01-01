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
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.drawable.toBitmap
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import kotlinx.coroutines.Dispatchers
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt
import com.morvel.squareme.ui.liquiddroid.liquidGlassSurface

@Composable
internal fun DragReorderTile(id: String, width: androidx.compose.ui.unit.Dp, height: androidx.compose.ui.unit.Dp, dragBounds: Rect = Rect.Zero, isDropTarget: Boolean = false, onDragPosition: (Offset?) -> Unit = {}, onTileDrag: (Boolean) -> Unit, onClick: () -> Unit, onLongPress: () -> Unit, onDrop: (Offset) -> Unit, layoutLocked: Boolean = false, content: @Composable () -> Unit) {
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
        .pointerInput(id, dragBounds, layoutLocked) {
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false)
                if (layoutLocked) {
                    var movedWhileLocked = false
                    var releasedWhileLocked = false
                    val completedTap = withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) {
                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                            if (!change.pressed) {
                                releasedWhileLocked = true
                                return@withTimeoutOrNull true
                            }
                            if ((change.position - down.position).getDistance() > viewConfiguration.touchSlop) {
                                movedWhileLocked = true
                                change.consume()
                                return@withTimeoutOrNull false
                            }
                        }
                        false
                    }
                    if (completedTap == true && releasedWhileLocked && !movedWhileLocked) onClick()
                    return@awaitEachGesture
                }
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
    weatherInfo: WeatherInfo,
    isLarge: Boolean,
    transparentBackground: Boolean,
    tileBackground: TileBackgroundOption,
    modifier: Modifier = Modifier,
    style: String = "classic"
) {
    when (style) {
        "glass" -> GlassWeatherClockTile(time, date, longDate, location, weatherInfo, isLarge, transparentBackground, tileBackground, modifier)
        "split" -> SplitWeatherClockTile(time, date, longDate, location, weatherInfo, isLarge, transparentBackground, tileBackground, modifier)
        "glassmorphism", "swiss", "cyber", "flip", "bento", "pastel" ->
            GalleryWeatherClockTile(style, time, date, longDate, location, weatherInfo, isLarge, transparentBackground, tileBackground, modifier)
        else -> ClassicWeatherClockTile(time, date, longDate, location, weatherInfo, isLarge, transparentBackground, tileBackground, modifier)
    }
}

@Composable
private fun ClassicWeatherClockTile(
    time: String, date: String, longDate: String, location: String, weather: WeatherInfo,
    isLarge: Boolean, transparentBackground: Boolean, tileBackground: TileBackgroundOption,
    modifier: Modifier = Modifier
) {

    val (tintPosition, foreground) = glassIconTint(tileBackground)
    val shape = LocalTileCornerShape.current
    BoxWithConstraints(modifier.then(tintPosition).liquidGlassSurface(
        shape = shape,
        normalBrush = if (transparentBackground) Brush.linearGradient(listOf(Color.Transparent, Color.Transparent)) else tileBackground.brush,
        tint = tileBackground.colors.firstOrNull() ?: Color.Transparent
    ).clip(shape)) {
        val clockSize = (maxHeight.value * if (isLarge) 0.31f else 0.40f).coerceIn(18f, if (isLarge) 58f else 42f).sp
        val infoSize = (maxHeight.value * 0.105f).coerceIn(9f, 14f).sp
        if (!isLarge) {
            Row(Modifier.fillMaxSize().padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.Center) {
                    Text(time, color = foreground, fontSize = clockSize, maxLines = 1)
                    Text(date, color = foreground.copy(alpha = .75f), fontSize = infoSize, maxLines = 1)
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text("${weather.icon} ${weather.temperature}", color = foreground, fontSize = (clockSize.value * .48f).sp, maxLines = 1)
                    Text(location, color = foreground.copy(alpha = .75f), fontSize = infoSize, maxLines = 1)
                }
            }
        } else {
            Column(Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 9.dp), verticalArrangement = Arrangement.SpaceBetween) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(time, color = foreground, fontSize = clockSize, lineHeight = clockSize, maxLines = 1)
                        Text("$date · $longDate", color = foreground.copy(alpha = .72f), fontSize = infoSize, maxLines = 1)
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text(weather.icon, fontSize = 30.sp)
                        Text(weather.temperature, color = foreground, fontSize = 24.sp, fontWeight = FontWeight.Medium)
                    }
                }
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                    Column(Modifier.weight(1f)) {
                        Text(location, color = foreground, fontSize = infoSize, maxLines = 1)
                        Text(weather.description.ifBlank { " " }, color = foreground.copy(alpha = .78f), fontSize = infoSize, maxLines = 1)
                    }
                }
            }
        }
    }
}

@Composable
private fun GlassWeatherClockTile(
    time: String, date: String, longDate: String, location: String, weather: WeatherInfo,
    isLarge: Boolean, transparentBackground: Boolean, tileBackground: TileBackgroundOption,
    modifier: Modifier = Modifier
) {

    val (tintPosition, foreground) = glassIconTint(tileBackground)
    val shape = LocalTileCornerShape.current
    BoxWithConstraints(modifier.then(tintPosition).liquidGlassSurface(
        shape = shape,
        normalBrush = if (transparentBackground) Brush.linearGradient(listOf(Color.Transparent, Color.Transparent)) else tileBackground.brush,
        tint = tileBackground.colors.firstOrNull() ?: Color.Transparent
    ).clip(shape)) {
        val timeSize = (maxHeight.value * if (isLarge) .32f else .36f).coerceIn(20f, if (isLarge) 60f else 44f).sp
        val small = (maxHeight.value * .105f).coerceIn(9f, 14f).sp
        Column(Modifier.fillMaxSize().padding(if (isLarge) 14.dp else 9.dp), verticalArrangement = Arrangement.SpaceBetween) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(date, color = foreground.copy(alpha = .8f), fontSize = small)
                Text("◦ LIVE", color = foreground.copy(alpha = .62f), fontSize = (small.value * .8f).sp)
            }
            if (isLarge) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(time, color = foreground, fontSize = timeSize, lineHeight = timeSize, modifier = Modifier.weight(1f), maxLines = 1)
                    Column(horizontalAlignment = Alignment.End) {
                        Text(weather.icon, fontSize = 29.sp)
                        Text(weather.temperature, color = foreground, fontSize = 22.sp, fontWeight = FontWeight.Medium)
                    }
                }
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(foreground.copy(alpha = .10f)).padding(horizontal = 10.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(location, color = foreground, fontSize = small, maxLines = 1)
                        Text(weather.description, color = foreground.copy(alpha = .75f), fontSize = (small.value * .9f).sp, maxLines = 1)
                        Text("${stringResource(R.string.humidity)} ${weather.humidity} · ${stringResource(R.string.wind)} ${weather.wind}", color = foreground.copy(alpha = .68f), fontSize = (small.value * .78f).sp, maxLines = 1)
                    }
                    Text("↓ ${weather.minimum}  ↑ ${weather.maximum}", color = foreground, fontSize = small, fontWeight = FontWeight.Medium)
                }
                HourlyForecastStrip(weather.hourly, small, foreground)
            } else {
                Text(time, color = foreground, fontSize = timeSize, lineHeight = timeSize, maxLines = 1)
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(foreground.copy(alpha = .10f)).padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(weather.icon, fontSize = 22.sp)
                    Spacer(Modifier.width(6.dp))
                    Text(weather.temperature, color = foreground, fontSize = 18.sp, fontWeight = FontWeight.Medium)
                    Spacer(Modifier.width(6.dp))
                    Text(location, color = foreground.copy(alpha = .78f), fontSize = small, maxLines = 1)
                }
            }
        }
    }
}

@Composable
private fun SplitWeatherClockTile(
    time: String, date: String, longDate: String, location: String, weather: WeatherInfo,
    isLarge: Boolean, transparentBackground: Boolean, tileBackground: TileBackgroundOption,
    modifier: Modifier = Modifier
) {

    val (tintPosition, foreground) = glassIconTint(tileBackground)
    val shape = LocalTileCornerShape.current
    BoxWithConstraints(modifier.then(tintPosition).liquidGlassSurface(
        shape = shape,
        normalBrush = if (transparentBackground) Brush.linearGradient(listOf(Color.Transparent, Color.Transparent)) else tileBackground.brush,
        tint = tileBackground.colors.firstOrNull() ?: Color.Transparent
    ).clip(shape)) {
        val timeSize = (maxHeight.value * if (isLarge) .30f else .34f).coerceIn(18f, if (isLarge) 56f else 42f).sp
        val infoSize = (maxHeight.value * .105f).coerceIn(9f, 14f).sp
        if (isLarge) {
            Column(Modifier.fillMaxSize().padding(12.dp), verticalArrangement = Arrangement.SpaceBetween) {
                Row(Modifier.fillMaxWidth().weight(1f), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1.1f)) {
                        Text(time, color = foreground, fontSize = timeSize, lineHeight = timeSize, maxLines = 1)
                        Text(date, color = foreground.copy(alpha = .75f), fontSize = infoSize)
                        Text(longDate, color = foreground.copy(alpha = .6f), fontSize = (infoSize.value * .85f).sp, maxLines = 1)
                    }
                    Box(Modifier.width(1.dp).fillMaxHeight(.8f).background(foreground.copy(alpha = .22f)))
                    Column(Modifier.weight(.9f), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                        Text(weather.icon, fontSize = 30.sp)
                        Text(weather.temperature, color = foreground, fontSize = 25.sp, fontWeight = FontWeight.Medium)
                        Text(weather.description, color = foreground.copy(alpha = .75f), fontSize = infoSize, maxLines = 1)
                    }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Column(Modifier.weight(1f)) {
                        Text(location, color = foreground, fontSize = infoSize, maxLines = 1)
                        Text("${stringResource(R.string.humidity)} ${weather.humidity} · ${stringResource(R.string.wind)} ${weather.wind}", color = foreground.copy(alpha = .7f), fontSize = (infoSize.value * .78f).sp, maxLines = 1)
                    }
                    Text("↓ ${weather.minimum}   ↑ ${weather.maximum}", color = foreground, fontSize = infoSize, fontWeight = FontWeight.Medium)
                }
                HourlyForecastStrip(weather.hourly, infoSize, foreground)
            }
        } else {
            Row(Modifier.fillMaxSize().padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(time, color = foreground, fontSize = timeSize, maxLines = 1)
                    Text(date, color = foreground.copy(alpha = .7f), fontSize = infoSize)
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(weather.icon, fontSize = 22.sp)
                    Text(weather.temperature, color = foreground, fontSize = 17.sp)
                }
            }
        }
    }
}


@Composable
private fun GalleryWeatherClockTile(
    style: String, time: String, date: String, longDate: String, location: String, weather: WeatherInfo,
    isLarge: Boolean, transparentBackground: Boolean, tileBackground: TileBackgroundOption,
    modifier: Modifier = Modifier
) {

    val (tintPosition, foreground) = glassIconTint(tileBackground)
    val base = when (style) {
        "cyber" -> Color(0xFF090D1C)
        "flip" -> Color(0xFF241B13)
        "pastel" -> Color(0xFFE7DDF4)
        "glassmorphism" -> Color(0xFF24334B)
        "bento" -> Color(0xFF17202B)
        else -> Color(0xFFF1F2F3)
    }
    val ink = foreground
    val accent = foreground
    val shape = LocalTileCornerShape.current
    BoxWithConstraints(
        modifier.then(tintPosition).liquidGlassSurface(
            shape = shape,
            normalBrush = when {
                transparentBackground -> Brush.linearGradient(listOf(Color.Transparent, Color.Transparent))
                style == "pastel" -> Brush.linearGradient(listOf(Color(0xFFF8E8E9), Color(0xFFDDEAF7)))
                style == "cyber" -> Brush.linearGradient(listOf(Color(0xFF090D1C), Color(0xFF20132E)))
                style == "glassmorphism" -> Brush.linearGradient(listOf(Color(0xFF314C70), Color(0xFF725B91)))
                style == "flip" -> Brush.linearGradient(listOf(Color(0xFF33251A), Color(0xFF17120E)))
                style == "bento" -> Brush.linearGradient(listOf(Color(0xFF1B2838), Color(0xFF101820)))
                else -> Brush.linearGradient(listOf(Color(0xFFF7F7F5), Color(0xFFE2E5E8)))
            },
            tint = tileBackground.colors.firstOrNull() ?: Color.Transparent
        ).clip(shape)
    ) {
        val clock = (maxHeight.value * if (isLarge) .34f else .40f).coerceIn(18f, if (isLarge) 58f else 40f).sp
        val small = (maxHeight.value * .105f).coerceIn(9f, 14f).sp
        if (!isLarge) {
            Column(Modifier.fillMaxSize().padding(9.dp), verticalArrangement = Arrangement.SpaceBetween) {
                Text(time, color = ink, fontSize = clock, maxLines = 1)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(weather.icon, fontSize = 22.sp)
                    Spacer(Modifier.width(6.dp))
                    Column(Modifier.weight(1f)) {
                        Text(weather.temperature, color = ink, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
                        Text(location, color = ink.copy(alpha = .72f), fontSize = small, maxLines = 1)
                    }
                }
            }
        } else when (style) {
            "swiss" -> Column(Modifier.fillMaxSize().padding(14.dp), verticalArrangement = Arrangement.SpaceBetween) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("SYS.LOC  /  ${location.uppercase()}", color = ink.copy(alpha = .7f), fontSize = small, maxLines = 1)
                    Text("UTC", color = ink.copy(alpha = .55f), fontSize = small)
                }
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom) {
                    Text(time, color = ink, fontSize = clock, lineHeight = clock, modifier = Modifier.weight(1f), maxLines = 1)
                    Column(horizontalAlignment = Alignment.End) {
                        Text(weather.icon, fontSize = 28.sp)
                        Text(weather.temperature, color = ink, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                    }
                }
                Box(Modifier.fillMaxWidth().height(1.dp).background(ink.copy(alpha = .35f)))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("$date  ·  ${weather.description}", color = ink, fontSize = small, maxLines = 1)
                    Text("↓${weather.minimum}  ↑${weather.maximum}", color = ink, fontSize = small, fontWeight = FontWeight.Bold)
                }
                HourlyForecastStrip(weather.hourly, small, ink)
            }
            "cyber" -> Column(Modifier.fillMaxSize().padding(13.dp), verticalArrangement = Arrangement.SpaceBetween) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("● ${location.uppercase()}", color = accent, fontSize = small, maxLines = 1)
                    Text("LIVE //", color = Color(0xFFFF4CCB), fontSize = small)
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(time, color = ink, fontSize = clock, lineHeight = clock, modifier = Modifier.weight(1f), maxLines = 1)
                    Column(horizontalAlignment = Alignment.End) {
                        Text(weather.icon, fontSize = 27.sp)
                        Text(weather.temperature, color = accent, fontSize = 23.sp, fontWeight = FontWeight.Bold)
                    }
                }
                Text("${weather.description}   ${stringResource(R.string.low)} ${weather.minimum}  /  ${stringResource(R.string.high)} ${weather.maximum}", color = ink, fontSize = small, maxLines = 1)
                Box(Modifier.fillMaxWidth().height(1.dp).background(accent.copy(alpha = .65f)))
                HourlyForecastStrip(weather.hourly, small, ink)
            }
            "flip" -> Column(Modifier.fillMaxSize().padding(12.dp), verticalArrangement = Arrangement.SpaceBetween) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(location, color = accent, fontSize = small, maxLines = 1)
                    Text(date, color = ink.copy(alpha = .65f), fontSize = small)
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(time, color = ink, fontSize = clock, lineHeight = clock, modifier = Modifier.weight(1f), maxLines = 1)
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(weather.icon, fontSize = 29.sp)
                        Text(weather.temperature, color = accent, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                    }
                }
                Text(weather.description, color = ink, fontSize = small)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("${stringResource(R.string.low)}  ${weather.minimum}", color = accent, fontSize = small)
                    Text("${stringResource(R.string.high)}  ${weather.maximum}", color = accent, fontSize = small)
                }
                HourlyForecastStrip(weather.hourly, small, ink)
            }
            "bento" -> Column(Modifier.fillMaxSize().padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(Modifier.weight(1f).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Column(Modifier.weight(1.3f).fillMaxHeight().clip(RoundedCornerShape(10.dp)).background(ink.copy(alpha = .09f)).padding(8.dp), verticalArrangement = Arrangement.SpaceBetween) {
                        Text(time, color = ink, fontSize = clock, maxLines = 1)
                        Text(date, color = ink.copy(alpha = .7f), fontSize = small)
                    }
                    Column(Modifier.weight(.8f).fillMaxHeight().clip(RoundedCornerShape(10.dp)).background(ink.copy(alpha = .09f)).padding(8.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                        Text(weather.icon, fontSize = 25.sp)
                        Text(weather.temperature, color = ink, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                        Text(weather.description, color = ink, fontSize = (small.value * .8f).sp, maxLines = 1)
                    }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("↓ ${weather.minimum}", color = ink, fontSize = small, modifier = Modifier.weight(1f).clip(RoundedCornerShape(8.dp)).background(ink.copy(alpha = .09f)).padding(7.dp))
                    Text("↑ ${weather.maximum}", color = ink, fontSize = small, modifier = Modifier.weight(1f).clip(RoundedCornerShape(8.dp)).background(ink.copy(alpha = .09f)).padding(7.dp))
                }
                HourlyForecastStrip(weather.hourly, small, ink)
            }
            "pastel" -> Column(Modifier.fillMaxSize().padding(13.dp), verticalArrangement = Arrangement.SpaceBetween) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(location, color = ink.copy(alpha = .75f), fontSize = small, maxLines = 1)
                    Text(date, color = ink.copy(alpha = .65f), fontSize = small)
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(time, color = ink, fontSize = clock, lineHeight = clock, maxLines = 1)
                        Text(longDate, color = ink.copy(alpha = .65f), fontSize = small, maxLines = 1)
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(weather.icon, fontSize = 28.sp)
                        Text(weather.temperature, color = ink, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                    }
                }
                Text(weather.description, color = ink, fontSize = small)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("${stringResource(R.string.min)} ${weather.minimum}", color = accent, fontSize = small, fontWeight = FontWeight.SemiBold)
                    Text("${stringResource(R.string.max)} ${weather.maximum}", color = accent, fontSize = small, fontWeight = FontWeight.SemiBold)
                }
                HourlyForecastStrip(weather.hourly, small, ink)
            }
            else -> Column(Modifier.fillMaxSize().padding(13.dp), verticalArrangement = Arrangement.SpaceBetween) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(location, color = ink, fontSize = small, maxLines = 1)
                    Text(date, color = ink.copy(alpha = .7f), fontSize = small)
                }
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(time, color = ink, fontSize = clock, lineHeight = clock, modifier = Modifier.weight(1f), maxLines = 1)
                    Column(horizontalAlignment = Alignment.End) {
                        Text(weather.icon, fontSize = 30.sp)
                        Text(weather.temperature, color = ink, fontSize = 24.sp, fontWeight = FontWeight.Bold)
                    }
                }
                Text(weather.description, color = ink, fontSize = small)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("${stringResource(R.string.humidity)} ${weather.humidity}  ·  ${stringResource(R.string.wind)} ${weather.wind}", color = ink.copy(alpha = .7f), fontSize = small)
                    Text("↓ ${weather.minimum}   ↑ ${weather.maximum}", color = ink, fontSize = small, fontWeight = FontWeight.SemiBold)
                }
                HourlyForecastStrip(weather.hourly, small, ink)
            }
        }
    }
}

@Composable
private fun HourlyForecastStrip(items: List<HourlyWeather>, fontSize: androidx.compose.ui.unit.TextUnit, foreground: Color) {
    if (items.isEmpty()) return
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        items.take(6).forEach { item ->
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(item.time, color = foreground.copy(alpha = .68f), fontSize = (fontSize.value * .78f).sp, maxLines = 1)
                Text(item.icon, fontSize = (fontSize.value * 1.2f).sp, maxLines = 1)
                Text(item.temperature, color = foreground, fontSize = (fontSize.value * .9f).sp, maxLines = 1)
            }
        }
    }
}

@Composable
internal fun MusicTile(
    snapshot: MusicSnapshot,
    hasAccess: Boolean,
    tileBackground: TileBackgroundOption,
    transparentBackground: Boolean,
    isCompact: Boolean = false,
    modifier: Modifier = Modifier,
    onEnableAccess: () -> Unit,
    onOpenMediaApp: () -> Unit
) {
    val (tintPosition, foreground) = glassIconTint(tileBackground)
    val tileModifier = modifier.then(tintPosition).liquidGlassSurface(
        shape = LocalTileCornerShape.current,
        normalBrush = if (transparentBackground) Brush.linearGradient(listOf(Color.Transparent, Color.Transparent)) else tileBackground.brush,
        tint = tileBackground.colors.firstOrNull() ?: Color.Transparent
    ).clip(LocalTileCornerShape.current)

    if (isCompact) {
        // Compact 2x2 player: artwork fills the tile and transport controls sit
        // directly over the cover. Keep the same MediaPlaybackStore actions used
        // by the wide player so both layouts control the same active session.
        Box(tileModifier) {
            Box(
                Modifier.fillMaxSize()
                    .then(if (transparentBackground) Modifier else Modifier.background(tileBackground.brush))
                    .clickable(onClick = if (!hasAccess) onEnableAccess else onOpenMediaApp),
                contentAlignment = Alignment.Center
            ) {
                if (snapshot.artwork != null) {
                    androidx.compose.foundation.Image(
                        snapshot.artwork.asImageBitmap(),
                        contentDescription = androidx.compose.ui.res.stringResource(R.string.music_album_art),
                        modifier = Modifier.fillMaxSize(),
                        contentScale = androidx.compose.ui.layout.ContentScale.Crop
                    )
                } else {
                    Text("♫", color = tileIconTint(tileBackground), fontSize = 56.sp)
                }
            }

            // Size the overlay from the actual tile width. Fixed 38/50dp controls
            // overflow on narrow phone grids even though they fit on tablets.
            BoxWithConstraints(Modifier.align(Alignment.Center).fillMaxWidth()) {
                val sideButtonSize = (maxWidth * 0.24f).coerceIn(24.dp, 34.dp)
                val centerButtonSize = (maxWidth * 0.30f).coerceIn(30.dp, 40.dp)
                val sideIconSize = (sideButtonSize.value * 0.43f).sp
                val centerIconSize = (centerButtonSize.value * 0.46f).sp
                val controlBackground = Color.Black.copy(alpha = 0.42f)

                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 4.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        Modifier.size(sideButtonSize).clip(CircleShape).background(controlBackground)
                            .clickable { if (!hasAccess) onEnableAccess() else MediaPlaybackStore.previous() },
                        contentAlignment = Alignment.Center
                    ) {
                        Text("|◀", color = Color.White, fontSize = sideIconSize, fontWeight = FontWeight.SemiBold)
                    }
                    Box(
                        Modifier.size(centerButtonSize).clip(CircleShape).background(controlBackground)
                            .clickable { if (!hasAccess) onEnableAccess() else MediaPlaybackStore.togglePlayback() },
                        contentAlignment = Alignment.Center
                    ) {
                        Text(if (snapshot.playing) "Ⅱ" else "▶", color = Color.White, fontSize = centerIconSize, fontWeight = FontWeight.Bold)
                    }
                    Box(
                        Modifier.size(sideButtonSize).clip(CircleShape).background(controlBackground)
                            .clickable { if (!hasAccess) onEnableAccess() else MediaPlaybackStore.next() },
                        contentAlignment = Alignment.Center
                    ) {
                        Text("▶|", color = Color.White, fontSize = sideIconSize, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
    } else {
        Row(tileModifier) {
            Box(
                Modifier.weight(1f).fillMaxHeight()
                    .then(if (transparentBackground) Modifier else Modifier.background(tileBackground.brush))
                    .clickable(onClick = if (!hasAccess) onEnableAccess else onOpenMediaApp),
                contentAlignment = Alignment.Center
            ) {
                if (snapshot.artwork != null) {
                    androidx.compose.foundation.Image(
                        snapshot.artwork.asImageBitmap(),
                        contentDescription = androidx.compose.ui.res.stringResource(R.string.music_album_art),
                        modifier = Modifier.fillMaxSize(),
                        contentScale = androidx.compose.ui.layout.ContentScale.Crop
                    )
                } else Text("♫", color = tileIconTint(tileBackground), fontSize = 48.sp)
            }
            BoxWithConstraints(Modifier.weight(1f).fillMaxHeight()) {
                val titleSize = (maxHeight.value * 0.15f).coerceIn(10f, 18f).sp
                val artistSize = (maxHeight.value * 0.112f).coerceIn(9f, 14f).sp
                Column(Modifier.fillMaxSize()) {
                    Column(
                        Modifier.weight(1f).fillMaxWidth()
                            .then(if (!hasAccess) Modifier.clickable(onClick = onEnableAccess) else Modifier)
                            .padding(horizontal = 12.dp, vertical = 2.dp),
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
                        Text(heading, color = foreground, fontSize = titleSize, lineHeight = titleSize * 1.2f, maxLines = 1, softWrap = false, modifier = Modifier.fillMaxWidth().basicMarquee(iterations = Int.MAX_VALUE, initialDelayMillis = 1_000))
                        Text(
                            subtitle,
                            color = foreground.copy(alpha = 0.78f),
                            fontSize = artistSize,
                            lineHeight = artistSize * 1.2f,
                            maxLines = 1,
                            softWrap = false,
                            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    val mediaIconTint = foreground
                    Row(Modifier.weight(1f).fillMaxWidth().padding(horizontal = 8.dp), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
                        Text("|◀", color = mediaIconTint, fontSize = 22.sp, modifier = Modifier.clickable { MediaPlaybackStore.previous() })
                        Text(if (snapshot.playing) "Ⅱ" else "▶", color = mediaIconTint, fontSize = 27.sp, modifier = Modifier.clickable { MediaPlaybackStore.togglePlayback() })
                        Text("▶|", color = mediaIconTint, fontSize = 22.sp, modifier = Modifier.clickable { MediaPlaybackStore.next() })
                    }
                }
            }
        }
    }
}

@Composable
internal fun FolderTile(packageNames: List<String>, apps: List<LaunchableApp>, tileBackground: TileBackgroundOption, notificationCounts: Map<String, Int>, folderIcon: String = "", modifier: Modifier = Modifier) {
    val (tintPosition, glassTint) = glassIconTint(tileBackground)
    BoxWithConstraints(modifier.then(tintPosition).liquidGlassSurface(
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
            "latest", "general" -> R.drawable.ic_folder_latest
            "recent" -> R.drawable.ic_folder_recent
            "shortcuts" -> R.drawable.ic_folder_shortcuts
            else -> null
        }
        if (categoryDrawable != null) {
            androidx.compose.foundation.Image(
                painter = androidx.compose.ui.res.painterResource(categoryDrawable),
                contentDescription = androidx.compose.ui.res.stringResource(R.string.folder_icon_accessibility, folderIcon),
                modifier = Modifier.align(Alignment.Center).size(minOf(maxWidth, maxHeight) * 0.58f),
                // All folder symbols use the same adaptive foreground color. The
                // drawable paths are monochrome so the wallpaper-aware tint remains visible.
                colorFilter = androidx.compose.ui.graphics.ColorFilter.tint(glassTint)
            )
            // Circular folder tiles use an upward semicircle; other shapes keep the straight line.
            val isCircularFolder = TileCornerStyleStore.selected == TileCornerStyle.FULL &&
                (maxWidth.value / maxHeight.value.coerceAtLeast(1f)) in 0.84f..1.18f
            if (isCircularFolder) {
                // Resolve the composable color before entering Canvas' non-composable draw scope.
                val folderForegroundColor = glassTint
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
                        .background(glassTint.copy(alpha = 0.55f))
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
                        colorFilter = if (app.isLawnicon) androidx.compose.ui.graphics.ColorFilter.tint(glassTint) else null
                    )
                    NotificationBadge(notificationCounts[app.packageName] ?: 0, Modifier.align(Alignment.TopEnd).padding(2.dp))
                } }
            }
        }
        Box(Modifier.align(Alignment.Center).fillMaxWidth().height(1.dp).background(glassTint.copy(alpha = 0.38f)))
        Box(Modifier.align(Alignment.Center).fillMaxHeight().width(1.dp).background(glassTint.copy(alpha = 0.38f)))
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


/**
 * Metro live-notification tile. The original app tile remains the front face;
 * the back face shows the app name and the currently selected notification.
 */
@Composable
internal fun NotificationFlipTile(
    packageName: String,
    appName: String,
    feed: AppNotificationFeed,
    tileBackground: TileBackgroundOption,
    shape: Shape,
    modifier: Modifier = Modifier,
    isWide: Boolean,
    frontContent: @Composable () -> Unit
) {
    if (feed.items.isEmpty()) {
        Box(modifier.fillMaxSize(), content = { frontContent() })
        return
    }

    var showingNotification by remember(packageName) { mutableStateOf(false) }
    var selectedNotificationKey by remember(packageName) { mutableStateOf<String?>(null) }
    val currentItems = rememberUpdatedState(feed.items)
    val currentLatestKey = rememberUpdatedState(feed.latestPostedKey)
    val currentLatestVersion = rememberUpdatedState(feed.latestPostedVersion)
    val currentLatestPostedAt = rememberUpdatedState(feed.latestPostedAt)

    LaunchedEffect(packageName) {
        var lastSeenVersion = currentLatestVersion.value
        var firstFreshBatch = currentLatestVersion.value > 0L &&
            currentLatestPostedAt.value > 0L &&
            System.currentTimeMillis() - currentLatestPostedAt.value <= 2_000L
        if (firstFreshBatch) {
            lastSeenVersion = (currentLatestVersion.value - 1L).coerceAtLeast(0L)
        }
        var cycleIndex = 0
        var isShowing = false

        while (isActive) {
            val newVersion = withTimeoutOrNull(4_000L) {
                snapshotFlow { currentLatestVersion.value }.first { it > lastSeenVersion }
            }

            if (newVersion != null) {
                lastSeenVersion = newVersion
                val activeItems = currentItems.value
                val postedIndex = if (firstFreshBatch && activeItems.isNotEmpty()) {
                    0
                } else {
                    activeItems.indexOfFirst { it.key == currentLatestKey.value }
                }
                firstFreshBatch = false
                if (postedIndex >= 0) {
                    cycleIndex = postedIndex
                } else if (activeItems.isNotEmpty()) {
                    cycleIndex = (cycleIndex % activeItems.size)
                }
                selectedNotificationKey = activeItems.getOrNull(cycleIndex)?.key
                isShowing = selectedNotificationKey != null
            } else if (isShowing) {
                // A notification face has been visible for four seconds. Return
                // to the original app tile before showing the next item.
                isShowing = false
                val activeItems = currentItems.value
                if (activeItems.isEmpty()) {
                    selectedNotificationKey = null
                    cycleIndex = 0
                } else {
                    val currentIndex = activeItems.indexOfFirst { it.key == selectedNotificationKey }
                    cycleIndex = if (currentIndex >= 0) (currentIndex + 1) % activeItems.size else 0
                    selectedNotificationKey = activeItems[cycleIndex].key
                }
            } else {
                // The normal app face stays visible for four seconds.
                val activeItems = currentItems.value
                if (activeItems.isNotEmpty()) {
                    val currentIndex = activeItems.indexOfFirst { it.key == selectedNotificationKey }
                    if (currentIndex >= 0) cycleIndex = currentIndex
                    cycleIndex %= activeItems.size
                    selectedNotificationKey = activeItems[cycleIndex].key
                    isShowing = true
                }
            }

            showingNotification = isShowing
        }
    }

    val displayedNotification = feed.items.firstOrNull { it.key == selectedNotificationKey }
        ?: feed.items.getOrNull(0)
    val (backFaceTintPosition, backFaceTextColor) = glassIconTint(tileBackground)
    val rotation by androidx.compose.animation.core.animateFloatAsState(
        targetValue = if (showingNotification) 180f else 0f,
        animationSpec = tween(durationMillis = 620),
        label = "notification-tile-flip"
    )
    val density = androidx.compose.ui.platform.LocalDensity.current

    Box(
        modifier.fillMaxSize().clip(shape).graphicsLayer {
            rotationY = rotation
            cameraDistance = 16f * density.density
        }
    ) {
        if (rotation <= 90f) {
            frontContent()
        } else {
            Box(
                Modifier.fillMaxSize().graphicsLayer {
                    rotationY = 180f
                    cameraDistance = 16f * density.density
                }
            ) {
                Column(
                    Modifier.fillMaxSize().then(backFaceTintPosition).liquidGlassSurface(
                        shape = shape,
                        normalBrush = tileBackground.brush,
                        tint = tileBackground.colors.firstOrNull() ?: Color.Transparent
                    ).clip(shape).padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        displayedNotification?.appName ?: appName,
                        modifier = Modifier.fillMaxWidth(),
                        color = backFaceTextColor,
                        fontSize = if (isWide) 17.sp else 15.sp,
                        fontWeight = FontWeight.SemiBold,
                        textAlign = TextAlign.Center,
                        maxLines = 1,
                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        displayedNotification?.message.orEmpty(),
                        modifier = Modifier.fillMaxWidth(),
                        color = backFaceTextColor,
                        fontSize = if (isWide) 14.sp else 12.sp,
                        lineHeight = if (isWide) 18.sp else 15.sp,
                        textAlign = TextAlign.Center,
                        maxLines = if (isWide) 3 else 4,
                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}
