package com.morvel.squareme

import android.content.Context
import android.content.SharedPreferences
import android.content.res.Configuration
import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.core.graphics.drawable.toBitmap
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.util.Locale

internal enum class GestureDirection(val preferenceKey: String, val symbol: String) {
    LEFT("left", "←"),
    RIGHT("right", "→"),
    UP("up", "↑"),
    DOWN("down", "↓");

    fun opposite(): GestureDirection = when (this) {
        LEFT -> RIGHT
        RIGHT -> LEFT
        UP -> DOWN
        DOWN -> UP
    }
}

internal object GestureAction {
    const val DRAWER = "drawer"
    const val SEARCH = "search"
    const val TOOLS = "tools"
    const val NOTIFICATIONS = "notifications"
    const val NONE = "none"
    const val APP_PREFIX = "app:"
}

internal object GestureSettingsSignal {
    private val mutableVersion = MutableStateFlow(0)
    val version: StateFlow<Int> = mutableVersion
    fun request() { mutableVersion.value += 1 }
}

private const val GESTURE_PREF_PREFIX = "home_swipe_action_"

internal fun readGestureAssignments(prefs: SharedPreferences): LinkedHashMap<GestureDirection, String> {
    val defaults = linkedMapOf(
        GestureDirection.LEFT to GestureAction.DRAWER,
        GestureDirection.RIGHT to GestureAction.TOOLS,
        GestureDirection.UP to GestureAction.SEARCH,
        GestureDirection.DOWN to GestureAction.NOTIFICATIONS
    )
    val result = linkedMapOf<GestureDirection, String>()
    GestureDirection.entries.forEach { direction ->
        result[direction] = prefs.getString(GESTURE_PREF_PREFIX + direction.preferenceKey, defaults.getValue(direction))
            ?: defaults.getValue(direction)
    }

    // The app drawer is permanently opened by a left swipe. If an older setting
    // placed it elsewhere, move the previous left-swipe action to that direction.
    val previousDrawerDirection = result.entries.firstOrNull { it.value == GestureAction.DRAWER }?.key
    if (previousDrawerDirection != null && previousDrawerDirection != GestureDirection.LEFT) {
        val previousLeftAction = result.getValue(GestureDirection.LEFT)
        result[previousDrawerDirection] =
            if (previousLeftAction == GestureAction.DRAWER) GestureAction.NONE else previousLeftAction
    }
    result[GestureDirection.LEFT] = GestureAction.DRAWER

    // No other direction may open the app drawer.
    GestureDirection.entries.filter { it != GestureDirection.LEFT }.forEach { direction ->
        if (result[direction] == GestureAction.DRAWER) result[direction] = GestureAction.NONE
    }

    // A built-in action or app can only occupy one direction. Repair duplicate saved values safely.
    val seen = mutableSetOf<String>()
    GestureDirection.entries.forEach { direction ->
        val action = result.getValue(direction)
        if (action != GestureAction.NONE && !seen.add(action) && action != GestureAction.DRAWER) {
            result[direction] = GestureAction.NONE
        }
    }
    return result
}

/** Assigns an existing action by swapping it with the action currently in the chosen direction. */
internal fun assignGestureAction(
    prefs: SharedPreferences,
    direction: GestureDirection,
    newAction: String
): Boolean {
    val next = readGestureAssignments(prefs)
    val oldAction = next.getValue(direction)
    if (oldAction == newAction) return true

    // Keep the drawer exclusively bound to a left swipe.
    if (direction == GestureDirection.LEFT || newAction == GestureAction.DRAWER) return false

    val previousDirection = if (newAction == GestureAction.NONE) null else
        next.entries.firstOrNull { (existingDirection, action) -> existingDirection != direction && action == newAction }?.key

    if (previousDirection != null) {
        next[previousDirection] = oldAction
        next[direction] = newAction
    } else {
        next[direction] = newAction
    }

    if (next.values.count { it == GestureAction.DRAWER } != 1) return false
    val editor = prefs.edit()
    next.forEach { (itemDirection, action) ->
        editor.putString(GESTURE_PREF_PREFIX + itemDirection.preferenceKey, action)
    }
    editor.apply()
    GestureSettingsSignal.request()
    return true
}

internal fun gestureLocalizedText(context: Context, language: String, key: String): String {
    val resourceId = when (key) {
        "tab" -> R.string.gesture_tab
        "title" -> R.string.gesture_title
        "hint" -> R.string.gesture_hint
        "left" -> R.string.gesture_left
        "right" -> R.string.gesture_right
        "up" -> R.string.gesture_up
        "down" -> R.string.gesture_down
        "drawer" -> R.string.gesture_action_drawer
        "search" -> R.string.gesture_action_search
        "tools" -> R.string.gesture_action_tools
        "notifications" -> R.string.gesture_action_notifications
        "none" -> R.string.gesture_action_none
        "search_settings" -> R.string.gesture_search_settings
        "choose_app" -> R.string.gesture_choose_app
        "pick_title" -> R.string.gesture_pick_title
        "pick_hint" -> R.string.gesture_pick_hint
        "empty" -> R.string.gesture_empty
        "required" -> R.string.gesture_required
        else -> return key
    }

    val selectedLanguage = language.lowercase(Locale.ROOT).substringBefore('-')
    if (selectedLanguage.isBlank() || selectedLanguage == "system") return context.getString(resourceId)

    val locale = Locale.forLanguageTag(selectedLanguage)
    val configuration = Configuration(context.resources.configuration).apply {
        setLocale(locale)
        setLayoutDirection(locale)
    }
    return context.createConfigurationContext(configuration).getString(resourceId)
}

private fun gestureActionLabel(context: Context, action: String, apps: List<LaunchableApp>, language: String): String = when {
    action == GestureAction.DRAWER -> gestureLocalizedText(context, language, "drawer")
    action == GestureAction.SEARCH -> gestureLocalizedText(context, language, "search")
    action == GestureAction.TOOLS -> gestureLocalizedText(context, language, "tools")
    action == GestureAction.NOTIFICATIONS -> gestureLocalizedText(context, language, "notifications")
    action == GestureAction.NONE -> gestureLocalizedText(context, language, "none")
    action.startsWith(GestureAction.APP_PREFIX) -> apps.firstOrNull { it.packageName == action.removePrefix(GestureAction.APP_PREFIX) }?.label
        ?: action.removePrefix(GestureAction.APP_PREFIX)
    else -> gestureLocalizedText(context, language, "none")
}

@Composable
internal fun GestureSettingsSection(
    apps: List<LaunchableApp>,
    prefs: SharedPreferences,
    accent: Brush,
    language: String
) {
    val context = LocalContext.current
    val version by GestureSettingsSignal.version.collectAsState()
    val assignments = remember(prefs, version) { readGestureAssignments(prefs) }
    var pickerDirection by remember { mutableStateOf<GestureDirection?>(null) }
    var searchQuery by remember { mutableStateOf("") }

    Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
        Text(gestureLocalizedText(context, language, "title"), color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Light)
        Text(gestureLocalizedText(context, language, "hint"), color = Color.LightGray, fontSize = 12.sp)

        GestureDirection.entries.forEach { direction ->
            var expanded by remember(direction) { mutableStateOf(false) }
            val action = assignments.getValue(direction)
            Row(
                Modifier.fillMaxWidth()
                    .background(Color.White.copy(alpha = 0.055f), RoundedCornerShape(8.dp))
                    .border(1.dp, Color.White.copy(alpha = 0.10f), RoundedCornerShape(8.dp))
                    .clickable(enabled = direction != GestureDirection.LEFT) { expanded = true }
                    .padding(horizontal = 10.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    Modifier.size(38.dp).background(accent, RoundedCornerShape(5.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Text(direction.symbol, color = Color.White, fontSize = 25.sp, fontWeight = FontWeight.Light)
                }
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(gestureLocalizedText(context, language, direction.preferenceKey), color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                    Text(gestureActionLabel(context, action, apps, language), color = Color.LightGray, fontSize = 12.sp, maxLines = 1)
                }
                if (direction != GestureDirection.LEFT) {
                    Text("⌄", color = Color.White, fontSize = 22.sp)
                }
                DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                    listOf(
                        GestureAction.SEARCH,
                        GestureAction.TOOLS,
                        GestureAction.NOTIFICATIONS,
                        GestureAction.NONE
                    ).forEach { option ->
                        DropdownMenuItem(
                            text = { Text(gestureActionLabel(context, option, apps, language)) },
                            enabled = true,
                            onClick = {
                                expanded = false
                                if (!assignGestureAction(prefs, direction, option)) {
                                    Toast.makeText(context, gestureLocalizedText(context, language, "required"), Toast.LENGTH_SHORT).show()
                                }
                            }
                        )
                    }
                    DropdownMenuItem(
                        text = { Text(gestureLocalizedText(context, language, "choose_app")) },
                        enabled = action != GestureAction.DRAWER,
                        onClick = {
                            expanded = false
                            searchQuery = ""
                            pickerDirection = direction
                        }
                    )
                }
            }
        }
    }

    val targetDirection = pickerDirection
    if (targetDirection != null) {
        val candidates = remember(apps, searchQuery) {
            val query = searchQuery.trim().lowercase(Locale.getDefault())
            apps.filter { query.isEmpty() || it.label.lowercase(Locale.getDefault()).contains(query) }
                .sortedBy { it.label.lowercase(Locale.getDefault()) }
        }
        Dialog(onDismissRequest = { pickerDirection = null }) {
            Column(
                Modifier.fillMaxWidth().background(Color(0xFF17191F), RoundedCornerShape(16.dp)).padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(gestureLocalizedText(context, language, "pick_title"), color = Color.White, fontSize = 21.sp, fontWeight = FontWeight.Light)
                BasicTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    singleLine = true,
                    textStyle = androidx.compose.ui.text.TextStyle(color = Color.White, fontSize = 15.sp),
                    modifier = Modifier.fillMaxWidth().background(Color.White.copy(alpha = 0.08f), RoundedCornerShape(8.dp)).padding(12.dp),
                    decorationBox = { inner ->
                        Box {
                            if (searchQuery.isEmpty()) Text(gestureLocalizedText(context, language, "pick_hint"), color = Color.Gray, fontSize = 14.sp)
                            inner()
                        }
                    }
                )
                if (candidates.isEmpty()) {
                    Text(gestureLocalizedText(context, language, "empty"), color = Color.LightGray, fontSize = 14.sp, modifier = Modifier.padding(vertical = 18.dp))
                } else {
                    LazyColumn(Modifier.fillMaxWidth().height(360.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        items(candidates, key = { it.packageName }) { app ->
                            Row(
                                Modifier.fillMaxWidth().clickable {
                                    val success = assignGestureAction(prefs, targetDirection, GestureAction.APP_PREFIX + app.packageName)
                                    if (success) pickerDirection = null
                                    else Toast.makeText(context, gestureLocalizedText(context, language, "required"), Toast.LENGTH_SHORT).show()
                                }.padding(vertical = 7.dp, horizontal = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                val bitmap = remember(app.packageName, app.icon) { app.icon.toBitmap(64, 64).asImageBitmap() }
                                Image(bitmap, contentDescription = app.label, modifier = Modifier.size(36.dp), contentScale = ContentScale.Fit)
                                Spacer(Modifier.width(12.dp))
                                Text(app.label, color = Color.White, fontSize = 15.sp, maxLines = 1)
                            }
                        }
                    }
                }
                TextButton(onClick = { pickerDirection = null }, modifier = Modifier.align(Alignment.End)) {
                    Text(gestureLocalizedText(context, language, "none"), color = Color.White)
                }
            }
        }
    }
}
