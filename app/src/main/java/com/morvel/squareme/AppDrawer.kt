package com.morvel.squareme

import android.content.Intent
import android.net.Uri
import android.os.SystemClock
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectDragGestures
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
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.SolidColor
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
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.toArgb
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.LinearEasing
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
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
import kotlin.math.abs


/** Drawer controls use a subtle tint of the active tile palette instead of fixed gray surfaces. */
private fun drawerSurfaceColor(accent: Color, base: Color = Color(0xFF17141A), amount: Float = 0.22f): Color {
    val t = amount.coerceIn(0f, 1f)
    return Color(
        red = base.red + (accent.red - base.red) * t,
        green = base.green + (accent.green - base.green) * t,
        blue = base.blue + (accent.blue - base.blue) * t,
        alpha = 1f
    )
}

@Composable
internal fun AppDrawerScreen(
    apps: List<LaunchableApp>, tileBackground: TileBackgroundOption, showSettings: Boolean,
    weatherLocation: String, weatherTemperature: String, weatherBackgroundMode: String, weatherWidgetStyle: String = "classic",
    clockWidgetEnabled: Boolean, musicWidgetEnabled: Boolean,
    onWeatherLocationSelected: (WeatherPlace) -> Unit,
    onWeatherBackgroundChanged: (String) -> Unit, onWeatherWidgetStyleChanged: (String) -> Unit,
    onClockWidgetChanged: (Boolean) -> Unit, onMusicWidgetChanged: (Boolean) -> Unit,
    onOpenSettings: () -> Unit, onBackFromSettings: () -> Unit,
    openWallpaperPickerRequest: Int = 0,
    onWallpaperPickerRequestConsumed: () -> Unit = {},
    onTileBackgroundChanged: (TileBackgroundOption) -> Unit,
    onLaunch: (LaunchableApp) -> Unit, onAdd: (LaunchableApp) -> Unit
) {
    val context = LocalContext.current
    val prefs = remember(context) { context.getSharedPreferences("launcher", 0) }
    val themeAccent = tileBackground.colors.first()
    val iconTint = tileIconTint(tileBackground)
    val drawerSurface = remember(themeAccent) { drawerSurfaceColor(themeAccent, amount = 0.24f) }
    val drawerSurfaceRaised = remember(themeAccent) { drawerSurfaceColor(themeAccent, base = Color(0xFF211B24), amount = 0.30f) }
    val drawerBorder = themeAccent.copy(alpha = 0.55f)
    val customizationVersion by AppCustomizationSignal.version.collectAsState()
    val hiddenApps = remember(prefs, customizationVersion) { readHiddenApps(prefs) }
    val searchFocusRequester = remember { FocusRequester() }
    val keyboardController = LocalSoftwareKeyboardController.current
    val focusManager = LocalFocusManager.current
    val clearSearchFocus: () -> Unit = {
        keyboardController?.hide()
        focusManager.clearFocus(force = true)
    }
    var query by remember { mutableStateOf("") }
    var selectedPackage by remember { mutableStateOf<String?>(null) }
    var showAlphabetPicker by remember { mutableStateOf(false) }
    var alphabetPickerClosing by remember { mutableStateOf(false) }
    var pendingPickerLetter by remember { mutableStateOf<String?>(null) }
    var renameTarget by remember { mutableStateOf<LaunchableApp?>(null) }
    var renameDraft by remember { mutableStateOf("") }
    val visibleApps = remember(apps, hiddenApps) { apps.filter { it.packageName !in hiddenApps } }
    val filtered = remember(visibleApps, query) {
        val needle = query.trim().lowercase(appLocale)
        if (needle.isEmpty()) visibleApps else visibleApps.filter { it.label.lowercase(appLocale).contains(needle) }
    }
    val alphabet = remember(context.resources.configuration.locales[0]) {
        when (context.resources.configuration.locales[0].language) {
            "tr" -> listOf("#", "A", "B", "C", "Ç", "D", "E", "F", "G", "Ğ", "H", "I", "İ", "J", "K", "L", "M", "N", "O", "Ö", "P", "Q", "R", "S", "Ş", "T", "U", "Ü", "V", "W", "X", "Y", "Z")
            "ru" -> listOf("#") + "АБВГДЕЁЖЗИЙКЛМНОПРСТУФХЦЧШЩЪЫЬЭЮЯ".map(Char::toString)
            "ar" -> listOf("#") + "ابتثجحخدذرزسشصضطظعغفقكلمنهوي".map(Char::toString)
            else -> listOf("#") + ('A'..'Z').map(Char::toString)
        }
    }
    val rows = remember(filtered) {
        val grouped = filtered.groupBy { app -> app.label.firstOrNull()?.uppercase(appLocale)?.take(1)?.takeIf { it in alphabet } ?: "#" }
        buildList<DrawerListRow> {
            alphabet.forEach { letter ->
                val entries = grouped[letter].orEmpty().sortedWith(compareBy(localeStringComparator) { it.label })
                if (entries.isNotEmpty()) {
                    add(DrawerListRow.Header(letter))
                    entries.forEach { add(DrawerListRow.Entry(it)) }
                }
            }
        }
    }
    val listState = rememberLazyListState()
    LaunchedEffect(listState.isScrollInProgress) {
        if (listState.isScrollInProgress) clearSearchFocus()
    }
    val scope = rememberCoroutineScope()
    val headerIndices = remember(rows) { rows.mapIndexedNotNull { index, row -> (row as? DrawerListRow.Header)?.letter?.let { it to index } }.toMap() }
    var activeLetter by remember { mutableStateOf<String?>(null) }
    val jumpToLetter: (String) -> Unit = { letter ->
        activeLetter = letter
        val later = alphabet.dropWhile { it != letter }.drop(1).firstNotNullOfOrNull { headerIndices[it] }
        val target = headerIndices[letter] ?: later ?: headerIndices.values.maxOrNull()
        if (target != null) scope.launch { listState.scrollToItem(target) }
    }
    val closeAlphabetPicker: (String?) -> Unit = { letter ->
        if (showAlphabetPicker && !alphabetPickerClosing) {
            pendingPickerLetter = letter
            alphabetPickerClosing = true
            scope.launch {
                // 4 columns; stagger the tiles in reading order, then finish their 3D turn.
                val tileCount = alphabet.size
                val staggerMs = ((tileCount - 1).coerceAtLeast(0) * 8L)
                delay(staggerMs + 190L)
                showAlphabetPicker = false
                alphabetPickerClosing = false
                pendingPickerLetter?.let(jumpToLetter)
                pendingPickerLetter = null
            }
        }
    }
    if (showSettings) {
        MetroSettingsScreen(
            apps = apps,
            onBack = onBackFromSettings,
            onBackgroundSelected = onTileBackgroundChanged,
            weatherLocation = weatherLocation,
            weatherTemperature = weatherTemperature,
            weatherBackgroundMode = weatherBackgroundMode,
            weatherWidgetStyle = weatherWidgetStyle,
            onWeatherWidgetStyleChanged = onWeatherWidgetStyleChanged,
            clockWidgetEnabled = clockWidgetEnabled,
            musicWidgetEnabled = musicWidgetEnabled,
            onWeatherLocationSelected = onWeatherLocationSelected,
            onWeatherBackgroundChanged = onWeatherBackgroundChanged,
            onClockWidgetChanged = onClockWidgetChanged,
            onMusicWidgetChanged = onMusicWidgetChanged,
            openWallpaperPickerRequest = openWallpaperPickerRequest,
            onWallpaperPickerRequestConsumed = onWallpaperPickerRequestConsumed
        )
    } else Column(
        Modifier.fillMaxSize()
            .pointerInput(Unit) {
                detectHorizontalDragGestures(
                    onHorizontalDrag = { _, _ -> clearSearchFocus() }
                )
            }
            .background(Color.Black.copy(alpha = 0.30f))
            .modernOverlay()
            .padding(start = 20.dp, end = 16.dp, top = 28.dp)
    ) {
        Text(androidx.compose.ui.res.stringResource(R.string.drawer_title), color = launcherForegroundColor(), fontSize = 40.sp, fontWeight = FontWeight.Light)
        Spacer(Modifier.height(16.dp))
        Row(Modifier.fillMaxWidth().padding(top = 2.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f).height(48.dp)
                .clip(RoundedCornerShape(6.dp))
                .background(themeAccent.copy(alpha = 0.20f))
                .border(1.dp, themeAccent.copy(alpha = 0.38f), RoundedCornerShape(6.dp))
                .clickable { searchFocusRequester.requestFocus(); keyboardController?.show() }
                .padding(horizontal = 10.dp), contentAlignment = Alignment.CenterStart) {
                if (query.isEmpty()) Text(androidx.compose.ui.res.stringResource(R.string.app_search_hint), color = launcherForegroundColor().copy(alpha = 0.72f), fontSize = 17.sp)
                BasicTextField(
                    value = query,
                    onValueChange = { query = it },
                    textStyle = androidx.compose.ui.text.TextStyle(color = launcherForegroundColor(), fontSize = 17.sp),
                    cursorBrush = SolidColor(launcherForegroundColor()),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().focusRequester(searchFocusRequester)
                )
            }
            Box(Modifier.size(48.dp).background(tileBackground.brush).border(1.dp, launcherForegroundColor().copy(alpha = 0.35f), RoundedCornerShape(0.dp)).clickable { clearSearchFocus(); onOpenSettings() }, contentAlignment = Alignment.Center) {
                Text("⚙", color = iconTint, fontSize = 23.sp)
            }
        }
        Text(androidx.compose.ui.res.stringResource(R.string.drawer_instruction), color = launcherForegroundColor().copy(alpha = 0.72f), fontSize = 13.sp, modifier = Modifier.padding(start = 8.dp, top = 8.dp))
        Spacer(Modifier.height(12.dp))
        Row(Modifier.weight(1f).fillMaxWidth()) {
            LazyColumn(state = listState, contentPadding = PaddingValues(bottom = 24.dp), modifier = Modifier.weight(1f)) {
                items(rows, key = { it.key }) { row ->
                    when (row) {
                        is DrawerListRow.Header -> Row(
                            Modifier.fillMaxWidth().padding(top = 12.dp, bottom = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                Modifier.size(40.dp)
                                    .border(1.5.dp, themeAccent, RoundedCornerShape(2.dp))
                                    .clickable { clearSearchFocus(); showAlphabetPicker = true },
                                contentAlignment = Alignment.Center
                            ) {
                                Text(row.letter, color = launcherForegroundColor(), fontSize = 28.sp, fontWeight = FontWeight.Light, lineHeight = 30.sp)
                            }
                            Spacer(Modifier.width(10.dp))
                            Box(Modifier.weight(1f).height(1.dp).background(tileBackground.colors.first().copy(alpha = 0.55f)))
                        }
                        is DrawerListRow.Entry -> {
                            val app = row.app
                            Box {
                                Row(Modifier.fillMaxWidth().height(58.dp).pointerInput(app.packageName) {
                                    awaitEachGesture {
                                        clearSearchFocus()
                                        val down = awaitFirstDown(requireUnconsumed = false)
                                        val completed = withTimeoutOrNull(500L) {
                                            while (true) {
                                                val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: return@withTimeoutOrNull false
                                                if (!change.pressed) return@withTimeoutOrNull true
                                                if ((change.position - down.position).getDistance() > viewConfiguration.touchSlop) return@withTimeoutOrNull false
                                            }
                                            false
                                        }
                                        when (completed) {
                                            true -> {
                                                keyboardController?.hide()
                                                focusManager.clearFocus(force = true)
                                                onLaunch(app)
                                            }
                                            null -> selectedPackage = app.packageName
                                            false -> Unit
                                        }
                                    }
                                }.padding(horizontal = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                                    val bitmap = remember(app.packageName, app.icon) { app.icon.toBitmap(48, 48).asImageBitmap() }
                                    Box(Modifier.size(40.dp).clip(RoundedCornerShape(4.dp)).background(tileBackground.brush), contentAlignment = Alignment.Center) {
                                        androidx.compose.foundation.Image(
                                            bitmap,
                                            contentDescription = app.label,
                                            modifier = Modifier.size(28.dp),
                                            contentScale = androidx.compose.ui.layout.ContentScale.Fit,
                                            colorFilter = if (app.isLawnicon) androidx.compose.ui.graphics.ColorFilter.tint(iconTint) else null
                                        )
                                    }
                                    Spacer(Modifier.width(14.dp))
                                    Text(app.label, color = launcherForegroundColor(), fontSize = 18.sp)
                                }
                                DropdownMenu(expanded = selectedPackage == app.packageName, onDismissRequest = { selectedPackage = null }) {
                                    DropdownMenuItem(text = { Text(androidx.compose.ui.res.stringResource(R.string.add_tile_1x1)) }, onClick = { onAdd(app); selectedPackage = null })
                                    DropdownMenuItem(text = { Text(androidx.compose.ui.res.stringResource(R.string.rename)) }, onClick = {
                                        renameTarget = app
                                        renameDraft = app.label
                                        selectedPackage = null
                                    })
                                    DropdownMenuItem(text = { Text(androidx.compose.ui.res.stringResource(R.string.hide_app)) }, onClick = {
                                        setAppHidden(prefs, app.packageName, true)
                                        Toast.makeText(context, context.getString(R.string.app_hidden_toast, app.label), Toast.LENGTH_SHORT).show()
                                        selectedPackage = null
                                    })
                                    DropdownMenuItem(text = { Text(androidx.compose.ui.res.stringResource(R.string.app_info)) }, onClick = {
                                        context.launchSafely(Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${app.packageName}")), R.string.app_info_failed)
                                        selectedPackage = null
                                    })
                                    DropdownMenuItem(text = { Text(androidx.compose.ui.res.stringResource(R.string.uninstall_app)) }, onClick = {
                                        context.launchSafely(Intent(Intent.ACTION_DELETE, Uri.parse("package:${app.packageName}")), R.string.uninstall_screen_failed)
                                        selectedPackage = null
                                    })
                                }
                            }
                        }
                    }
                }
            }
            BoxWithConstraints(
                Modifier.width(30.dp).fillMaxHeight().pointerInput(alphabet, headerIndices) {
                    fun letterAt(y: Float): String {
                        val index = (y / size.height.coerceAtLeast(1) * alphabet.size).toInt().coerceIn(0, alphabet.lastIndex)
                        return alphabet[index]
                    }
                    detectDragGestures(
                        onDragStart = { clearSearchFocus(); jumpToLetter(letterAt(it.y)) },
                        onDrag = { change, _ -> change.consume(); jumpToLetter(letterAt(change.position.y)) }
                    )
                },
                contentAlignment = Alignment.Center
            ) {
                val letterHeight = maxHeight / alphabet.size
                Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.SpaceEvenly) {
                    alphabet.forEach { letter ->
                        val selected = activeLetter == letter
                        val scale by animateFloatAsState(if (selected) 1.35f else 1f, spring(dampingRatio = 0.55f, stiffness = 500f), label = "alphabet-letter")
                        Box(Modifier.height(letterHeight).fillMaxWidth(), contentAlignment = Alignment.Center) {
                            if (selected) {
                                Text(letter, color = launcherForegroundColor(), fontSize = (letterHeight.value * 0.70f).coerceIn(14f, 22f).sp, fontWeight = FontWeight.Medium,
                                    modifier = Modifier.graphicsLayer { scaleX = scale; scaleY = scale })
                            } else {
                                Box(Modifier.width(9.dp).height(3.dp).background(themeAccent.copy(alpha = if (headerIndices.containsKey(letter)) 0.90f else 0.28f), RoundedCornerShape(2.dp)))
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAlphabetPicker) {
        Dialog(
            onDismissRequest = { closeAlphabetPicker(null) },
            properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)
        ) {
            Box(
                Modifier.fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.58f))
                    .clickable { closeAlphabetPicker(null) },
                contentAlignment = Alignment.BottomEnd
            ) {
                BoxWithConstraints(
                    Modifier.padding(end = 12.dp, bottom = 28.dp)
                ) {
                    val columns = 4
                    val rowCount = (alphabet.size + columns - 1) / columns
                    val gap = 8.dp
                    val maxCellSize = 42.dp
                    val availableCellHeight = (maxHeight * 0.70f - gap * (rowCount - 1)) / rowCount
                    val cellSize = if (availableCellHeight < maxCellSize) availableCellHeight else maxCellSize

                    Column(
                        verticalArrangement = Arrangement.spacedBy(gap)
                    ) {
                        alphabet.chunked(columns).forEachIndexed { rowIndex, letters ->
                            Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
                                letters.forEach { letter ->
                                    val available = headerIndices.containsKey(letter)
                                    val tileIndex = alphabet.indexOf(letter)
                                    val tileProgress = remember(letter) { Animatable(-1f) }
                                    LaunchedEffect(alphabetPickerClosing) {
                                        if (alphabetPickerClosing) {
                                            delay(tileIndex * 8L)
                                            tileProgress.animateTo(
                                                1f,
                                                tween(180, easing = FastOutLinearInEasing)
                                            )
                                        } else {
                                            delay(tileIndex * 8L)
                                            tileProgress.animateTo(
                                                0f,
                                                tween(260, easing = LinearOutSlowInEasing)
                                            )
                                        }
                                    }
                                    Box(
                                        Modifier.size(cellSize)
                                            .graphicsLayer {
                                                cameraDistance = 12f * density
                                                transformOrigin = TransformOrigin(0.5f, 0.5f)
                                                rotationY = tileProgress.value * 80f
                                                alpha = 1f - kotlin.math.abs(tileProgress.value)
                                            }
                                            .border(
                                                1.5.dp,
                                                themeAccent.copy(alpha = if (available) 1f else 0.28f),
                                                RoundedCornerShape(2.dp)
                                            )
                                            .clickable {
                                                clearSearchFocus()
                                                closeAlphabetPicker(letter)
                                            },
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            letter,
                                            color = launcherForegroundColor().copy(alpha = if (available) 1f else 0.28f),
                                            fontSize = (cellSize.value * 0.70f).coerceIn(14f, 22f).sp,
                                            fontWeight = FontWeight.Light,
                                            textAlign = androidx.compose.ui.text.style.TextAlign.Center
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
    renameTarget?.let { target ->
        Dialog(
            onDismissRequest = { renameTarget = null },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Column(
                Modifier.fillMaxWidth(0.90f)
                    .background(drawerSurfaceRaised, RectangleShape)
                    .border(1.dp, drawerBorder.copy(alpha = 0.55f), RectangleShape)
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(androidx.compose.ui.res.stringResource(R.string.rename_title), color = launcherForegroundColor(), fontSize = 26.sp, fontWeight = FontWeight.Light)
                Text(androidx.compose.ui.res.stringResource(R.string.original_name, target.originalLabel), color = launcherForegroundColor().copy(alpha = 0.72f), fontSize = 12.sp)
                Box(
                    Modifier.fillMaxWidth().height(46.dp)
                        .background(drawerSurface, RectangleShape)
                        .border(1.dp, drawerBorder.copy(alpha = 0.32f), RectangleShape)
                        .padding(horizontal = 12.dp),
                    contentAlignment = Alignment.CenterStart
                ) {
                    if (renameDraft.isEmpty()) Text(target.originalLabel, color = Color.Gray, fontSize = 16.sp)
                    BasicTextField(
                        value = renameDraft,
                        onValueChange = { renameDraft = it },
                        singleLine = true,
                        cursorBrush = SolidColor(launcherForegroundColor()),
                        textStyle = androidx.compose.ui.text.TextStyle(color = launcherForegroundColor(), fontSize = 16.sp),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                Spacer(Modifier.height(4.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    if (target.label != target.originalLabel) {
                        Box(
                            Modifier.background(drawerSurface, RectangleShape)
                                .border(1.dp, drawerBorder.copy(alpha = 0.32f), RectangleShape)
                                .clickable {
                                    saveCustomLabel(prefs, target.packageName, "")
                                    renameTarget = null
                                }
                                .padding(horizontal = 14.dp, vertical = 10.dp)
                        ) {
                            Text(androidx.compose.ui.res.stringResource(R.string.reset), color = launcherForegroundColor().copy(alpha = 0.72f), fontSize = 14.sp, fontWeight = FontWeight.Light)
                        }
                        Spacer(Modifier.width(8.dp))
                    }
                    Box(
                        Modifier.background(drawerSurface, RectangleShape)
                            .border(1.dp, drawerBorder.copy(alpha = 0.32f), RectangleShape)
                            .clickable { renameTarget = null }
                            .padding(horizontal = 16.dp, vertical = 10.dp)
                    ) {
                        Text(androidx.compose.ui.res.stringResource(R.string.cancel), color = launcherForegroundColor(), fontSize = 14.sp, fontWeight = FontWeight.Light)
                    }
                    Spacer(Modifier.width(8.dp))
                    Box(
                        Modifier.background(tileBackground.brush)
                            .border(1.dp, launcherForegroundColor().copy(alpha = 0.45f), RectangleShape)
                            .clickable {
                                val next = renameDraft.trim()
                                saveCustomLabel(prefs, target.packageName, if (next == target.originalLabel) "" else next)
                                renameTarget = null
                            }
                            .padding(horizontal = 18.dp, vertical = 10.dp)
                    ) {
                        Text(androidx.compose.ui.res.stringResource(R.string.save), color = launcherForegroundColor(), fontSize = 14.sp, fontWeight = FontWeight.Medium)
                    }
                }
            }
        }
    }
}

internal sealed interface DrawerListRow {
    val key: String
    data class Header(val letter: String) : DrawerListRow { override val key = "header:$letter" }
    data class Entry(val app: LaunchableApp) : DrawerListRow { override val key = "app:${app.packageName}" }
}
