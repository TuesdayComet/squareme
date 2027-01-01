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
                        context.getString(R.string.screen_lock_failed),
                        Toast.LENGTH_SHORT
                    ).show()
                }
            return
        }

        val request = Intent(DevicePolicyManager.ACTION_ADD_DEVICE_ADMIN).apply {
            putExtra(DevicePolicyManager.EXTRA_DEVICE_ADMIN, admin)
            putExtra(
                DevicePolicyManager.EXTRA_ADD_EXPLANATION,
                context.getString(R.string.device_admin_explanation)
            )
            if (context !is android.app.Activity) addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }

        runCatching { context.startActivity(request) }
            .onFailure {
                Toast.makeText(
                    context,
                    context.getString(R.string.device_admin_settings_open_failed),
                    Toast.LENGTH_SHORT
                ).show()
            }
    }
}
