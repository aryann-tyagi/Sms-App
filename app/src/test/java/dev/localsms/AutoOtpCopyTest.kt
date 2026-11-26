package dev.localsms

import android.Manifest
import android.app.Application
import android.app.KeyguardManager
import android.app.role.RoleManager
import android.content.ClipData
import android.content.ClipboardManager
import android.os.PowerManager
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class AutoOtpCopyTest {
    private val context get() = RuntimeEnvironment.getApplication()
    private val clipboard get() = context.getSystemService(ClipboardManager::class.java)
    private fun message(body: String = "Your OTP is 001234", type: Int = 1, age: Long = 0) = Sms(1, 1, "TEST", body, System.currentTimeMillis() - age, type, false)
    @Before fun setup() {
        Preferences(context).autoCopy = true
        shadowOf(context.getSystemService(RoleManager::class.java)).addHeldRole(RoleManager.ROLE_SMS)
        shadowOf(context).grantPermissions(Manifest.permission.READ_SMS)
        shadowOf(context.getSystemService(KeyguardManager::class.java)).setIsDeviceLocked(false)
        shadowOf(context.getSystemService(KeyguardManager::class.java)).setKeyguardLocked(false)
        shadowOf(context.getSystemService(PowerManager::class.java)).setIsInteractive(true)
        clipboard.setPrimaryClip(ClipData.newPlainText("Existing", "keep me"))
    }
    @Test fun newOtpWritesOnlyCodeAndMarksItSensitive() {
        assertEquals(AutoOtpCopy.Result.REQUESTED, AutoOtpCopy.onIncoming(context, message()))
        assertEquals("001234", clipboard.primaryClip!!.getItemAt(0).text.toString())
        assertTrue(clipboard.primaryClipDescription!!.extras!!.getBoolean("android.content.extra.IS_SENSITIVE"))
    }
    @Test fun disabledPreservesClipboard() {
        Preferences(context).autoCopy = false
        assertEquals(AutoOtpCopy.Result.DISABLED, AutoOtpCopy.onIncoming(context, message()))
        assertUnchanged()
    }
    @Test fun lockedPhonePreservesClipboard() {
        shadowOf(context.getSystemService(KeyguardManager::class.java)).setIsDeviceLocked(true)
        assertEquals(AutoOtpCopy.Result.LOCKED, AutoOtpCopy.onIncoming(context, message()))
        shadowOf(context.getSystemService(KeyguardManager::class.java)).setIsDeviceLocked(false)
        assertUnchanged()
    }
    @Test fun screenOffPreservesClipboard() {
        shadowOf(context.getSystemService(PowerManager::class.java)).setIsInteractive(false)
        assertEquals(AutoOtpCopy.Result.LOCKED, AutoOtpCopy.onIncoming(context, message()))
        assertUnchanged()
    }
    @Test fun ordinarySmsDoesNotReplaceClipboard() {
        assertEquals(AutoOtpCopy.Result.NOT_ELIGIBLE, AutoOtpCopy.onIncoming(context, message("See you at 1234")))
        assertUnchanged()
    }
    @Test fun outgoingAndExpiredMessagesAreIgnored() {
        assertEquals(AutoOtpCopy.Result.NOT_ELIGIBLE, AutoOtpCopy.onIncoming(context, message(type = 2)))
        assertEquals(AutoOtpCopy.Result.NOT_ELIGIBLE, AutoOtpCopy.onIncoming(context, message(age = 301_000)))
        assertUnchanged()
    }
    @Test fun losingRoleOrPermissionPreservesClipboard() {
        shadowOf(context).denyPermissions(Manifest.permission.READ_SMS)
        assertEquals(AutoOtpCopy.Result.NOT_ELIGIBLE, AutoOtpCopy.onIncoming(context, message()))
        shadowOf(context).grantPermissions(Manifest.permission.READ_SMS)
        shadowOf(context.getSystemService(RoleManager::class.java)).removeHeldRole(RoleManager.ROLE_SMS)
        assertEquals(AutoOtpCopy.Result.NOT_ELIGIBLE, AutoOtpCopy.onIncoming(context, message()))
        assertUnchanged()
    }
    private fun assertUnchanged() { assertEquals("keep me", clipboard.primaryClip!!.getItemAt(0).text.toString()) }
}
