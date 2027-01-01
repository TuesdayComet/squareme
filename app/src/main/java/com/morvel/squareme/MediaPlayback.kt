package com.morvel.squareme

import android.content.ComponentName
import android.content.Context
import android.app.Notification
import android.os.Handler
import android.os.Looper
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.provider.Settings
import android.graphics.Bitmap
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

data class MusicSnapshot(
    val hasSession: Boolean = false,
    val packageName: String = "",
    val title: String = "",
    val artist: String = "",
    val artwork: Bitmap? = null,
    val playing: Boolean = false
)

data class TileNotification(
    val key: String,
    val appName: String,
    val message: String,
    val postTime: Long
)

data class AppNotificationFeed(
    val items: List<TileNotification>,
    val latestPostedKey: String?,
    val latestPostedVersion: Long,
    val latestPostedAt: Long = 0L
)

object NotificationBadgeStore {
    private val mutableCounts = MutableStateFlow<Map<String, Int>>(emptyMap())
    val counts: StateFlow<Map<String, Int>> = mutableCounts
    internal fun update(value: Map<String, Int>) { mutableCounts.value = value }
}

/** Notification text is held in memory only while the user-enabled live-tile option is active. */
object NotificationTileStore {
    private val mutableFeeds = MutableStateFlow<Map<String, AppNotificationFeed>>(emptyMap())
    val feeds: StateFlow<Map<String, AppNotificationFeed>> = mutableFeeds

    @Volatile private var listener: PlaybackNotificationListener? = null

    internal fun attach(value: PlaybackNotificationListener) { listener = value }

    internal fun detach(value: PlaybackNotificationListener) {
        if (listener === value) listener = null
    }

    internal fun publish(value: Map<String, AppNotificationFeed>) {
        mutableFeeds.value = value
    }

    fun clear() { mutableFeeds.value = emptyMap() }

    fun refreshNow() { listener?.refreshNotificationSnapshot() }
}

object MediaPlaybackStore {
    private val mutableSnapshot = MutableStateFlow(MusicSnapshot())
    private val mutableAccess = MutableStateFlow(false)
    val snapshot: StateFlow<MusicSnapshot> = mutableSnapshot
    val accessEnabled: StateFlow<Boolean> = mutableAccess

    @Volatile private var controller: MediaController? = null

    fun refreshAccess(context: Context) {
        val enabled = Settings.Secure.getString(context.contentResolver, "enabled_notification_listeners").orEmpty()
            .split(':').any { ComponentName.unflattenFromString(it)?.packageName == context.packageName }
        mutableAccess.value = enabled
        if (!enabled) {
            mutableSnapshot.value = MusicSnapshot()
            NotificationBadgeStore.update(emptyMap())
            NotificationTileStore.clear()
        }
    }

    internal fun setController(value: MediaController?) {
        if (controller === value) return
        controller = value
        publish(value)
    }

    internal fun update() = publish(controller)

    private fun publish(value: MediaController?) {
        if (value == null) {
            mutableSnapshot.value = MusicSnapshot()
            return
        }
        val metadata = value.metadata
        val playback = value.playbackState
        mutableSnapshot.value = MusicSnapshot(
            hasSession = true,
            packageName = value.packageName.orEmpty(),
            title = metadata?.getString(MediaMetadata.METADATA_KEY_TITLE).orEmpty(),
            artist = metadata?.getString(MediaMetadata.METADATA_KEY_ARTIST)
                ?: metadata?.getString(MediaMetadata.METADATA_KEY_ALBUM_ARTIST).orEmpty(),
            artwork = metadata?.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART)
                ?: metadata?.getBitmap(MediaMetadata.METADATA_KEY_ART),
            playing = playback?.state == PlaybackState.STATE_PLAYING
        )
    }

    fun togglePlayback() {
        val active = controller ?: return
        if (active.playbackState?.state == PlaybackState.STATE_PLAYING) active.transportControls.pause()
        else active.transportControls.play()
    }

    fun next() { controller?.transportControls?.skipToNext() }
    fun previous() { controller?.transportControls?.skipToPrevious() }
}

class PlaybackNotificationListener : NotificationListenerService() {
    private var manager: MediaSessionManager? = null
    private var activeController: MediaController? = null
    private val notificationHandler = Handler(Looper.getMainLooper())
    private val latestPostedKeys = mutableMapOf<String, String>()
    private val latestPostVersions = mutableMapOf<String, Long>()
    private val latestPostTimes = mutableMapOf<String, Long>()
    private val appLabelCache = mutableMapOf<String, String>()
    private val refreshNotificationCounts = Runnable { updateNotificationCounts() }

    private val callback = object : MediaController.Callback() {
        override fun onMetadataChanged(metadata: MediaMetadata?) = MediaPlaybackStore.update()
        override fun onPlaybackStateChanged(state: PlaybackState?) = MediaPlaybackStore.update()
        override fun onSessionDestroyed() {
            activeController = null
            MediaPlaybackStore.setController(null)
        }
    }

    private val sessionsListener = MediaSessionManager.OnActiveSessionsChangedListener { controllers ->
        bindActiveSession(controllers.orEmpty())
    }

    override fun onListenerConnected() {
        super.onListenerConnected()
        NotificationTileStore.attach(this)
        MediaPlaybackStore.refreshAccess(this)
        updateNotificationCounts()
        val sessionManager = getSystemService(MediaSessionManager::class.java) ?: return
        manager = sessionManager
        val listenerComponent = ComponentName(this, PlaybackNotificationListener::class.java)
        try {
            sessionManager.addOnActiveSessionsChangedListener(sessionsListener, listenerComponent, notificationHandler)
            bindActiveSession(sessionManager.getActiveSessions(listenerComponent).orEmpty())
        } catch (_: SecurityException) {
            MediaPlaybackStore.setController(null)
        }
    }

    override fun onListenerDisconnected() {
        notificationHandler.removeCallbacks(refreshNotificationCounts)
        manager?.removeOnActiveSessionsChangedListener(sessionsListener)
        activeController?.unregisterCallback(callback)
        activeController = null
        MediaPlaybackStore.setController(null)
        MediaPlaybackStore.refreshAccess(this)
        NotificationBadgeStore.update(emptyMap())
        NotificationTileStore.detach(this)
        NotificationTileStore.clear()
        super.onListenerDisconnected()
    }

    override fun onNotificationPosted(sbn: StatusBarNotification) {
        if (isDisplayableNotification(sbn)) {
            latestPostedKeys[sbn.packageName] = sbn.key
            latestPostVersions[sbn.packageName] = (latestPostVersions[sbn.packageName] ?: 0L) + 1L
            latestPostTimes[sbn.packageName] = System.currentTimeMillis()
        }
        scheduleNotificationCountRefresh()
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification) {
        scheduleNotificationCountRefresh()
    }

    override fun onDestroy() {
        notificationHandler.removeCallbacks(refreshNotificationCounts)
        manager?.removeOnActiveSessionsChangedListener(sessionsListener)
        activeController?.unregisterCallback(callback)
        activeController = null
        MediaPlaybackStore.setController(null)
        NotificationBadgeStore.update(emptyMap())
        NotificationTileStore.detach(this)
        NotificationTileStore.clear()
        super.onDestroy()
    }

    internal fun refreshNotificationSnapshot() {
        scheduleNotificationCountRefresh()
    }

    private fun bindActiveSession(controllers: List<MediaController>) {
        // Prefer the active playback session, then YouTube Music, then the first available media session.
        val match = controllers.firstOrNull { it.playbackState?.state == PlaybackState.STATE_PLAYING }
            ?: controllers.firstOrNull { it.packageName == "com.google.android.apps.youtube.music" }
            ?: controllers.firstOrNull()
        if (activeController !== match) {
            activeController?.unregisterCallback(callback)
            activeController = match
            match?.registerCallback(callback, notificationHandler)
        }
        MediaPlaybackStore.setController(match)
    }

    private fun isDisplayableNotification(sbn: StatusBarNotification): Boolean =
        sbn.packageName != packageName &&
            (sbn.notification.flags and Notification.FLAG_GROUP_SUMMARY) == 0 &&
            (sbn.notification.flags and Notification.FLAG_ONGOING_EVENT) == 0

    private fun appLabel(packageName: String): String =
        appLabelCache.getOrPut(packageName) {
            runCatching {
                val info = packageManager.getApplicationInfo(packageName, 0)
                packageManager.getApplicationLabel(info).toString()
            }.getOrDefault(packageName.substringAfterLast('.'))
        }

    private fun notificationMessage(sbn: StatusBarNotification): String {
        val extras = sbn.notification.extras
        val text = extras.getCharSequence(Notification.EXTRA_BIG_TEXT)
            ?: extras.getCharSequence(Notification.EXTRA_TEXT)
            ?: extras.getCharSequence(Notification.EXTRA_SUB_TEXT)
            ?: sbn.notification.tickerText
            ?: extras.getCharSequence(Notification.EXTRA_TITLE)
        return text?.toString()?.replace(Regex("\\s+"), " ")?.trim()?.take(180)
            .orEmpty()
    }

    private fun updateNotificationCounts() {
        val visibleNotifications = runCatching { activeNotifications.orEmpty().toList() }
            .getOrDefault(emptyList())
            .filter(::isDisplayableNotification)

        val counts = visibleNotifications.groupingBy { it.packageName }.eachCount()
        NotificationBadgeStore.update(counts)

        val enabled = getSharedPreferences("launcher", Context.MODE_PRIVATE)
            .getBoolean("live_notification_tiles_enabled", false)
        if (!enabled) {
            NotificationTileStore.clear()
            return
        }

        val feeds = visibleNotifications
            .groupBy { it.packageName }
            .mapValues { (packageName, notifications) ->
                val items = notifications
                    .sortedBy { it.postTime }
                    .map { sbn ->
                        TileNotification(
                            key = sbn.key,
                            appName = appLabel(packageName),
                            message = notificationMessage(sbn).ifBlank { getString(R.string.live_notification_text_fallback) },
                            postTime = sbn.postTime
                        )
                    }
                AppNotificationFeed(
                    items = items,
                    latestPostedKey = latestPostedKeys[packageName],
                    latestPostedVersion = latestPostVersions[packageName] ?: 0L,
                    latestPostedAt = latestPostTimes[packageName] ?: 0L
                )
            }
        NotificationTileStore.publish(feeds)
    }

    /** Combines notification arrays into one count to avoid unnecessary launcher recompositions. */
    private fun scheduleNotificationCountRefresh() {
        notificationHandler.removeCallbacks(refreshNotificationCounts)
        notificationHandler.postDelayed(refreshNotificationCounts, 200L)
    }
}
