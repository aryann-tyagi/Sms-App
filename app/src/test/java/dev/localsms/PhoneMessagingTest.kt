package dev.localsms

import android.Manifest
import android.app.Application
import android.app.role.RoleManager
import android.content.ContentProvider
import android.content.ContentValues
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import android.provider.ContactsContract
import android.provider.Telephony
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowContentResolver

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class PhoneMessagingTest {
    private val context get() = RuntimeEnvironment.getApplication()

    private class Provider(val column: String, val value: Any?) : ContentProvider() {
        var saved: ContentValues? = null
        override fun onCreate() = true
        override fun getType(uri: Uri): String? = null
        override fun insert(uri: Uri, values: ContentValues?): Uri {
            saved = ContentValues(values)
            return Uri.parse("content://sms/41")
        }
        override fun query(uri: Uri, projection: Array<out String>?, selection: String?, args: Array<out String>?, order: String?): Cursor =
            MatrixCursor(arrayOf(column)).apply { if (value != null) addRow(arrayOf(value)) }
        override fun update(uri: Uri, values: ContentValues?, selection: String?, args: Array<out String>?) = 0
        override fun delete(uri: Uri, selection: String?, args: Array<out String>?) = 0
    }

    @Test fun incomingSmsIsStoredWithReceivingSimAndProviderAssignedThread() {
        shadowOf(context.getSystemService(RoleManager::class.java)).addHeldRole(RoleManager.ROLE_SMS)
        val provider = Provider("thread_id", 22)
        ShadowContentResolver.registerProviderInternal("sms", provider)
        val row = SmsRepository(context).insertIncoming("5550123", "Synthetic message", 1000L, 7)
        assertEquals(41L, row.id)
        assertEquals(22L, row.thread)
        assertEquals("Synthetic message", provider.saved?.getAsString(Telephony.Sms.BODY))
        assertEquals(7, provider.saved?.getAsInteger("sub_id"))
    }

    @Test fun contactLookupUsesProviderNameAndFallsBackAfterRevocation() {
        shadowOf(context).grantPermissions(Manifest.permission.READ_CONTACTS)
        ShadowContentResolver.registerProviderInternal(ContactsContract.AUTHORITY, Provider("display_name", "Test Contact"))
        val names = PhoneDirectory(context)
        assertEquals("Test Contact", names.name("+1 555 0123"))
        shadowOf(context).denyPermissions(Manifest.permission.READ_CONTACTS)
        assertEquals("+1 555 0123", names.name("+1 555 0123"))
    }

    @Test fun unavailableExplicitSimCannotSilentlySendOnTheDefaultSim() {
        shadowOf(context.getSystemService(RoleManager::class.java)).addHeldRole(RoleManager.ROLE_SMS)
        shadowOf(context).grantPermissions(Manifest.permission.SEND_SMS)
        shadowOf(context).denyPermissions(Manifest.permission.READ_PHONE_STATE)
        val error = assertThrows(IllegalStateException::class.java) { SmsRepository(context).send("5550123", "Synthetic message", 77) }
        assertTrue(error.message.orEmpty().contains("selected SIM is unavailable"))
    }
}
