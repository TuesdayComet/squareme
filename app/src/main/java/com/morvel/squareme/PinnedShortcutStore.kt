package com.morvel.squareme

import android.content.Context
import android.content.Intent
import android.content.pm.LauncherApps
import android.content.pm.ShortcutInfo
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.Drawable
import android.os.Process
import android.util.Base64
import androidx.core.graphics.drawable.toBitmap
import java.io.File
import java.io.FileOutputStream

/**
 * Persists shortcuts pinned through Android's LauncherApps.PinItemRequest API.
 * The stable tile key is an encoded package/id pair, so different apps may safely
 * use the same shortcut ID.
 */
internal object PinnedShortcutStore {
    private const val PREFS = "launcher"
    private const val IDS_KEY = "pinned_shortcut_ids"
    private const val PREFIX = "pinned_shortcut:"

    private fun key(packageName: String, shortcutId: String): String =
        Base64.encodeToString("$packageName|$shortcutId".toByteArray(Charsets.UTF_8),
            Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)

    fun save(context: Context, shortcut: ShortcutInfo) {
        val tileId = key(shortcut.`package`, shortcut.id)
        val label = shortcut.shortLabel?.toString()
            ?.takeIf(String::isNotBlank) ?: shortcut.`package`
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val ids = prefs.getStringSet(IDS_KEY, emptySet()).orEmpty().toMutableSet()
        ids.add(tileId)
        prefs.edit()
            .putStringSet(IDS_KEY, ids)
            .putString("$PREFIX$tileId:package", shortcut.`package`)
            .putString("$PREFIX$tileId:id", shortcut.id)
            .putString("$PREFIX$tileId:label", label)
            .apply()

        // Store pinned shortcuts inside the dedicated Shortcuts folder instead of
        // creating standalone tiles on the home screen.
        val folderId = "shortcuts_auto"
        val folderIds = prefs.getString("folders", "").orEmpty().split(',').filter(String::isNotBlank)
        val folderShortcutsKey = "folder_shortcut_ids:$folderId"
        val folderShortcutIds = prefs.getString(folderShortcutsKey, "").orEmpty()
            .split(',').filter(String::isNotBlank)
        prefs.edit()
            .putString("folders", (folderIds + folderId).distinct().joinToString(","))
            .putString("folder_name:$folderId", context.getString(R.string.shortcuts_folder))
            .putString("folder_icon:$folderId", "shortcuts")
            .putString(folderShortcutsKey, (folderShortcutIds + tileId).distinct().joinToString(","))
            .apply()

        runCatching {
            val launcherApps = context.getSystemService(LauncherApps::class.java)
            val drawable = launcherApps?.getShortcutIconDrawable(shortcut, context.resources.displayMetrics.densityDpi)
                ?: context.packageManager.getApplicationIcon(shortcut.`package`)
            val bitmap = drawable.toBitmap(192, 192, Bitmap.Config.ARGB_8888)
            val file = iconFile(context, tileId) ?: return@runCatching
            FileOutputStream(file).use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
            if (!bitmap.isRecycled) bitmap.recycle()
        }
    }

    fun ids(context: Context): List<String> =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getStringSet(IDS_KEY, emptySet()).orEmpty().toList()

    fun label(context: Context, tileId: String): String =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString("$PREFIX$tileId:label", context.getString(R.string.pinned_shortcut_fallback))
            ?: context.getString(R.string.pinned_shortcut_fallback)

    fun iconFile(context: Context, tileId: String): File? {
        val directory = File(context.filesDir, "pinned_shortcut_icons")
        if (!directory.exists() && !directory.mkdirs()) return null
        return File(directory, "$tileId.png")
    }

    fun launchIntent(context: Context, tileId: String): Intent? {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val packageName = prefs.getString("$PREFIX$tileId:package", null) ?: return null
        val shortcutId = prefs.getString("$PREFIX$tileId:id", null) ?: return null
        return Intent("com.morvel.squareme.action.LAUNCH_PINNED_SHORTCUT")
            .setPackage(context.packageName)
            .putExtra("shortcut_package", packageName)
            .putExtra("shortcut_id", shortcutId)
    }

    fun launch(context: Context, tileId: String): Boolean {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val packageName = prefs.getString("$PREFIX$tileId:package", null) ?: return false
        val shortcutId = prefs.getString("$PREFIX$tileId:id", null) ?: return false
        return runCatching {
            val launcherApps = context.getSystemService(LauncherApps::class.java) ?: return false
            launcherApps.startShortcut(packageName, shortcutId, null, null, Process.myUserHandle())
            true
        }.getOrDefault(false)
    }

    fun remove(context: Context, tileId: String) {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val ids = prefs.getStringSet(IDS_KEY, emptySet()).orEmpty().toMutableSet()
        ids.remove(tileId)
        val shortcutFolderIds = prefs.getString("folder_shortcut_ids:shortcuts_auto", "").orEmpty()
            .split(',').filter { it.isNotBlank() && it != tileId }
        prefs.edit()
            .putString("folder_shortcut_ids:shortcuts_auto", shortcutFolderIds.joinToString(","))
            .putStringSet(IDS_KEY, ids)
            .remove("$PREFIX$tileId:package")
            .remove("$PREFIX$tileId:id")
            .remove("$PREFIX$tileId:label")
            .apply()
        iconFile(context, tileId)?.delete()
        HomeTileRefreshSignal.requestRefresh()
    }
}
