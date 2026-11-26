package dev.localsms

import android.Manifest
import android.app.Application
import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class NotificationBrandingTest {
    @Test fun existingNotificationGetsLogoAndKeepsItsPrivacyAndCopyAction() {
        val app = RuntimeEnvironment.getApplication()
        shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        Notices.channels(app)
        app.getSharedPreferences("notification_branding", Context.MODE_PRIVATE).edit().clear().commit()
        val copy = PendingIntent.getActivity(app, 12, Intent(app, CopyActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE)
        val old = Notification.Builder(app, "private_sms")
            .setSmallIcon(android.R.drawable.ic_dialog_email)
            .setContentTitle("New SMS")
            .setContentText("Unlock to read or copy your message")
            .setVisibility(Notification.VISIBILITY_SECRET)
            .setWhen(1234L)
            .addAction(Notification.Action.Builder(null, "Copy SMS", copy)
                .setAuthenticationRequired(true).build())
            .build()
        val manager = app.getSystemService(NotificationManager::class.java)
        manager.notify("sms:12", 1, old)
        Notices.channels(app)
        val active = manager.activeNotifications.single()
        assertEquals("sms:12", active.tag)
        assertEquals(1, active.id)
        val updated = active.notification
        assertEquals(R.drawable.ic_message, updated.smallIcon.resId)
        assertNotNull(updated.getLargeIcon())
        assertEquals(Notification.VISIBILITY_SECRET, updated.visibility)
        assertEquals(1234L, updated.`when`)
        assertEquals(old.extras.getString(Notification.EXTRA_TEXT), updated.extras.getString(Notification.EXTRA_TEXT))
        assertEquals(copy, updated.actions.single().actionIntent)
        assertTrue(updated.actions.single().isAuthenticationRequired)
        assertTrue(updated.flags and Notification.FLAG_ONLY_ALERT_ONCE != 0)
    }

    @Test fun newSmsUsesBrandedIconsAndPrivatePreview() {
        val app = RuntimeEnvironment.getApplication()
        shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        Notices.channels(app)
        Notices.message(app, Sms(1, 12, "5550100", "Test message", 1234L, 1, false))
        val notice = app.getSystemService(NotificationManager::class.java).activeNotifications.single().notification
        assertEquals(R.drawable.ic_message, notice.smallIcon.resId)
        assertNotNull(notice.getLargeIcon())
        assertEquals(Notification.VISIBILITY_SECRET, notice.visibility)
        assertEquals("Unlock to read or copy your message", notice.extras.getString(Notification.EXTRA_TEXT))
    }
}
