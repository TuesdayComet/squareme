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
import androidx.compose.foundation.horizontalScroll
import androidx.compose.ui.graphics.RectangleShape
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

@Composable
internal fun MetroSettingsScreen(
    onBack: () -> Unit,
    onBackgroundSelected: (TileBackgroundOption) -> Unit,
    weatherLocation: String,
    weatherTemperature: String,
    weatherBackgroundMode: String,
    musicBackgroundMode: String,
    onWeatherLocationSelected: (WeatherPlace) -> Unit,
    onWeatherBackgroundChanged: (String) -> Unit,
    onMusicBackgroundChanged: (String) -> Unit
) {
    val context = LocalContext.current
    val prefs = remember(context) { context.getSharedPreferences("launcher", 0) }
    val mediaAccess by MediaPlaybackStore.accessEnabled.collectAsState()
    var selectedBackgroundKey by remember { mutableStateOf(initialTileBackground(prefs).key) }
    var useLawnicons by remember { mutableStateOf(prefs.getBoolean("use_lawnicons", true)) }
    var clockWidgetEnabled by remember { mutableStateOf(prefs.getBoolean("clock_widget_enabled", true)) }
    var musicTileEnabled by remember { mutableStateOf(prefs.getBoolean("music_tile_enabled", true)) }
    var musicProvider by remember { mutableStateOf(prefs.getString("music_provider", "youtube_music") ?: "youtube_music") }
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
    var pendingWallpaperUri by remember { mutableStateOf<Uri?>(null) }
    val photoPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) pendingWallpaperUri = uri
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
                    else Toast.makeText(context, "Could not load photo", Toast.LENGTH_SHORT).show()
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
    val tabs = listOf("Appearance", "Tiles", "General", "About")
    var tab by remember { mutableStateOf(0) }
    val pageScroll = rememberScrollState()
    LaunchedEffect(tab) { pageScroll.scrollTo(0) }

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

        // Keep the preview visible on the Appearance and Tiles tabs so changes can be seen immediately.
        if (tab <= 1) {
            Box(Modifier.padding(horizontal = 20.dp).fillMaxWidth().launcherBackdrop(0.30f, includeOverlay = true).padding(10.dp)) {
                Row(Modifier.fillMaxWidth().height(84.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    Box(Modifier.weight(2f).fillMaxHeight().background(tileLook.brush)) {
                        Text(selected.name, color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Light, modifier = Modifier.align(Alignment.TopStart).padding(10.dp))
                        Text("preview", color = Color.White.copy(alpha = 0.85f), fontSize = 12.sp, modifier = Modifier.align(Alignment.BottomStart).padding(10.dp))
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

        // Tab headers (pivot).
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 20.dp),
            horizontalArrangement = Arrangement.spacedBy(22.dp),
            verticalAlignment = Alignment.Bottom
        ) {
            tabs.forEachIndexed { index, label ->
                val active = index == tab
                Column(Modifier.clickable { tab = index }) {
                    Text(label, color = if (active) Color.White else Color(0xFF7C7C7C), fontSize = 26.sp, fontWeight = FontWeight.Light)
                    Box(Modifier.padding(top = 2.dp).fillMaxWidth().height(3.dp).background(if (active) accent else Color.Transparent))
                }
            }
        }

        Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(pageScroll).padding(horizontal = 20.dp)) {
            when (tab) {
                0 -> {
                    SettingsSectionTitle("Interface")
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        ModeCard("Classic", "Black background with solid-color tiles", appearance.mode == UiMode.Classic, selected.brush, Modifier.weight(1f)) { appearance.changeMode(UiMode.Classic) }
                        ModeCard("Modern", "Photo background with transparent tiles", appearance.mode == UiMode.Modern, selected.brush, Modifier.weight(1f)) { appearance.changeMode(UiMode.Modern) }
                    }
                    // Wallpaper, overlay, and opacity settings are available only in Modern mode.
                    if (appearance.isModern) {
                        SettingsSectionTitle("Background")
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            SettingsOption("Wallpaper photo", if (appearance.photo != null) "Tap to change" else "Choose a photo from your gallery", "▤", accent = selected.brush) {
                                photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                            }
                            if (appearance.photo != null) {
                                SettingsOption("Remove photo", "Restore default background", "✕", accent = selected.brush) {
                                    LauncherPhoto.remove(context)
                                    appearance.reloadPhoto()
                                }
                            }
                        }

                        SettingsSectionTitle("Background overlay")
                        SettingsHint("Choose the color and opacity of the overlay above the photo.")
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
                        SettingsHint("Increasing opacity makes the wallpaper less visible.")

                        SettingsSectionTitle("Tile transparency")
                        SliderRow("Tile transparency", appearance.tileTransparency, MAX_TILE_TRANSPARENCY, accent) { v, persist ->
                            appearance.setTileTransparency(v, persist = persist)
                        }
                        SettingsHint("Only tile backgrounds become transparent; icons and labels remain clear.")
                    }
                }

                1 -> {
                    // Compact clock switch: a single square, with no adjacent label.
                    SettingsSectionTitle("Clock Widget")
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            Modifier.size(28.dp)
                                .border(2.dp, if (clockWidgetEnabled) accent else Color.Gray, RoundedCornerShape(2.dp))
                                .background(if (clockWidgetEnabled) accent else Color.Transparent, RoundedCornerShape(2.dp))
                                .clickable {
                                    clockWidgetEnabled = !clockWidgetEnabled
                                    prefs.edit().putBoolean("clock_widget_enabled", clockWidgetEnabled).apply()
                                    TileConfigSignal.request()
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            if (clockWidgetEnabled) Text("✓", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                        }
                        if (clockWidgetEnabled) {
                            Spacer(Modifier.width(12.dp))
                            Box(Modifier.weight(1f)) {
                                BasicTextField(
                                    value = locationDraft,
                                    onValueChange = { locationDraft = it; locationMenuExpanded = true },
                                    singleLine = true,
                                    textStyle = androidx.compose.ui.text.TextStyle(color = Color.White, fontSize = 15.sp),
                                    cursorBrush = Brush.linearGradient(listOf(Color.White, Color.White)),
                                    decorationBox = { inner ->
                                        Box(Modifier.fillMaxWidth().padding(horizontal = 11.dp, vertical = 14.dp)) {
                                            if (locationDraft.isBlank()) Text("Search city or district", color = Color.Gray, fontSize = 14.sp)
                                            inner()
                                        }
                                    },
                                    modifier = Modifier.fillMaxWidth().background(surfaceColor()).border(1.dp, Color.White.copy(alpha = 0.15f))
                                )
                                DropdownMenu(
                                    expanded = locationMenuExpanded && locationResults.isNotEmpty(),
                                    onDismissRequest = { locationMenuExpanded = false },
                                    modifier = Modifier.fillMaxWidth(0.92f).background(Color(0xFF252525))
                                ) {
                                    locationResults.forEach { place ->
                                        DropdownMenuItem(text = {
                                            Column {
                                                Text(place.name, color = Color.White, fontSize = 15.sp)
                                                val subtitle = listOf(place.admin1, place.country).filter { it.isNotBlank() }.distinct().joinToString(", ")
                                                if (subtitle.isNotBlank()) Text(subtitle, color = Color.LightGray, fontSize = 11.sp)
                                            }
                                        }, onClick = {
                                            locationDraft = place.name
                                            locationMenuExpanded = false
                                            locationResults = emptyList()
                                            prefs.edit().putString("weather_location", place.name).putString("weather_latitude", place.latitude.toString()).putString("weather_longitude", place.longitude.toString()).apply()
                                            onWeatherLocationSelected(place)
                                        })
                                    }
                                }
                            }
                        }
                    }
                    if (clockWidgetEnabled) {
                        Text(when {
                            locationSearchLoading -> "Searching locations…"
                            locationDraft.trim().length >= 2 && locationDraft.trim() != weatherLocation && locationResults.isEmpty() -> "No matching locations found."
                            else -> "Selected location: $weatherLocation"
                        }, color = Color.Gray, fontSize = 12.sp, modifier = Modifier.padding(top = 5.dp))
                        Spacer(Modifier.height(10.dp))
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            IconPackChoice("System Color", "", weatherBackgroundMode == "system", selected.brush, Modifier.weight(1f)) {
                                prefs.edit().putString("weather_background_mode", "system").apply()
                                onWeatherBackgroundChanged("system")
                            }
                            IconPackChoice("Transparent", "", weatherBackgroundMode == "transparent", selected.brush, Modifier.weight(1f)) {
                                prefs.edit().putString("weather_background_mode", "transparent").apply()
                                onWeatherBackgroundChanged("transparent")
                            }
                        }
                    }

                    SettingsSectionTitle("Music Tile")
                    // Styled switch card; the provider selector remains visible when disabled.
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp))
                            .background(surfaceColor()).border(1.dp, Color.White.copy(alpha = 0.12f), RoundedCornerShape(8.dp))
                            .clickable {
                                musicTileEnabled = !musicTileEnabled
                                prefs.edit().putBoolean("music_tile_enabled", musicTileEnabled).apply()
                                TileConfigSignal.request()
                            }.padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text("Show Music Tile", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                            Text(if (musicTileEnabled) "Visible on the home screen" else "Hidden from the home screen", color = Color.LightGray, fontSize = 12.sp)
                        }
                        Box(
                            Modifier.width(48.dp).height(28.dp).clip(RoundedCornerShape(14.dp))
                                .background(if (musicTileEnabled) Color(0xFF3DAD79) else Color(0xFF555555)).padding(3.dp),
                            contentAlignment = if (musicTileEnabled) Alignment.CenterEnd else Alignment.CenterStart
                        ) {
                            Box(Modifier.size(22.dp).clip(CircleShape).background(Color.White))
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        IconPackChoice("YouTube Music", "", musicProvider == "youtube_music", selected.brush, Modifier.weight(1f)) {
                            musicProvider = "youtube_music"
                            prefs.edit().putString("music_provider", musicProvider).apply()
                            MediaPlaybackStore.requestRefresh()
                        }
                        IconPackChoice("Spotify", "", musicProvider == "spotify", selected.brush, Modifier.weight(1f)) {
                            musicProvider = "spotify"
                            prefs.edit().putString("music_provider", musicProvider).apply()
                            MediaPlaybackStore.requestRefresh()
                        }
                    }

                    SettingsSectionTitle("Tile Colors")
                    SettingsHint("The selected color is used for tile backgrounds, icons, and highlights on this screen.")
                    ColorGroup("Solid colors", solidOptions, selectedBackgroundKey, onSelectColor)
                    Spacer(Modifier.height(12.dp))
                    ColorGroup("Gradients", gradientOptions, selectedBackgroundKey, onSelectColor)
                }

                2 -> {
                    SettingsSectionTitle("General")
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        SettingsOption(
                            "Media and notification access",
                            if (mediaAccess) "Music tile and notification counters enabled" else "Grant access for media information and notification counters",
                            "♫", accent = selected.brush,
                            badge = if (mediaAccess) "On" else "Off",
                            badgeColor = if (mediaAccess) Color(0xFF7BD88F) else Color(0xFFE0A050)
                        ) {
                            context.startActivity(Intent(android.provider.Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
                        }
                        val shadeEnabled = NotificationShadeController.isEnabled(context)
                        SettingsOption(
                            "Notification shade on swipe down",
                            if (shadeEnabled) "Swipe down on the home screen is enabled" else "Enable Squareme in Accessibility settings to use this feature",
                            "↓", accent = selected.brush,
                            badge = if (shadeEnabled) "On" else "Off",
                            badgeColor = if (shadeEnabled) Color(0xFF7BD88F) else Color(0xFFE0A050)
                        ) {
                            context.startActivity(Intent(android.provider.Settings.ACTION_ACCESSIBILITY_SETTINGS))
                        }
                        SettingsOption("Default home app", "Open Android home app selection", "⌂", accent = selected.brush) {
                            context.startActivity(Intent(android.provider.Settings.ACTION_HOME_SETTINGS))
                        }
                        SettingsOption("Icon pack", if (useLawnicons) "Lawnicons · Built in" else "Android app icons", "▣", accent = selected.brush) {
                            showIconPackPicker = true
                        }
                    }
                }

                else -> {
                    SettingsSectionTitle("About")
                    SettingsOption("Licenses", "Open-source components and attributions", "©", accent = selected.brush) { showLicenses = true }
                    Spacer(Modifier.height(20.dp))
                    SettingsHint("Long-press tiles on the home screen to move or resize them.")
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
                    Text("Lawnicons icons are included; no separate installation is needed.", fontSize = 14.sp, modifier = Modifier.padding(bottom = 14.dp))
                    IconPackChoice("Lawnicons", "White outline icons", useLawnicons, selected.brush) { chooseIconPack(true) }
                    Spacer(Modifier.height(4.dp))
                    IconPackChoice("Default icons", "Android app icons", !useLawnicons, selected.brush) { chooseIconPack(false) }
                }
            },
            confirmButton = { TextButton(onClick = { showIconPackPicker = false }) { Text("Close") } }
        )
    }
}

/** Row and card background: translucent black in Modern mode (allowing the photo to show through), dark gray in Classic mode. */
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

/** Solid square color swatches; the selected swatch has a white outline and a check mark. */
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

/** [onChange] reports the value and whether the interaction has ended, using a thin track and square thumb. */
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
private fun IconPackChoice(title: String, summary: String, isSelected: Boolean, accent: Brush, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Row(
        modifier.fillMaxWidth().background(surfaceColor()).border(1.dp, Color.White.copy(alpha = 0.10f)).clickable(onClick = onClick).padding(12.dp),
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
