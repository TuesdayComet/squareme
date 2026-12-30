package com.morvel.squareme

import android.content.Context

/** Adds newly installed launcher apps to Squareme's dedicated Latest Apps folder. */
internal object LatestAppsFolder {
    private const val FOLDER_ID = "latest_apps_auto"

    fun addInstalledPackage(context: Context, packageName: String) {
        if (packageName.isBlank() || packageName == context.packageName) return
        val prefs = context.getSharedPreferences("launcher", Context.MODE_PRIVATE)
        val installed = runCatching {
            context.packageManager.getLaunchIntentForPackage(packageName) != null
        }.getOrDefault(false)
        if (!installed) return

        val folders = prefs.getString("folders", "").orEmpty()
            .split(',').filter(String::isNotBlank)
        val pins = prefs.getString("pinned_apps", "").orEmpty()
            .split(',').filter(String::isNotBlank)
        val members = prefs.getString("folder_apps:$FOLDER_ID", "").orEmpty()
            .split(',').filter(String::isNotBlank)

        // Do not duplicate apps already assigned to another folder.
        val alreadyInFolder = folders.any { folder ->
            prefs.getString("folder_apps:$folder", "").orEmpty()
                .split(',').any { it == packageName }
        }
        if (alreadyInFolder) return

        val updatedFolders = if (FOLDER_ID in folders) folders else folders + FOLDER_ID
        val updatedMembers = (members + packageName).distinct()
        prefs.edit()
            .putString("folders", updatedFolders.joinToString(","))
            .putString("folder_apps:$FOLDER_ID", updatedMembers.joinToString(","))
            .putString("folder_name:$FOLDER_ID", context.getString(R.string.latest_apps_folder))
            .putString("folder_icon:$FOLDER_ID", "recent")
            .putString("pinned_apps", (pins - packageName).joinToString(","))
            .apply()
        HomeTileRefreshSignal.requestRefresh()
    }
}
