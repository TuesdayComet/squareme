package com.morvel.squareme

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.net.Uri
import android.graphics.BitmapFactory
import android.os.SystemClock
import android.os.Build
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
import androidx.compose.foundation.layout.FlowRow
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
    weatherWidgetStyle: String,
    onWeatherWidgetStyleChanged: (String) -> Unit,
    clockWidgetEnabled: Boolean,
    musicWidgetEnabled: Boolean,
    onWeatherLocationSelected: (WeatherPlace) -> Unit,
    onWeatherBackgroundChanged: (String) -> Unit,
    onClockWidgetChanged: (Boolean) -> Unit,
    onMusicWidgetChanged: (Boolean) -> Unit,
    openWallpaperPickerRequest: Int = 0,
    onWallpaperPickerRequestConsumed: () -> Unit = {}
) {
    val context = LocalContext.current
    val prefs = remember(context) { context.getSharedPreferences("launcher", 0) }
    val mediaAccess by MediaPlaybackStore.accessEnabled.collectAsState()
    val appearance = LocalAppearance.current
    LaunchedEffect(Unit) {
        MediaPlaybackStore.refreshAccess(context)
    }
    var selectedBackgroundKey by remember(appearance.mode) {
        mutableStateOf(initialTileBackground(prefs, appearance.mode).key)
    }
    var useLawnicons by remember { mutableStateOf(prefs.getBoolean("use_lawnicons", true)) }
    var showIconPackPicker by remember { mutableStateOf(false) }
    var showLicenses by remember { mutableStateOf(false) }
    var showLanguagePicker by remember { mutableStateOf(false) }
    var selectedAppLanguage by remember { mutableStateOf(prefs.getString("app_language", "system") ?: "system") }
    var doubleTapLockEnabled by remember { mutableStateOf(prefs.getBoolean("double_tap_lock_enabled", true)) }
    var liveNotificationTilesEnabled by remember { mutableStateOf(prefs.getBoolean("live_notification_tiles_enabled", false)) }
    var locationDraft by remember(weatherLocation) { mutableStateOf(weatherLocation) }
    var locationResults by remember { mutableStateOf(emptyList<WeatherPlace>()) }
    var locationSearchLoading by remember { mutableStateOf(false) }
    var locationMenuExpanded by remember { mutableStateOf(false) }
    var pendingRestoreUri by remember { mutableStateOf<Uri?>(null) }

    LaunchedEffect(mediaAccess) {
        liveNotificationTilesEnabled = prefs.getBoolean("live_notification_tiles_enabled", false)
        if (liveNotificationTilesEnabled && mediaAccess) NotificationTileStore.refreshNow()
    }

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
    val selected = (tileBackgroundOptions + liquidGlassColorOptions).firstOrNull { it.key == selectedBackgroundKey } ?: tileBackgroundOptions.first()
    val availableColorOptions = remember(appearance.mode) { tileBackgroundOptionsForMode(appearance.mode) }
    val scope = rememberCoroutineScope()
    val createBackupLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/zip")
    ) { uri ->
        if (uri != null) scope.launch {
            val success = withContext(Dispatchers.IO) { SquaremeBackup.create(context, uri) }
            Toast.makeText(
                context,
                context.getString(if (success) R.string.backup_create_success else R.string.backup_create_error),
                Toast.LENGTH_LONG
            ).show()
        }
    }
    val restoreBackupLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) pendingRestoreUri = uri
    }
    val wallpaperFileName = if (appearance.isLiquidGlass) "liquid_glass_background.jpg" else "launcher_background.jpg"
    var hasCustomPhoto by remember(appearance.mode) { mutableStateOf(false) }
    LaunchedEffect(appearance.photoVersion, appearance.mode) {
        hasCustomPhoto = withContext(Dispatchers.IO) { LauncherPhoto.hasCustomPhoto(context, wallpaperFileName) }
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
                Text(androidx.compose.ui.res.stringResource(R.string.photo_choose), color = Color.White, fontSize = 23.sp, fontWeight = FontWeight.Medium)
                Text(androidx.compose.ui.res.stringResource(R.string.photo_choose_description), color = Color.LightGray, fontSize = 13.sp)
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
                        val active = !hasCustomPhoto && appearance.activeWallpaperKey == wallpaper.key
                        Column(
                            Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Color(0xFF252A34))
                                .border(if (active) 2.dp else 1.dp, if (active) Color(0xFF55B9FF) else Color.White.copy(alpha = 0.12f), RoundedCornerShape(12.dp))
                                .clickable {
                                    LauncherPhoto.remove(context, wallpaperFileName)
                                    hasCustomPhoto = false
                                    if (appearance.isLiquidGlass) appearance.selectLiquidGlassWallpaper(wallpaper.key) else appearance.selectBuiltInWallpaper(wallpaper.key)
                                    showWallpaperPicker = false
                                }.padding(6.dp)
                        ) {
                            val previewBitmap = bitmap
                            if (previewBitmap != null) Image(previewBitmap, contentDescription = context.getString(wallpaper.titleRes), modifier = Modifier.fillMaxWidth().height(112.dp).clip(RoundedCornerShape(8.dp)), contentScale = ContentScale.Crop)
                            else Box(Modifier.fillMaxWidth().height(112.dp).clip(RoundedCornerShape(8.dp)).background(Color(0xFF1C2028)))
                            Text(androidx.compose.ui.res.stringResource(wallpaper.titleRes), color = Color.White, fontSize = 13.sp, modifier = Modifier.padding(top = 7.dp, start = 3.dp, bottom = 3.dp))
                            if (active) Text(androidx.compose.ui.res.stringResource(R.string.selected), color = Color(0xFF55B9FF), fontSize = 10.sp, modifier = Modifier.padding(start = 3.dp, bottom = 2.dp))
                        }
                    }
                }
                SettingsOption(androidx.compose.ui.res.stringResource(R.string.upload_from_gallery), androidx.compose.ui.res.stringResource(R.string.choose_own_photo), "▤", accent = selected.brush) {
                    showWallpaperPicker = false
                    photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                }
                TextButton(onClick = { showWallpaperPicker = false }, modifier = Modifier.align(Alignment.End)) { Text(androidx.compose.ui.res.stringResource(R.string.close), color = Color.White) }
            }
        }
    }
    pendingWallpaperUri?.let { uri ->
        WallpaperCropDialog(
            uri = uri,
            onDismiss = { pendingWallpaperUri = null },
            panoramic = !appearance.isLiquidGlass,
            onConfirm = { left, top, right, bottom ->
                pendingWallpaperUri = null
                scope.launch {
                    val ok = LauncherPhoto.importCropped(context, uri, left, top, right, bottom, wallpaperFileName)
                    if (ok) appearance.reloadPhoto()
                    else Toast.makeText(context, context.getString(R.string.photo_upload_failed), Toast.LENGTH_SHORT).show()
                }
            }
        )
    }
    val tileLook = when { appearance.isModern -> selected.withAlpha(1f - appearance.tileTransparency); appearance.isLiquidGlass -> selected.withAlpha(1f - appearance.liquidGlassTransparency); else -> selected }
    val onSelectColor: (TileBackgroundOption) -> Unit = { option ->
        selectedBackgroundKey = option.key
        val edit = prefs.edit().putString(tileBackgroundPreferenceKey(appearance.mode), option.key)
        // Keep legacy values synchronized for compatibility with older installs.
        if (appearance.mode == UiMode.Classic) {
            edit.putString("tile_background_key", option.key)
            if (option.colors.size == 1) edit.putInt("tile_color", option.colors.first().toArgb())
        }
        edit.apply()
        onBackgroundSelected(option)
    }

    val accent = selected.colors.first()
    val tabs = listOf(R.string.tab_appearance, R.string.tab_tiles, R.string.tab_tools, R.string.tab_general, R.string.tab_about)
    var tab by remember { mutableStateOf(0) }
    LaunchedEffect(openWallpaperPickerRequest) {
        if (openWallpaperPickerRequest > 0) {
            tab = 0
            showWallpaperPicker = true
            onWallpaperPickerRequestConsumed()
        }
    }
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
    val gestureSettingsVersion by GestureSettingsSignal.version.collectAsState()
    val gestureAssignments = remember(prefs, gestureSettingsVersion) { readGestureAssignments(prefs) }
    val showQuickToolsSettings = gestureAssignments.values.contains(GestureAction.TOOLS)
    val showSearchSettings = gestureAssignments.values.contains(GestureAction.SEARCH)
    var showToolPicker by remember { mutableStateOf(false) }
    var showCustomEngineDialog by remember { mutableStateOf(false) }
    var showHiddenAppsDialog by remember { mutableStateOf(false) }

    pendingRestoreUri?.let { restoreUri ->
        AlertDialog(
            onDismissRequest = { pendingRestoreUri = null },
            containerColor = Color(0xFF1C1C1C),
            titleContentColor = Color.White,
            textContentColor = Color.LightGray,
            shape = RectangleShape,
            title = { Text(androidx.compose.ui.res.stringResource(R.string.backup_restore_confirm_title)) },
            text = { Text(androidx.compose.ui.res.stringResource(R.string.backup_restore_confirm_message)) },
            confirmButton = {
                TextButton(onClick = {
                    pendingRestoreUri = null
                    scope.launch {
                        val restored = withContext(Dispatchers.IO) { SquaremeBackup.restore(context, restoreUri) }
                        Toast.makeText(
                            context,
                            context.getString(if (restored) R.string.backup_restore_success else R.string.backup_restore_error),
                            Toast.LENGTH_LONG
                        ).show()
                        if (restored) {
                            delay(450)
                            context.findActivity()?.recreate()
                        }
                    }
                }) { Text(androidx.compose.ui.res.stringResource(R.string.backup_restore_confirm_action), color = Color.White) }
            },
            dismissButton = {
                TextButton(onClick = { pendingRestoreUri = null }) {
                    Text(androidx.compose.ui.res.stringResource(R.string.cancel), color = Color.LightGray)
                }
            }
        )
    }

    Column(Modifier.fillMaxSize().launcherBackdrop(0.78f, drawPhoto = false).padding(top = 28.dp)) {
        Column(Modifier.padding(horizontal = 20.dp)) {
            Row(Modifier.fillMaxWidth().clickable(onClick = onBack), verticalAlignment = Alignment.CenterVertically) {
                Text("‹", color = Color.White, fontSize = 34.sp)
                Spacer(Modifier.width(10.dp))
                Text(androidx.compose.ui.res.stringResource(R.string.applications), color = Color.LightGray, fontSize = 17.sp)
            }
            Text(androidx.compose.ui.res.stringResource(R.string.settings), color = Color.White, fontSize = 40.sp, fontWeight = FontWeight.Light)
        }
        Spacer(Modifier.height(10.dp))

        // Keep a fixed preview visible on the Appearance and Tiles tabs so changes can be seen immediately.
        if (tab <= 1) {
            Box(Modifier.padding(horizontal = 20.dp).fillMaxWidth().launcherBackdrop(0.30f, includeOverlay = true, panoramic = false).padding(10.dp)) {
                Row(Modifier.fillMaxWidth().height(84.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    Box(Modifier.weight(2f).fillMaxHeight().background(tileLook.brush)) {
                        Text(androidx.compose.ui.res.stringResource(selected.nameRes), color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Light, modifier = Modifier.align(Alignment.TopStart).padding(10.dp))
                        Text(androidx.compose.ui.res.stringResource(R.string.preview), color = Color.White.copy(alpha = 0.85f), fontSize = 12.sp, modifier = Modifier.align(Alignment.BottomStart).padding(10.dp))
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

        // Pivot tab headings.
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 20.dp),
            horizontalArrangement = Arrangement.spacedBy(22.dp),
            verticalAlignment = Alignment.Bottom
        ) {
            tabs.forEachIndexed { index, label ->
                val active = index == tab
                Column(Modifier.width(IntrinsicSize.Max).clickable { tab = index }) {
                    Text(
                        if (index == 2) gestureLocalizedText(context, selectedAppLanguage, "tab") else androidx.compose.ui.res.stringResource(label),
                        color = if (active) Color.White else Color(0xFF7C7C7C),
                        fontSize = 26.sp,
                        fontWeight = FontWeight.Light,
                        maxLines = 1
                    )
                    Box(Modifier.padding(top = 4.dp).fillMaxWidth().height(3.dp).background(if (active) accent else Color.Transparent))
                }
            }
        }

        Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(pageScroll).padding(horizontal = 20.dp)) {
            when (tab) {
                0 -> {
                    SettingsSectionTitle(androidx.compose.ui.res.stringResource(R.string.ui_interface))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        ModeCard(androidx.compose.ui.res.stringResource(R.string.classic), androidx.compose.ui.res.stringResource(R.string.classic_description), appearance.mode == UiMode.Classic, selected.brush, Modifier.weight(1f)) { appearance.changeMode(UiMode.Classic) }
                        ModeCard(androidx.compose.ui.res.stringResource(R.string.modern), androidx.compose.ui.res.stringResource(R.string.modern_description), appearance.mode == UiMode.Modern, selected.brush, Modifier.weight(1f)) { appearance.changeMode(UiMode.Modern) }
                        ModeCard(
                            androidx.compose.ui.res.stringResource(R.string.liquid_glass),
                            androidx.compose.ui.res.stringResource(if (Build.VERSION.SDK_INT >= 35) R.string.liquid_glass_description else R.string.liquid_glass_requires_android_15),
                            appearance.mode == UiMode.LiquidGlass,
                            Brush.linearGradient(listOf(Color(0xFFF4BFD0), Color(0xFFB9DFF8))),
                            Modifier.weight(1f),
                            enabled = Build.VERSION.SDK_INT >= 35
                        ) { appearance.changeMode(UiMode.LiquidGlass) }
                    }

                    SettingsSectionTitle(androidx.compose.ui.res.stringResource(R.string.tile_color))
                    SettingsHint(androidx.compose.ui.res.stringResource(R.string.tile_color_hint))
                    ColorGroup(
                        androidx.compose.ui.res.stringResource(
                            when (appearance.mode) { UiMode.Classic -> R.string.solid_colors; UiMode.Modern -> R.string.gradients; UiMode.LiquidGlass -> R.string.liquid_glass }
                        ),
                        availableColorOptions,
                        selectedBackgroundKey,
                        onSelectColor
                    )

                    // Wallpaper, overlay, and transparency controls are available only in Modern mode.
                    if (appearance.isModern || appearance.isLiquidGlass) {
                        SettingsSectionTitle(androidx.compose.ui.res.stringResource(R.string.background))
                        SettingsOption(
                            androidx.compose.ui.res.stringResource(R.string.photo_choose),
                            when {
                                hasCustomPhoto -> androidx.compose.ui.res.stringResource(R.string.custom_photo_active)
                                else -> builtInWallpapers.firstOrNull { it.key == appearance.activeWallpaperKey }?.let { androidx.compose.ui.res.stringResource(it.titleRes) } ?: androidx.compose.ui.res.stringResource(R.string.ocean_blue)
                            },
                            "▧",
                            accent = selected.brush
                        ) { showWallpaperPicker = true }
                        if (hasCustomPhoto) {
                            SettingsOption(androidx.compose.ui.res.stringResource(R.string.remove_custom_photo), androidx.compose.ui.res.stringResource(R.string.return_to_wallpaper), "✕", accent = selected.brush) {
                                LauncherPhoto.remove(context, wallpaperFileName)
                                hasCustomPhoto = false
                                appearance.reloadPhoto()
                            }
                        }

                        if (appearance.isLiquidGlass) {
                            SettingsSectionTitle(androidx.compose.ui.res.stringResource(R.string.tile_transparency))
                            SliderRow(androidx.compose.ui.res.stringResource(R.string.transparency), appearance.liquidGlassTransparency, MAX_LIQUID_GLASS_TRANSPARENCY, accent) { v, persist ->
                                appearance.setLiquidGlassTransparency(v, persist = persist)
                            }
                            SettingsHint(androidx.compose.ui.res.stringResource(R.string.tile_transparency_hint))
                        }

                        if (appearance.isModern) {
                            SettingsSectionTitle(androidx.compose.ui.res.stringResource(R.string.background_overlay))
                            SettingsHint(androidx.compose.ui.res.stringResource(R.string.overlay_color_opacity_hint))
                            SwatchGrid(
                                items = overlayColorOptions,
                                brushOf = { Brush.linearGradient(listOf(it, it)) },
                                isSelected = { appearance.overlayColor == it },
                                onSelect = { appearance.updateOverlayColor(it) }
                            )
                            Spacer(Modifier.height(14.dp))
                            SliderRow(androidx.compose.ui.res.stringResource(R.string.overlay_opacity), appearance.overlayOpacity, 0.85f, accent) { v, persist ->
                                appearance.setOverlayOpacity(v, persist = persist)
                            }
                            SettingsHint(androidx.compose.ui.res.stringResource(R.string.overlay_opacity_hint))

                            SettingsSectionTitle(androidx.compose.ui.res.stringResource(R.string.tile_transparency))
                            SliderRow(androidx.compose.ui.res.stringResource(R.string.transparency), appearance.tileTransparency, MAX_TILE_TRANSPARENCY, accent) { v, persist ->
                                appearance.setTileTransparency(v, persist = persist)
                            }
                            SettingsHint(androidx.compose.ui.res.stringResource(R.string.tile_transparency_hint))
                        }
                    }
                }

                1 -> {
                    SettingsSectionTitle(androidx.compose.ui.res.stringResource(R.string.tile_corner_shape))
                    SettingsHint(androidx.compose.ui.res.stringResource(R.string.tile_corner_hint))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                        TileCornerStyle.values().forEach { style ->
                            val chosen = TileCornerStyleStore.selected == style
                            Column(
                                Modifier.weight(1f)
                                    .clip(RoundedCornerShape(9.dp))
                                    .background(if (chosen) Color.White.copy(alpha = 0.10f) else Color.Transparent)
                                    .clickable { TileCornerStyleStore.select(prefs, style) }
                                    .padding(vertical = 9.dp, horizontal = 2.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Box(
                                    Modifier.size(width = 42.dp, height = 34.dp)
                                        .clip(style.shape())
                                        .background(selected.brush)
                                        .border(if (chosen) 2.dp else 1.dp, if (chosen) Color.White else Color.White.copy(alpha = 0.22f), style.shape()),
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (chosen) Text("✓", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                                }
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    androidx.compose.ui.res.stringResource(style.labelRes),
                                    color = if (chosen) Color.White else Color.LightGray,
                                    fontSize = 9.sp,
                                    lineHeight = 11.sp,
                                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                                    minLines = 2,
                                    maxLines = 2
                                )
                            }
                        }
                    }

                    BoxWithConstraints(Modifier.fillMaxWidth()) {
                        val optionSize = ((maxWidth - 16.dp) / 3).coerceAtMost(108.dp)
                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally)
                        ) {
                            SquareSettingChoice(
                                title = if (weatherBackgroundMode == "system") androidx.compose.ui.res.stringResource(R.string.system_color) else androidx.compose.ui.res.stringResource(R.string.transparent),
                                isSelected = weatherBackgroundMode == "system",
                                accent = selected.brush,
                                modifier = Modifier.size(optionSize)
                            ) {
                                val next = if (weatherBackgroundMode == "system") "transparent" else "system"
                                prefs.edit().putString("weather_background_mode", next).apply()
                                onWeatherBackgroundChanged(next)
                            }
                            SquareSettingChoice(
                                title = androidx.compose.ui.res.stringResource(R.string.music_widget),
                                isSelected = musicWidgetEnabled,
                                accent = selected.brush,
                                modifier = Modifier.size(optionSize)
                            ) {
                                val next = !musicWidgetEnabled
                                prefs.edit().putBoolean("music_widget_enabled", next).apply()
                                onMusicWidgetChanged(next)
                            }
                            SquareSettingChoice(
                                title = androidx.compose.ui.res.stringResource(R.string.clock_weather_widget),
                                isSelected = clockWidgetEnabled,
                                accent = selected.brush,
                                modifier = Modifier.size(optionSize)
                            ) {
                                val next = !clockWidgetEnabled
                                prefs.edit().putBoolean("clock_widget_enabled", next).apply()
                                onClockWidgetChanged(next)
                            }
                        }
                    }

                    if (clockWidgetEnabled) {
                        Spacer(Modifier.height(12.dp))
                        SettingsHint(androidx.compose.ui.res.stringResource(R.string.weather_location_hint))
                        Column(Modifier.fillMaxWidth()) {
                            Text(androidx.compose.ui.res.stringResource(R.string.city_district), color = Color.LightGray, fontSize = 12.sp, modifier = Modifier.padding(bottom = 4.dp))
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
                                    locationSearchLoading -> androidx.compose.ui.res.stringResource(R.string.locations_searching)
                                    locationDraft.trim().length >= 2 && locationDraft.trim() != weatherLocation && locationResults.isEmpty() -> androidx.compose.ui.res.stringResource(R.string.no_locations_found)
                                    else -> androidx.compose.ui.res.stringResource(R.string.selected_location, weatherLocation)
                                },
                                color = Color.Gray,
                                fontSize = 12.sp
                            )
                        }
                        Spacer(Modifier.height(14.dp))
                        Text(androidx.compose.ui.res.stringResource(R.string.widget_style), color = Color.LightGray, fontSize = 13.sp, modifier = Modifier.padding(bottom = 8.dp))
                        val styles = listOf(
                            "Metro Classic" to "classic",
                            "Liquid Glass" to "glass",
                            "Split Dashboard" to "split",
                            "Glassmorphism" to "glassmorphism",
                            "Swiss Typography" to "swiss",
                            "Cyberpunk" to "cyber",
                            "Retro Flip Clock" to "flip",
                            "Bento Grid" to "bento",
                            "Soft Pastel" to "pastel"
                        )
                        FlowRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            styles.forEach { (label, value) ->
                                SquareSettingChoice(
                                    title = label,
                                    isSelected = weatherWidgetStyle == value,
                                    accent = selected.brush,
                                    modifier = Modifier.size(108.dp)
                                ) {
                                    prefs.edit().putString("weather_widget_style", value).apply()
                                    onWeatherWidgetStyleChanged(value)
                                }
                            }
                        }
                    }
                    SettingsHint(androidx.compose.ui.res.stringResource(R.string.media_access_general_hint))
                }

                2 -> {
                    GestureSettingsSection(
                        apps = apps,
                        prefs = prefs,
                        accent = selected.brush,
                        language = selectedAppLanguage
                    )
                    Spacer(Modifier.height(18.dp))

                    if (showQuickToolsSettings) {
                        SettingsSectionTitle(androidx.compose.ui.res.stringResource(R.string.quick_tools_menu))
                        SettingsHint(androidx.compose.ui.res.stringResource(R.string.quick_tools_menu_hint, MAX_SYSTEM_TOOLS))
                        if (railTools.isEmpty()) {
                            Box(
                                Modifier.fillMaxWidth().background(surfaceColor()).border(1.dp, Color.White.copy(alpha = 0.10f)).padding(16.dp)
                            ) {
                                Text(androidx.compose.ui.res.stringResource(R.string.quick_tools_empty), color = Color.LightGray, fontSize = 14.sp)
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
                                            Image(
                                                bitmap,
                                                contentDescription = app.label,
                                                modifier = Modifier.size(26.dp),
                                                contentScale = ContentScale.Fit,
                                                colorFilter = if (app.isLawnicon) androidx.compose.ui.graphics.ColorFilter.tint(tileIconTint(selected)) else null
                                            )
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
                            title = androidx.compose.ui.res.stringResource(R.string.flashlight_shortcut),
                            summary = "",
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
                                Text(androidx.compose.ui.res.stringResource(R.string.squareme_settings), color = Color.White, fontSize = 16.sp, maxLines = 1)
                            }
                        }
                        Spacer(Modifier.height(14.dp))
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            SettingsOption(
                                androidx.compose.ui.res.stringResource(R.string.add_app),
                                if (railTools.size >= MAX_SYSTEM_TOOLS) context.getString(R.string.max_apps_can_add, MAX_SYSTEM_TOOLS) else context.getString(R.string.apps_selected_count, railTools.size, MAX_SYSTEM_TOOLS),
                                "＋", accent = selected.brush
                            ) {
                                if (railTools.size >= MAX_SYSTEM_TOOLS) {
                                    Toast.makeText(context, context.getString(R.string.remove_an_app_first, MAX_SYSTEM_TOOLS), Toast.LENGTH_SHORT).show()
                                } else {
                                    showToolPicker = true
                                }
                            }
                            SettingsOption(
                                androidx.compose.ui.res.stringResource(R.string.restore_defaults),
                                androidx.compose.ui.res.stringResource(R.string.restore_default_four_apps),
                                "↺", accent = selected.brush
                            ) {
                                resetSystemToolsPackages(prefs)
                                Toast.makeText(context, context.getString(R.string.quick_tools_reset), Toast.LENGTH_SHORT).show()
                            }
                        }
                    }

                    if (showSearchSettings) {
                        SettingsSectionTitle(gestureLocalizedText(context, selectedAppLanguage, "search_settings"))
                        FlowRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            SearchProvider.optionalProviders.forEach { option ->
                                SquareSettingChoice(
                                    title = androidx.compose.ui.res.stringResource(option.titleRes),
                                    isSelected = option in enabledBuiltIns,
                                    accent = selected.brush,
                                    modifier = Modifier.size(108.dp)
                                ) {
                                    setBuiltInProviderEnabled(prefs, option, option !in enabledBuiltIns)
                                }
                            }
                        }

                        SettingsSectionTitle(androidx.compose.ui.res.stringResource(R.string.custom_search_engines))
                        SettingsHint(androidx.compose.ui.res.stringResource(R.string.custom_search_help, "%s"))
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
                            androidx.compose.ui.res.stringResource(R.string.add_custom_search_engine),
                            androidx.compose.ui.res.stringResource(R.string.custom_search_add_summary),
                            "＋", accent = selected.brush
                        ) {
                            showCustomEngineDialog = true
                        }
                    }
                }

                3 -> {
                    SettingsSectionTitle(androidx.compose.ui.res.stringResource(R.string.tab_general))
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        val languageTitle = androidx.compose.ui.res.stringResource(R.string.app_language)
                        val languageSummary = when (selectedAppLanguage) {
                            "en" -> androidx.compose.ui.res.stringResource(R.string.language_english)
                            "tr" -> androidx.compose.ui.res.stringResource(R.string.language_turkish)
                            "ja" -> androidx.compose.ui.res.stringResource(R.string.language_japanese)
                            "ar" -> androidx.compose.ui.res.stringResource(R.string.language_arabic)
                            "ru" -> androidx.compose.ui.res.stringResource(R.string.language_russian)
                            "es" -> androidx.compose.ui.res.stringResource(R.string.language_spanish)
                            "de" -> androidx.compose.ui.res.stringResource(R.string.language_german)
                            else -> androidx.compose.ui.res.stringResource(R.string.language_system_default)
                        }
                        SettingsOption(languageTitle, languageSummary, "文", accent = selected.brush) {
                            showLanguagePicker = true
                        }
                        SettingsToggle(
                            title = androidx.compose.ui.res.stringResource(R.string.double_tap_lock_title),
                            summary = "",
                            checked = doubleTapLockEnabled,
                            accent = selected.brush
                        ) { enabled ->
                            doubleTapLockEnabled = enabled
                            prefs.edit().putBoolean("double_tap_lock_enabled", enabled).apply()
                        }
                        SettingsOption(
                            androidx.compose.ui.res.stringResource(R.string.media_notification_access),
                            "",
                            "♫", accent = selected.brush,
                            badge = if (mediaAccess) androidx.compose.ui.res.stringResource(R.string.on) else androidx.compose.ui.res.stringResource(R.string.off),
                            badgeColor = if (mediaAccess) Color(0xFF7BD88F) else Color(0xFFE0A050)
                        ) {
                            context.launchSafely(Intent(android.provider.Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS), R.string.notification_settings_open_failed)
                        }
                        SettingsToggle(
                            title = androidx.compose.ui.res.stringResource(R.string.live_notification_tiles_title),
                            summary = "",
                            checked = liveNotificationTilesEnabled,
                            accent = selected.brush
                        ) { enabled ->
                            if (!enabled) {
                                liveNotificationTilesEnabled = false
                                prefs.edit()
                                    .putBoolean("live_notification_tiles_enabled", false)
                                    .remove("live_notification_permission_pending")
                                    .apply()
                                NotificationTileStore.clear()
                            } else if (mediaAccess) {
                                liveNotificationTilesEnabled = true
                                prefs.edit()
                                    .putBoolean("live_notification_tiles_enabled", true)
                                    .remove("live_notification_permission_pending")
                                    .apply()
                                NotificationTileStore.refreshNow()
                            } else {
                                // Do not enable the feature until the user grants Android's
                                // existing notification-listener access in system settings.
                                prefs.edit().putBoolean("live_notification_permission_pending", true).apply()
                                context.launchSafely(
                                    Intent(android.provider.Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS),
                                    R.string.notification_settings_open_failed
                                )
                            }
                        }
                        SettingsOption(androidx.compose.ui.res.stringResource(R.string.default_home_app), androidx.compose.ui.res.stringResource(R.string.open_android_home_settings), "⌂", accent = selected.brush) {
                            context.launchSafely(Intent(android.provider.Settings.ACTION_HOME_SETTINGS), R.string.home_settings_open_failed)
                        }
                        SettingsOption(androidx.compose.ui.res.stringResource(R.string.icon_pack), if (useLawnicons) androidx.compose.ui.res.stringResource(R.string.lawnicons_embedded) else androidx.compose.ui.res.stringResource(R.string.android_app_icons), "▣", accent = selected.brush) {
                            showIconPackPicker = true
                        }
                        SettingsOption(
                            androidx.compose.ui.res.stringResource(R.string.hidden_apps),
                            if (hiddenApps.isEmpty()) androidx.compose.ui.res.stringResource(R.string.no_hidden_apps) else androidx.compose.ui.res.stringResource(R.string.hidden_apps_count, hiddenApps.size),
                            "◌", accent = selected.brush
                        ) {
                            showHiddenAppsDialog = true
                        }
                        SettingsSectionTitle(androidx.compose.ui.res.stringResource(R.string.backup_restore_title))
                        SettingsOption(
                            androidx.compose.ui.res.stringResource(R.string.backup_create_action),
                            "",
                            "↓", accent = selected.brush
                        ) {
                            createBackupLauncher.launch("Squareme_Backup.zip")
                        }
                        SettingsOption(
                            androidx.compose.ui.res.stringResource(R.string.backup_restore_action),
                            "",
                            "↑", accent = selected.brush
                        ) {
                            restoreBackupLauncher.launch(arrayOf("application/zip", "application/x-zip-compressed", "application/octet-stream"))
                        }
                    }
                }

                else -> {
                    SettingsSectionTitle(androidx.compose.ui.res.stringResource(R.string.tab_about))
                    SettingsSectionTitle(androidx.compose.ui.res.stringResource(R.string.squareme_project))
                    AboutLinkCard(
                        title = "Squareme",
                        subtitle = androidx.compose.ui.res.stringResource(R.string.squareme_github_description),
                        url = "https://github.com/TuesdayComet/squareme"
                    )
                    Text(androidx.compose.ui.res.stringResource(R.string.squareme_unlicense_notice), color = Color.LightGray, fontSize = 13.sp, modifier = Modifier.padding(top = 8.dp, bottom = 4.dp))
                    AboutLinkCard(
                        title = androidx.compose.ui.res.stringResource(R.string.the_unlicense),
                        subtitle = androidx.compose.ui.res.stringResource(R.string.unlicense_summary),
                        url = "https://unlicense.org/"
                    )

                    SettingsSectionTitle(androidx.compose.ui.res.stringResource(R.string.third_party_components))
                    AboutLinkCard("Lawnicons", androidx.compose.ui.res.stringResource(R.string.credit_lawnicons), "https://github.com/LawnchairLauncher/lawnicons")
                    AboutLinkCard("AndroidSVG", androidx.compose.ui.res.stringResource(R.string.credit_androidsvg), "https://github.com/BigBadaboom/androidsvg")
                    AboutLinkCard("Jetpack Compose and AndroidX", androidx.compose.ui.res.stringResource(R.string.credit_androidx), "https://developer.android.com/jetpack")
                    AboutLinkCard("LiquidDroid", androidx.compose.ui.res.stringResource(R.string.credit_liquiddroid), "https://github.com/NiladriHazra/LiquidDroid")
                    Spacer(Modifier.height(12.dp))
                    SettingsOption(androidx.compose.ui.res.stringResource(R.string.licenses), androidx.compose.ui.res.stringResource(R.string.apache_license_only), "©", accent = selected.brush) { showLicenses = true }
                    Spacer(Modifier.height(20.dp))
                    SettingsHint(androidx.compose.ui.res.stringResource(R.string.home_tile_help))
                }
            }
            Spacer(Modifier.height(32.dp))
        }
    }

    if (showLanguagePicker) {
        AlertDialog(
            onDismissRequest = { showLanguagePicker = false },
            containerColor = Color(0xFF1C1C1C),
            titleContentColor = Color.White,
            textContentColor = Color.LightGray,
            shape = RectangleShape,
            title = { Text(androidx.compose.ui.res.stringResource(R.string.app_language), fontSize = 24.sp, fontWeight = FontWeight.Light) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    listOf(
                        "system" to androidx.compose.ui.res.stringResource(R.string.language_system_default),
                        "en" to androidx.compose.ui.res.stringResource(R.string.language_english),
                        "tr" to androidx.compose.ui.res.stringResource(R.string.language_turkish),
                        "ja" to androidx.compose.ui.res.stringResource(R.string.language_japanese),
                        "ar" to androidx.compose.ui.res.stringResource(R.string.language_arabic),
                        "ru" to androidx.compose.ui.res.stringResource(R.string.language_russian),
                        "es" to androidx.compose.ui.res.stringResource(R.string.language_spanish),
                        "de" to androidx.compose.ui.res.stringResource(R.string.language_german)
                    ).forEach { (tag, label) ->
                        Row(
                            Modifier.fillMaxWidth()
                                .background(if (selectedAppLanguage == tag) Color.White.copy(alpha = 0.10f) else Color.Transparent)
                                .clickable {
                                    selectedAppLanguage = tag
                                    prefs.edit().putString("app_language", tag).apply()
                                    showLanguagePicker = false
                                    context.findActivity()?.recreate()
                                }
                                .padding(horizontal = 10.dp, vertical = 13.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(if (selectedAppLanguage == tag) "●" else "○", color = if (selectedAppLanguage == tag) Color(0xFF55B9FF) else Color.Gray, fontSize = 17.sp)
                            Spacer(Modifier.width(12.dp))
                            Text(label, color = Color.White, fontSize = 16.sp)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showLanguagePicker = false }) {
                    Text(androidx.compose.ui.res.stringResource(R.string.language_close), color = Color.White)
                }
            }
        )
    }

    if (showLicenses) {
        AlertDialog(
            onDismissRequest = { showLicenses = false },
            containerColor = Color(0xFF1C1C1C),
            titleContentColor = Color.White,
            textContentColor = Color.LightGray,
            shape = RectangleShape,
            title = { Text(androidx.compose.ui.res.stringResource(R.string.licenses), fontSize = 26.sp, fontWeight = FontWeight.Light) },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    Text("Apache License, Version 2.0", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = Color.White)
                    Spacer(Modifier.height(8.dp))
                    Text(APACHE_2_0_TEXT, fontSize = 12.sp, lineHeight = 17.sp, color = Color.LightGray)
                }
            },
            confirmButton = { TextButton(onClick = { showLicenses = false }) { Text(androidx.compose.ui.res.stringResource(R.string.close)) } }
        )
    }

    if (showToolPicker) {
        val currentPackages = railTools.mapTo(hashSetOf()) { it.packageName }
        var searchQuery by remember { mutableStateOf("") }
        val candidates = remember(apps, currentPackages, searchQuery) {
            val needle = searchQuery.trim().lowercase(appLocale)
            apps.filter { app ->
                app.packageName !in currentPackages &&
                    (needle.isEmpty() || app.label.lowercase(appLocale).contains(needle))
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
                Text(androidx.compose.ui.res.stringResource(R.string.add_app_title), color = Color.White, fontSize = 28.sp, fontWeight = FontWeight.Light)
                Spacer(Modifier.height(12.dp))
                Box(
                    Modifier.fillMaxWidth().height(46.dp)
                        .background(Color(0xFF252525), RectangleShape)
                        .border(1.dp, Color.White.copy(alpha = 0.16f), RectangleShape)
                        .padding(horizontal = 14.dp),
                    contentAlignment = Alignment.CenterStart
                ) {
                    if (searchQuery.isEmpty()) Text(androidx.compose.ui.res.stringResource(R.string.app_search_hint), color = Color.LightGray, fontSize = 16.sp)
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
                                Image(
                                    bitmap,
                                    contentDescription = app.label,
                                    modifier = Modifier.size(24.dp),
                                    contentScale = ContentScale.Fit,
                                    colorFilter = if (app.isLawnicon) androidx.compose.ui.graphics.ColorFilter.tint(tileIconTint(selected)) else null
                                )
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
                    Text(androidx.compose.ui.res.stringResource(R.string.close_lower), color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Light)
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
                Text(androidx.compose.ui.res.stringResource(R.string.custom_search_engine), color = Color.White, fontSize = 26.sp, fontWeight = FontWeight.Light)
                Text(androidx.compose.ui.res.stringResource(R.string.name), color = Color.LightGray, fontSize = 12.sp)
                Box(
                    Modifier.fillMaxWidth().height(46.dp)
                        .background(Color(0xFF252525), RectangleShape)
                        .border(1.dp, Color.White.copy(alpha = 0.16f), RectangleShape)
                        .padding(horizontal = 12.dp),
                    contentAlignment = Alignment.CenterStart
                ) {
                    if (nameDraft.isEmpty()) Text(androidx.compose.ui.res.stringResource(R.string.name_example), color = Color.Gray, fontSize = 15.sp)
                    BasicTextField(
                        value = nameDraft,
                        onValueChange = { nameDraft = it; errorText = null },
                        singleLine = true,
                        cursorBrush = SolidColor(Color.White),
                        textStyle = androidx.compose.ui.text.TextStyle(color = Color.White, fontSize = 16.sp),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                Text(androidx.compose.ui.res.stringResource(R.string.search_url_template), color = Color.LightGray, fontSize = 12.sp)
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
                Text(androidx.compose.ui.res.stringResource(R.string.url_template_help, "%s"), color = Color.Gray, fontSize = 11.sp)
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
                        Text(androidx.compose.ui.res.stringResource(R.string.cancel), color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Light)
                    }
                    Spacer(Modifier.width(8.dp))
                    Box(
                        Modifier.background(selected.brush)
                            .border(1.dp, Color.White.copy(alpha = 0.45f), RectangleShape)
                            .clickable {
                                val cleanName = nameDraft.trim()
                                val normalizedUrl = normalizeSearchUrlTemplate(urlDraft)
                                when {
                                    cleanName.isEmpty() -> errorText = context.getString(R.string.enter_name)
                                    normalizedUrl == null -> errorText = context.getString(R.string.enter_valid_search_url)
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
                        Text(androidx.compose.ui.res.stringResource(R.string.add), color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                    }
                }
            }
        }
    }

    if (showHiddenAppsDialog) {
        var hiddenQuery by remember { mutableStateOf("") }
        val sortedApps = remember(apps, hiddenApps, hiddenQuery) {
            val needle = hiddenQuery.trim().lowercase(appLocale)
            apps.filter { needle.isEmpty() || it.label.lowercase(appLocale).contains(needle) }
                .sortedWith(compareByDescending<LaunchableApp> { it.packageName in hiddenApps }.thenBy(localeStringComparator) { it.label })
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
                Text(androidx.compose.ui.res.stringResource(R.string.hidden_apps_title), color = Color.White, fontSize = 26.sp, fontWeight = FontWeight.Light)
                Spacer(Modifier.height(4.dp))
                Text(androidx.compose.ui.res.stringResource(R.string.hidden_apps_hint), color = Color.LightGray, fontSize = 12.sp)
                Spacer(Modifier.height(12.dp))
                Box(
                    Modifier.fillMaxWidth().height(46.dp)
                        .background(Color(0xFF252525), RectangleShape)
                        .border(1.dp, Color.White.copy(alpha = 0.16f), RectangleShape)
                        .padding(horizontal = 12.dp),
                    contentAlignment = Alignment.CenterStart
                ) {
                    if (hiddenQuery.isEmpty()) Text(androidx.compose.ui.res.stringResource(R.string.app_search_hint), color = Color.LightGray, fontSize = 15.sp)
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
                                if (isHidden) Text("✓", color = tileIconTint(selected), fontSize = 14.sp, fontWeight = FontWeight.Bold)
                            }
                            Spacer(Modifier.width(12.dp))
                            Box(Modifier.size(36.dp).background(selected.brush), contentAlignment = Alignment.Center) {
                                Image(
                                    bitmap,
                                    contentDescription = app.label,
                                    modifier = Modifier.size(24.dp),
                                    contentScale = ContentScale.Fit,
                                    colorFilter = if (app.isLawnicon) androidx.compose.ui.graphics.ColorFilter.tint(tileIconTint(selected)) else null
                                )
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
                    Text(androidx.compose.ui.res.stringResource(R.string.close_lower), color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Light)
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
            title = { Text(androidx.compose.ui.res.stringResource(R.string.icon_pack), fontSize = 26.sp, fontWeight = FontWeight.Light) },
            text = {
                Column {
                    Text(androidx.compose.ui.res.stringResource(R.string.icon_pack_description), fontSize = 14.sp, modifier = Modifier.padding(bottom = 14.dp))
                    IconPackChoice(androidx.compose.ui.res.stringResource(R.string.lawnicons), androidx.compose.ui.res.stringResource(R.string.white_line_icons), useLawnicons, selected.brush) { chooseIconPack(true) }
                    Spacer(Modifier.height(4.dp))
                    IconPackChoice(androidx.compose.ui.res.stringResource(R.string.default_icons), androidx.compose.ui.res.stringResource(R.string.android_app_icons), !useLawnicons, selected.brush) { chooseIconPack(false) }
                }
            },
            confirmButton = { TextButton(onClick = { showIconPackPicker = false }) { Text(androidx.compose.ui.res.stringResource(R.string.close)) } }
        )
    }
}

/** Row and card surface: translucent black in Modern mode and dark gray in Classic mode. */

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

@Composable
private fun surfaceColor(): Color = if (LocalAppearance.current.isModern) Color(0x8C000000) else Color(0xFF1C1C1C)

@Composable
private fun AboutLinkCard(title: String, subtitle: String, url: String) {
    val context = LocalContext.current
    Column(
        Modifier.fillMaxWidth()
            .background(surfaceColor())
            .border(1.dp, Color.White.copy(alpha = 0.10f))
            .clickable {
                runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
            }
            .padding(12.dp)
    ) {
        Text(title, color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Medium)
        Text(subtitle, color = Color.LightGray, fontSize = 12.sp, modifier = Modifier.padding(top = 3.dp))
        Text(url, color = Color(0xFF9CCBFF), fontSize = 12.sp, modifier = Modifier.padding(top = 5.dp))
    }
    Spacer(Modifier.height(5.dp))
}

@Composable
private fun ModeCard(title: String, summary: String, isSelected: Boolean, accent: Brush, modifier: Modifier = Modifier, enabled: Boolean = true, onClick: () -> Unit) {
    Box(
        modifier.aspectRatio(1f)
            .then(if (isSelected) Modifier.background(accent) else Modifier.background(Color.Transparent))
            .border(if (isSelected) 2.dp else 1.dp, if (isSelected) Color.White else Color.White.copy(alpha = 0.32f))
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 7.dp, vertical = 8.dp)
    ) {
        Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
            Text(
                title,
                color = if (enabled) Color.White else Color.Gray,
                fontSize = 14.sp,
                lineHeight = 16.sp,
                fontWeight = FontWeight.Medium,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                maxLines = 2
            )
            Text(
                summary,
                color = if (isSelected) Color.White.copy(alpha = 0.88f) else Color.LightGray,
                fontSize = 9.sp,
                lineHeight = 11.sp,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                maxLines = 3,
                modifier = Modifier.padding(top = 5.dp)
            )
        }
        if (isSelected) Text("✓", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold, modifier = Modifier.align(Alignment.TopEnd))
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

/** Square color swatches with a white outline and checkmark for the selected option. */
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

/** Displays a label, a percentage value, and a slider with a square thumb. */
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

/** Thin track with a square thumb. [onChange] reports the value and whether the gesture ended. */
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
private fun WeatherWidgetStyleChoice(title: String, value: String, selectedValue: String, accent: Brush, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().background(surfaceColor())
            .border(1.dp, Color.White.copy(alpha = 0.10f))
            .clickable(onClick = onClick).padding(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            Modifier.size(22.dp)
                .then(if (selectedValue == value) Modifier.background(accent) else Modifier)
                .border(2.dp, if (selectedValue == value) Color.White else Color.Gray),
            contentAlignment = Alignment.Center
        ) {
            if (selectedValue == value) Text("✓", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold)
        }
        Spacer(Modifier.width(14.dp))
        Text(title, color = Color.White, fontSize = 16.sp)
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

/** Angular toggle row with an outlined track and a square thumb. */
@Composable
private fun SettingsToggle(title: String, summary: String, checked: Boolean, accent: Brush, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().background(surfaceColor()).border(1.dp, Color.White.copy(alpha = 0.10f)).clickable { onChange(!checked) }.padding(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, color = Color.White, fontSize = 16.sp)
            if (summary.isNotBlank()) {
                Text(summary, color = Color.LightGray, fontSize = 12.sp, modifier = Modifier.padding(top = 2.dp))
            }
        }
        Spacer(Modifier.width(12.dp))
        Text(if (checked) androidx.compose.ui.res.stringResource(R.string.on) else androidx.compose.ui.res.stringResource(R.string.off), color = if (checked) Color.White else Color.Gray, fontSize = 13.sp)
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
private fun SquareSettingChoice(
    title: String,
    isSelected: Boolean,
    accent: Brush,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Box(
        modifier.aspectRatio(1f)
            .then(if (isSelected) Modifier.background(accent) else Modifier.background(Color.Transparent))
            .border(if (isSelected) 2.dp else 1.dp, if (isSelected) Color.White else Color.White.copy(alpha = 0.32f))
            .clickable(onClick = onClick)
            .padding(8.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            title,
            color = Color.White,
            fontSize = 12.sp,
            lineHeight = 14.sp,
            fontWeight = FontWeight.Medium,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
            maxLines = 3
        )
        if (isSelected) Text("✓", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold, modifier = Modifier.align(Alignment.TopEnd))
    }
}

@Composable
private fun MusicWidgetChoice(title: String, enabled: Boolean, accent: Brush, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth()
            .height(68.dp)
            .then(if (enabled) Modifier.background(accent) else Modifier.background(Color.Transparent))
            .border(if (enabled) 2.dp else 1.dp, if (enabled) Color.White else Color.White.copy(alpha = 0.32f))
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Medium, maxLines = 1)
            Text(
                if (enabled) androidx.compose.ui.res.stringResource(R.string.on) else androidx.compose.ui.res.stringResource(R.string.off),
                color = if (enabled) Color.White else Color.LightGray,
                fontSize = 12.sp,
                modifier = Modifier.padding(top = 3.dp)
            )
        }
        Text(if (enabled) "✓" else "+", color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Light)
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
            if (summary.isNotBlank()) {
                Text(summary, color = Color.LightGray, fontSize = 12.sp, modifier = Modifier.padding(top = 2.dp))
            }
        }
        if (badge != null) {
            Spacer(Modifier.width(8.dp))
            Text(badge, color = badgeColor, fontSize = 13.sp, fontWeight = FontWeight.Medium)
        }
        Spacer(Modifier.width(8.dp))
        Text("›", color = Color.Gray, fontSize = 26.sp)
    }
}
