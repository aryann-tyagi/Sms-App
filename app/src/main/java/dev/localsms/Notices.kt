package dev.localsms

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.graphics.drawable.toBitmap

object Notices {
    private const val CHANNEL = "private_sms"
    private fun brandIcon(c: Context) = requireNotNull(c.getDrawable(R.mipmap.ic_launcher)).toBitmap(128, 128)
    fun channels(context: Context) {
        context.getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(CHANNEL, "Private SMS notifications", NotificationManager.IMPORTANCE_HIGH).apply {
                description = "New SMS and sending errors. Message content is hidden on the lock screen."
                lockscreenVisibility = Notification.VISIBILITY_SECRET
            })
        refreshBranding(context)
    }
    private fun refreshBranding(c: Context) {
        val prefs = c.getSharedPreferences("notification_branding", Context.MODE_PRIVATE)
        if (prefs.getInt("revision", 0) >= 1 || !allowed(c)) return
        val manager = c.getSystemService(NotificationManager::class.java)
        // Update existing cards using their original content, actions, tag and ID.
        // OnlyAlertOnce prevents the icon update from sounding another alert.
        runCatching {
            val icon = brandIcon(c)
            manager.activeNotifications.filter { it.notification.channelId == CHANNEL }.forEach { active ->
                val updated = Notification.Builder.recoverBuilder(c, active.notification)
                    .setSmallIcon(R.drawable.ic_message)
                    .setLargeIcon(icon)
                    .setOnlyAlertOnce(true)
                    .build()
                manager.notify(active.tag, active.id, updated)
            }
            prefs.edit().putInt("revision", 1).apply()
        }
    }
    private fun allowed(c: Context) = Build.VERSION.SDK_INT < 33 || Access.granted(c, Manifest.permission.POST_NOTIFICATIONS)
    private fun open(c: Context, thread: Long = -1) = PendingIntent.getActivity(c, 0,
        Intent(c, MainActivity::class.java).setData(Uri.parse("localsms://thread/$thread")).putExtra("thread", thread),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    fun message(c: Context, sms: Sms) {
        if (!allowed(c)) return
        val preview = Preferences(c).previews
        val builder = NotificationCompat.Builder(c, CHANNEL).setSmallIcon(R.drawable.ic_message)
            .setLargeIcon(brandIcon(c))
            .setContentTitle(if (preview) PhoneDirectory(c).name(sms.address) else "New SMS")
            .setContentText(if (preview) sms.body else "Unlock to read or copy your message")
            .setVisibility(NotificationCompat.VISIBILITY_SECRET).setCategory(NotificationCompat.CATEGORY_MESSAGE)
            .setContentIntent(open(c, sms.thread)).setAutoCancel(true).setOnlyAlertOnce(false)
            .setAllowSystemGeneratedContextualActions(false)
        if (preview) builder.setStyle(NotificationCompat.BigTextStyle().bigText(sms.body))
        fun action(otp: Boolean): NotificationCompat.Action {
            val pending = PendingIntent.getActivity(c, 0, Intent(c, CopyActivity::class.java).apply {
                data = Uri.parse("localsms://copy/${sms.id}/$otp")
                putExtra("id", sms.id); putExtra("otp", otp)
            }, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
            return NotificationCompat.Action.Builder(R.drawable.ic_message, if (otp) "Copy OTP" else "Copy SMS", pending)
                .setAuthenticationRequired(true).build()
        }
        if (MessageRules.otp(sms.body) != null) {
            builder.addAction(action(true))
            if (Preferences(c).autoCopy) builder.setSubText("OTP auto-copy on · unlocked only")
        }
        builder.addAction(action(false))
        c.getSystemService(NotificationManager::class.java).notify("sms:${sms.thread}", 1, builder.build())
    }
    fun cancel(c: Context, thread: Long) { c.getSystemService(NotificationManager::class.java).cancel("sms:$thread", 1) }
    fun clear(c: Context) { c.getSystemService(NotificationManager::class.java).cancelAll() }
    fun problem(c: Context, title: String, text: String) {
        if (!allowed(c)) return
        c.getSystemService(NotificationManager::class.java).notify("problem", 2,
            NotificationCompat.Builder(c, CHANNEL).setSmallIcon(R.drawable.ic_message).setContentTitle(title)
                .setLargeIcon(brandIcon(c))
                .setContentText(text).setStyle(NotificationCompat.BigTextStyle().bigText(text))
                .setVisibility(NotificationCompat.VISIBILITY_SECRET).setContentIntent(open(c)).setAutoCancel(true).build())
    }
}
