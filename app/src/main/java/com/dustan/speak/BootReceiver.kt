package com.dustan.speak

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.service.notification.NotificationListenerService
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat

/**
 * After a reboot (or an app update) ask the system to rebind the
 * notification listener, so DustSpeak works again without being opened.
 * The system normally rebinds on its own; this is a nudge for devices
 * that are slow to do so. The 通知栏开关 notification is restored at
 * the same time when its switch is on.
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
            NotificationSwitch.refresh(context)
        }
    }
}

/**
 * 通知栏开关：a plain ongoing notification (no foreground service) in
 * the notification shade, so the user can pause or resume reading
 * without opening the app. Lowest importance, silent, no vibration,
 * nothing shown on the lock screen. Tapping the notification opens
 * the app; its one button flips the master switch. DustSpeak's own
 * notifications are never read aloud (SpeakService skips its own
 * package), so this one cannot speak itself.
 */
object NotificationSwitch {
    private const val CHANNEL_ID = "dustspeak_switch"
    private const val NOTIFICATION_ID = 1009
    const val ACTION_TOGGLE = "com.dustan.speak.TOGGLE_MASTER"

    /** Android 13+ needs the runtime permission; older versions do not. */
    fun hasPermission(context: Context): Boolean =
        Build.VERSION.SDK_INT < 33 ||
            ContextCompat.checkSelfPermission(
                context, Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED

    /** Post or cancel to match the saved switch and master state. */
    fun refresh(context: Context) {
        when (Logic.notificationSwitchAction(Prefs.notificationSwitch(context))) {
            Logic.NotificationSwitchAction.POST -> post(context)
            Logic.NotificationSwitchAction.CANCEL -> cancel(context)
        }
    }

    fun cancel(context: Context) {
        try {
            val manager = context.getSystemService(NotificationManager::class.java)
            manager?.cancel(NOTIFICATION_ID)
        } catch (e: Exception) {
            // Nothing to cancel; the switch state is what matters.
        }
    }

    private fun post(context: Context) {
        try {
            val manager =
                context.getSystemService(NotificationManager::class.java) ?: return
            // Lowest importance: no sound, no vibration, no heads-up,
            // tucked at the bottom of the shade. Lock screen shows
            // nothing of it.
            val channel = NotificationChannel(
                CHANNEL_ID, "通知栏开关", NotificationManager.IMPORTANCE_MIN
            ).apply {
                setShowBadge(false)
                setSound(null, null)
                enableVibration(false)
                lockscreenVisibility = android.app.Notification.VISIBILITY_SECRET
            }
            manager.createNotificationChannel(channel)

            val (content, button) =
                Logic.notificationSwitchText(Prefs.masterEnabled(context))

            val openIntent = PendingIntent.getActivity(
                context, 0,
                Intent(context, MainActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                        Intent.FLAG_ACTIVITY_CLEAR_TOP or
                        Intent.FLAG_ACTIVITY_SINGLE_TOP
                },
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            val toggleIntent = PendingIntent.getBroadcast(
                context, 1,
                Intent(context, ToggleMasterReceiver::class.java)
                    .setAction(ACTION_TOGGLE),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            val notification = NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_notification)
                .setContentTitle("DustSpeak")
                .setContentText(content)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setSilent(true)
                .setShowWhen(false)
                .setPriority(NotificationCompat.PRIORITY_MIN)
                .setVisibility(NotificationCompat.VISIBILITY_SECRET)
                .setCategory(NotificationCompat.CATEGORY_STATUS)
                .setContentIntent(openIntent)
                .addAction(0, button, toggleIntent)
                .build()
            manager.notify(NOTIFICATION_ID, notification)
        } catch (e: Exception) {
            // Permission revoked or an OEM quirk: the switch stays as
            // saved and the next refresh tries again.
        }
    }
}

/** The 通知栏开关 button: flip the master switch, stop speech at once
 *  when pausing (same as the home circle), and redraw the
 *  notification with the new wording. The home circle reads the same
 *  preference, so it is in step when the user opens the app. */
class ToggleMasterReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        if (intent?.action != NotificationSwitch.ACTION_TOGGLE) return
        val nowEnabled = !Prefs.masterEnabled(context)
        Prefs.setMasterEnabled(context, nowEnabled)
        if (!nowEnabled) SpeakEngine.stopAll()
        NotificationSwitch.refresh(context)
    }
}
