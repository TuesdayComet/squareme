package com.example.squareme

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

object NotificationBadgeStore {
    private val mutableCounts = MutableStateFlow<Map<String, Int>>(emptyMap())
    val counts: StateFlow<Map<String, Int>> = mutableCounts
    internal fun update(value: Map<String, Int>) { mutableCounts.value = value }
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
        super.onListenerDisconnected()
    }

    override fun onNotificationPosted(sbn: StatusBarNotification) {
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
        super.onDestroy()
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

    private fun updateNotificationCounts() {
        val counts = runCatching { activeNotifications.orEmpty().toList() }.getOrDefault(emptyList())
            .filter {
                it.packageName != packageName &&
                    (it.notification.flags and Notification.FLAG_GROUP_SUMMARY) == 0 &&
                    (it.notification.flags and Notification.FLAG_ONGOING_EVENT) == 0
            }
            .groupingBy { it.packageName }
            .eachCount()
        NotificationBadgeStore.update(counts)
    }

    /** Combines rapid notification updates into a single count to reduce unnecessary launcher redraws. */
    private fun scheduleNotificationCountRefresh() {
        notificationHandler.removeCallbacks(refreshNotificationCounts)
        notificationHandler.postDelayed(refreshNotificationCounts, 200L)
    }
}
