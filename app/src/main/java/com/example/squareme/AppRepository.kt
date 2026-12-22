package com.example.squareme

import android.content.Intent
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.RectF
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import java.util.concurrent.ConcurrentHashMap
import com.caverock.androidsvg.SVG
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserFactory
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

data class LaunchableApp(val label: String, val packageName: String, val icon: Drawable)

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

object TileConfigSignal {
    private val mutableVersion = MutableStateFlow(0)
    val version: StateFlow<Int> = mutableVersion
    fun request() { mutableVersion.value += 1 }
}

class AppRepository(private val context: Context) {
    private val packageManager: PackageManager = context.packageManager
    private val lawniconCache = ConcurrentHashMap<String, Drawable>()
    // appfilter.xml is large, so parse it only on first use rather than on every refresh.
    private val lawniconIndex: Map<String, String> by lazy { runCatching { loadLawniconMap() }.getOrDefault(emptyMap()) }

    fun loadApps(): List<LaunchableApp> {
        val useLawnicons = context.getSharedPreferences("launcher", Context.MODE_PRIVATE).getBoolean("use_lawnicons", true)
        val lawniconMap = if (useLawnicons) lawniconIndex else emptyMap()
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        return packageManager.queryIntentActivities(intent, 0)
            .distinctBy { it.activityInfo.packageName }
            .mapNotNull { resolve ->
                val name = resolve.loadLabel(packageManager)?.toString()?.takeIf(String::isNotBlank) ?: return@mapNotNull null
                val packageName = resolve.activityInfo.packageName
                val componentKey = "$packageName/${resolve.activityInfo.name}"
                // Load our icon directly from the alpha-channel PNG; adaptive drawables
                // may flatten transparent backgrounds to black or another color on some devices.
                val ownIcon = if (packageName == context.packageName) {
                    BitmapFactory.decodeResource(context.resources, R.drawable.ic_launcher_art)
                        ?.let { BitmapDrawable(context.resources, it) }
                } else null
                val icon = ownIcon
                    ?: (lawniconMap[componentKey] ?: lawniconMap[packageName])?.let(::loadLawnicon)
                    ?: resolve.loadIcon(packageManager)
                LaunchableApp(name, packageName, icon)
            }
            .distinctBy { it.packageName }
            .sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.label })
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
                .replace("#000", "#fff", ignoreCase = true)
            val svg = SVG.getFromString(svgText)
            // If viewBox is missing, derive it from the document dimensions so the icon can be scaled and centered without cropping.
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
