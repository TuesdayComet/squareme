package com.morvel.squareme

import android.content.Intent
import android.content.Context
import android.content.res.Configuration
import android.os.Bundle
import java.util.Locale
import android.content.pm.LauncherApps
import android.os.UserHandle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.morvel.squareme.ui.theme.SquaremeTheme

class MainActivity : ComponentActivity() {
    override fun attachBaseContext(newBase: Context) {
        val language = newBase.getSharedPreferences("launcher", Context.MODE_PRIVATE)
            .getString("app_language", "system") ?: "system"
        if (language == "system") {
            Locale.setDefault(newBase.resources.configuration.locales[0])
            super.attachBaseContext(newBase)
        } else {
            val locale = Locale.forLanguageTag(language)
            Locale.setDefault(locale)
            val configuration = Configuration(newBase.resources.configuration).apply {
                setLocale(locale)
                setLayoutDirection(locale)
            }
            super.attachBaseContext(newBase.createConfigurationContext(configuration))
        }
    }

    private var launcherApps: LauncherApps? = null

    // Refresh the app list when packages are installed, removed, or updated (not on every onResume).
    private val packageCallback = object : LauncherApps.Callback() {
        override fun onPackageRemoved(packageName: String, user: UserHandle) = AppListRefreshSignal.requestRefresh()
        override fun onPackageAdded(packageName: String, user: UserHandle) {
            AppListRefreshSignal.requestRefresh()
            // Work-profile packages are not added to the personal home-screen folder.
            if (user == android.os.Process.myUserHandle()) {
                LatestAppsFolder.addInstalledPackage(this@MainActivity, packageName)
            }
        }
        override fun onPackageChanged(packageName: String, user: UserHandle) = AppListRefreshSignal.requestRefresh()
        override fun onPackagesAvailable(packageNames: Array<out String>, user: UserHandle, replacing: Boolean) = AppListRefreshSignal.requestRefresh()
        override fun onPackagesUnavailable(packageNames: Array<out String>, user: UserHandle, replacing: Boolean) = AppListRefreshSignal.requestRefresh()
    }

    override fun onResume() {
        super.onResume()
        MediaPlaybackStore.refreshAccess(this)

        val prefs = getSharedPreferences("launcher", Context.MODE_PRIVATE)
        if (prefs.getBoolean("live_notification_permission_pending", false)) {
            val granted = MediaPlaybackStore.accessEnabled.value
            prefs.edit()
                .putBoolean("live_notification_tiles_enabled", granted)
                .remove("live_notification_permission_pending")
                .apply()
            if (granted) NotificationTileStore.refreshNow() else NotificationTileStore.clear()
        } else if (prefs.getBoolean("live_notification_tiles_enabled", false) && MediaPlaybackStore.accessEnabled.value) {
            NotificationTileStore.refreshNow()
        } else if (!prefs.getBoolean("live_notification_tiles_enabled", false)) {
            NotificationTileStore.clear()
        }

        Turnstile.onResume()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        // Android sends pinned-shortcut requests to the selected HOME launcher.
        handlePinShortcutRequest(intent)
        // Return to the launcher home page when the Home button is pressed.
        if (intent.hasCategory(Intent.CATEGORY_HOME)) HomeSignal.request()
    }

    private fun handlePinShortcutRequest(intent: Intent) {
        if (android.os.Build.VERSION.SDK_INT < android.os.Build.VERSION_CODES.O) return
        val request = intent.getParcelableExtra<LauncherApps.PinItemRequest>(
            LauncherApps.EXTRA_PIN_ITEM_REQUEST
        ) ?: return
        if (request.requestType != LauncherApps.PinItemRequest.REQUEST_TYPE_SHORTCUT) return
        val shortcut = request.shortcutInfo ?: return
        runCatching {
            if (request.accept()) {
                PinnedShortcutStore.save(this, shortcut)
                HomeTileRefreshSignal.requestRefresh()
            }
        }.onFailure {
            android.widget.Toast.makeText(
                this,
                getString(R.string.shortcut_pin_failed),
                android.widget.Toast.LENGTH_SHORT
            ).show()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        launcherApps = getSystemService(LauncherApps::class.java)?.also { it.registerCallback(packageCallback) }
        val repository = AppRepository(this)
        setContent { SquaremeTheme { LauncherApp(repository) } }
        handlePinShortcutRequest(intent)
    }

    override fun onDestroy() {
        launcherApps?.unregisterCallback(packageCallback)
        launcherApps = null
        super.onDestroy()
    }
}
