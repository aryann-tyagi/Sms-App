package dev.localsms

import android.Manifest
import android.app.Application
import android.app.role.RoleManager
import android.content.ContentProvider
import android.content.ContentValues
import android.database.MatrixCursor
import android.net.Uri
import android.os.Looper
import android.provider.Telephony
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.cancel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowContentResolver
import java.time.Duration

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class InboxRefreshTest {
    // Deliberately never calls notifyChange, like a provider that skips its writer.
    private class SilentProvider : ContentProvider() {
        private val rows = mutableListOf<ContentValues>()
        override fun onCreate() = true
        override fun getType(uri: Uri): String? = null
        @Synchronized override fun insert(uri: Uri, values: ContentValues?): Uri {
            val id = rows.size + 1
            rows.add(ContentValues(values).apply {
                put("_id", id)
                put("thread_id", 12)
                put("type", Telephony.Sms.MESSAGE_TYPE_INBOX)
            })
            return Uri.parse("content://sms/$id")
        }
        @Synchronized override fun query(uri: Uri, projection: Array<out String>?, selection: String?,
            selectionArgs: Array<out String>?, sortOrder: String?) = MatrixCursor(requireNotNull(projection)).apply {
            val id = uri.lastPathSegment?.toIntOrNull()
            rows.asReversed().filter { id == null || it.getAsInteger("_id") == id }.forEach { row ->
                addRow(columnNames.map { row[it] })
            }
        }
        override fun update(uri: Uri, values: ContentValues?, selection: String?, args: Array<out String>?) = 0
        override fun delete(uri: Uri, selection: String?, args: Array<out String>?) = 0
    }

    private fun awaitState(model: InboxModel, condition: (InboxState) -> Boolean) {
        val deadline = System.nanoTime() + Duration.ofSeconds(8).toNanos()
        while (System.nanoTime() < deadline && !condition(model.state.value)) {
            shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(125))
            Thread.sleep(5)
        }
        assertTrue("Inbox update did not complete: " + model.state.value.error, condition(model.state.value))
    }

    @Test fun newlySavedSmsRefreshesOpenThreadAndInboxWithoutProviderCallback() {
        val app = RuntimeEnvironment.getApplication()
        shadowOf(app.getSystemService(RoleManager::class.java)).addHeldRole(RoleManager.ROLE_SMS)
        shadowOf(app).grantPermissions(Manifest.permission.READ_SMS)
        val provider = SilentProvider()
        ShadowContentResolver.registerProviderInternal("sms", provider)
        val repo = SmsRepository(app)
        val model = InboxModel(app)
        try {
            repo.insertIncoming("5550100", "First", 1, 0)
            model.foreground()
            model.open(12)
            awaitState(model) { it.messages.firstOrNull()?.body == "First" }
            repo.insertIncoming("5550100", "Second", 2, 0)
            awaitState(model) { it.conversations.firstOrNull()?.latest?.body == "Second" && it.messages.size == 2 }
            model.back()
            provider.insert(Telephony.Sms.Inbox.CONTENT_URI, ContentValues().apply {
                put("address", "5550100"); put("body", "Third"); put("date", System.currentTimeMillis()); put("read", 0)
            })
            model.checkInbox()
            awaitState(model) { it.lastManualCheck != null && !it.checkingInbox && it.conversations.firstOrNull()?.latest?.body == "Third" }
            assertEquals(3, model.state.value.conversations.single().unread)
        } finally {
            model.background()
            model.viewModelScope.cancel()
        }
    }
}
