package dev.localsms

import android.Manifest
import android.app.Application
import android.app.role.RoleManager
import android.content.Intent
import android.database.ContentObserver
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.provider.Telephony
import android.view.WindowManager
import android.view.autofill.AutofillManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.DateFormat
import java.util.Date

data class InboxState(
    val ready: Boolean = false, val isDefault: Boolean = false, val loading: Boolean = false,
    val conversations: List<Conversation> = emptyList(), val messages: List<Sms> = emptyList(),
    val thread: Long? = null, val composing: Boolean = false, val settings: Boolean = false,
    val recipient: String = "", val draft: String = "", val sending: Boolean = false,
    val error: String? = null, val categories: Boolean = false, val previews: Boolean = false,
    val contactsAllowed: Boolean = false, val simAccess: Boolean = false,
    val sims: List<SmsLine> = emptyList(), val selectedSim: Int? = null,
    val hasOlder: Boolean = false, val receiveAllowed: Boolean = true,
    val checkingInbox: Boolean = false, val lastManualCheck: Long? = null,
    val autofill: Boolean = false, val systemAutofill: Boolean = false, val autoCopy: Boolean = true
)

// The SMS provider can omit the originating app from its change notifications.
// Publish only an invalidation, after the provider accepts the incoming SMS.
internal object IncomingChanges {
    val saved = MutableSharedFlow<Unit>(extraBufferCapacity = 1, onBufferOverflow = BufferOverflow.DROP_OLDEST)
}

class InboxModel(app: Application) : AndroidViewModel(app) {
    val state = MutableStateFlow(InboxState())
    private val repo = SmsRepository(app)
    private val prefs = Preferences(app)
    private var refreshJob: Job? = null
    private var namesJob: Job? = null
    private val directory = PhoneDirectory(app)
    private val readDispatcher = Dispatchers.IO.limitedParallelism(1)
    private var historyLimit = 100
    private val handler = Handler(Looper.getMainLooper())
    private var changeScheduled = false
    private val scheduleRead = Runnable { changeScheduled = false; refresh() }
    private var visible = false
    private var readAgain = false
    private var manualCheckRequested = false
    init {
        viewModelScope.launch { IncomingChanges.saved.collect { scheduleRefresh() } }
    }
    private fun scheduleRefresh() {
        if (visible && !changeScheduled) {
            changeScheduled = true
            handler.postDelayed(scheduleRead, 100)
        }
    }
    fun checkInbox() {
        if (!visible) return
        manualCheckRequested = true
        state.update { it.copy(checkingInbox = true) }
        refresh()
    }
    fun foreground() { visible = true; directory.clear(); refresh() }
    fun background() {
        visible = false
        changeScheduled = false
        handler.removeCallbacks(scheduleRead)
        namesJob?.cancel()
        refreshJob?.cancel()
        refreshJob = null
        readAgain = false
        manualCheckRequested = false
        if (observing) {
            getApplication<Application>().contentResolver.unregisterContentObserver(observer)
            observing = false
        }
        state.update { it.copy(conversations = emptyList(), messages = emptyList(), loading = false, checkingInbox = false) }
    }
    fun selectSim(id: Int?) { state.update { it.copy(selectedSim = id) } }
    fun loadOlder() { historyLimit += 100; refresh() }
    private val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
        override fun onChange(selfChange: Boolean) = scheduleRefresh()
    }
    private var observing = false
    fun refresh() {
        if (!visible) return
        val context = getApplication<Application>()
        val ready = Access.canRead(context)
        if (ready && !observing) {
            try { context.contentResolver.registerContentObserver(Telephony.Sms.CONTENT_URI, true, observer); observing = true
                context.contentResolver.registerContentObserver(Telephony.MmsSms.CONTENT_URI, true, observer) }
            catch (_: SecurityException) { /* Rechecked below and on next foreground. */ }
        }
        state.update { it.copy(ready = ready, isDefault = Access.isDefault(context), categories = prefs.categories,
            contactsAllowed = Access.granted(context, Manifest.permission.READ_CONTACTS), simAccess = Access.granted(context, Manifest.permission.READ_PHONE_STATE),
            receiveAllowed = Access.granted(context, Manifest.permission.RECEIVE_SMS),
            previews = prefs.previews, autofill = prefs.autofill, autoCopy = prefs.autoCopy,
            systemAutofill = context.getSystemService(AutofillManager::class.java)?.hasEnabledAutofillServices() == true) }
        if (!ready) {
            namesJob?.cancel()
            refreshJob?.cancel()
            refreshJob = null
            manualCheckRequested = false
            if (observing) { context.contentResolver.unregisterContentObserver(observer); observing = false }
            state.update { it.copy(conversations = emptyList(), messages = emptyList(), loading = false, checkingInbox = false) }
            Notices.clear(context)
            return
        }
        if (refreshJob?.isActive == true) {
            readAgain = true
            return
        }
        refreshJob = viewModelScope.launch {
            do {
                readAgain = false
                readInbox(context)
            } while (readAgain && visible)
        }
    }
    private suspend fun readInbox(context: Application) {
        namesJob?.cancel()
        val manual = manualCheckRequested
        manualCheckRequested = false
        state.update { it.copy(loading = true) }
        try {
            val thread = state.value.thread
            val limit = historyLimit
            val data = withContext(readDispatcher) {
                val conversations = repo.conversations()
                val messages = if (thread != null) repo.messages(thread, limit = limit + 1) else emptyList()
                Triple(conversations, messages, activeSmsLines(context))
            }
            state.update {
                val sameThread = it.thread == thread
                it.copy(conversations = data.first, messages = if (sameThread) data.second.take(limit) else it.messages,
                    hasOlder = sameThread && data.second.size > limit, sims = data.third, loading = false,
                    error = it.error.takeUnless { message -> message == READ_ERROR },
                    checkingInbox = manualCheckRequested, lastManualCheck = if (manual) System.currentTimeMillis() else it.lastManualCheck)
            }
            if (!readAgain && state.value.contactsAllowed) {
                namesJob = viewModelScope.launch {
                    val named = withContext(Dispatchers.IO) {
                        data.first.map { row ->
                            ensureActive()
                            row.copy(displayName = directory.name(row.latest.address))
                        }
                    }
                    state.update { it.copy(conversations = named) }
                }
            }
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (_: Exception) {
            state.update { it.copy(loading = false, checkingInbox = manualCheckRequested, error = READ_ERROR) }
        }
    }
    private companion object {
        const val READ_ERROR = "Unable to read SMS. Check permissions and default SMS settings."
    }
    fun open(thread: Long) {
        historyLimit = 100
        state.update { it.copy(thread = thread, messages = emptyList(), composing = false, settings = false, draft = "", error = null) }
        refresh()
    }
    fun markRead(thread: Long) { viewModelScope.launch(Dispatchers.IO) { runCatching { repo.markRead(thread) } } }
    fun compose(address: String = "", body: String = "") {
        state.update { it.copy(thread = null, messages = emptyList(), composing = true, settings = false, recipient = address, draft = body.take(10_000), error = null) }
    }
    fun back() {
        state.update { if (it.settings) it.copy(settings = false, error = null)
            else it.copy(thread = null, messages = emptyList(), composing = false, draft = "", error = null) }
        refresh()
    }
    fun settings() { state.update { it.copy(settings = true, error = null) } }
    fun recipient(value: String) { state.update { it.copy(recipient = value) } }
    fun draft(value: String) { if (value.length <= 10_000) state.update { it.copy(draft = value) } }
    fun error(text: String?) { state.update { it.copy(error = text) } }
    fun categories(value: Boolean) { prefs.categories = value; refresh() }
    fun autoCopy(value: Boolean) { prefs.autoCopy = value; state.update { it.copy(autoCopy = value) }; Notices.clear(getApplication()) }
    fun previews(value: Boolean) { prefs.previews = value; Notices.clear(getApplication()); refresh() }
    fun autofill(value: Boolean) { prefs.autofill = value; if (!value) FillTickets.clear(); refresh() }
    fun send() {
        val current = state.value
        if (current.sending) return
        val recipient = if (current.composing) current.recipient else current.messages.firstOrNull()?.address.orEmpty()
        state.update { it.copy(sending = true, error = null) }
        viewModelScope.launch {
            try {
                val thread = withContext(Dispatchers.IO) { repo.send(recipient, current.draft, current.selectedSim) }
                state.update { it.copy(sending = false, draft = "", thread = thread, composing = false) }
                refresh()
            } catch (_: kotlinx.coroutines.CancellationException) { state.update { it.copy(sending = false) } }
            catch (e: Exception) { state.update { it.copy(sending = false, error = e.message ?: "Could not send SMS.") }; refresh() }
        }
    }
    override fun onCleared() {
        handler.removeCallbacks(scheduleRead)
        if (observing) getApplication<Application>().contentResolver.unregisterContentObserver(observer)
    }
}

class MainActivity : ComponentActivity() {
    private val model by viewModels<InboxModel>()
    private val roleRequest = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        model.refresh()
        if (Access.isDefault(this)) model.error(null)
        else model.error("Default SMS was not changed. If the chooser did not appear, tap Open default app settings, then SMS app → Foldnote.")
    }
    private val permissions = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { grants ->
        model.refresh()
        if (grants.any { !it.value }) model.error("Permission was not granted. You can enable it in Settings → App permissions.")
    }
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        if (savedInstanceState == null) handleIntent(intent)
        setContent {
            LocalTheme {
                val state by model.state.collectAsStateWithLifecycle()
                SmsScreen(state, model,
                    requestRole = ::requestRole,
                    contactsPermission = { permissions.launch(arrayOf(Manifest.permission.READ_CONTACTS)) },
                    simPermission = { permissions.launch(arrayOf(Manifest.permission.READ_PHONE_STATE)) },
                    defaultSettings = ::openDefaultSettings,
                    requestPermissions = {
                        if (Access.isDefault(this)) permissions.launch(arrayOf(Manifest.permission.READ_SMS, Manifest.permission.SEND_SMS,
                            Manifest.permission.RECEIVE_SMS, Manifest.permission.RECEIVE_MMS, Manifest.permission.RECEIVE_WAP_PUSH))
                    },
                    notifications = {
                        if (Build.VERSION.SDK_INT >= 33 && !Access.granted(this, Manifest.permission.POST_NOTIFICATIONS))
                            permissions.launch(arrayOf(Manifest.permission.POST_NOTIFICATIONS))
                        else openSettings(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, packageName))
                    },
                    enableAutofill = { model.autofill(true); openSettings(Intent(Settings.ACTION_REQUEST_SET_AUTOFILL_SERVICE, Uri.parse("package:$packageName"))) },
                    disableAutofill = { model.autofill(false); getSystemService(AutofillManager::class.java)?.disableAutofillServices() },
                    copy = { runCatching { PrivateClipboard.copy(this, it) }.onFailure { model.error("Unlock your phone before copying.") }.isSuccess },
                    appSettings = { openSettings(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName"))) })
            }
        }
    }
    override fun onResume() { super.onResume(); model.foreground() }
    override fun onStop() { model.background(); super.onStop() }
    override fun onNewIntent(intent: Intent) { super.onNewIntent(intent); setIntent(intent); handleIntent(intent) }
    private fun handleIntent(intent: Intent) {
        if (intent.action == Intent.ACTION_SENDTO) {
            val uri = intent.data
            val address = uri?.schemeSpecificPart?.substringBefore('?').orEmpty()
            val query = uri?.encodedSchemeSpecificPart?.substringAfter('?', "").orEmpty()
            val body = intent.getStringExtra("sms_body") ?: runCatching { Uri.parse("https://local.invalid/?$query").getQueryParameter("body") }.getOrNull().orEmpty()
            model.compose(address, body)
            if (uri?.scheme in listOf("mms", "mmsto")) model.error("MMS is unsupported. This composer sends plain SMS only.")
        } else {
            val thread = intent.getLongExtra("thread", -1)
            if (thread >= 0) model.open(thread)
        }
    }
    private fun requestRole() {
        if (Access.isDefault(this)) { model.error(null); model.refresh(); return }
        try {
            if (Build.VERSION.SDK_INT >= 29) {
                val role = getSystemService(RoleManager::class.java)
                if (role != null && role.isRoleAvailable(RoleManager.ROLE_SMS)) {
                    roleRequest.launch(role.createRequestRoleIntent(RoleManager.ROLE_SMS))
                } else model.error("Android has not made default SMS selection available for this device or user profile. Check Open default app settings.")
            } else roleRequest.launch(Intent(Telephony.Sms.Intents.ACTION_CHANGE_DEFAULT).putExtra(Telephony.Sms.Intents.EXTRA_PACKAGE_NAME, packageName))
        } catch (_: android.content.ActivityNotFoundException) {
            model.error("Your phone could not open the SMS chooser. Use Open default app settings → SMS app → Foldnote.")
        } catch (_: SecurityException) {
            model.error("Android blocked the default SMS request. Try Open default app settings; a work profile or administrator may restrict this setting.")
        }
    }
    private fun openDefaultSettings() {
        try { startActivity(Intent(Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS)) }
        catch (_: android.content.ActivityNotFoundException) { openSettings(Intent(Settings.ACTION_SETTINGS)) }
        catch (_: SecurityException) { model.error("Android blocked this settings page. Open your phone’s Settings → Apps → Default apps → SMS app manually.") }
    }
    private fun openSettings(intent: Intent) {
        runCatching { startActivity(intent) }.onFailure { model.error("This setting is unavailable on this device. Open Android Settings manually.") }
    }
}
