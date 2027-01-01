package com.morvel.squareme

import android.content.Intent
import android.content.res.Configuration
import android.net.Uri
import android.os.SystemClock
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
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

internal val ink = Color.Black

internal val metroBlue = Color(0xFF0878C9)

internal val purple = Color(0xFF7434C8)

@Composable
fun LauncherApp(repository: AppRepository) {
    val context = LocalContext.current
    val configuration = LocalConfiguration.current
    val layoutOrientation = homeLayoutOrientation(configuration.orientation == Configuration.ORIENTATION_LANDSCAPE)
    val gridColumns = if (layoutOrientation == HomeLayoutOrientation.LANDSCAPE) 12 else 6
    val launcherPrefs = remember(context) { context.getSharedPreferences("launcher", 0) }
    remember(launcherPrefs) { migrateLegacyHomeLayout(launcherPrefs); TileCornerStyleStore.load(launcherPrefs); true }
    var tileBackground by remember(context) { mutableStateOf(initialTileBackground(launcherPrefs, readMode(launcherPrefs))) }
    var weatherLocation by remember(launcherPrefs) { mutableStateOf(launcherPrefs.getString("weather_location", "Çaycuma") ?: "Çaycuma") }
    var weatherLatitude by remember(launcherPrefs) { mutableStateOf(launcherPrefs.getString("weather_latitude", "")?.toDoubleOrNull()) }
    var weatherLongitude by remember(launcherPrefs) { mutableStateOf(launcherPrefs.getString("weather_longitude", "")?.toDoubleOrNull()) }
    var weatherInfo by remember { mutableStateOf(WeatherInfo("--°", "…", "", "--°", "--°", emptyList())) }
    val displayedWeatherTemperature = weatherInfo.temperature
    val weatherIcon = weatherInfo.icon
    var weatherBackgroundMode by remember(launcherPrefs) { mutableStateOf(launcherPrefs.getString("weather_background_mode", "system") ?: "system") }
    var weatherWidgetStyle by remember(launcherPrefs) { mutableStateOf(launcherPrefs.getString("weather_widget_style", "classic") ?: "classic") }
    var clockWidgetEnabled by remember(launcherPrefs) { mutableStateOf(launcherPrefs.getBoolean("clock_widget_enabled", true)) }
    var musicWidgetEnabled by remember(launcherPrefs) { mutableStateOf(launcherPrefs.getBoolean("music_widget_enabled", true)) }

    // For older installs without saved coordinates, look up the selected district once.
    LaunchedEffect(weatherLocation, weatherLatitude, weatherLongitude, clockWidgetEnabled) {
        // Do not fetch weather while the clock widget is disabled.
        if (!clockWidgetEnabled || weatherLocation.isBlank()) return@LaunchedEffect

        if (weatherLatitude == null || weatherLongitude == null) {
            val match = withContext(Dispatchers.IO) {
                runCatching { WeatherRepository.searchLocations(weatherLocation).firstOrNull() }.getOrNull()
            }
            if (match != null) {
                weatherLatitude = match.latitude
                weatherLongitude = match.longitude
                launcherPrefs.edit()
                    .putString("weather_latitude", match.latitude.toString())
                    .putString("weather_longitude", match.longitude.toString())
                    .apply()
            } else {
                weatherInfo = WeatherInfo("--°", "?", "", "--°", "--°", emptyList())
            }
            return@LaunchedEffect
        }

        while (true) {
            val result = withContext(Dispatchers.IO) {
                runCatching { WeatherRepository.fetch(context, weatherLatitude!!, weatherLongitude!!) }.getOrNull()
            }
            if (result != null) {
                weatherInfo = result
            }
            delay(30 * 60 * 1000L)
        }
    }

    val appearance = remember(launcherPrefs) { AppearanceState(launcherPrefs) }
    // Load and draw the wallpaper only in Modern mode.
    LaunchedEffect(appearance.mode, appearance.photoVersion) {
        appearance.photo = when {
            appearance.isModern -> LauncherPhoto.load(context, appearance.wallpaperKey)
            appearance.isLiquidGlass -> LauncherPhoto.load(context, appearance.liquidGlassWallpaperKey, "liquid_glass_background.jpg")
            else -> null
        }
    }
    LaunchedEffect(appearance.mode) {
        tileBackground = initialTileBackground(launcherPrefs, appearance.mode)
    }
    val tileLook = when { appearance.isModern -> tileBackground.withAlpha(1f - appearance.tileTransparency); appearance.isLiquidGlass -> tileBackground.withAlpha(1f - appearance.liquidGlassTransparency); else -> tileBackground }
    var apps by remember { mutableStateOf(emptyList<LaunchableApp>()) }
    var drawer by remember { mutableStateOf(false) }
    var metroSettings by remember { mutableStateOf(false) }
    var homeQuickMenuVisible by remember { mutableStateOf(false) }
    var homeWallpaperPickerVisible by remember { mutableStateOf(false) }
    var homeLayoutLocked by remember { mutableStateOf(launcherPrefs.getBoolean("home_layout_locked", true)) }
    var openWallpaperPickerRequest by remember { mutableIntStateOf(0) }
    var toolsRailOpen by remember { mutableStateOf(false) }
    var toolsRailProgress by remember { mutableFloatStateOf(0f) }
    var toolsRailSettleToken by remember { mutableIntStateOf(0) }
    var showSearchOverlay by remember { mutableStateOf(false) }
    var tileDragging by remember { mutableStateOf(false) }
    var settleToken by remember { mutableStateOf(0) }
    var drawerProgress by remember { mutableFloatStateOf(0f) }
    val latestDrawer by rememberUpdatedState(drawer)
    val rootWidthPx = with(androidx.compose.ui.platform.LocalDensity.current) { androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp.dp.toPx() }.coerceAtLeast(1f)
    val rootHeightPx = with(androidx.compose.ui.platform.LocalDensity.current) { androidx.compose.ui.platform.LocalConfiguration.current.screenHeightDp.dp.toPx() }.coerceAtLeast(1f)
    val notificationSwipeThreshold = with(androidx.compose.ui.platform.LocalDensity.current) { 64.dp.toPx() }
    val appRefreshVersion by AppListRefreshSignal.version.collectAsState()
    LaunchedEffect(appRefreshVersion) {
        if (apps.isNotEmpty()) delay(250) // Combine consecutive install and uninstall events into one refresh.
        apps = withContext(Dispatchers.IO) { repository.loadApps() }
    }
    val homeVersion by HomeSignal.version.collectAsState()
    val initialHomeVersion = remember { HomeSignal.version.value }
    var homeMaxRows by remember(layoutOrientation) { mutableIntStateOf(launcherPrefs.getInt("${layoutOrientation.storageKey}_grid_rows", if (layoutOrientation == HomeLayoutOrientation.LANDSCAPE) 4 else 8)) }
    LaunchedEffect(homeVersion) {
        if (homeVersion == initialHomeVersion) return@LaunchedEffect
        drawer = false
        metroSettings = false
        toolsRailOpen = false
        showSearchOverlay = false
        settleToken += 1
    }
    var drawerWasOpen by remember { mutableStateOf(false) }
    LaunchedEffect(drawer, settleToken) {
        // When returning from the app drawer, replay the exact tile entrance
        // used by Turnstile when an app is closed and the home screen resumes.
        if (drawerWasOpen && !drawer) {
            Turnstile.phase = TurnstilePhase.ENTER
        }
        drawerWasOpen = drawer

        val target = if (drawer) 1f else 0f
        val start = drawerProgress
        val remaining = kotlin.math.abs(target - start)
        if (remaining > 0f) animate(start, target, animationSpec = tween((remaining * 320f).roundToInt().coerceAtLeast(1), easing = LinearEasing)) { value, _ -> drawerProgress = value }
    }
    LaunchedEffect(toolsRailOpen, toolsRailSettleToken) {
        val target = if (toolsRailOpen) 1f else 0f
        val start = toolsRailProgress
        val remaining = kotlin.math.abs(target - start)
        if (remaining > 0f) animate(start, target, animationSpec = tween((remaining * 280f).roundToInt().coerceAtLeast(1), easing = LinearEasing)) { value, _ -> toolsRailProgress = value }
    }
    BackHandler(enabled = drawer && metroSettings) { metroSettings = false }
    BackHandler(enabled = drawer && !metroSettings) { drawer = false }
    BackHandler(enabled = showSearchOverlay) { showSearchOverlay = false }
    BackHandler(enabled = toolsRailOpen) { toolsRailOpen = false; toolsRailSettleToken += 1 }
    // Keep Back from finishing the launcher activity and causing HOME to restart it.
    BackHandler(enabled = !drawer && !showSearchOverlay && !toolsRailOpen) { }

    // Yalnızca görünürlük değişince yeniden bileşim yapılır, her karede değil.
    val toolsRailVisible by remember { androidx.compose.runtime.derivedStateOf { toolsRailProgress > 0.001f } }

    CompositionLocalProvider(
        LocalAppearance provides appearance,
        LocalTileCornerShape provides TileCornerStyleStore.selected.shape()
    ) {
    BoxWithConstraints(Modifier.fillMaxSize().clipToBounds().launcherBackdrop(if (appearance.isLiquidGlass) 0f else 0.30f, panoramic = false).pointerInput(
        drawer, metroSettings, tileDragging, rootWidthPx, rootHeightPx, toolsRailOpen, showSearchOverlay, homeQuickMenuVisible, notificationSwipeThreshold
    ) {
        // Disable horizontal launcher gestures while Settings is open so its content can use horizontal controls.
        if (metroSettings || tileDragging || showSearchOverlay || homeQuickMenuVisible) return@pointerInput

        // Resolve all four swipe directions from one pointer stream. The direction is chosen once
        // after touch slop, so a small reverse movement never changes the selected action.
        val touchSlop = 12.dp.toPx()
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false)
            var previousX = down.position.x
            var previousY = down.position.y
            var totalX = 0f
            var totalY = 0f
            var axis = 0 // 0: undecided, 1: horizontal, 2: vertical
            var gestureDirection: GestureDirection? = null
            var gestureAction = GestureAction.NONE
            var activePanel: String? = null
            var panelIsClosing = false
            var panelStartProgress = 0f
            var gestureDistance = 0f
            var gestureStarted = false

            try {
                while (true) {
                    val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                    val dx = change.position.x - previousX
                    val dy = change.position.y - previousY
                    previousX = change.position.x
                    previousY = change.position.y
                    totalX = change.position.x - down.position.x
                    totalY = change.position.y - down.position.y

                    if (axis == 0) {
                        if (kotlin.math.abs(totalX) > touchSlop &&
                            kotlin.math.abs(totalX) > kotlin.math.abs(totalY) * 1.15f
                        ) {
                            axis = 1
                        } else if (kotlin.math.abs(totalY) > touchSlop &&
                            kotlin.math.abs(totalY) > kotlin.math.abs(totalX) * 1.15f
                        ) {
                            axis = 2
                        }
                    }

                    // The app drawer owns vertical scrolling; do not trigger home-screen gestures here.
                    // Horizontal gestures remain available so the drawer can still be closed by swiping.
                    if (axis == 2 && latestDrawer) break

                    if (axis != 0) {
                        change.consume()
                        if (!gestureStarted) {
                            val direction = when (axis) {
                                1 -> if (totalX < 0f) GestureDirection.LEFT else GestureDirection.RIGHT
                                else -> if (totalY < 0f) GestureDirection.UP else GestureDirection.DOWN
                            }
                            gestureDirection = direction
                            val assignments = readGestureAssignments(launcherPrefs)
                            val drawerDirection = assignments.entries.first { it.value == GestureAction.DRAWER }.key
                            val toolsDirection = assignments.entries.firstOrNull { it.value == GestureAction.TOOLS }?.key
                            val mappedAction = assignments[direction] ?: GestureAction.NONE

                            when {
                                latestDrawer && direction == drawerDirection.opposite() -> {
                                    activePanel = GestureAction.DRAWER
                                    panelIsClosing = true
                                    panelStartProgress = drawerProgress
                                }
                                toolsRailOpen && toolsDirection != null && direction == toolsDirection.opposite() -> {
                                    activePanel = GestureAction.TOOLS
                                    panelIsClosing = true
                                    panelStartProgress = toolsRailProgress
                                }
                                mappedAction == GestureAction.DRAWER -> {
                                    activePanel = GestureAction.DRAWER
                                    panelStartProgress = drawerProgress
                                }
                                mappedAction == GestureAction.TOOLS -> {
                                    activePanel = GestureAction.TOOLS
                                    panelStartProgress = toolsRailProgress
                                }
                                else -> gestureAction = mappedAction
                            }
                            gestureStarted = true
                        }

                        val direction = gestureDirection ?: GestureDirection.LEFT
                        gestureDistance = when (direction) {
                            GestureDirection.LEFT -> -totalX
                            GestureDirection.RIGHT -> totalX
                            GestureDirection.UP -> -totalY
                            GestureDirection.DOWN -> totalY
                        }

                        val dimensionPx = if (axis == 1) rootWidthPx else rootHeightPx
                        val directedProgress = if (panelIsClosing) -gestureDistance else gestureDistance
                        when (activePanel) {
                            GestureAction.DRAWER -> {
                                drawerProgress = (panelStartProgress + directedProgress / dimensionPx).coerceIn(0f, 1f)
                            }
                            GestureAction.TOOLS -> {
                                toolsRailProgress = (panelStartProgress + directedProgress / dimensionPx).coerceIn(0f, 1f)
                            }
                        }
                    }

                    if (!change.pressed) break
                }
            } finally {
                if (gestureStarted) {
                    when (activePanel) {
                        GestureAction.DRAWER -> {
                            drawer = if (panelIsClosing) drawerProgress >= 0.95f else drawerProgress >= 0.05f
                            if (!drawer) metroSettings = false
                            settleToken += 1
                        }
                        GestureAction.TOOLS -> {
                            toolsRailOpen = toolsRailProgress >= 0.1f
                            toolsRailSettleToken += 1
                        }
                        else -> {
                            if (gestureDistance >= notificationSwipeThreshold) {
                                when {
                                    gestureAction == GestureAction.SEARCH -> showSearchOverlay = true
                                    gestureAction == GestureAction.NOTIFICATIONS -> NotificationShadeController.open(context)
                                    gestureAction.startsWith(GestureAction.APP_PREFIX) -> {
                                        val packageName = gestureAction.removePrefix(GestureAction.APP_PREFIX)
                                        context.packageManager.getLaunchIntentForPackage(packageName)?.let { intent ->
                                            context.launchSafely(intent)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }) {
        Box(Modifier.graphicsLayer { translationX = -size.width * drawerProgress }.fillMaxSize()) {
            HomeScreen(
                apps, tileLook,
                weatherLocation = weatherLocation,
                weatherTemperature = displayedWeatherTemperature,
                weatherIcon = weatherIcon,
                weatherInfo = weatherInfo,
                weatherTransparentBackground = weatherBackgroundMode == "transparent",
                weatherWidgetStyle = weatherWidgetStyle,
                clockWidgetEnabled = clockWidgetEnabled,
                musicWidgetEnabled = musicWidgetEnabled,
                onClockWidgetChanged = { clockWidgetEnabled = it },
                onMusicWidgetChanged = { musicWidgetEnabled = it },
                onTileDrag = { tileDragging = it },
                onGridRowsChanged = { homeMaxRows = it },
                layoutLocked = homeLayoutLocked,
                onDoubleTapEmptySpace = {
                    if (launcherPrefs.getBoolean("double_tap_lock_enabled", true)) {
                        ScreenLockController.lockOrRequestAdmin(context)
                    }
                },
                onEmptySpaceLongPress = {
                    if (!drawer && !metroSettings && !toolsRailOpen && !showSearchOverlay) {
                        homeQuickMenuVisible = true
                    }
                }
            )
        }
        Box(Modifier.graphicsLayer { translationX = size.width * (1f - drawerProgress) }.fillMaxSize()) {
            AppDrawerScreen(
                apps, tileBackground, showSettings = metroSettings,
                weatherLocation = weatherLocation,
                weatherTemperature = displayedWeatherTemperature,
                weatherBackgroundMode = weatherBackgroundMode,
                weatherWidgetStyle = weatherWidgetStyle,
                clockWidgetEnabled = clockWidgetEnabled,
                musicWidgetEnabled = musicWidgetEnabled,
                onWeatherLocationSelected = { place ->
                    weatherLocation = place.name
                    weatherLatitude = place.latitude
                    weatherLongitude = place.longitude
                    weatherInfo = WeatherInfo("--°", "…", "", "--°", "--°", emptyList())
                    launcherPrefs.edit()
                        .putString("weather_location", place.name)
                        .putString("weather_latitude", place.latitude.toString())
                        .putString("weather_longitude", place.longitude.toString())
                        .apply()
                },
                onWeatherBackgroundChanged = { weatherBackgroundMode = it },
                onWeatherWidgetStyleChanged = { style ->
                    weatherWidgetStyle = style
                    launcherPrefs.edit().putString("weather_widget_style", style).apply()
                },
                onClockWidgetChanged = { clockWidgetEnabled = it },
                onMusicWidgetChanged = { musicWidgetEnabled = it },
                onOpenSettings = { metroSettings = true },
                onBackFromSettings = { metroSettings = false },
                openWallpaperPickerRequest = openWallpaperPickerRequest,
                onWallpaperPickerRequestConsumed = { openWallpaperPickerRequest = 0 },
                onTileBackgroundChanged = { tileBackground = it }, onLaunch = { app ->
            context.packageManager.getLaunchIntentForPackage(app.packageName)?.let { intent -> context.launchSafely(intent) }
        }, onAdd = { app ->
            if (homeLayoutLocked) {
                Toast.makeText(
                    context,
                    context.getString(R.string.home_layout_locked_notice),
                    Toast.LENGTH_SHORT
                ).show()
            } else {
                val prefs = context.getSharedPreferences("launcher", 0)
                val pins = prefs.getString("pinned_apps", "").orEmpty().split(",").filter(String::isNotBlank).toMutableSet()
                val allStored = storedPackages(prefs)
                if (app.packageName in pins) {
                    Toast.makeText(context, context.getString(R.string.folder_home_add_duplicate), Toast.LENGTH_SHORT).show()
                } else if (app.packageName in allStored) {
                    Toast.makeText(context, context.getString(R.string.folder_duplicate), Toast.LENGTH_SHORT).show()
                } else {
                    val appId = "app:${app.packageName}"
                    val folders = prefs.getString("folders", "").orEmpty().split(",").filter(String::isNotBlank).map { "folder:$it" }
                    val fixedIds = listOfNotNull("weather".takeIf { clockWidgetEnabled }, "music".takeIf { musicWidgetEnabled })
                    val homeIds = fixedIds + pins.map { "app:$it" } + folders
                    val sizes = readHomeTileSizes(prefs, layoutOrientation, homeIds) + (appId to "1x1")
                    val positions = placeTilePositionsWithinRows(
                        homeIds, sizes, initialTilePositions(homeIds, sizes, prefs, layoutOrientation, gridColumns), homeMaxRows, columns = gridColumns
                    )
                    val firstFree = findFirstFreePositionWithinRows(appId, sizes, positions, homeMaxRows, gridColumns)
                    if (firstFree == null) {
                        Toast.makeText(context, context.getString(R.string.home_full_remove_first), Toast.LENGTH_SHORT).show()
                    } else {
                        pins.add(app.packageName)
                        val order = readHomeTileOrder(prefs, layoutOrientation, homeIds) + appId
                        val updatedPositions = positions + (appId to firstFree)
                        prefs.edit().putString("pinned_apps", pins.joinToString(",")).apply()
                        saveHomeTileLayout(prefs, layoutOrientation, order, sizes, updatedPositions)
                        // Refresh the home tiles without closing the app drawer.
                        HomeTileRefreshSignal.requestRefresh()
                        Toast.makeText(context, context.getString(R.string.app_added_home), Toast.LENGTH_SHORT).show()
                    }
                }
            }
        })
        }
        if (toolsRailVisible || toolsRailOpen) {
            SystemToolsRail(
                apps = apps,
                tileBackground = if (appearance.isLiquidGlass) tileBackground.withAlpha(0.62f) else tileBackground,
                progress = { toolsRailProgress },
                onDismiss = { toolsRailOpen = false; toolsRailSettleToken += 1 },
                onLaunch = { app ->
                    context.packageManager.getLaunchIntentForPackage(app.packageName)?.let { intent -> context.launchSafely(intent) }
                    toolsRailOpen = false
                    toolsRailSettleToken += 1
                },
                onOpenSettings = {
                    toolsRailOpen = false
                    toolsRailSettleToken += 1
                    drawer = true
                    metroSettings = true
                    settleToken += 1
                }
            )
        }
        if (showSearchOverlay) WebSearchOverlay(apps = apps, tileBackground = tileLook, onDismiss = { showSearchOverlay = false })

        HomeQuickActionMenu(
            visible = homeQuickMenuVisible,
            layoutLocked = homeLayoutLocked,
            accent = tileLook.brush,
            onDismiss = { homeQuickMenuVisible = false },
            onToggleLock = {
                homeLayoutLocked = !homeLayoutLocked
                launcherPrefs.edit().putBoolean("home_layout_locked", homeLayoutLocked).apply()
            },
            onWallpaper = {
                homeQuickMenuVisible = false
                homeWallpaperPickerVisible = true
            },
            onSettings = {
                homeQuickMenuVisible = false
                drawer = true
                metroSettings = true
                openWallpaperPickerRequest = 0
                settleToken += 1
            }
        )
        HomeWallpaperPicker(
            visible = homeWallpaperPickerVisible,
            appearance = appearance,
            onDismiss = { homeWallpaperPickerVisible = false }
        )
    }
    }
}
