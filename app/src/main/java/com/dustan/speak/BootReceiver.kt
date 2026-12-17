package com.dustan.speak

import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.service.notification.NotificationListenerService

/**
 * After a reboot (or an app update) ask the system to rebind the
 * notification listener, so DustSpeak works again without being opened.
 * The system normally rebinds on its own; this is a nudge for devices
 * that are slow to do so.
 */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        if (action == Intent.ACTION_BOOT_COMPLETED ||
            action == Intent.ACTION_MY_PACKAGE_REPLACED
        ) {
            try {
                NotificationListenerService.requestRebind(
                    ComponentName(context, SpeakService::class.java)
                )
            } catch (e: Exception) {
                // Notification access may not be granted yet; nothing to do.
            }
        }
    }
}
