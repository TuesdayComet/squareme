package com.example.squareme

import android.content.Intent
import android.content.pm.LauncherApps
import android.os.Bundle
import android.os.UserHandle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.example.squareme.ui.theme.SquaremeTheme

class MainActivity : ComponentActivity() {
    private var launcherApps: LauncherApps? = null

    // Refresh the app list when an app is installed, removed, or updated (not on every onResume).
    private val packageCallback = object : LauncherApps.Callback() {
        override fun onPackageRemoved(packageName: String, user: UserHandle) = AppListRefreshSignal.requestRefresh()
        override fun onPackageAdded(packageName: String, user: UserHandle) = AppListRefreshSignal.requestRefresh()
        override fun onPackageChanged(packageName: String, user: UserHandle) = AppListRefreshSignal.requestRefresh()
        override fun onPackagesAvailable(packageNames: Array<out String>, user: UserHandle, replacing: Boolean) = AppListRefreshSignal.requestRefresh()
        override fun onPackagesUnavailable(packageNames: Array<out String>, user: UserHandle, replacing: Boolean) = AppListRefreshSignal.requestRefresh()
    }

    override fun onResume() {
        super.onResume()
        MediaPlaybackStore.refreshAccess(this)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        // Return to the launcher home screen when the Home button is pressed.
        if (intent.hasCategory(Intent.CATEGORY_HOME)) HomeSignal.request()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        launcherApps = getSystemService(LauncherApps::class.java)?.also { it.registerCallback(packageCallback) }
        val repository = AppRepository(this)
        setContent { SquaremeTheme { LauncherApp(repository) } }
    }

    override fun onDestroy() {
        launcherApps?.unregisterCallback(packageCallback)
        launcherApps = null
        super.onDestroy()
    }
}
