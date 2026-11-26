package dev.localsms

import android.Manifest
import android.app.Application
import android.app.role.RoleManager
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Telephony
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class SmsRoleTest {
    private val context get() = RuntimeEnvironment.getApplication()
    private val role get() = context.getSystemService(RoleManager::class.java)

    @Test fun selectedRoleDoesNotDependOnTelephonyPackageLookup() {
        // Reproduce a missing/filtered Telephony package lookup while our role is held.
        assertNull(Telephony.Sms.getDefaultSmsPackage(context))
        shadowOf(role).addHeldRole(RoleManager.ROLE_SMS)
        assertTrue(Access.isDefault(context))
    }
    @Test fun availableRoleIsNotTheSameAsSelectedRole() {
        shadowOf(role).addAvailableRole(RoleManager.ROLE_SMS)
        assertFalse(Access.isDefault(context))
    }
    @Test fun roleRemovalImmediatelyStopsAccessDespiteRetainedPermissions() {
        shadowOf(context).grantPermissions(Manifest.permission.READ_SMS, Manifest.permission.SEND_SMS)
        shadowOf(role).addHeldRole(RoleManager.ROLE_SMS)
        assertTrue(Access.canRead(context))
        assertTrue(Access.canSend(context))
        shadowOf(role).removeHeldRole(RoleManager.ROLE_SMS)
        assertFalse(Access.canRead(context))
        assertFalse(Access.canSend(context))
    }
    @Test fun roleWithoutPermissionDoesNotReadMessages() {
        shadowOf(role).addHeldRole(RoleManager.ROLE_SMS)
        shadowOf(context).denyPermissions(Manifest.permission.READ_SMS)
        assertFalse(Access.canRead(context))
    }
    @Test fun smsRoleRequiredComponentsResolveWithSystemPermissions() {
        val pm = context.packageManager
        val sms = pm.queryBroadcastReceivers(Intent(Telephony.Sms.Intents.SMS_DELIVER_ACTION).setPackage(context.packageName), 0).single().activityInfo
        assertTrue(sms.exported)
        assertEquals(Manifest.permission.BROADCAST_SMS, sms.permission)
        val mms = pm.queryBroadcastReceivers(Intent(Telephony.Sms.Intents.WAP_PUSH_DELIVER_ACTION).setType("application/vnd.wap.mms-message").setPackage(context.packageName), 0).single().activityInfo
        assertTrue(mms.exported)
        assertEquals(Manifest.permission.BROADCAST_WAP_PUSH, mms.permission)
        val service = pm.resolveService(Intent("android.intent.action.RESPOND_VIA_MESSAGE", Uri.parse("smsto:12345")).setPackage(context.packageName), 0)!!.serviceInfo
        assertTrue(service.exported)
        assertEquals(Manifest.permission.SEND_RESPOND_VIA_MESSAGE, service.permission)
        val activity = pm.resolveActivity(Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:12345")).setPackage(context.packageName), PackageManager.MATCH_DEFAULT_ONLY)!!.activityInfo
        assertTrue(activity.exported)
    }
}
