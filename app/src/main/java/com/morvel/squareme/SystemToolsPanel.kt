package com.morvel.squareme

import com.morvel.squareme.ui.liquiddroid.LiquidGlassScreen
import com.morvel.squareme.ui.liquiddroid.liquidGlassSurface
import androidx.compose.ui.draw.drawBehind

import android.app.ActivityManager
import android.app.SearchManager
import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.SharedPreferences
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.net.Uri
import android.os.BatteryManager
import android.os.Environment
import android.os.StatFs
import android.widget.Toast
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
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
            Toast.makeText(context, context.getString(R.string.flashlight_not_found), Toast.LENGTH_SHORT).show()
            return
        }
        ensureCallback(context)
        val cameraId = torchCameraId ?: findTorchCameraId(manager).also { torchCameraId = it }
        if (cameraId == null) {
            Toast.makeText(context, context.getString(R.string.no_flashlight_device), Toast.LENGTH_SHORT).show()
            return
        }
        val target = !mutableIsOn.value
        runCatching {
            manager.setTorchMode(cameraId, target)
            mutableIsOn.value = target
        }.onFailure {
            Toast.makeText(context, context.getString(R.string.flashlight_unavailable), Toast.LENGTH_SHORT).show()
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
    val titleRes: Int,
    val shortLabelRes: Int,
    val summaryRes: Int,
    val placeholderRes: Int
) {
    System("system", R.string.system_search_title, R.string.system_short, R.string.system_search_summary, R.string.search_the_web),
    Google("google", R.string.provider_google, R.string.provider_google, R.string.google_search_summary, R.string.search_google),
    Gemini("gemini", R.string.provider_gemini, R.string.provider_gemini, R.string.gemini_search_summary, R.string.ask_gemini),
    ChatGpt("chatgpt", R.string.provider_chatgpt, R.string.provider_chatgpt, R.string.chatgpt_search_summary, R.string.ask_chatgpt),
    Claude("claude", R.string.provider_claude, R.string.provider_claude, R.string.claude_search_summary, R.string.ask_claude),
    DuckDuckGo("duckduckgo", R.string.provider_duckduckgo, R.string.provider_duckduckgo, R.string.duckduckgo_search_summary, R.string.search_duckduckgo),
    Yandex("yandex", R.string.provider_yandex, R.string.provider_yandex, R.string.yandex_search_summary, R.string.search_yandex);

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

internal fun buildActiveSearchOptions(context: Context, prefs: SharedPreferences): List<SearchBarOption> {
    val enabledBuiltIns = readEnabledBuiltInProviders(prefs)
    val builtInOptions = SearchProvider.entries
        .filter { it in enabledBuiltIns }
        .map { SearchBarOption(it.key, context.getString(it.titleRes), context.getString(it.shortLabelRes), context.getString(it.placeholderRes)) }
    val customOptions = readCustomSearchEngines(prefs)
        .filter { it.enabled }
        .map { engine ->
            SearchBarOption(
                key = "custom:${engine.id}",
                title = engine.name,
                shortLabel = engine.name,
                placeholder = context.getString(R.string.custom_search_placeholder, engine.name),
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
        Toast.makeText(context, context.getString(R.string.no_app_can_open_link), Toast.LENGTH_SHORT).show()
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
                    context.launchSafely(launch, R.string.google_open_failed)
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
                    context.launchSafely(launch, R.string.gemini_open_failed)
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
                    Toast.makeText(context, context.getString(R.string.question_copied), Toast.LENGTH_SHORT).show()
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
                    context.launchSafely(launch, R.string.claude_open_failed)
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
                    Toast.makeText(context, context.getString(R.string.question_copied), Toast.LENGTH_SHORT).show()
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
            openUrl("https://yandex.com.tr/search/?text=$encoded")
        }
    }
}

internal object SystemToolsSignal {
    private val mutableVersion = MutableStateFlow(0)
    val version: StateFlow<Int> = mutableVersion
    fun request() { mutableVersion.value += 1 }
}

private data class SystemToolSpec(
    val exactLabels: Set<String>,
    val preferredPackages: Set<String>,
    val wordTerms: List<String>
)

private val systemToolSpecs = listOf(
    SystemToolSpec(
        setOf("hesap makinesi", "calculator", "kalkulator"),
        setOf("com.google.android.calculator", "com.android.calculator2", "com.sec.android.app.popupcalculator"),
        listOf("hesap makinesi", "calculator", "kalkulator")
    ),
    SystemToolSpec(
        setOf("dosyalar", "dosyalarım", "files", "file manager", "my files"),
        setOf("com.google.android.apps.nbu.files", "com.android.documentsui", "com.google.android.documentsui", "com.sec.android.app.myfiles"),
        listOf("dosyalar", "files", "documentsui", "filemanager")
    ),
    SystemToolSpec(
        setOf("saat", "clock"),
        setOf("com.google.android.deskclock", "com.android.deskclock", "com.sec.android.app.clockpackage"),
        listOf("saat", "clock", "deskclock")
    ),
    SystemToolSpec(
        setOf("kamera", "camera"),
        setOf("com.google.android.GoogleCamera", "com.android.camera", "com.android.camera2", "com.sec.android.app.camera"),
        listOf("kamera", "camera")
    ),
)

private fun findSystemTools(apps: List<LaunchableApp>): List<LaunchableApp> = systemToolSpecs.mapNotNull { spec ->
    val wordRegexes = spec.wordTerms.map { term -> Regex("(^|[^\\p{L}\\p{N}])${Regex.escape(term)}([^\\p{L}\\p{N}]|$)") }
    apps.mapNotNull { app ->
        val label = app.label.lowercase(appLocale).trim()
        val pkg = app.packageName.lowercase(Locale.ROOT)
        val score = when {
            pkg in spec.preferredPackages.map { it.lowercase(Locale.ROOT) } -> 100
            label in spec.exactLabels -> 80
            wordRegexes.any { it.containsMatchIn(label) } -> 50
            spec.wordTerms.any { pkg.substringAfterLast('.') == it } -> 40
            else -> 0
        }
        if (score > 0) score to app else null
    }.maxByOrNull { it.first }?.second
}

internal fun resolveSystemTools(apps: List<LaunchableApp>, prefs: SharedPreferences): List<LaunchableApp> {
    if (!prefs.contains(SYSTEM_TOOLS_PREF_KEY)) {
        return findSystemTools(apps).take(MAX_SYSTEM_TOOLS)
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

private data class SystemMonitorSnapshot(
    val batteryPercent: Int? = null,
    val charging: Boolean = false,
    val batteryTemperatureC: Float? = null,
    val ramUsedBytes: Long = 0L,
    val ramTotalBytes: Long = 0L,
    val storageUsedBytes: Long = 0L,
    val storageTotalBytes: Long = 0L,
    val storageFreeBytes: Long = 0L
)

private fun readSystemMonitorSnapshot(context: Context): SystemMonitorSnapshot {
    val batteryIntent = runCatching {
        context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
    }.getOrNull()

    val level = batteryIntent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
    val scale = batteryIntent?.getIntExtra(BatteryManager.EXTRA_SCALE, -1) ?: -1
    val batteryPercent = if (level >= 0 && scale > 0) ((level * 100f) / scale).toInt().coerceIn(0, 100) else null
    val batteryStatus = batteryIntent?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
    val charging = batteryStatus == BatteryManager.BATTERY_STATUS_CHARGING ||
        batteryStatus == BatteryManager.BATTERY_STATUS_FULL
    val rawTemperature = batteryIntent?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, Int.MIN_VALUE)
    val batteryTemperature = rawTemperature
        ?.takeIf { it != Int.MIN_VALUE && it > 0 }
        ?.div(10f)

    val memoryInfo = ActivityManager.MemoryInfo()
    val activityManager = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
    runCatching { activityManager?.getMemoryInfo(memoryInfo) }
    val ramTotal = memoryInfo.totalMem.coerceAtLeast(0L)
    val ramAvailable = memoryInfo.availMem.coerceIn(0L, ramTotal)
    val ramUsed = (ramTotal - ramAvailable).coerceAtLeast(0L)

    val (storageTotal, storageFree) = runCatching {
        val stat = StatFs(Environment.getDataDirectory().absolutePath)
        stat.totalBytes.coerceAtLeast(0L) to stat.availableBytes.coerceAtLeast(0L)
    }.getOrDefault(0L to 0L)
    val safeStorageFree = storageFree.coerceAtMost(storageTotal)
    val storageUsed = (storageTotal - safeStorageFree).coerceAtLeast(0L)

    return SystemMonitorSnapshot(
        batteryPercent = batteryPercent,
        charging = charging,
        batteryTemperatureC = batteryTemperature,
        ramUsedBytes = ramUsed,
        ramTotalBytes = ramTotal,
        storageUsedBytes = storageUsed,
        storageTotalBytes = storageTotal,
        storageFreeBytes = safeStorageFree
    )
}

private fun bytesToGiB(bytes: Long, decimals: Int = 1): String {
    if (bytes <= 0L) return String.format(Locale.getDefault(), if (decimals == 0) "%.0f" else "%.${decimals}f", 0.0).trim()
    val value = bytes.toDouble() / (1024.0 * 1024.0 * 1024.0)
    return if (decimals == 0) {
        String.format(Locale.getDefault(), "%.0f", value)
    } else {
        String.format(Locale.getDefault(), "%.${decimals}f", value)
    }
}

private fun temperatureState(context: Context, value: Float?): String = when {
    value == null -> context.getString(R.string.no_data)
    value < 40f -> context.getString(R.string.temperature_normal)
    value < 45f -> context.getString(R.string.temperature_warm)
    else -> context.getString(R.string.temperature_high)
}

@Composable
private fun SystemMonitorProgress(value: Float, modifier: Modifier = Modifier) {
    Box(
        modifier
            .clip(CircleShape)
            .background(Color.White.copy(alpha = 0.24f))
    ) {
        Box(
            Modifier
                .fillMaxWidth(value.coerceIn(0f, 1f))
                .fillMaxHeight()
                .clip(CircleShape)
                .background(Color.White.copy(alpha = 0.92f))
        )
    }
}

@Composable
private fun SystemMonitorCard(
    tileBackground: TileBackgroundOption,
    modifier: Modifier = Modifier,
    content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit
) {
    Column(
        modifier
            .liquidGlassSurface(
                shape = LocalTileCornerShape.current,
                normalBrush = tileBackground.brush,
                tint = tileBackground.colors.firstOrNull() ?: Color.Transparent
            )
            .clip(LocalTileCornerShape.current)
            .border(1.dp, Color.White.copy(alpha = 0.10f), LocalTileCornerShape.current)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        content = content
    )
}

@Composable
private fun BatteryMonitorCard(snapshot: SystemMonitorSnapshot, tileBackground: TileBackgroundOption, modifier: Modifier = Modifier) {
    val iconTint = tileIconTint(tileBackground)
    SystemMonitorCard(tileBackground, modifier) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(9.dp)) {
            Image(painterResource(R.drawable.ic_monitor_battery), null, Modifier.size(30.dp), colorFilter = ColorFilter.tint(iconTint))
            Text(androidx.compose.ui.res.stringResource(R.string.battery), color = launcherForegroundColor(), fontSize = 15.sp)
        }
        Spacer(Modifier.height(2.dp))
        Text(
            snapshot.batteryPercent?.let { "%$it" } ?: "—",
            color = launcherForegroundColor(),
            fontSize = 33.sp,
            fontWeight = FontWeight.Light,
            maxLines = 1
        )
        Text(
            if (snapshot.charging) androidx.compose.ui.res.stringResource(R.string.charging) else androidx.compose.ui.res.stringResource(R.string.not_charging),
            color = launcherForegroundColor().copy(alpha = 0.94f),
            fontSize = 12.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun TemperatureMonitorCard(snapshot: SystemMonitorSnapshot, tileBackground: TileBackgroundOption, modifier: Modifier = Modifier) {
    val iconTint = tileIconTint(tileBackground)
    SystemMonitorCard(tileBackground, modifier) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
            Image(painterResource(R.drawable.ic_monitor_temperature), null, Modifier.size(28.dp), colorFilter = ColorFilter.tint(iconTint))
            Text(androidx.compose.ui.res.stringResource(R.string.temperature), color = launcherForegroundColor(), fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Spacer(Modifier.height(2.dp))
        Text(
            snapshot.batteryTemperatureC?.let { "${it.toInt()}°" } ?: "—",
            color = launcherForegroundColor(),
            fontSize = 31.sp,
            fontWeight = FontWeight.Light,
            maxLines = 1
        )
        Text(temperatureState(androidx.compose.ui.platform.LocalContext.current, snapshot.batteryTemperatureC), color = launcherForegroundColor().copy(alpha = 0.94f), fontSize = 12.sp)
    }
}

@Composable
private fun RamMonitorCard(snapshot: SystemMonitorSnapshot, tileBackground: TileBackgroundOption, modifier: Modifier = Modifier) {
    val iconTint = tileIconTint(tileBackground)
    val ratio = if (snapshot.ramTotalBytes > 0L) snapshot.ramUsedBytes.toFloat() / snapshot.ramTotalBytes else 0f
    SystemMonitorCard(tileBackground, modifier) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Image(painterResource(R.drawable.ic_monitor_ram), null, Modifier.size(28.dp), colorFilter = ColorFilter.tint(iconTint))
            Text("RAM", color = launcherForegroundColor(), fontSize = 15.sp)
        }
        Spacer(Modifier.height(4.dp))
        Text("%${(ratio * 100f).toInt()}", color = launcherForegroundColor(), fontSize = 31.sp, fontWeight = FontWeight.Light, maxLines = 1)
        Text(
            "${bytesToGiB(snapshot.ramUsedBytes)} / ${bytesToGiB(snapshot.ramTotalBytes)} GB",
            color = launcherForegroundColor().copy(alpha = 0.96f), fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis
        )
        Spacer(Modifier.weight(1f))
        SystemMonitorProgress(ratio, Modifier.fillMaxWidth().height(5.dp))
    }
}

@Composable
private fun StorageMonitorCard(snapshot: SystemMonitorSnapshot, tileBackground: TileBackgroundOption, modifier: Modifier = Modifier) {
    val iconTint = tileIconTint(tileBackground)
    val ratio = if (snapshot.storageTotalBytes > 0L) snapshot.storageUsedBytes.toFloat() / snapshot.storageTotalBytes else 0f
    SystemMonitorCard(tileBackground, modifier) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Image(painterResource(R.drawable.ic_monitor_storage), null, Modifier.size(27.dp), colorFilter = ColorFilter.tint(iconTint))
            Text(androidx.compose.ui.res.stringResource(R.string.storage), color = launcherForegroundColor(), fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Spacer(Modifier.height(4.dp))
        Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            Text(bytesToGiB(snapshot.storageFreeBytes, 0), color = launcherForegroundColor(), fontSize = 30.sp, fontWeight = FontWeight.Light, maxLines = 1)
            Text(androidx.compose.ui.res.stringResource(R.string.gb_free), color = launcherForegroundColor().copy(alpha = 0.96f), fontSize = 12.sp, modifier = Modifier.padding(bottom = 4.dp), maxLines = 1)
        }
        Text(
            androidx.compose.ui.res.stringResource(R.string.storage_usage_summary, bytesToGiB(snapshot.storageUsedBytes, 0), bytesToGiB(snapshot.storageTotalBytes, 0)),
            color = launcherForegroundColor().copy(alpha = 0.96f), fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis
        )
        Spacer(Modifier.weight(1f))
        SystemMonitorProgress(ratio, Modifier.fillMaxWidth().height(5.dp))
    }
}

private sealed class SystemToolAction {
    data class App(val app: LaunchableApp) : SystemToolAction()
    object Flashlight : SystemToolAction()
    object Settings : SystemToolAction()
}

@Composable
private fun SystemToolTile(
    action: SystemToolAction,
    tileBackground: TileBackgroundOption,
    torchOn: Boolean,
    onLaunch: (LaunchableApp) -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val iconTint = tileIconTint(tileBackground)
    BoxWithConstraints(
        modifier
            .liquidGlassSurface(
                shape = LocalTileCornerShape.current,
                normalBrush = tileBackground.brush,
                tint = tileBackground.colors.firstOrNull() ?: Color.Transparent
            )
            .clip(LocalTileCornerShape.current)
            .border(1.dp, Color.White.copy(alpha = 0.08f), LocalTileCornerShape.current)
            .clickable {
                when (action) {
                    is SystemToolAction.App -> onLaunch(action.app)
                    SystemToolAction.Flashlight -> FlashlightController.toggle(context)
                    SystemToolAction.Settings -> onOpenSettings()
                }
            },
        contentAlignment = Alignment.Center
    ) {
        val iconSize = minOf(maxWidth, maxHeight) * 0.62f
        when (action) {
            is SystemToolAction.App -> {
                val bitmap = remember(action.app.packageName, action.app.icon) {
                    action.app.icon.toBitmap(120, 120).asImageBitmap()
                }
                Image(
                    bitmap,
                    contentDescription = action.app.label,
                    modifier = Modifier.size(iconSize),
                    contentScale = ContentScale.Fit,
                    colorFilter = if (action.app.isLawnicon) ColorFilter.tint(iconTint) else null
                )
            }
            SystemToolAction.Flashlight -> {
                val glowAlpha by animateFloatAsState(
                    targetValue = if (torchOn) 1f else 0f,
                    animationSpec = tween(durationMillis = 280),
                    label = "flashlightGlow"
                )
                Canvas(Modifier.size(iconSize * 1.12f).graphicsLayer { alpha = glowAlpha }) {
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
                    painter = painterResource(R.drawable.ic_lumolight),
                    contentDescription = if (torchOn) androidx.compose.ui.res.stringResource(R.string.flashlight_on) else androidx.compose.ui.res.stringResource(R.string.flashlight),
                    modifier = Modifier.size(iconSize),
                    contentScale = ContentScale.Fit,
                    colorFilter = ColorFilter.tint(iconTint)
                )
            }
            SystemToolAction.Settings -> Text("⚙", color = iconTint, fontSize = (iconSize.value * 0.88f).sp)
        }
    }
}

@Composable
internal fun SystemToolsRail(
    apps: List<LaunchableApp>,
    tileBackground: TileBackgroundOption,
    progress: () -> Float,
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
    var snapshot by remember(context) { mutableStateOf(readSystemMonitorSnapshot(context)) }

    LaunchedEffect(Unit) { FlashlightController.ensureCallback(context) }
    LaunchedEffect(context) {
        while (true) {
            snapshot = readSystemMonitorSnapshot(context)
            delay(3_000)
        }
    }

    val actions = buildList {
        tools.take(4).forEach { add(SystemToolAction.App(it)) }
        if (flashlightEnabled) add(SystemToolAction.Flashlight)
        add(SystemToolAction.Settings)
    }

    LiquidGlassScreen {
    BoxWithConstraints(
        Modifier.fillMaxSize()
            .then(
                if (LocalAppearance.current.isLiquidGlass) Modifier
                else Modifier.drawBehind { drawRect(Color(0xFF090615).copy(alpha = 0.90f * progress())) }
            )
            .graphicsLayer {
                val p = progress().coerceIn(0f, 1f)
                // Quick tools use the same 3D turn as the drawer, in both directions.
                rotationY = 68f * (1f - p)
                transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0f, 0.5f)
                cameraDistance = 18f * density
                alpha = p
            }
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onDismiss)
    ) {
        val scale = (maxHeight.value / 780f).coerceIn(0.72f, 1f)
        val gap = (9f * scale).dp
        val headerHeight = (54f * scale).dp
        val upperCardHeight = (124f * scale).dp
        val lowerCardHeight = (142f * scale).dp
        val toolTitleHeight = (43f * scale).dp
        val contentWidth = maxWidth - 32.dp
        // Capture BoxWithConstraints dimensions before entering ColumnScope.
        // ColumnScope does not expose BoxWithConstraintsScope's maxWidth/maxHeight.
        val panelMaxWidth = maxWidth
        val panelMaxHeight = maxHeight
        val scrollState = rememberScrollState()

        Column(
            Modifier.fillMaxWidth()
                .heightIn(max = (maxHeight - 20.dp).coerceAtLeast(1.dp))
                .align(Alignment.BottomCenter)
                .graphicsLayer {
                    val p = progress()
                    translationX = size.width * (1f - p)
                    alpha = p.coerceIn(0f, 1f)
                }
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { }
                .padding(horizontal = 16.dp, vertical = 12.dp)
                .navigationBarsPadding()
                .verticalScroll(scrollState),
            verticalArrangement = Arrangement.spacedBy(gap)
        ) {
            Row(
                Modifier.fillMaxWidth().height(headerHeight).padding(start = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                        Box(Modifier.size(13.dp).clip(RoundedCornerShape(1.dp)).background(Color(0xFF9B36F0)))
                        Box(Modifier.size(13.dp).clip(RoundedCornerShape(1.dp)).background(Color(0xFF6A16D8)))
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                        Box(Modifier.size(13.dp).clip(RoundedCornerShape(1.dp)).background(Color.White))
                        Box(Modifier.size(13.dp).clip(RoundedCornerShape(1.dp)).background(Color.White.copy(alpha = 0.78f)))
                    }
                }
                Text(androidx.compose.ui.res.stringResource(R.string.system_header), color = launcherForegroundColor(), fontSize = (34f * scale).sp, fontWeight = FontWeight.Light, maxLines = 1)
            }

            Row(Modifier.fillMaxWidth().height(upperCardHeight), horizontalArrangement = Arrangement.spacedBy(gap)) {
                BatteryMonitorCard(snapshot, tileBackground, Modifier.weight(2f).fillMaxHeight())
                TemperatureMonitorCard(snapshot, tileBackground, Modifier.weight(1f).fillMaxHeight())
            }

            Row(Modifier.fillMaxWidth().height(lowerCardHeight), horizontalArrangement = Arrangement.spacedBy(gap)) {
                RamMonitorCard(snapshot, tileBackground, Modifier.weight(1f).fillMaxHeight())
                StorageMonitorCard(snapshot, tileBackground, Modifier.weight(1f).fillMaxHeight())
            }

            Row(
                Modifier.fillMaxWidth().height(toolTitleHeight).padding(start = 2.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(androidx.compose.ui.res.stringResource(R.string.quick_tools_header), color = launcherForegroundColor(), fontSize = (31f * scale).sp, fontWeight = FontWeight.Light, maxLines = 1)
            }

            val useSingleToolRow = panelMaxWidth > panelMaxHeight || panelMaxWidth >= 600.dp
            if (useSingleToolRow) {
                // Landscape phones and tablet-width layouts use one compact row.
                // Capping the row width keeps the square tools from becoming oversized.
                val wideToolsRowWidth = minOf(contentWidth, 112.dp * 6f + gap * 5f)
                Row(
                    Modifier.width(wideToolsRowWidth).align(Alignment.CenterHorizontally),
                    horizontalArrangement = Arrangement.spacedBy(gap)
                ) {
                    actions.take(6).forEach { action ->
                        SystemToolTile(
                            action = action,
                            tileBackground = tileBackground,
                            torchOn = torchOn,
                            onLaunch = onLaunch,
                            onOpenSettings = onOpenSettings,
                            modifier = Modifier.weight(1f).aspectRatio(1f)
                        )
                    }
                    repeat((6 - actions.size).coerceAtLeast(0)) {
                        Spacer(Modifier.weight(1f).aspectRatio(1f))
                    }
                }
            } else {
                actions.chunked(3).forEach { rowActions ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(gap)) {
                        rowActions.forEach { action ->
                            SystemToolTile(
                                action = action,
                                tileBackground = tileBackground,
                                torchOn = torchOn,
                                onLaunch = onLaunch,
                                onOpenSettings = onOpenSettings,
                                modifier = Modifier.weight(1f).aspectRatio(1f)
                            )
                        }
                        repeat(3 - rowActions.size) {
                            Spacer(Modifier.weight(1f).aspectRatio(1f))
                        }
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
        }
    }
}

    }

@Composable
internal fun WebSearchOverlay(apps: List<LaunchableApp>, tileBackground: TileBackgroundOption, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val prefs = remember(context) { context.getSharedPreferences("launcher", 0) }
    val searchConfigVersion by SearchConfigSignal.version.collectAsState()
    val customizationVersion by AppCustomizationSignal.version.collectAsState()
    val hiddenApps = remember(prefs, customizationVersion) { readHiddenApps(prefs) }
    val options = remember(context, prefs, searchConfigVersion) { buildActiveSearchOptions(context, prefs) }
    var activeKey by remember(prefs, options) { mutableStateOf(readActiveSearchKey(prefs, options)) }
    val activeOption = options.firstOrNull { it.key == activeKey } ?: options.first()

    val iconTint = glassIconTint(tileBackground).second
    val keyboardController = LocalSoftwareKeyboardController.current
    val focusRequester = remember { FocusRequester() }
    var query by remember { mutableStateOf("") }
    val matchingApps = remember(apps, hiddenApps, query) {
        val needle = query.trim().lowercase(appLocale)
        if (needle.isEmpty()) emptyList()
        else apps.filter { it.packageName !in hiddenApps && it.label.lowercase(appLocale).contains(needle) }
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
                        if (query.isEmpty()) Text(activeOption.placeholder, color = launcherForegroundColor().copy(alpha = 0.72f), fontSize = 28.sp, fontWeight = FontWeight.Light, maxLines = 1)
                        BasicTextField(
                            value = query,
                            onValueChange = { query = it },
                            modifier = Modifier.fillMaxWidth().focusRequester(focusRequester),
                            textStyle = TextStyle(color = launcherForegroundColor(), fontSize = 28.sp, fontWeight = FontWeight.Light),
                            cursorBrush = SolidColor(launcherForegroundColor()),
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
                            Text("✕", color = launcherForegroundColor(), fontSize = 18.sp)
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
                        Text("⌕", color = iconTint, fontSize = 24.sp)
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
                                    color = if (selected) iconTint else launcherForegroundColor().copy(alpha = 0.65f),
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
                                Box(Modifier.size(38.dp).background(tileBackground.brush, RectangleShape), contentAlignment = Alignment.Center) {
                                    Image(
                                        bitmap,
                                        contentDescription = app.label,
                                        modifier = Modifier.size(26.dp),
                                        contentScale = ContentScale.Fit,
                                        colorFilter = if (app.isLawnicon) ColorFilter.tint(iconTint) else null
                                    )
                                }
                                Spacer(Modifier.height(5.dp))
                                Text(
                                    app.label,
                                    color = launcherForegroundColor(),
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


