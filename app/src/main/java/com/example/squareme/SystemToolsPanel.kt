package com.example.squareme

import android.app.SearchManager
import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.graphics.drawable.toBitmap
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder
import java.util.Locale

internal const val MAX_SYSTEM_TOOLS = 4
private const val SYSTEM_TOOLS_PREF_KEY = "system_tools_packages"
private const val FLASHLIGHT_ENABLED_KEY = "system_tools_flashlight_enabled"
private const val SEARCH_PROVIDER_PREF_KEY = "swipe_up_search_provider"
private const val ENABLED_SEARCH_PROVIDERS_KEY = "enabled_search_providers"
private const val CUSTOM_SEARCH_ENGINES_KEY = "custom_search_engines"

internal fun isFlashlightShortcutEnabled(prefs: SharedPreferences): Boolean =
    prefs.getBoolean(FLASHLIGHT_ENABLED_KEY, true)

internal fun setFlashlightShortcutEnabled(prefs: SharedPreferences, enabled: Boolean) {
    prefs.edit().putBoolean(FLASHLIGHT_ENABLED_KEY, enabled).apply()
    SystemToolsSignal.request()
}

internal object FlashlightController {
    private val mutableIsOn = MutableStateFlow(false)
    val isOn: StateFlow<Boolean> = mutableIsOn
    @Volatile private var callbackRegistered = false
    @Volatile private var torchCameraId: String? = null

    fun ensureCallback(context: Context) {
        if (callbackRegistered) return
        val manager = context.applicationContext.getSystemService(CameraManager::class.java) ?: return
        torchCameraId = findTorchCameraId(manager)
        runCatching {
            manager.registerTorchCallback(object : CameraManager.TorchCallback() {
                override fun onTorchModeChanged(cameraId: String, enabled: Boolean) {
                    if (cameraId == torchCameraId || torchCameraId == null) {
                        torchCameraId = cameraId
                        mutableIsOn.value = enabled
                    }
                }
            }, null)
            callbackRegistered = true
        }
    }

    private fun findTorchCameraId(manager: CameraManager): String? = runCatching {
        manager.cameraIdList.firstOrNull { id ->
            val chars = manager.getCameraCharacteristics(id)
            val hasFlash = chars.get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
            val isBack = chars.get(CameraCharacteristics.LENS_FACING) == CameraCharacteristics.LENS_FACING_BACK
            hasFlash && isBack
        } ?: manager.cameraIdList.firstOrNull { id ->
            manager.getCameraCharacteristics(id).get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
        }
    }.getOrNull()

    fun toggle(context: Context) {
        val manager = context.applicationContext.getSystemService(CameraManager::class.java)
        if (manager == null) {
            Toast.makeText(context, "Flashlight not found", Toast.LENGTH_SHORT).show()
            return
        }
        ensureCallback(context)
        val cameraId = torchCameraId ?: findTorchCameraId(manager).also { torchCameraId = it }
        if (cameraId == null) {
            Toast.makeText(context, "This device does not have a flashlight", Toast.LENGTH_SHORT).show()
            return
        }
        val target = !mutableIsOn.value
        runCatching {
            manager.setTorchMode(cameraId, target)
            mutableIsOn.value = target
        }.onFailure {
            Toast.makeText(context, "The flashlight is unavailable right now", Toast.LENGTH_SHORT).show()
        }
    }
}

internal object SearchConfigSignal {
    private val mutableVersion = MutableStateFlow(0)
    val version: StateFlow<Int> = mutableVersion
    fun request() { mutableVersion.value += 1 }
}

internal data class CustomSearchEngine(
    val id: String,
    val name: String,
    val urlTemplate: String,
    val enabled: Boolean = true
)

internal data class SearchBarOption(
    val key: String,
    val title: String,
    val shortLabel: String,
    val placeholder: String,
    val customEngine: CustomSearchEngine? = null
)

internal enum class SearchProvider(
    val key: String,
    val title: String,
    val shortLabel: String,
    val summary: String,
    val placeholder: String
) {
    System("system", "System Search", "System", "Android's default web search (always available)", "Search the web"),
    Google("google", "Google", "Google", "Search with the Google app or a browser", "Search Google"),
    Gemini("gemini", "Gemini", "Gemini", "Start a Gemini chat (shares or copies your text)", "Ask Gemini"),
    ChatGpt("chatgpt", "ChatGPT", "ChatGPT", "Start a new ChatGPT conversation", "Ask ChatGPT"),
    Claude("claude", "Claude", "Claude", "Start a new Claude conversation (shares or copies your text)", "Ask Claude"),
    DuckDuckGo("duckduckgo", "DuckDuckGo", "DuckDuckGo", "Search the web with DuckDuckGo", "Search DuckDuckGo"),
    Yandex("yandex", "Yandex", "Yandex", "Search the web with Yandex", "Search Yandex");

    companion object {
        val optionalProviders: List<SearchProvider> = listOf(Google, Gemini, ChatGpt, Claude, DuckDuckGo, Yandex)
        fun fromKey(key: String?): SearchProvider = entries.firstOrNull { it.key == key } ?: System
    }
}

internal fun readEnabledBuiltInProviders(prefs: SharedPreferences): Set<SearchProvider> {
    val saved = prefs.getString(ENABLED_SEARCH_PROVIDERS_KEY, "").orEmpty()
        .split(',')
        .mapNotNull { key -> SearchProvider.entries.firstOrNull { it.key == key.trim() } }
        .toSet()
    return saved + SearchProvider.System
}

internal fun setBuiltInProviderEnabled(prefs: SharedPreferences, provider: SearchProvider, enabled: Boolean) {
    if (provider == SearchProvider.System) return
    val current = readEnabledBuiltInProviders(prefs).toMutableSet()
    if (enabled) current.add(provider) else current.remove(provider)
    val edit = prefs.edit()
        .putString(
            ENABLED_SEARCH_PROVIDERS_KEY,
            current.filter { it != SearchProvider.System }.joinToString(",") { it.key }
        )
    if (!enabled && prefs.getString(SEARCH_PROVIDER_PREF_KEY, SearchProvider.System.key) == provider.key) {
        edit.putString(SEARCH_PROVIDER_PREF_KEY, SearchProvider.System.key)
    }
    edit.apply()
    SearchConfigSignal.request()
}

internal fun readCustomSearchEngines(prefs: SharedPreferences): List<CustomSearchEngine> {
    val raw = prefs.getString(CUSTOM_SEARCH_ENGINES_KEY, null).orEmpty()
    if (raw.isBlank()) return emptyList()
    return runCatching {
        val array = JSONArray(raw)
        buildList {
            for (i in 0 until array.length()) {
                val obj = array.optJSONObject(i) ?: continue
                val id = obj.optString("id").trim()
                val name = obj.optString("name").trim()
                val url = obj.optString("url").trim()
                if (id.isNotBlank() && name.isNotBlank() && url.isNotBlank()) {
                    add(CustomSearchEngine(id, name, url, obj.optBoolean("enabled", true)))
                }
            }
        }
    }.getOrDefault(emptyList())
}

internal fun saveCustomSearchEngines(prefs: SharedPreferences, engines: List<CustomSearchEngine>) {
    val array = JSONArray()
    engines.forEach { engine ->
        array.put(
            JSONObject()
                .put("id", engine.id)
                .put("name", engine.name)
                .put("url", engine.urlTemplate)
                .put("enabled", engine.enabled)
        )
    }
    val edit = prefs.edit().putString(CUSTOM_SEARCH_ENGINES_KEY, array.toString())
    val activeKey = prefs.getString(SEARCH_PROVIDER_PREF_KEY, SearchProvider.System.key).orEmpty()
    if (activeKey.startsWith("custom:")) {
        val activeId = activeKey.removePrefix("custom:")
        if (engines.none { it.id == activeId && it.enabled }) {
            edit.putString(SEARCH_PROVIDER_PREF_KEY, SearchProvider.System.key)
        }
    }
    edit.apply()
    SearchConfigSignal.request()
}

internal fun normalizeSearchUrlTemplate(rawUrl: String): String? {
    val trimmed = rawUrl.trim()
    if (trimmed.isEmpty()) return null
    val withScheme = if (trimmed.startsWith("http://", ignoreCase = true) || trimmed.startsWith("https://", ignoreCase = true)) {
        trimmed
    } else {
        "https://$trimmed"
    }
    val parsed = runCatching { Uri.parse(withScheme) }.getOrNull() ?: return null
    if (parsed.host.isNullOrBlank()) return null
    return withScheme
}

internal fun buildActiveSearchOptions(prefs: SharedPreferences): List<SearchBarOption> {
    val enabledBuiltIns = readEnabledBuiltInProviders(prefs)
    val builtInOptions = SearchProvider.entries
        .filter { it in enabledBuiltIns }
        .map { SearchBarOption(it.key, it.title, it.shortLabel, it.placeholder) }
    val customOptions = readCustomSearchEngines(prefs)
        .filter { it.enabled }
        .map { engine ->
            SearchBarOption(
                key = "custom:${engine.id}",
                title = engine.name,
                shortLabel = engine.name,
                placeholder = "Search ${engine.name}",
                customEngine = engine
            )
        }
    return builtInOptions + customOptions
}

internal fun readActiveSearchKey(prefs: SharedPreferences, options: List<SearchBarOption>): String {
    val saved = prefs.getString(SEARCH_PROVIDER_PREF_KEY, SearchProvider.System.key)
    return if (options.any { it.key == saved }) saved!! else SearchProvider.System.key
}

internal fun saveActiveSearchKey(prefs: SharedPreferences, key: String) {
    prefs.edit().putString(SEARCH_PROVIDER_PREF_KEY, key).apply()
}

private fun buildCustomSearchUrl(template: String, encodedQuery: String): String =
    if (template.contains("%s")) template.replace("%s", encodedQuery) else "$template$encodedQuery"

private fun launchSearchOption(context: Context, option: SearchBarOption, rawQuery: String): Boolean {
    val text = rawQuery.trim()
    val encoded = URLEncoder.encode(text, "UTF-8")
    fun openUrl(url: String): Boolean = try {
        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
        true
    } catch (_: ActivityNotFoundException) {
        Toast.makeText(context, "No app found to open this link", Toast.LENGTH_SHORT).show()
        false
    }

    val custom = option.customEngine
    if (custom != null) {
        if (text.isEmpty()) return false
        return openUrl(buildCustomSearchUrl(custom.urlTemplate, encoded))
    }

    return when (SearchProvider.fromKey(option.key)) {
        SearchProvider.System -> {
            if (text.isEmpty()) return false
            try {
                context.startActivity(Intent(Intent.ACTION_WEB_SEARCH).putExtra(SearchManager.QUERY, text))
                true
            } catch (_: ActivityNotFoundException) {
                openUrl("https://www.google.com/search?q=$encoded")
            }
        }
        SearchProvider.Google -> {
            if (text.isEmpty()) {
                val launch = context.packageManager.getLaunchIntentForPackage("com.google.android.googlequicksearchbox")
                if (launch != null) {
                    context.launchSafely(launch, "Unable to open Google")
                    true
                } else openUrl("https://www.google.com")
            } else {
                try {
                    context.startActivity(
                        Intent(Intent.ACTION_WEB_SEARCH)
                            .setPackage("com.google.android.googlequicksearchbox")
                            .putExtra(SearchManager.QUERY, text)
                    )
                    true
                } catch (_: ActivityNotFoundException) {
                    openUrl("https://www.google.com/search?q=$encoded")
                }
            }
        }
        SearchProvider.Gemini -> {
            if (text.isEmpty()) {
                val launch = context.packageManager.getLaunchIntentForPackage("com.google.android.apps.bard")
                if (launch != null) {
                    context.launchSafely(launch, "Unable to open Gemini")
                    true
                } else openUrl("https://gemini.google.com/app")
            } else {
                try {
                    context.startActivity(
                        Intent(Intent.ACTION_SEND)
                            .setType("text/plain")
                            .setPackage("com.google.android.apps.bard")
                            .putExtra(Intent.EXTRA_TEXT, text)
                    )
                    true
                } catch (_: ActivityNotFoundException) {
                    val clipboard = context.getSystemService(ClipboardManager::class.java)
                    clipboard?.setPrimaryClip(ClipData.newPlainText("Gemini", text))
                    Toast.makeText(context, "Prompt copied to the clipboard", Toast.LENGTH_SHORT).show()
                    openUrl("https://gemini.google.com/app")
                }
            }
        }
        SearchProvider.ChatGpt -> {
            val url = if (text.isEmpty()) "https://chatgpt.com/" else "https://chatgpt.com/?q=$encoded"
            openUrl(url)
        }
        SearchProvider.Claude -> {
            if (text.isEmpty()) {
                val launch = context.packageManager.getLaunchIntentForPackage("com.anthropic.claude")
                if (launch != null) {
                    context.launchSafely(launch, "Unable to open Claude")
                    true
                } else openUrl("https://claude.ai/new")
            } else {
                try {
                    context.startActivity(
                        Intent(Intent.ACTION_SEND)
                            .setType("text/plain")
                            .setPackage("com.anthropic.claude")
                            .putExtra(Intent.EXTRA_TEXT, text)
                    )
                    true
                } catch (_: ActivityNotFoundException) {
                    val clipboard = context.getSystemService(ClipboardManager::class.java)
                    clipboard?.setPrimaryClip(ClipData.newPlainText("Claude", text))
                    Toast.makeText(context, "Prompt copied to the clipboard", Toast.LENGTH_SHORT).show()
                    openUrl("https://claude.ai/new")
                }
            }
        }
        SearchProvider.DuckDuckGo -> {
            if (text.isEmpty()) return false
            openUrl("https://duckduckgo.com/?q=$encoded")
        }
        SearchProvider.Yandex -> {
            if (text.isEmpty()) return false
            openUrl("https://yandex.com/search/?text=$encoded")
        }
    }
}

internal object SystemToolsSignal {
    private val mutableVersion = MutableStateFlow(0)
    val version: StateFlow<Int> = mutableVersion
    fun request() { mutableVersion.value += 1 }
}

private data class SystemTool(val title: String, val app: LaunchableApp)

private data class SystemToolSpec(
    val title: String,
    val exactLabels: Set<String>,
    val preferredPackages: Set<String>,
    val wordTerms: List<String>
)

private val systemToolSpecs = listOf(
    SystemToolSpec(
        "Calculator",
        setOf("calculator"),
        setOf("com.google.android.calculator", "com.android.calculator2", "com.sec.android.app.popupcalculator"),
        listOf("calculator")
    ),
    SystemToolSpec(
        "Files",
        setOf("files", "file manager", "my files"),
        setOf("com.google.android.apps.nbu.files", "com.android.documentsui", "com.google.android.documentsui", "com.sec.android.app.myfiles"),
        listOf("files", "documentsui", "filemanager")
    ),
    SystemToolSpec(
        "Clock",
        setOf("clock"),
        setOf("com.google.android.deskclock", "com.android.deskclock", "com.sec.android.app.clockpackage"),
        listOf("clock", "deskclock")
    ),
    SystemToolSpec(
        "Camera",
        setOf("camera"),
        setOf("com.google.android.GoogleCamera", "com.android.camera", "com.android.camera2", "com.sec.android.app.camera"),
        listOf("camera")
    ),
)

private fun findSystemTools(apps: List<LaunchableApp>): List<SystemTool> = systemToolSpecs.mapNotNull { spec ->
    val wordRegexes = spec.wordTerms.map { term -> Regex("(^|[^\\p{L}\\p{N}])${Regex.escape(term)}([^\\p{L}\\p{N}]|$)") }
    apps.mapNotNull { app ->
        val label = app.label.lowercase(englishLocale).trim()
        val pkg = app.packageName.lowercase(Locale.ROOT)
        val score = when {
            pkg in spec.preferredPackages.map { it.lowercase(Locale.ROOT) } -> 100
            label in spec.exactLabels -> 80
            wordRegexes.any { it.containsMatchIn(label) } -> 50
            spec.wordTerms.any { pkg.substringAfterLast('.') == it } -> 40
            else -> 0
        }
        if (score > 0) score to app else null
    }.maxByOrNull { it.first }?.second?.let { SystemTool(spec.title, it) }
}

internal fun resolveSystemTools(apps: List<LaunchableApp>, prefs: SharedPreferences): List<LaunchableApp> {
    if (!prefs.contains(SYSTEM_TOOLS_PREF_KEY)) {
        return findSystemTools(apps).map { it.app }.take(MAX_SYSTEM_TOOLS)
    }
    val byPackage = apps.associateBy { it.packageName }
    val calendarPackages = setOf(
        "com.google.android.calendar",
        "com.android.calendar",
        "com.samsung.android.calendar"
    )
    return prefs.getString(SYSTEM_TOOLS_PREF_KEY, "").orEmpty()
        .split(',')
        .filter(String::isNotBlank)
        .filterNot { it.lowercase(Locale.ROOT) in calendarPackages }
        .distinct()
        .mapNotNull { byPackage[it] }
        .take(MAX_SYSTEM_TOOLS)
}

internal fun saveSystemToolsPackages(prefs: SharedPreferences, packages: List<String>) {
    prefs.edit()
        .putString(SYSTEM_TOOLS_PREF_KEY, packages.filterNot { it.lowercase(Locale.ROOT) in setOf("com.google.android.calendar", "com.android.calendar", "com.samsung.android.calendar") }.distinct().take(MAX_SYSTEM_TOOLS).joinToString(","))
        .apply()
    SystemToolsSignal.request()
}

internal fun resetSystemToolsPackages(prefs: SharedPreferences) {
    prefs.edit().remove(SYSTEM_TOOLS_PREF_KEY).apply()
    SystemToolsSignal.request()
}

@Composable
internal fun SystemToolsRail(
    apps: List<LaunchableApp>,
    tileBackground: TileBackgroundOption,
    progress: Float,
    onDismiss: () -> Unit,
    onLaunch: (LaunchableApp) -> Unit,
    onOpenSettings: () -> Unit
) {
    val context = LocalContext.current
    val prefs = remember(context) { context.getSharedPreferences("launcher", 0) }
    val toolsVersion by SystemToolsSignal.version.collectAsState()
    val tools = remember(apps, toolsVersion) { resolveSystemTools(apps, prefs) }
    val flashlightEnabled = remember(prefs, toolsVersion) { isFlashlightShortcutEnabled(prefs) }
    val torchOn by FlashlightController.isOn.collectAsState()
    LaunchedEffect(Unit) { FlashlightController.ensureCallback(context) }
    val totalSlots = tools.size + (if (flashlightEnabled) 1 else 0) + 1
    BoxWithConstraints(
        Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.50f * progress))
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onDismiss)
    ) {
        val gridCell = ((maxWidth - 36.dp - 40.dp) / 6).coerceAtLeast(1.dp)
        val desiredTileSize = gridCell * 2 + 8.dp
        val fitTileSize = ((maxHeight - 56.dp - 8.dp * (totalSlots - 1).coerceAtLeast(0)) / totalSlots.coerceAtLeast(1)).coerceAtLeast(0.dp)
        val tileSize = minOf(desiredTileSize, fitTileSize)
        Column(
            Modifier.align(Alignment.CenterEnd).offset(x = tileSize * (1f - progress))
                .padding(end = 18.dp).navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            tools.forEach { app ->
                val bitmap = remember(app.packageName, app.icon) { app.icon.toBitmap(72, 72).asImageBitmap() }
                Box(
                    Modifier.size(tileSize).clip(RectangleShape).background(tileBackground.brush)
                        .clickable { onLaunch(app) },
                    contentAlignment = Alignment.Center
                ) {
                    Image(bitmap, contentDescription = app.label, modifier = Modifier.size(tileSize * 0.42f), contentScale = ContentScale.Fit)
                }
            }
            if (flashlightEnabled) {
                Box(
                    Modifier.size(tileSize).clip(RectangleShape)
                        .background(tileBackground.brush)
                        .then(if (torchOn) Modifier.border(2.dp, Color.White, RectangleShape) else Modifier)
                        .clickable { FlashlightController.toggle(context) },
                    contentAlignment = Alignment.Center
                ) {
                    val glowAlpha by animateFloatAsState(
                        targetValue = if (torchOn) 1f else 0f,
                        animationSpec = tween(durationMillis = 280),
                        label = "flashlightGlow"
                    )

                    // Soft radial halo appears only while the torch is enabled.
                    Canvas(
                        modifier = Modifier
                            .size(tileSize * 0.92f)
                            .graphicsLayer { alpha = glowAlpha }
                    ) {
                        drawCircle(
                            brush = Brush.radialGradient(
                                colors = listOf(
                                    Color(0xFFFFF4C2).copy(alpha = 0.62f),
                                    Color(0xFFFFD36A).copy(alpha = 0.30f),
                                    Color(0xFFFFB84D).copy(alpha = 0.10f),
                                    Color.Transparent
                                ),
                                center = center,
                                radius = size.minDimension * 0.50f
                            )
                        )
                    }

                    Image(
                        painter = painterResource(id = R.drawable.ic_lumolight),
                        contentDescription = if (torchOn) "Flashlight on" else "Flashlight off",
                        modifier = Modifier.size(tileSize * 0.48f),
                        contentScale = ContentScale.Fit,
                        colorFilter = ColorFilter.tint(Color.White)
                    )
                }
            }
            Box(
                Modifier.size(tileSize).clip(RectangleShape).background(tileBackground.brush)
                    .clickable(onClick = onOpenSettings),
                contentAlignment = Alignment.Center
            ) {
                Text("⚙", color = Color.White, fontSize = (tileSize.value * 0.36f).coerceIn(20f, 36f).sp)
            }
        }
    }
}

@Composable
internal fun WebSearchOverlay(apps: List<LaunchableApp>, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val prefs = remember(context) { context.getSharedPreferences("launcher", 0) }
    val searchConfigVersion by SearchConfigSignal.version.collectAsState()
    val customizationVersion by AppCustomizationSignal.version.collectAsState()
    val hiddenApps = remember(prefs, customizationVersion) { readHiddenApps(prefs) }
    val options = remember(prefs, searchConfigVersion) { buildActiveSearchOptions(prefs) }
    var activeKey by remember(prefs, options) { mutableStateOf(readActiveSearchKey(prefs, options)) }
    val activeOption = options.firstOrNull { it.key == activeKey } ?: options.first()

    val tileBackground = remember(prefs) { initialTileBackground(prefs) }
    val accent = tileBackground.colors.first()
    val keyboardController = LocalSoftwareKeyboardController.current
    val focusRequester = remember { FocusRequester() }
    var query by remember { mutableStateOf("") }
    val matchingApps = remember(apps, hiddenApps, query) {
        val needle = query.trim().lowercase(englishLocale)
        if (needle.isEmpty()) emptyList()
        else apps.filter { it.packageName !in hiddenApps && it.label.lowercase(englishLocale).contains(needle) }
            .take(6)
    }
    val search = {
        val canLaunchEmpty = activeOption.key in setOf("google", "gemini", "chatgpt", "claude")
        if (query.isNotBlank() || canLaunchEmpty) {
            if (launchSearchOption(context, activeOption, query)) {
                keyboardController?.hide()
                onDismiss()
            }
        }
    }
    LaunchedEffect(Unit) {
        delay(120)
        focusRequester.requestFocus()
        keyboardController?.show()
    }

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Box(
            Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.72f))
                .imePadding()
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onDismiss),
            contentAlignment = Alignment.Center
        ) {
            Column(
                Modifier.fillMaxWidth(0.92f)
                    .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {
                        focusRequester.requestFocus()
                        keyboardController?.show()
                    }
                    .padding(horizontal = 14.dp)
            ) {
                Row(
                    Modifier.fillMaxWidth().height(64.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                        if (query.isEmpty()) Text(activeOption.placeholder, color = Color.LightGray, fontSize = 28.sp, fontWeight = FontWeight.Light, maxLines = 1)
                        BasicTextField(
                            value = query,
                            onValueChange = { query = it },
                            modifier = Modifier.fillMaxWidth().focusRequester(focusRequester),
                            textStyle = TextStyle(color = Color.White, fontSize = 28.sp, fontWeight = FontWeight.Light),
                            cursorBrush = SolidColor(Color.White),
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                            keyboardActions = KeyboardActions(onSearch = { search() })
                        )
                    }
                    if (query.isNotEmpty()) {
                        Spacer(Modifier.width(8.dp))
                        Box(
                            Modifier.size(44.dp)
                                .background(Color(0xFF252525), RectangleShape)
                                .border(1.dp, Color.White.copy(alpha = 0.25f), RectangleShape)
                                .clickable {
                                    query = ""
                                    focusRequester.requestFocus()
                                    keyboardController?.show()
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Text("✕", color = Color.White, fontSize = 18.sp)
                        }
                    }
                    Spacer(Modifier.width(8.dp))
                    Box(
                        Modifier.size(44.dp)
                            .background(tileBackground.brush, RectangleShape)
                            .border(1.dp, Color.White.copy(alpha = 0.35f), RectangleShape)
                            .clickable(onClick = search),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("⌕", color = Color.White, fontSize = 24.sp)
                    }
                }
                Box(Modifier.fillMaxWidth().height(2.dp).background(tileBackground.brush))
                if (options.size > 1) {
                    Spacer(Modifier.height(10.dp))
                    Row(
                        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        options.forEach { option ->
                            val selected = option.key == activeOption.key
                            Box(
                                Modifier.background(if (selected) tileBackground.brush else SolidColor(Color(0xCC1F1F1F)), RectangleShape)
                                    .border(
                                        1.dp,
                                        if (selected) Color.White.copy(alpha = 0.65f) else Color.White.copy(alpha = 0.16f),
                                        RectangleShape
                                    )
                                    .clickable {
                                        activeKey = option.key
                                        saveActiveSearchKey(prefs, option.key)
                                    }
                                    .padding(horizontal = 12.dp, vertical = 7.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    option.shortLabel,
                                    color = if (selected) Color.White else Color.LightGray,
                                    fontSize = 13.sp,
                                    fontWeight = if (selected) FontWeight.Medium else FontWeight.Light,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }
                if (matchingApps.isNotEmpty()) {
                    Spacer(Modifier.height(14.dp))
                    Row(
                        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        matchingApps.forEach { app ->
                            val bitmap = remember(app.packageName, app.icon) { app.icon.toBitmap(72, 72).asImageBitmap() }
                            Column(
                                Modifier.width(68.dp)
                                    .background(Color(0xCC1C1C1C), RectangleShape)
                                    .border(1.dp, Color.White.copy(alpha = 0.14f), RectangleShape)
                                    .clickable {
                                        context.packageManager.getLaunchIntentForPackage(app.packageName)?.let { intent ->
                                            context.launchSafely(intent)
                                        }
                                        keyboardController?.hide()
                                        onDismiss()
                                    }
                                    .padding(vertical = 8.dp, horizontal = 4.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Box(Modifier.size(38.dp).background(accent, RectangleShape), contentAlignment = Alignment.Center) {
                                    Image(bitmap, contentDescription = app.label, modifier = Modifier.size(26.dp), contentScale = ContentScale.Fit)
                                }
                                Spacer(Modifier.height(5.dp))
                                Text(
                                    app.label,
                                    color = Color.White,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Light,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    textAlign = TextAlign.Center
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}


