package com.morvel.squareme

import android.os.Bundle
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.widget.Toast
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

private const val HIDDEN_APPS_KEY = "hidden_apps"
private const val CUSTOM_LABEL_PREFIX = "custom_label:"

internal object AppCustomizationSignal {
    private val mutableVersion = MutableStateFlow(0)
    val version: StateFlow<Int> = mutableVersion
    fun request() { mutableVersion.value += 1 }
}

internal fun readHiddenApps(prefs: SharedPreferences): Set<String> =
    prefs.getString(HIDDEN_APPS_KEY, "").orEmpty()
        .split(",")
        .filter(String::isNotBlank)
        .toSet()

internal fun setAppHidden(prefs: SharedPreferences, packageName: String, hidden: Boolean) {
    val next = readHiddenApps(prefs).toMutableSet()
    if (hidden) next.add(packageName) else next.remove(packageName)
    prefs.edit().putString(HIDDEN_APPS_KEY, next.joinToString(",")).apply()
    AppCustomizationSignal.request()
}

internal fun readCustomLabel(prefs: SharedPreferences, packageName: String): String? =
    prefs.getString("$CUSTOM_LABEL_PREFIX$packageName", null)?.takeIf { it.isNotBlank() }

internal fun saveCustomLabel(prefs: SharedPreferences, packageName: String, label: String) {
    val trimmed = label.trim()
    val edit = prefs.edit()
    if (trimmed.isEmpty()) edit.remove("$CUSTOM_LABEL_PREFIX$packageName")
    else edit.putString("$CUSTOM_LABEL_PREFIX$packageName", trimmed)
    edit.apply()
    AppCustomizationSignal.request()
    AppListRefreshSignal.requestRefresh()
}

/** Starts an external activity safely and shows a brief message if it cannot be opened. */
internal fun Context.launchSafely(intent: Intent, errorMessageRes: Int = R.string.app_launch_failed, options: Bundle? = null) {
    try {
        startActivity(intent, options)
    } catch (_: ActivityNotFoundException) {
        Toast.makeText(this, getString(errorMessageRes), Toast.LENGTH_SHORT).show()
    } catch (_: SecurityException) {
        Toast.makeText(this, getString(errorMessageRes), Toast.LENGTH_SHORT).show()
    }
}

private fun SharedPreferences.csv(key: String): List<String> =
    getString(key, "").orEmpty().split(",").filter(String::isNotBlank)

/** Returns all package names pinned to the home screen or stored in folders. */
internal fun storedPackages(prefs: SharedPreferences): Set<String> {
    val result = linkedSetOf<String>()
    result += prefs.csv("pinned_apps")
    prefs.csv("folders").forEach { folder -> result += prefs.csv("folder_apps:$folder") }
    return result
}

/** Checks whether a package is still installed to avoid removing entries during a temporary incomplete listing. */
internal fun isPackageInstalled(context: Context, packageName: String): Boolean =
    try {
        context.packageManager.getPackageInfo(packageName, 0)
        true
    } catch (e: PackageManager.NameNotFoundException) {
        false
    }

/** Removes all saved tile, size, position, and folder-membership data for uninstalled apps. */
internal fun pruneRemovedPackages(prefs: SharedPreferences, gone: Set<String>) {
    if (gone.isEmpty()) return
    val goneIds = gone.mapTo(hashSetOf<String>()) { "app:$it" }
    val folders = prefs.csv("folders")
    val edit = prefs.edit()
    edit.putString("pinned_apps", prefs.csv("pinned_apps").filterNot { it in gone }.joinToString(","))
    edit.putString(HIDDEN_APPS_KEY, prefs.csv(HIDDEN_APPS_KEY).filterNot { it in gone }.joinToString(","))
    HomeLayoutOrientation.values().forEach { orientation ->
        val orderKey = homeLayoutOrderKey(orientation)
        prefs.getString(orderKey, null)?.let { order ->
            edit.putString(orderKey, order.split(",").filter { it.isNotBlank() && it !in goneIds }.joinToString(","))
        }
    }
    folders.forEach { folder ->
        edit.putString("folder_apps:$folder", prefs.csv("folder_apps:$folder").filterNot { it in gone }.joinToString(","))
        prefs.getString("folder_order:$folder", null)?.let { order ->
            edit.putString("folder_order:$folder", order.split(",").filter { it.isNotBlank() && it !in goneIds }.joinToString(","))
        }
    }
    gone.forEach { pkg ->
        val id = "app:$pkg"
        removeHomeTileLayoutData(edit, id)
        edit.remove("$CUSTOM_LABEL_PREFIX$pkg")
        folders.forEach { folder -> edit.remove("folder_pos:$folder:$id").remove("folder_size:$folder:$id") }
    }
    edit.apply()
}
