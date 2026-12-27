package com.morvel.squareme

import android.content.Intent
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.RectF
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import java.text.Collator
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import com.caverock.androidsvg.SVG
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserFactory
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

internal val appLocale: Locale get() = Locale.getDefault()
internal val localeStringComparator: Comparator<String> = Comparator { a, b ->
    val collator = Collator.getInstance(Locale.getDefault()).apply { strength = Collator.PRIMARY }
    collator.compare(a, b)
}
private val svgBlackHexRegex = Regex("#000(?![0-9a-fA-F])", RegexOption.IGNORE_CASE)

data class LaunchableApp(
    val label: String,
    val packageName: String,
    val icon: Drawable,
    val originalLabel: String = label,
    /** True only when the displayed drawable was successfully loaded from the Lawnicons pack. */
    val isLawnicon: Boolean = false
)

object AppListRefreshSignal {
    private val mutableVersion = MutableStateFlow(0)
    val version: StateFlow<Int> = mutableVersion
    fun requestRefresh() { mutableVersion.value += 1 }
}

object HomeSignal {
    private val mutableVersion = MutableStateFlow(0)
    val version: StateFlow<Int> = mutableVersion
    fun request() { mutableVersion.value += 1 }
}

object HomeTileRefreshSignal {
    private val mutableVersion = MutableStateFlow(0)
    val version: StateFlow<Int> = mutableVersion
    fun requestRefresh() { mutableVersion.value += 1 }
}

class AppRepository(private val context: Context) {
    private val packageManager: PackageManager = context.packageManager
    private val lawniconCache = ConcurrentHashMap<String, Drawable>()
    // appfilter.xml is large, so it is parsed only on first use rather than on every refresh.
    private val lawniconIndex: Map<String, String> by lazy { runCatching { loadLawniconMap() }.getOrDefault(emptyMap()) }

    fun loadApps(): List<LaunchableApp> {
        val prefs = context.getSharedPreferences("launcher", Context.MODE_PRIVATE)
        val useLawnicons = prefs.getBoolean("use_lawnicons", true)
        val lawniconMap = if (useLawnicons) lawniconIndex else emptyMap()
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        return packageManager.queryIntentActivities(intent, 0)
            .distinctBy { it.activityInfo.packageName }
            .mapNotNull { resolve ->
                val originalName = resolve.loadLabel(packageManager)?.toString()?.takeIf(String::isNotBlank) ?: return@mapNotNull null
                val packageName = resolve.activityInfo.packageName
                val displayName = readCustomLabel(prefs, packageName) ?: originalName
                val componentKey = "$packageName/${resolve.activityInfo.name}"
                // Load our launcher icon directly from an alpha-channel PNG; adaptive drawables can
                // flatten transparent backgrounds to black or another color on some devices.
                val ownIcon = if (packageName == context.packageName) {
                    BitmapFactory.decodeResource(context.resources, R.drawable.ic_launcher_art)
                        ?.let { BitmapDrawable(context.resources, it) }
                } else null
                val lawnicon = if (ownIcon == null) {
                    (lawniconMap[componentKey] ?: lawniconMap[packageName])?.let(::loadLawnicon)
                } else null
                val icon = ownIcon ?: lawnicon ?: resolve.loadIcon(packageManager)
                LaunchableApp(
                    label = displayName,
                    packageName = packageName,
                    icon = icon,
                    originalLabel = originalName,
                    isLawnicon = lawnicon != null
                )
            }
            .sortedWith(compareBy(localeStringComparator) { it.label })
    }

    private fun loadLawniconMap(): Map<String, String> {
        val result = linkedMapOf<String, String>()
        val parser = XmlPullParserFactory.newInstance().newPullParser()
        context.assets.open("lawnicons/appfilter.xml").use { input ->
            parser.setInput(input, "UTF-8")
            var event = parser.eventType
            while (event != XmlPullParser.END_DOCUMENT) {
                if (event == XmlPullParser.START_TAG && parser.name == "item") {
                    val component = parser.getAttributeValue(null, "component").orEmpty()
                    val drawable = parser.getAttributeValue(null, "drawable").orEmpty()
                    val componentKey = component.substringAfter("ComponentInfo{", "").removeSuffix("}")
                    val packageName = componentKey.substringBefore('/')
                    if (packageName.isNotBlank() && drawable.isNotBlank()) {
                        result.putIfAbsent(componentKey, drawable)
                        result.putIfAbsent(packageName, drawable)
                    }
                }
                event = parser.next()
            }
        }
        return result
    }

    private fun loadLawnicon(name: String): Drawable? {
        lawniconCache[name]?.let { return it }
        val icon = runCatching {
            val svgText = context.assets.open("lawnicons/svgs/$name.svg").bufferedReader().use { it.readText() }
                .replace(svgBlackHexRegex, "#fff")
            val svg = SVG.getFromString(svgText)
            // Generate a viewBox from the document size when missing so the icon is not cropped.
            val docW = svg.documentWidth.takeIf { it > 0f } ?: 192f
            val docH = svg.documentHeight.takeIf { it > 0f } ?: 192f
            if (svg.documentViewBox == null) svg.setDocumentViewBox(0f, 0f, docW, docH)
            svg.setDocumentWidth(128f)
            svg.setDocumentHeight(128f)
            val bitmap = Bitmap.createBitmap(128, 128, Bitmap.Config.ARGB_8888)
            svg.renderToCanvas(Canvas(bitmap), RectF(0f, 0f, 128f, 128f))
            BitmapDrawable(context.resources, bitmap)
        }.getOrNull() ?: return null
        lawniconCache[name] = icon
        return icon
    }
}
