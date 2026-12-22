package com.example.squareme

import android.accessibilityservice.AccessibilityService
import android.content.ComponentName
import android.content.Context
import android.provider.Settings
import android.view.accessibility.AccessibilityEvent
import java.lang.ref.WeakReference

/** Opens Android's notification shade when the launcher receives a downward swipe. */
internal class NotificationShadeAccessibilityService : AccessibilityService() {
    override fun onServiceConnected() {
        super.onServiceConnected()
        NotificationShadeController.attach(this)
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) = Unit

    override fun onInterrupt() = Unit

    override fun onDestroy() {
        NotificationShadeController.detach(this)
        super.onDestroy()
    }

    fun openNotifications(): Boolean = performGlobalAction(GLOBAL_ACTION_NOTIFICATIONS)
}

internal object NotificationShadeController {
    @Volatile private var service = WeakReference<NotificationShadeAccessibilityService>(null)

    fun attach(value: NotificationShadeAccessibilityService) { service = WeakReference(value) }

    fun detach(value: NotificationShadeAccessibilityService) {
        if (service.get() === value) service.clear()
    }

    fun open(): Boolean = service.get()?.openNotifications() == true

    fun isEnabled(context: Context): Boolean {
        val expected = ComponentName(context, NotificationShadeAccessibilityService::class.java).flattenToString()
        val enabled = Settings.Secure.getString(context.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES).orEmpty()
        return enabled.split(':').any { it.equals(expected, ignoreCase = true) }
    }
}
