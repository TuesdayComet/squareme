package com.example.squareme

import android.content.Intent
import android.net.Uri
import android.graphics.BitmapFactory
import android.os.SystemClock
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.width
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.window.DialogProperties
import androidx.compose.foundation.layout.offset
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.horizontalScroll
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.grid.items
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
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.toArgb
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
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

@Composable
internal fun MetroSettingsScreen(
    apps: List<LaunchableApp>,
    onBack: () -> Unit,
    onBackgroundSelected: (TileBackgroundOption) -> Unit,
    weatherLocation: String,
    weatherTemperature: String,
    weatherBackgroundMode: String,
    clockWidgetEnabled: Boolean,
    musicWidgetEnabled: Boolean,
    onWeatherLocationSelected: (WeatherPlace) -> Unit,
    onWeatherBackgroundChanged: (String) -> Unit,
    onClockWidgetChanged: (Boolean) -> Unit,
    onMusicWidgetChanged: (Boolean) -> Unit
) {
    val context = LocalContext.current
    val prefs = remember(context) { context.getSharedPreferences("launcher", 0) }
    val mediaAccess by MediaPlaybackStore.accessEnabled.collectAsState()
    LaunchedEffect(Unit) {
        MediaPlaybackStore.refreshAccess(context)
    }
    var selectedBackgroundKey by remember { mutableStateOf(initialTileBackground(prefs).key) }
    var useLawnicons by remember { mutableStateOf(prefs.getBoolean("use_lawnicons", true)) }
    var showIconPackPicker by remember { mutableStateOf(false) }
    var showLicenses by remember { mutableStateOf(false) }
    var locationDraft by remember(weatherLocation) { mutableStateOf(weatherLocation) }
    var locationResults by remember { mutableStateOf(emptyList<WeatherPlace>()) }
    var locationSearchLoading by remember { mutableStateOf(false) }
    var locationMenuExpanded by remember { mutableStateOf(false) }

    LaunchedEffect(locationDraft) {
        if (locationDraft.trim().length < 2 || locationDraft.trim() == weatherLocation) {
            locationResults = emptyList()
            locationMenuExpanded = false
            locationSearchLoading = false
        } else {
            delay(400)
            locationSearchLoading = true
            val results = withContext(Dispatchers.IO) {
                runCatching { WeatherRepository.searchLocations(locationDraft) }.getOrDefault(emptyList())
            }
            locationResults = results
            locationSearchLoading = false
            locationMenuExpanded = results.isNotEmpty()
        }
    }
    val selected = tileBackgroundOptions.firstOrNull { it.key == selectedBackgroundKey } ?: tileBackgroundOptions.first()
    val solidOptions = remember { tileBackgroundOptions.filter { it.colors.size == 1 } }
    val gradientOptions = remember { tileBackgroundOptions.filter { it.colors.size > 1 } }
    val appearance = LocalAppearance.current
    val scope = rememberCoroutineScope()
    var hasCustomPhoto by remember { mutableStateOf(false) }
    LaunchedEffect(appearance.photoVersion) {
        hasCustomPhoto = withContext(Dispatchers.IO) { LauncherPhoto.hasCustomPhoto(context) }
    }
    var pendingWallpaperUri by remember { mutableStateOf<Uri?>(null) }
    var showWallpaperPicker by remember { mutableStateOf(false) }
    val photoPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) pendingWallpaperUri = uri
    }
    if (showWallpaperPicker) {
        Dialog(onDismissRequest = { showWallpaperPicker = false }) {
            Column(
                Modifier.fillMaxWidth().background(Color(0xFF17191F), RoundedCornerShape(18.dp)).padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text("Choose a photo", color = Color.White, fontSize = 23.sp, fontWeight = FontWeight.Medium)
                Text("Choose a Squareme wallpaper or a photo from your gallery.", color = Color.LightGray, fontSize = 13.sp)
                androidx.compose.foundation.lazy.grid.LazyVerticalGrid(
                    columns = androidx.compose.foundation.lazy.grid.GridCells.Fixed(2),
                    modifier = Modifier.fillMaxWidth().height(300.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(builtInWallpapers.size) { index ->
                        val wallpaper = builtInWallpapers[index]
                        val bitmap by produceState<androidx.compose.ui.graphics.ImageBitmap?>(initialValue = null, key1 = wallpaper.assetName) {
                            value = LauncherPhoto.loadThumbnail(context, wallpaper.assetName)
                        }
                        val active = !hasCustomPhoto && appearance.wallpaperKey == wallpaper.key
                        Column(
                            Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Color(0xFF252A34))
                                .border(if (active) 2.dp else 1.dp, if (active) Color(0xFF55B9FF) else Color.White.copy(alpha = 0.12f), RoundedCornerShape(12.dp))
                                .clickable {
                                    LauncherPhoto.remove(context)
                                    hasCustomPhoto = false
                                    appearance.selectBuiltInWallpaper(wallpaper.key)
                                    showWallpaperPicker = false
                                }.padding(6.dp)
                        ) {
                            val previewBitmap = bitmap
                            if (previewBitmap != null) Image(previewBitmap, contentDescription = wallpaper.title, modifier = Modifier.fillMaxWidth().height(112.dp).clip(RoundedCornerShape(8.dp)), contentScale = ContentScale.Crop)
                            else Box(Modifier.fillMaxWidth().height(112.dp).clip(RoundedCornerShape(8.dp)).background(Color(0xFF1C2028)))
                            Text(wallpaper.title, color = Color.White, fontSize = 13.sp, modifier = Modifier.padding(top = 7.dp, start = 3.dp, bottom = 3.dp))
                            if (active) Text("SELECTED", color = Color(0xFF55B9FF), fontSize = 10.sp, modifier = Modifier.padding(start = 3.dp, bottom = 2.dp))
                        }
                    }
                }
                SettingsOption("Choose from gallery", "Choose your own photo", "▤", accent = selected.brush) {
                    showWallpaperPicker = false
                    photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                }
                TextButton(onClick = { showWallpaperPicker = false }, modifier = Modifier.align(Alignment.End)) { Text("Close", color = Color.White) }
            }
        }
    }
    pendingWallpaperUri?.let { uri ->
        WallpaperCropDialog(
            uri = uri,
            onDismiss = { pendingWallpaperUri = null },
            onConfirm = { left, top, right, bottom ->
                pendingWallpaperUri = null
                scope.launch {
                    val ok = LauncherPhoto.importCropped(context, uri, left, top, right, bottom)
                    if (ok) appearance.reloadPhoto()
                    else Toast.makeText(context, "Unable to load photo", Toast.LENGTH_SHORT).show()
                }
            }
        )
    }
    val tileLook = if (appearance.isModern) selected.withAlpha(1f - appearance.tileTransparency) else selected
    val onSelectColor: (TileBackgroundOption) -> Unit = { option ->
        selectedBackgroundKey = option.key
        val edit = prefs.edit().putString("tile_background_key", option.key)
        if (option.colors.size == 1) edit.putInt("tile_color", option.colors.first().toArgb())
        edit.apply()
        onBackgroundSelected(option)
    }

    val accent = selected.colors.first()
    val tabs = listOf("appearance", "tiles", "tools", "general", "about")
    var tab by remember { mutableStateOf(0) }
    val pageScroll = rememberScrollState()
    LaunchedEffect(tab) { pageScroll.scrollTo(0) }
    val toolsVersion by SystemToolsSignal.version.collectAsState()
    val railTools = remember(apps, toolsVersion) { resolveSystemTools(apps, prefs) }
    val searchConfigVersion by SearchConfigSignal.version.collectAsState()
    val customizationVersion by AppCustomizationSignal.version.collectAsState()
    val enabledBuiltIns = remember(prefs, searchConfigVersion) { readEnabledBuiltInProviders(prefs) }
    val customEngines = remember(prefs, searchConfigVersion) { readCustomSearchEngines(prefs) }
    val hiddenApps = remember(prefs, customizationVersion) { readHiddenApps(prefs) }
    val flashlightEnabled = remember(prefs, toolsVersion) { isFlashlightShortcutEnabled(prefs) }
    var showToolPicker by remember { mutableStateOf(false) }
    var showCustomEngineDialog by remember { mutableStateOf(false) }
    var showHiddenAppsDialog by remember { mutableStateOf(false) }

    Column(Modifier.fillMaxSize().launcherBackdrop(0.78f, drawPhoto = false).padding(top = 28.dp)) {
        Column(Modifier.padding(horizontal = 20.dp)) {
            Row(Modifier.fillMaxWidth().clickable(onClick = onBack), verticalAlignment = Alignment.CenterVertically) {
                Text("‹", color = Color.White, fontSize = 34.sp)
                Spacer(Modifier.width(10.dp))
                Text("Apps", color = Color.LightGray, fontSize = 17.sp)
            }
            Text("Settings", color = Color.White, fontSize = 40.sp, fontWeight = FontWeight.Light)
        }
        Spacer(Modifier.height(10.dp))

        // Fixed preview: lets users see changes immediately on the Appearance and Tiles tabs.
        if (tab <= 1) {
            Box(Modifier.padding(horizontal = 20.dp).fillMaxWidth().launcherBackdrop(0.30f, includeOverlay = true, panoramic = false).padding(10.dp)) {
                Row(Modifier.fillMaxWidth().height(84.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    Box(Modifier.weight(2f).fillMaxHeight().background(tileLook.brush)) {
                        Text(selected.name, color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Light, modifier = Modifier.align(Alignment.TopStart).padding(10.dp))
                        Text("Preview", color = Color.White.copy(alpha = 0.85f), fontSize = 12.sp, modifier = Modifier.align(Alignment.BottomStart).padding(10.dp))
                    }
                    Column(Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        repeat(2) {
                            Box(Modifier.weight(1f).fillMaxWidth().background(tileLook.brush), contentAlignment = Alignment.Center) {
                                Text("▣", color = Color.White, fontSize = 18.sp)
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
        }

        // Tab labels (pivot).
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 20.dp),
            horizontalArrangement = Arrangement.spacedBy(22.dp),
            verticalAlignment = Alignment.Bottom
        ) {
            tabs.forEachIndexed { index, label ->
                val active = index == tab
                Column(Modifier.width(IntrinsicSize.Max).clickable { tab = index }) {
                    Text(label, color = if (active) Color.White else Color(0xFF7C7C7C), fontSize = 26.sp, fontWeight = FontWeight.Light, maxLines = 1)
                    Box(Modifier.padding(top = 4.dp).fillMaxWidth().height(3.dp).background(if (active) accent else Color.Transparent))
                }
            }
        }

        Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(pageScroll).padding(horizontal = 20.dp)) {
            when (tab) {
                0 -> {
                    SettingsSectionTitle("Interface")
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        ModeCard("Classic", "Black background with solid-color tiles", appearance.mode == UiMode.Classic, selected.brush, Modifier.weight(1f)) { appearance.changeMode(UiMode.Classic) }
                        ModeCard("Modern", "Photo background with translucent tiles", appearance.mode == UiMode.Modern, selected.brush, Modifier.weight(1f)) { appearance.changeMode(UiMode.Modern) }
                    }
                    // Wallpaper, overlay, and transparency settings are available only in Modern mode.
                    if (appearance.isModern) {
                        SettingsSectionTitle("Wallpaper")
                        SettingsOption(
                            "Choose a photo",
                            when {
                                hasCustomPhoto -> "Using a custom photo"
                                else -> builtInWallpapers.firstOrNull { it.key == appearance.wallpaperKey }?.title ?: "Ocean Blue"
                            },
                            "▧",
                            accent = selected.brush
                        ) { showWallpaperPicker = true }
                        if (hasCustomPhoto) {
                            SettingsOption("Remove custom photo", "Return to the selected built-in wallpaper", "✕", accent = selected.brush) {
                                LauncherPhoto.remove(context)
                                hasCustomPhoto = false
                                appearance.reloadPhoto()
                            }
                        }

                        SettingsSectionTitle("Wallpaper overlay")
                        SettingsHint("Choose the color and opacity of the overlay placed above the wallpaper.")
                        SwatchGrid(
                            items = overlayColorOptions,
                            brushOf = { Brush.linearGradient(listOf(it, it)) },
                            isSelected = { appearance.overlayColor == it },
                            onSelect = { appearance.updateOverlayColor(it) }
                        )
                        Spacer(Modifier.height(14.dp))
                        SliderRow("Overlay opacity", appearance.overlayOpacity, 0.85f, accent) { v, persist ->
                            appearance.setOverlayOpacity(v, persist = persist)
                        }
                        SettingsHint("Increasing the opacity makes the wallpaper less visible.")

                        SettingsSectionTitle("Tile transparency")
                        SliderRow("Transparency", appearance.tileTransparency, MAX_TILE_TRANSPARENCY, accent) { v, persist ->
                            appearance.setTileTransparency(v, persist = persist)
                        }
                        SettingsHint("Only tile backgrounds become transparent; icons and text remain clear.")
                    }
                }

                1 -> {
                    SettingsSectionTitle("Tile color")
                    SettingsHint("The selected color is used for tile backgrounds, icons, and highlights on this screen.")
                    ColorGroup("Solid colors", solidOptions, selectedBackgroundKey, onSelectColor)
                    Spacer(Modifier.height(12.dp))
                    ColorGroup("Gradients", gradientOptions, selectedBackgroundKey, onSelectColor)

                    SettingsSectionTitle("Clock widget")
                    SettingsToggle("Clock & Weather Widget", "Show the time, date, and weather on the home screen", clockWidgetEnabled, selected.brush) { on ->
                        prefs.edit().putBoolean("clock_widget_enabled", on).apply()
                        onClockWidgetChanged(on)
                    }
                    if (clockWidgetEnabled) {
                        Spacer(Modifier.height(12.dp))
                        SettingsHint("Search for a city or area and select it from the list to show its weather.")
                    Column(Modifier.fillMaxWidth()) {
                        Text("City / area", color = Color.LightGray, fontSize = 12.sp, modifier = Modifier.padding(bottom = 4.dp))
                        Box(Modifier.fillMaxWidth()) {
                            BasicTextField(
                                value = locationDraft,
                                onValueChange = {
                                    locationDraft = it
                                    locationMenuExpanded = true
                                },
                                singleLine = true,
                                textStyle = androidx.compose.ui.text.TextStyle(color = Color.White, fontSize = 17.sp),
                                cursorBrush = Brush.linearGradient(listOf(Color.White, Color.White)),
                                modifier = Modifier.fillMaxWidth()
                                    .background(surfaceColor())
                                    .border(1.dp, Color.White.copy(alpha = 0.15f))
                                    .padding(horizontal = 12.dp, vertical = 13.dp)
                            )
                            DropdownMenu(
                                expanded = locationMenuExpanded && locationResults.isNotEmpty(),
                                onDismissRequest = { locationMenuExpanded = false },
                                modifier = Modifier.fillMaxWidth(0.92f).background(Color(0xFF252525))
                            ) {
                                locationResults.forEach { place ->
                                    DropdownMenuItem(
                                        text = {
                                            Column {
                                                Text(place.name, color = Color.White, fontSize = 15.sp)
                                                val subtitle = listOf(place.admin1, place.country).filter { it.isNotBlank() }.distinct().joinToString(", ")
                                                if (subtitle.isNotBlank()) Text(subtitle, color = Color.LightGray, fontSize = 11.sp)
                                            }
                                        },
                                        onClick = {
                                            locationDraft = place.name
                                            locationMenuExpanded = false
                                            locationResults = emptyList()
                                            prefs.edit()
                                                .putString("weather_location", place.name)
                                                .putString("weather_latitude", place.latitude.toString())
                                                .putString("weather_longitude", place.longitude.toString())
                                                .apply()
                                            onWeatherLocationSelected(place)
                                        }
                                    )
                                }
                            }
                        }
                        Spacer(Modifier.height(5.dp))
                        Text(
                            when {
                                locationSearchLoading -> "Searching for locations…"
                                locationDraft.trim().length >= 2 && locationDraft.trim() != weatherLocation && locationResults.isEmpty() -> "No matching locations found."
                                else -> "Selected location: $weatherLocation"
                            },
                            color = Color.Gray,
                            fontSize = 12.sp
                        )
                    }
                        Spacer(Modifier.height(14.dp))
                        Text("Tile background", color = Color.LightGray, fontSize = 13.sp, modifier = Modifier.padding(bottom = 6.dp))
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            IconPackChoice("Theme color", "Use the selected tile color", weatherBackgroundMode == "system", selected.brush) {
                                prefs.edit().putString("weather_background_mode", "system").apply()
                                onWeatherBackgroundChanged("system")
                            }
                            IconPackChoice("Transparent", "Remove the tile background", weatherBackgroundMode == "transparent", selected.brush) {
                                prefs.edit().putString("weather_background_mode", "transparent").apply()
                                onWeatherBackgroundChanged("transparent")
                            }
                        }
                    }

                    SettingsSectionTitle("Music widget")
                    SettingsToggle("Music Widget", "Show the currently playing track and album artwork", musicWidgetEnabled, selected.brush) { on ->
                        prefs.edit().putBoolean("music_widget_enabled", on).apply()
                        onMusicWidgetChanged(on)
                    }
                    SettingsHint("Enable media access from the General tab.")
                }

                2 -> {
                    SettingsSectionTitle("Quick tools panel")
                    SettingsHint("Choose and arrange up to $MAX_SYSTEM_TOOLS apps for the panel that opens when you swipe right on the home screen. The Flashlight and Settings tiles are fixed, for a total of 6 tiles.")
                    if (railTools.isEmpty()) {
                        Box(
                            Modifier.fillMaxWidth().background(surfaceColor()).border(1.dp, Color.White.copy(alpha = 0.10f)).padding(16.dp)
                        ) {
                            Text("There are no apps in this panel. Add apps below or restore the defaults.", color = Color.LightGray, fontSize = 14.sp)
                        }
                    } else {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            railTools.forEachIndexed { index, app ->
                                val bitmap = remember(app.packageName, app.icon) { app.icon.toBitmap(64, 64).asImageBitmap() }
                                Row(
                                    Modifier.fillMaxWidth().background(surfaceColor()).border(1.dp, Color.White.copy(alpha = 0.10f)).padding(8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Box(Modifier.size(40.dp).background(selected.brush), contentAlignment = Alignment.Center) {
                                        Image(bitmap, contentDescription = app.label, modifier = Modifier.size(26.dp), contentScale = ContentScale.Fit)
                                    }
                                    Spacer(Modifier.width(12.dp))
                                    Text(app.label, color = Color.White, fontSize = 16.sp, modifier = Modifier.weight(1f), maxLines = 1)
                                    Spacer(Modifier.width(6.dp))
                                    MetroSquareIconButton("▲", enabled = index > 0) {
                                        val next = railTools.map { it.packageName }.toMutableList()
                                        val moved = next.removeAt(index)
                                        next.add(index - 1, moved)
                                        saveSystemToolsPackages(prefs, next)
                                    }
                                    Spacer(Modifier.width(4.dp))
                                    MetroSquareIconButton("▼", enabled = index < railTools.lastIndex) {
                                        val next = railTools.map { it.packageName }.toMutableList()
                                        val moved = next.removeAt(index)
                                        next.add(index + 1, moved)
                                        saveSystemToolsPackages(prefs, next)
                                    }
                                    Spacer(Modifier.width(4.dp))
                                    MetroSquareIconButton("✕", enabled = true, tint = Color(0xFFFF7A7A)) {
                                        val next = railTools.map { it.packageName }.filterNot { it == app.packageName }
                                        saveSystemToolsPackages(prefs, next)
                                    }
                                }
                            }
                        }
                    }
                    Spacer(Modifier.height(4.dp))
                    SettingsToggle(
                        title = "Flashlight shortcut",
                        summary = "Show a flashlight button in the right-side panel without requesting additional permissions",
                        checked = flashlightEnabled,
                        accent = selected.brush
                    ) { on ->
                        setFlashlightShortcutEnabled(prefs, on)
                    }
                    Spacer(Modifier.height(4.dp))
                    Row(
                        Modifier.fillMaxWidth().background(surfaceColor()).border(1.dp, Color.White.copy(alpha = 0.10f)).padding(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(Modifier.size(40.dp).background(selected.brush), contentAlignment = Alignment.Center) {
                            Text("⚙", color = Color.White, fontSize = 20.sp)
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text("Squareme Settings", color = Color.White, fontSize = 16.sp, maxLines = 1)
                            Text("Fixed · at the bottom", color = Color.LightGray, fontSize = 11.sp, maxLines = 1)
                        }
                    }
                    Spacer(Modifier.height(14.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        SettingsOption(
                            "Add app",
                            if (railTools.size >= MAX_SYSTEM_TOOLS) "You can add up to $MAX_SYSTEM_TOOLS apps" else "${railTools.size}/$MAX_SYSTEM_TOOLS apps selected",
                            "＋", accent = selected.brush
                        ) {
                            if (railTools.size >= MAX_SYSTEM_TOOLS) {
                                Toast.makeText(context, "Remove an app first (maximum $MAX_SYSTEM_TOOLS)", Toast.LENGTH_SHORT).show()
                            } else {
                                showToolPicker = true
                            }
                        }
                        SettingsOption(
                            "Restore defaults",
                            "Restore the 4 default apps",
                            "↺", accent = selected.brush
                        ) {
                            resetSystemToolsPackages(prefs)
                            Toast.makeText(context, "Quick tools have been restored to defaults", Toast.LENGTH_SHORT).show()
                        }
                    }

                    SettingsSectionTitle("Swipe-up search buttons")
                    SettingsHint("Only System is enabled by default. Choose which buttons appear on the search screen; your most recently selected provider will be remembered.")
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        SearchProvider.optionalProviders.forEach { option ->
                            SettingsToggle(
                                title = option.title,
                                summary = option.summary,
                                checked = option in enabledBuiltIns,
                                accent = selected.brush
                            ) { checked ->
                                setBuiltInProviderEnabled(prefs, option, checked)
                            }
                        }
                    }

                    SettingsSectionTitle("Custom search engines")
                    SettingsHint("The search term replaces %s in the search URL. Example: https://www.perplexity.ai/search?q=%s")
                    if (customEngines.isNotEmpty()) {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            customEngines.forEach { engine ->
                                Row(
                                    Modifier.fillMaxWidth().background(surfaceColor()).border(1.dp, Color.White.copy(alpha = 0.10f)).padding(10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Box(
                                        Modifier.size(22.dp)
                                            .then(if (engine.enabled) Modifier.background(selected.brush) else Modifier)
                                            .border(2.dp, if (engine.enabled) Color.White else Color.Gray)
                                            .clickable {
                                                val updated = customEngines.map {
                                                    if (it.id == engine.id) it.copy(enabled = !it.enabled) else it
                                                }
                                                saveCustomSearchEngines(prefs, updated)
                                            },
                                        contentAlignment = Alignment.Center
                                    ) {
                                        if (engine.enabled) Text("✓", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                                    }
                                    Spacer(Modifier.width(12.dp))
                                    Column(Modifier.weight(1f)) {
                                        Text(engine.name, color = Color.White, fontSize = 15.sp, maxLines = 1)
                                        Text(engine.urlTemplate, color = Color.LightGray, fontSize = 11.sp, maxLines = 1)
                                    }
                                    Spacer(Modifier.width(8.dp))
                                    MetroSquareIconButton("✕", enabled = true, tint = Color(0xFFFF7A7A)) {
                                        saveCustomSearchEngines(prefs, customEngines.filterNot { it.id == engine.id })
                                    }
                                }
                            }
                        }
                        Spacer(Modifier.height(6.dp))
                    }
                    SettingsOption(
                        "Add custom search engine",
                        "Add any search URL as a button",
                        "＋", accent = selected.brush
                    ) {
                        showCustomEngineDialog = true
                    }
                }

                3 -> {
                    SettingsSectionTitle("general")
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        SettingsOption(
                            "Media & notification access",
                            if (mediaAccess) "The music widget and notification badges are enabled" else "Grant access to media information and notification badges",
                            "♫", accent = selected.brush,
                            badge = if (mediaAccess) "On" else "Off",
                            badgeColor = if (mediaAccess) Color(0xFF7BD88F) else Color(0xFFE0A050)
                        ) {
                            context.launchSafely(Intent(android.provider.Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS), "Unable to open notification settings")
                        }
                        SettingsOption("Default home app", "Open Android's home app selection screen", "⌂", accent = selected.brush) {
                            context.launchSafely(Intent(android.provider.Settings.ACTION_HOME_SETTINGS), "Unable to open home screen settings")
                        }
                        SettingsOption("Icon pack", if (useLawnicons) "Lawnicons · built into Squareme" else "Android app icons", "▣", accent = selected.brush) {
                            showIconPackPicker = true
                        }
                        SettingsOption(
                            "Hidden apps",
                            if (hiddenApps.isEmpty()) "No hidden apps" else "${hiddenApps.size} hidden apps",
                            "◌", accent = selected.brush
                        ) {
                            showHiddenAppsDialog = true
                        }
                    }
                }

                else -> {
                    SettingsSectionTitle("about")
                    SettingsOption("Licenses", "Open-source components and attributions", "©", accent = selected.brush) { showLicenses = true }
                    Spacer(Modifier.height(20.dp))
                    SettingsHint("Long-press tiles on the home screen to move and resize them.")
                }
            }
            Spacer(Modifier.height(32.dp))
        }
    }

    if (showLicenses) {
        AlertDialog(
            onDismissRequest = { showLicenses = false },
            containerColor = Color(0xFF1C1C1C),
            titleContentColor = Color.White,
            textContentColor = Color.LightGray,
            shape = RectangleShape,
            title = { Text("Licenses", fontSize = 26.sp, fontWeight = FontWeight.Light) },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    Text(LICENSES_NOTICE, fontSize = 13.sp)
                    Spacer(Modifier.height(16.dp))
                    Text(APACHE_2_0_TEXT, fontSize = 11.sp, color = Color.Gray)
                }
            },
            confirmButton = { TextButton(onClick = { showLicenses = false }) { Text("Close") } }
        )
    }

    if (showToolPicker) {
        val currentPackages = railTools.mapTo(hashSetOf()) { it.packageName }
        var searchQuery by remember { mutableStateOf("") }
        val candidates = remember(apps, currentPackages, searchQuery) {
            val needle = searchQuery.trim().lowercase(englishLocale)
            apps.filter { app ->
                app.packageName !in currentPackages &&
                    (needle.isEmpty() || app.label.lowercase(englishLocale).contains(needle))
            }
        }
        Dialog(
            onDismissRequest = { showToolPicker = false },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Column(
                Modifier.fillMaxWidth(0.92f).fillMaxHeight(0.80f)
                    .background(Color(0xFF141414), RectangleShape)
                    .border(1.dp, Color.White.copy(alpha = 0.20f), RectangleShape)
                    .padding(20.dp)
            ) {
                Text("Add apps", color = Color.White, fontSize = 28.sp, fontWeight = FontWeight.Light)
                Spacer(Modifier.height(12.dp))
                Box(
                    Modifier.fillMaxWidth().height(46.dp)
                        .background(Color(0xFF252525), RectangleShape)
                        .border(1.dp, Color.White.copy(alpha = 0.16f), RectangleShape)
                        .padding(horizontal = 14.dp),
                    contentAlignment = Alignment.CenterStart
                ) {
                    if (searchQuery.isEmpty()) Text("⌕  Search apps...", color = Color.LightGray, fontSize = 16.sp)
                    BasicTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        singleLine = true,
                        cursorBrush = SolidColor(Color.White),
                        textStyle = androidx.compose.ui.text.TextStyle(color = Color.White, fontSize = 16.sp),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                Spacer(Modifier.height(12.dp))
                LazyColumn(
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    items(candidates, key = { it.packageName }) { app ->
                        val bitmap = remember(app.packageName, app.icon) { app.icon.toBitmap(64, 64).asImageBitmap() }
                        Row(
                            Modifier.fillMaxWidth().background(Color(0xFF1F1F1F), RectangleShape)
                                .border(1.dp, Color.White.copy(alpha = 0.08f), RectangleShape)
                                .clickable {
                                    saveSystemToolsPackages(prefs, railTools.map { it.packageName } + app.packageName)
                                    showToolPicker = false
                                }
                                .padding(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(Modifier.size(38.dp).background(selected.brush), contentAlignment = Alignment.Center) {
                                Image(bitmap, contentDescription = app.label, modifier = Modifier.size(24.dp), contentScale = ContentScale.Fit)
                            }
                            Spacer(Modifier.width(12.dp))
                            Text(app.label, color = Color.White, fontSize = 16.sp, maxLines = 1)
                        }
                    }
                }
                Spacer(Modifier.height(12.dp))
                Box(
                    Modifier.align(Alignment.End)
                        .background(Color(0xFF252525), RectangleShape)
                        .border(1.dp, Color.White.copy(alpha = 0.35f), RectangleShape)
                        .clickable { showToolPicker = false }
                        .padding(horizontal = 22.dp, vertical = 10.dp)
                ) {
                    Text("kapat", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Light)
                }
            }
        }
    }

    if (showCustomEngineDialog) {
        var nameDraft by remember { mutableStateOf("") }
        var urlDraft by remember { mutableStateOf("") }
        var errorText by remember { mutableStateOf<String?>(null) }
        Dialog(
            onDismissRequest = { showCustomEngineDialog = false },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Column(
                Modifier.fillMaxWidth(0.92f)
                    .background(Color(0xFF141414), RectangleShape)
                    .border(1.dp, Color.White.copy(alpha = 0.20f), RectangleShape)
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("Custom search engine", color = Color.White, fontSize = 26.sp, fontWeight = FontWeight.Light)
                Text("Name", color = Color.LightGray, fontSize = 12.sp)
                Box(
                    Modifier.fillMaxWidth().height(46.dp)
                        .background(Color(0xFF252525), RectangleShape)
                        .border(1.dp, Color.White.copy(alpha = 0.16f), RectangleShape)
                        .padding(horizontal = 12.dp),
                    contentAlignment = Alignment.CenterStart
                ) {
                    if (nameDraft.isEmpty()) Text("e.g. Perplexity", color = Color.Gray, fontSize = 15.sp)
                    BasicTextField(
                        value = nameDraft,
                        onValueChange = { nameDraft = it; errorText = null },
                        singleLine = true,
                        cursorBrush = SolidColor(Color.White),
                        textStyle = androidx.compose.ui.text.TextStyle(color = Color.White, fontSize = 16.sp),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                Text("Search URL template", color = Color.LightGray, fontSize = 12.sp)
                Box(
                    Modifier.fillMaxWidth().height(46.dp)
                        .background(Color(0xFF252525), RectangleShape)
                        .border(1.dp, Color.White.copy(alpha = 0.16f), RectangleShape)
                        .padding(horizontal = 12.dp),
                    contentAlignment = Alignment.CenterStart
                ) {
                    if (urlDraft.isEmpty()) Text("https://.../search?q=%s", color = Color.Gray, fontSize = 14.sp)
                    BasicTextField(
                        value = urlDraft,
                        onValueChange = { urlDraft = it; errorText = null },
                        singleLine = true,
                        cursorBrush = SolidColor(Color.White),
                        textStyle = androidx.compose.ui.text.TextStyle(color = Color.White, fontSize = 14.sp),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                Text("The search term replaces %s. If %s is missing, it is appended to the end of the URL.", color = Color.Gray, fontSize = 11.sp)
                if (errorText != null) {
                    Text(errorText!!, color = Color(0xFFFF7A7A), fontSize = 12.sp)
                }
                Spacer(Modifier.height(4.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    Box(
                        Modifier.background(Color(0xFF252525), RectangleShape)
                            .border(1.dp, Color.White.copy(alpha = 0.25f), RectangleShape)
                            .clickable { showCustomEngineDialog = false }
                            .padding(horizontal = 18.dp, vertical = 10.dp)
                    ) {
                        Text("Cancel", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Light)
                    }
                    Spacer(Modifier.width(8.dp))
                    Box(
                        Modifier.background(selected.brush)
                            .border(1.dp, Color.White.copy(alpha = 0.45f), RectangleShape)
                            .clickable {
                                val cleanName = nameDraft.trim()
                                val normalizedUrl = normalizeSearchUrlTemplate(urlDraft)
                                when {
                                    cleanName.isEmpty() -> errorText = "Enter a name."
                                    normalizedUrl == null -> errorText = "Enter a valid search URL."
                                    else -> {
                                        val nextEngine = CustomSearchEngine(
                                            id = System.currentTimeMillis().toString(),
                                            name = cleanName,
                                            urlTemplate = normalizedUrl,
                                            enabled = true
                                        )
                                        saveCustomSearchEngines(prefs, customEngines + nextEngine)
                                        showCustomEngineDialog = false
                                    }
                                }
                            }
                            .padding(horizontal = 20.dp, vertical = 10.dp)
                    ) {
                        Text("Add", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                    }
                }
            }
        }
    }

    if (showHiddenAppsDialog) {
        var hiddenQuery by remember { mutableStateOf("") }
        val sortedApps = remember(apps, hiddenApps, hiddenQuery) {
            val needle = hiddenQuery.trim().lowercase(englishLocale)
            apps.filter { needle.isEmpty() || it.label.lowercase(englishLocale).contains(needle) }
                .sortedWith(compareByDescending<LaunchableApp> { it.packageName in hiddenApps }.thenBy(englishStringComparator) { it.label })
        }
        Dialog(
            onDismissRequest = { showHiddenAppsDialog = false },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Column(
                Modifier.fillMaxWidth(0.92f).fillMaxHeight(0.82f)
                    .background(Color(0xFF141414), RectangleShape)
                    .border(1.dp, Color.White.copy(alpha = 0.20f), RectangleShape)
                    .padding(20.dp)
            ) {
                Text("Hidden apps", color = Color.White, fontSize = 26.sp, fontWeight = FontWeight.Light)
                Spacer(Modifier.height(4.dp))
                Text("Selected apps are hidden from the app drawer and search results.", color = Color.LightGray, fontSize = 12.sp)
                Spacer(Modifier.height(12.dp))
                Box(
                    Modifier.fillMaxWidth().height(46.dp)
                        .background(Color(0xFF252525), RectangleShape)
                        .border(1.dp, Color.White.copy(alpha = 0.16f), RectangleShape)
                        .padding(horizontal = 12.dp),
                    contentAlignment = Alignment.CenterStart
                ) {
                    if (hiddenQuery.isEmpty()) Text("⌕  Search apps...", color = Color.LightGray, fontSize = 15.sp)
                    BasicTextField(
                        value = hiddenQuery,
                        onValueChange = { hiddenQuery = it },
                        singleLine = true,
                        cursorBrush = SolidColor(Color.White),
                        textStyle = androidx.compose.ui.text.TextStyle(color = Color.White, fontSize = 16.sp),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                Spacer(Modifier.height(12.dp))
                LazyColumn(
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    items(sortedApps, key = { it.packageName }) { app ->
                        val isHidden = app.packageName in hiddenApps
                        val bitmap = remember(app.packageName, app.icon) { app.icon.toBitmap(64, 64).asImageBitmap() }
                        Row(
                            Modifier.fillMaxWidth().background(Color(0xFF1F1F1F), RectangleShape)
                                .border(1.dp, Color.White.copy(alpha = 0.08f), RectangleShape)
                                .clickable { setAppHidden(prefs, app.packageName, !isHidden) }
                                .padding(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                Modifier.size(22.dp)
                                    .then(if (isHidden) Modifier.background(selected.brush) else Modifier)
                                    .border(2.dp, if (isHidden) Color.White else Color.Gray),
                                contentAlignment = Alignment.Center
                            ) {
                                if (isHidden) Text("✓", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                            }
                            Spacer(Modifier.width(12.dp))
                            Box(Modifier.size(36.dp).background(selected.brush), contentAlignment = Alignment.Center) {
                                Image(bitmap, contentDescription = app.label, modifier = Modifier.size(24.dp), contentScale = ContentScale.Fit)
                            }
                            Spacer(Modifier.width(12.dp))
                            Text(app.label, color = Color.White, fontSize = 15.sp, maxLines = 1, modifier = Modifier.weight(1f))
                        }
                    }
                }
                Spacer(Modifier.height(12.dp))
                Box(
                    Modifier.align(Alignment.End)
                        .background(Color(0xFF252525), RectangleShape)
                        .border(1.dp, Color.White.copy(alpha = 0.35f), RectangleShape)
                        .clickable { showHiddenAppsDialog = false }
                        .padding(horizontal = 22.dp, vertical = 10.dp)
                ) {
                    Text("kapat", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Light)
                }
            }
        }
    }

    if (showIconPackPicker) {
        val chooseIconPack: (Boolean) -> Unit = { lawnicons ->
            useLawnicons = lawnicons
            prefs.edit().putBoolean("use_lawnicons", lawnicons).apply()
            AppListRefreshSignal.requestRefresh()
            showIconPackPicker = false
        }
        AlertDialog(
            onDismissRequest = { showIconPackPicker = false },
            containerColor = Color(0xFF1C1C1C),
            titleContentColor = Color.White,
            textContentColor = Color.LightGray,
            shape = RectangleShape,
            title = { Text("Icon pack", fontSize = 26.sp, fontWeight = FontWeight.Light) },
            text = {
                Column {
                    Text("Lawnicons icons are included in Squareme; no separate installation is required.", fontSize = 14.sp, modifier = Modifier.padding(bottom = 14.dp))
                    IconPackChoice("Lawnicons", "White outline icons", useLawnicons, selected.brush) { chooseIconPack(true) }
                    Spacer(Modifier.height(4.dp))
                    IconPackChoice("Default icons", "Android app icons", !useLawnicons, selected.brush) { chooseIconPack(false) }
                }
            },
            confirmButton = { TextButton(onClick = { showIconPackPicker = false }) { Text("Close") } }
        )
    }
}

/** Row and card surfaces: translucent black in Modern mode (so the wallpaper remains visible), dark gray in Classic mode. */
@Composable
private fun surfaceColor(): Color = if (LocalAppearance.current.isModern) Color(0x8C000000) else Color(0xFF1C1C1C)

@Composable
private fun ModeCard(title: String, summary: String, isSelected: Boolean, accent: Brush, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Box(
        modifier.height(96.dp)
            .then(if (isSelected) Modifier.background(accent) else Modifier.background(surfaceColor()))
            .border(if (isSelected) 2.dp else 1.dp, if (isSelected) Color.White else Color.White.copy(alpha = 0.12f))
            .clickable(onClick = onClick).padding(14.dp)
    ) {
        Column(Modifier.align(Alignment.BottomStart)) {
            Text(title, color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Light)
            Text(summary, color = if (isSelected) Color.White.copy(alpha = 0.9f) else Color.LightGray, fontSize = 12.sp, modifier = Modifier.padding(top = 2.dp))
        }
        if (isSelected) Text("✓", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold, modifier = Modifier.align(Alignment.TopEnd))
    }
}

@Composable
private fun SettingsSectionTitle(text: String) {
    Text(text, color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Light, modifier = Modifier.padding(top = 26.dp, bottom = 8.dp))
}

@Composable
private fun SettingsHint(text: String) {
    Text(text, color = Color(0xFF9A9A9A), fontSize = 13.sp, modifier = Modifier.padding(top = 2.dp, bottom = 8.dp))
}

/** Solid-color square swatches; the selected option is marked with a white border and ✓. */
@Composable
private fun <T> SwatchGrid(items: List<T>, brushOf: (T) -> Brush, isSelected: (T) -> Boolean, onSelect: (T) -> Unit, minCellDp: Int = 44) {
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val columns = (maxWidth / minCellDp.dp).toInt().coerceIn(5, 12)
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            items.chunked(columns).forEach { rowItems ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    rowItems.forEach { item ->
                        val chosen = isSelected(item)
                        Box(
                            Modifier.weight(1f).aspectRatio(1f).background(brushOf(item))
                                .border(if (chosen) 2.dp else 1.dp, if (chosen) Color.White else Color.White.copy(alpha = 0.15f))
                                .clickable { onSelect(item) },
                            contentAlignment = Alignment.Center
                        ) {
                            if (chosen) Text("✓", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                    repeat(columns - rowItems.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    }
}

@Composable
private fun ColorGroup(title: String, options: List<TileBackgroundOption>, selectedKey: String, onSelect: (TileBackgroundOption) -> Unit) {
    Text(title, color = Color.LightGray, fontSize = 13.sp, modifier = Modifier.padding(top = 6.dp, bottom = 6.dp))
    SwatchGrid(items = options, brushOf = { it.brush }, isSelected = { it.key == selectedKey }, onSelect = onSelect)
}

/** Title, percentage value on the right, and a slider with a square thumb below. */
@Composable
private fun SliderRow(label: String, value: Float, max: Float, accent: Color, onChange: (Float, Boolean) -> Unit) {
    Column(Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(label, color = Color.LightGray, fontSize = 14.sp, modifier = Modifier.weight(1f))
            Text("%${(value * 100).roundToInt()}", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Light)
        }
        MetroSlider(value, max, accent, Modifier.fillMaxWidth(), onChange)
    }
}

/** Thin track with a square thumb. [onChange] receives the value and whether the change has been committed. */
@Composable
private fun MetroSlider(value: Float, max: Float, accent: Color, modifier: Modifier = Modifier, onChange: (Float, Boolean) -> Unit) {
    val latestOnChange by rememberUpdatedState(onChange)
    val fraction = if (max > 0f) (value / max).coerceIn(0f, 1f) else 0f
    BoxWithConstraints(
        modifier.height(40.dp).pointerInput(max) {
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false)
                down.consume()
                var last = (down.position.x / size.width * max).coerceIn(0f, max)
                latestOnChange(last, false)
                while (true) {
                    val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                    if (!change.pressed) break
                    change.consume()
                    last = (change.position.x / size.width * max).coerceIn(0f, max)
                    latestOnChange(last, false)
                }
                latestOnChange(last, true)
            }
        }
    ) {
        Box(Modifier.align(Alignment.CenterStart).fillMaxWidth().height(4.dp).background(Color.White.copy(alpha = 0.22f)))
        Box(Modifier.align(Alignment.CenterStart).fillMaxWidth(fraction).height(4.dp).background(accent))
        Box(Modifier.align(Alignment.CenterStart).offset(x = (maxWidth - 12.dp) * fraction).size(width = 12.dp, height = 28.dp).background(Color.White))
    }
}

@Composable
private fun IconPackChoice(title: String, summary: String, isSelected: Boolean, accent: Brush, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().background(surfaceColor()).border(1.dp, Color.White.copy(alpha = 0.10f)).clickable(onClick = onClick).padding(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            Modifier.size(22.dp)
                .then(if (isSelected) Modifier.background(accent) else Modifier)
                .border(2.dp, if (isSelected) Color.White else Color.Gray),
            contentAlignment = Alignment.Center
        ) {
            if (isSelected) Text("✓", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold)
        }
        Spacer(Modifier.width(14.dp))
        Column {
            Text(title, color = Color.White, fontSize = 16.sp)
            Text(summary, color = Color.LightGray, fontSize = 12.sp)
        }
    }
}

/** Square-corner toggle row: a bordered rectangular track and square thumb on the right. */
@Composable
private fun SettingsToggle(title: String, summary: String, checked: Boolean, accent: Brush, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().background(surfaceColor()).border(1.dp, Color.White.copy(alpha = 0.10f)).clickable { onChange(!checked) }.padding(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, color = Color.White, fontSize = 16.sp)
            Text(summary, color = Color.LightGray, fontSize = 12.sp, modifier = Modifier.padding(top = 2.dp))
        }
        Spacer(Modifier.width(12.dp))
        Text(if (checked) "On" else "Off", color = if (checked) Color.White else Color.Gray, fontSize = 13.sp)
        Spacer(Modifier.width(10.dp))
        Box(
            Modifier.size(width = 52.dp, height = 26.dp)
                .then(if (checked) Modifier.background(accent) else Modifier)
                .border(2.dp, if (checked) Color.White else Color.Gray)
                .padding(3.dp)
        ) {
            Box(Modifier.align(if (checked) Alignment.CenterEnd else Alignment.CenterStart).size(16.dp).background(if (checked) Color.White else Color.Gray))
        }
    }
}

@Composable
private fun MetroSquareIconButton(symbol: String, enabled: Boolean, tint: Color = Color.White, onClick: () -> Unit) {
    Box(
        Modifier.size(34.dp)
            .background(Color(0xFF252525), RectangleShape)
            .border(1.dp, if (enabled) Color.White.copy(alpha = 0.28f) else Color.White.copy(alpha = 0.08f), RectangleShape)
            .then(if (enabled) Modifier.clickable(onClick = onClick) else Modifier),
        contentAlignment = Alignment.Center
    ) {
        Text(symbol, color = if (enabled) tint else Color.Gray.copy(alpha = 0.45f), fontSize = 13.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
internal fun SettingsOption(
    title: String,
    summary: String,
    icon: String,
    accent: Brush = Brush.linearGradient(listOf(purple, purple)),
    badge: String? = null,
    badgeColor: Color = Color.LightGray,
    onClick: () -> Unit
) {
    Row(
        Modifier.fillMaxWidth().background(surfaceColor()).border(1.dp, Color.White.copy(alpha = 0.10f)).clickable(onClick = onClick).padding(10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(Modifier.size(44.dp).background(accent), contentAlignment = Alignment.Center) {
            Text(icon, color = Color.White, fontSize = 22.sp)
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(title, color = Color.White, fontSize = 16.sp)
            Text(summary, color = Color.LightGray, fontSize = 12.sp, modifier = Modifier.padding(top = 2.dp))
        }
        if (badge != null) {
            Spacer(Modifier.width(8.dp))
            Text(badge, color = badgeColor, fontSize = 13.sp, fontWeight = FontWeight.Medium)
        }
        Spacer(Modifier.width(8.dp))
        Text("›", color = Color.Gray, fontSize = 26.sp)
    }
}
