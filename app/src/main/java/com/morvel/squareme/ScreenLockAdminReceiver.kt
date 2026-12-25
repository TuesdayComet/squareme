package com.morvel.squareme

import android.app.admin.DeviceAdminReceiver
import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.Toast

/**
 * Device Admin is used only for the explicit user-requested lock-screen action.
 * The user can revoke this privilege at any time from Android's device admin settings.
 */
class ScreenLockAdminReceiver : DeviceAdminReceiver()

internal object ScreenLockController {
    fun lockOrRequestAdmin(context: Context) {
        val policyManager = context.getSystemService(DevicePolicyManager::class.java)
        val admin = ComponentName(context, ScreenLockAdminReceiver::class.java)

        if (policyManager.isAdminActive(admin)) {
            runCatching { policyManager.lockNow() }
                .onFailure {
                    Toast.makeText(
                        context,
                        if (context.resources.configuration.locales[0].language == "tr")
                            "Ekran kilitlenemedi."
                        else
                            "Unable to lock the screen.",
                        Toast.LENGTH_SHORT
                    ).show()
                }
            return
        }

        val isTurkish = context.resources.configuration.locales[0].language == "tr"
        val request = Intent(DevicePolicyManager.ACTION_ADD_DEVICE_ADMIN).apply {
            putExtra(DevicePolicyManager.EXTRA_DEVICE_ADMIN, admin)
            putExtra(
                DevicePolicyManager.EXTRA_ADD_EXPLANATION,
                if (isTurkish)
                    "Squareme, çift dokunma hareketiyle ekranı kilitlemek için bu cihaz yöneticisi iznini kullanır."
                else
                    "Squareme uses this device administrator permission only to lock the screen when you double-tap the home screen."
            )
            if (context !is android.app.Activity) addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }

        runCatching { context.startActivity(request) }
            .onFailure {
                Toast.makeText(
                    context,
                    if (isTurkish) "Cihaz yöneticisi ayarları açılamadı." else "Could not open device administrator settings.",
                    Toast.LENGTH_SHORT
                ).show()
            }
    }
}
