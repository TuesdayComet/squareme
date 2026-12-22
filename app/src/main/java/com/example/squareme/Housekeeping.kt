package com.example.squareme

import android.content.Context
import android.content.SharedPreferences
import android.content.pm.PackageManager

private fun SharedPreferences.csv(key: String): List<String> =
    getString(key, "").orEmpty().split(",").filter(String::isNotBlank)

/** All package names pinned to the home screen or stored inside folders. */
internal fun storedPackages(prefs: SharedPreferences): Set<String> {
    val result = linkedSetOf<String>()
    result += prefs.csv("pinned_apps")
    prefs.csv("folders").forEach { folder -> result += prefs.csv("folder_apps:$folder") }
    return result
}

/** Checks whether a package is still installed, preventing accidental cleanup if the app list is temporarily incomplete. */
internal fun isPackageInstalled(context: Context, packageName: String): Boolean =
    try {
        context.packageManager.getPackageInfo(packageName, 0)
        true
    } catch (e: PackageManager.NameNotFoundException) {
        false
    }

/** Removes all records for uninstalled apps, including tile, size, position, and folder membership data. */
internal fun pruneRemovedPackages(prefs: SharedPreferences, gone: Set<String>) {
    if (gone.isEmpty()) return
    val goneIds = gone.mapTo(hashSetOf<String>()) { "app:$it" }
    val folders = prefs.csv("folders")
    val edit = prefs.edit()
    edit.putString("pinned_apps", prefs.csv("pinned_apps").filterNot { it in gone }.joinToString(","))
    prefs.getString("tile_order", null)?.let { order ->
        edit.putString("tile_order", order.split(",").filter { it.isNotBlank() && it !in goneIds }.joinToString(","))
    }
    folders.forEach { folder ->
        edit.putString("folder_apps:$folder", prefs.csv("folder_apps:$folder").filterNot { it in gone }.joinToString(","))
        prefs.getString("folder_order:$folder", null)?.let { order ->
            edit.putString("folder_order:$folder", order.split(",").filter { it.isNotBlank() && it !in goneIds }.joinToString(","))
        }
    }
    gone.forEach { pkg ->
        val id = "app:$pkg"
        edit.remove("size_$id").remove("position_$id")
        folders.forEach { folder -> edit.remove("folder_pos:$folder:$id").remove("folder_size:$folder:$id") }
    }
    edit.apply()
}
