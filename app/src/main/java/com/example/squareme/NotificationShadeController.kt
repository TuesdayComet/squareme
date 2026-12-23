package com.example.squareme

import android.annotation.SuppressLint
import android.content.Context

/** Opens Android's notification shade using the normal EXPAND_STATUS_BAR permission. */
internal object NotificationShadeController {
    @SuppressLint("WrongConstant", "PrivateApi")
    fun open(context: Context): Boolean = runCatching {
        val statusBarService = context.applicationContext.getSystemService("statusbar") ?: return false
        val statusBarManager = Class.forName("android.app.StatusBarManager")
        val expand = statusBarManager.getMethod("expandNotificationsPanel")
        expand.invoke(statusBarService)
        true
    }.getOrDefault(false)
}
