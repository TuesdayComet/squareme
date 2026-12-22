package com.example.squareme

import android.content.Intent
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
    val launcherPrefs = remember(context) { context.getSharedPreferences("launcher", 0) }
    var tileBackground by remember(context) { mutableStateOf(initialTileBackground(launcherPrefs)) }
    val initialWeatherLocation = remember(launcherPrefs) {
        val savedLocation = launcherPrefs.getString("weather_location", null)
        if (savedLocation.isNullOrBlank()) {
            launcherPrefs.edit()
                .putString("weather_location", "London")
                .putString("weather_latitude", "51.5072")
                .putString("weather_longitude", "-0.1276")
                .apply()
            "London"
        } else {
            savedLocation
        }
    }
    var weatherLocation by remember(launcherPrefs) { mutableStateOf(initialWeatherLocation) }
    var weatherLatitude by remember(launcherPrefs) { mutableStateOf(launcherPrefs.getString("weather_latitude", "")?.toDoubleOrNull()) }
    var weatherLongitude by remember(launcherPrefs) { mutableStateOf(launcherPrefs.getString("weather_longitude", "")?.toDoubleOrNull()) }
    var displayedWeatherTemperature by remember { mutableStateOf("--°") }
    var weatherIcon by remember { mutableStateOf("…") }
    var weatherBackgroundMode by remember(launcherPrefs) { mutableStateOf(launcherPrefs.getString("weather_background_mode", "system") ?: "system") }
    var musicBackgroundMode by remember(launcherPrefs) { mutableStateOf(launcherPrefs.getString("music_background_mode", "system") ?: "system") }

    // On existing installations, look up the selected location once if coordinates are not saved.
    LaunchedEffect(weatherLocation, weatherLatitude, weatherLongitude) {
        if (weatherLocation.isBlank()) return@LaunchedEffect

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
            }
            return@LaunchedEffect
        }

        while (true) {
            val result = withContext(Dispatchers.IO) {
                runCatching { WeatherRepository.fetch(weatherLatitude!!, weatherLongitude!!) }.getOrNull()
            }
            if (result != null) {
                displayedWeatherTemperature = result.temperature
                weatherIcon = result.icon
            }
            delay(30 * 60 * 1000L)
        }
    }

    val appearance = remember(launcherPrefs) { AppearanceState(launcherPrefs) }
    // Load and draw the wallpaper only in Modern mode; Classic mode does not use it.
    LaunchedEffect(appearance.isModern, appearance.photoVersion) {
        appearance.photo = if (appearance.isModern) LauncherPhoto.load(context) else null
    }
    val tileLook = if (appearance.isModern) tileBackground.withAlpha(1f - appearance.tileTransparency) else tileBackground
    var apps by remember { mutableStateOf(emptyList<LaunchableApp>()) }
    var drawer by remember { mutableStateOf(false) }
    var metroSettings by remember { mutableStateOf(false) }
    var isSquaremeDefaultHome by remember { mutableStateOf(false) }
    var defaultHomePromptDismissed by remember {
        mutableStateOf(launcherPrefs.getBoolean("default_home_prompt_dismissed", false))
    }

    fun checkDefaultHome(): Boolean {
        val homeIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        val resolved = context.packageManager.resolveActivity(homeIntent, android.content.pm.PackageManager.MATCH_DEFAULT_ONLY)
        return resolved?.activityInfo?.packageName == context.packageName
    }

    LaunchedEffect(Unit) {
        while (true) {
            isSquaremeDefaultHome = checkDefaultHome()
            delay(1000)
        }
    }
    var toolsRailOpen by remember { mutableStateOf(false) }
    var toolsRailProgress by remember { mutableFloatStateOf(0f) }
    var toolsRailSettleToken by remember { mutableIntStateOf(0) }
    var showSearchOverlay by remember { mutableStateOf(false) }
    var tileDragging by remember { mutableStateOf(false) }
    var settleToken by remember { mutableStateOf(0) }
    var drawerProgress by remember { mutableFloatStateOf(0f) }
    val latestDrawer by rememberUpdatedState(drawer)
    val rootWidthPx = with(androidx.compose.ui.platform.LocalDensity.current) { androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp.dp.toPx() }.coerceAtLeast(1f)
    val notificationSwipeThreshold = with(androidx.compose.ui.platform.LocalDensity.current) { 64.dp.toPx() }
    val appRefreshVersion by AppListRefreshSignal.version.collectAsState()
    LaunchedEffect(appRefreshVersion) {
        if (apps.isNotEmpty()) delay(250) // Combine consecutive install/uninstall events into a single refresh.
        apps = withContext(Dispatchers.IO) { repository.loadApps() }
    }
    val homeVersion by HomeSignal.version.collectAsState()
    val initialHomeVersion = remember { HomeSignal.version.value }
    var homeMaxRows by remember { mutableIntStateOf(8) }
    LaunchedEffect(homeVersion) {
        if (homeVersion == initialHomeVersion) return@LaunchedEffect
        drawer = false
        metroSettings = false
        toolsRailOpen = false
        showSearchOverlay = false
        settleToken += 1
    }
    LaunchedEffect(drawer, settleToken) {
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
    // Prevent Back on the launcher home screen from finishing the Activity and relaunching it through HOME.
    BackHandler(enabled = !drawer && !showSearchOverlay && !toolsRailOpen) { }

    CompositionLocalProvider(LocalAppearance provides appearance) {
    BoxWithConstraints(Modifier.fillMaxSize().clipToBounds().launcherBackdrop(0.30f, parallax = { drawerProgress }).pointerInput(
        drawer, metroSettings, tileDragging, rootWidthPx, toolsRailOpen, showSearchOverlay, notificationSwipeThreshold
    ) {
        // Settings screen owns its own interactions; disable launcher edge swipes here.
        if (metroSettings || tileDragging || showSearchOverlay) return@pointerInput

        // Handle horizontal launcher swipes and vertical notification gestures in one pointer stream.
        // This prevents separate pointerInput handlers from cancelling each other's gestures.
        val touchSlop = 12.dp.toPx()
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false)
            var previousX = down.position.x
            var totalX = 0f
            var totalY = 0f
            var axis = 0 // 0: undecided, 1: horizontal, 2: vertical
            var toolGesture = !latestDrawer && toolsRailOpen
            var notificationRequested = false
            var horizontalStarted = false

            while (true) {
                val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                val dx = change.position.x - previousX
                previousX = change.position.x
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

                if (axis == 1) {
                    change.consume()
                    horizontalStarted = true
                    // Include movement from before touch slop in the first horizontal event.
                    val effectiveDx = if (kotlin.math.abs(totalX) > touchSlop &&
                        kotlin.math.abs(totalX - dx) <= touchSlop
                    ) totalX else dx
                    if (!latestDrawer && (toolGesture || effectiveDx > 0f)) {
                        toolGesture = true
                        toolsRailProgress = (toolsRailProgress + effectiveDx / rootWidthPx).coerceIn(0f, 1f)
                    } else if (!latestDrawer) {
                        // When opening a closed drawer, count movement only to the left.
                        // Small rightward corrections before the finger is lifted should not
                        // reverse the drawer's opening progress.
                        if (effectiveDx < 0f) {
                            drawerProgress = (drawerProgress - effectiveDx / rootWidthPx).coerceIn(0f, 1f)
                        }
                    } else {
                        // When closing an open drawer, count movement only to the right.
                        if (effectiveDx > 0f) {
                            drawerProgress = (drawerProgress - effectiveDx / rootWidthPx).coerceIn(0f, 1f)
                        }
                    }
                } else if (axis == 2 && !latestDrawer && !toolsRailOpen &&
                    !notificationRequested && kotlin.math.abs(totalY) >= notificationSwipeThreshold
                ) {
                    notificationRequested = true
                    change.consume()
                    if (totalY < 0f) showSearchOverlay = true
                    else NotificationShadeController.open()
                }

                if (!change.pressed) break
            }

            if (horizontalStarted) {
                if (toolGesture) {
                    toolsRailOpen = toolsRailProgress >= 0.1f
                    toolsRailSettleToken += 1
                } else {
                    // Keep the 5% threshold; animation always settles progress at 0 or 1.
                    drawer = if (latestDrawer) drawerProgress >= 0.95f else drawerProgress >= 0.05f
                    if (!drawer) metroSettings = false
                    settleToken += 1
                }
            }
        }
    }) {
        Box(Modifier.graphicsLayer { translationX = -size.width * drawerProgress }.fillMaxSize()) {
            HomeScreen(
                apps, tileLook,
                homeVersion = homeVersion,
                weatherLocation = weatherLocation,
                weatherTemperature = displayedWeatherTemperature,
                weatherIcon = weatherIcon,
                weatherTransparentBackground = weatherBackgroundMode == "transparent",
                musicTransparentBackground = false,
                onTileDrag = { tileDragging = it },
                onGridRowsChanged = { homeMaxRows = it }
            )
        }
        Box(Modifier.graphicsLayer { translationX = size.width * (1f - drawerProgress) }.fillMaxSize()) {
            AppDrawerScreen(
                apps, tileBackground, showSettings = metroSettings,
                weatherLocation = weatherLocation,
                weatherTemperature = displayedWeatherTemperature,
                weatherBackgroundMode = weatherBackgroundMode,
                musicBackgroundMode = musicBackgroundMode,
                onWeatherLocationSelected = { place ->
                    weatherLocation = place.name
                    weatherLatitude = place.latitude
                    weatherLongitude = place.longitude
                    launcherPrefs.edit()
                        .putString("weather_location", place.name)
                        .putString("weather_latitude", place.latitude.toString())
                        .putString("weather_longitude", place.longitude.toString())
                        .apply()
                },
                onWeatherBackgroundChanged = { weatherBackgroundMode = it },
                onMusicBackgroundChanged = { musicBackgroundMode = it },
                onOpenSettings = { metroSettings = true }, onBackFromSettings = { metroSettings = false }, onTileBackgroundChanged = { tileBackground = it }, onLaunch = { app ->
            context.packageManager.getLaunchIntentForPackage(app.packageName)?.let(context::startActivity)
        }, onAdd = { app ->
            val prefs = context.getSharedPreferences("launcher", 0)
            val pins = prefs.getString("pinned_apps", "").orEmpty().split(",").filter(String::isNotBlank).toMutableSet()
            if (app.packageName in pins) {
                Toast.makeText(context, "App is already on the home screen", Toast.LENGTH_SHORT).show()
            } else {
                val appId = "app:${app.packageName}"
                val folders = prefs.getString("folders", "").orEmpty().split(",").filter(String::isNotBlank).map { "folder:$it" }
                val homeIds = listOf("weather", "music") + pins.map { "app:$it" } + folders
                val sizes = homeIds.associateWith { id -> prefs.getString("size_$id", when { id == "weather" || id == "music" -> "4x2"; id.startsWith("folder:") -> "1x1"; else -> "2x2" })!! } + (appId to "1x1")
                val positions = placeTilePositionsWithinRows(homeIds, sizes, initialTilePositions(homeIds, sizes, prefs), homeMaxRows)
                val firstFree = findFirstFreePositionWithinRows(appId, sizes + (appId to "1x1"), positions, homeMaxRows)
                if (firstFree == null) {
                    Toast.makeText(context, "Home screen is full. Remove a tile first.", Toast.LENGTH_SHORT).show()
                } else {
                    pins.add(app.packageName)
                    val order = prefs.getString("tile_order", null)?.split(",")?.filter { it in homeIds }.orEmpty().ifEmpty { homeIds } + appId
                    val edit = prefs.edit().putString("pinned_apps", pins.joinToString(","))
                        .putString("size_$appId", "1x1")
                        .putString("position_$appId", "${firstFree.x},${firstFree.y}")
                        .putString("tile_order", order.joinToString(","))
                    positions.forEach { (key, pos) -> edit.putString("position_$key", "${pos.x},${pos.y}") }
                    edit.apply()
                    Toast.makeText(context, "App added to the home screen (1×1)", Toast.LENGTH_SHORT).show()
                }
            }
            })
        }
        if (toolsRailProgress > 0.001f || toolsRailOpen) {
            SystemToolsRail(
                apps = apps,
                tileBackground = tileBackground,
                progress = toolsRailProgress,
                onDismiss = { toolsRailOpen = false; toolsRailSettleToken += 1 },
                onLaunch = { app ->
                    context.packageManager.getLaunchIntentForPackage(app.packageName)?.let(context::startActivity)
                    toolsRailOpen = false
                    toolsRailSettleToken += 1
                }
            )
        }
        if (showSearchOverlay) WebSearchOverlay(onDismiss = { showSearchOverlay = false })

        if (!drawer && !isSquaremeDefaultHome && !defaultHomePromptDismissed) {
            Column(
                Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(Color(0xE6202633))
                    .border(1.dp, Color.White.copy(alpha = 0.16f), RoundedCornerShape(14.dp))
                    .padding(14.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        Modifier.size(38.dp).clip(RoundedCornerShape(10.dp)).background(Color(0xFF0878C9)),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("⌂", color = Color.White, fontSize = 23.sp)
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text("Make Squareme your default launcher", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                        Spacer(Modifier.height(3.dp))
                        Text("Set it as your home app for the full launcher experience.", color = Color(0xFFD0D5DE), fontSize = 12.sp)
                    }
                }
                Spacer(Modifier.height(12.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "Later",
                        color = Color(0xFFB8C2D1),
                        fontSize = 13.sp,
                        modifier = Modifier.clickable {
                            defaultHomePromptDismissed = true
                            launcherPrefs.edit().putBoolean("default_home_prompt_dismissed", true).apply()
                        }.padding(horizontal = 14.dp, vertical = 9.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Box(
                        Modifier.clip(RoundedCornerShape(8.dp)).background(Color(0xFF0878C9))
                            .clickable {
                                runCatching {
                                    context.startActivity(Intent(android.provider.Settings.ACTION_HOME_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                                }
                            }
                            .padding(horizontal = 14.dp, vertical = 9.dp)
                    ) {
                        Text("Set as default", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                    }
                }
            }
        }
    }
    }
}
