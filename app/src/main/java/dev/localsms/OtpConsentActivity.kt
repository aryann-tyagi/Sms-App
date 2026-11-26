package dev.localsms

import android.app.Activity
import android.app.KeyguardManager
import android.content.Intent
import android.os.Bundle
import android.service.autofill.Dataset
import android.view.WindowManager
import android.view.autofill.AutofillManager
import android.view.autofill.AutofillValue
import android.widget.RemoteViews
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class OtpConsentActivity : ComponentActivity() {
    private var rows by mutableStateOf<List<Sms>>(emptyList())
    private var status by mutableStateOf("Loading recent codes…")
    private var busy by mutableStateOf(false)
    private val token get() = intent.getStringExtra("token")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        setResult(Activity.RESULT_CANCELED)
        val ticket = FillTickets.get(token)
        if (ticket == null) { finish(); return }
        val label = runCatching { packageManager.getApplicationLabel(packageManager.getApplicationInfo(ticket.targetPackage, 0)).toString() }.getOrDefault(ticket.targetPackage)
        setContent {
            LocalTheme {
                Surface(Modifier.fillMaxSize()) {
                    LazyColumn(Modifier.fillMaxSize().safeDrawingPadding(), contentPadding = PaddingValues(24.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                        item { Text("Choose a code to share", style = MaterialTheme.typography.headlineSmall) }
                        item { Text("Destination: $label\n${ticket.targetPackage}", style = MaterialTheme.typography.titleMedium)
                            Text("Only continue if you requested this code in this app. Foldnote cannot verify which app a sender intended it for.") }
                        item { Text(status) }
                        items(rows, key = { it.id }) { sms ->
                            OutlinedCard {
                                Column(Modifier.padding(16.dp)) {
                                    Text("From ${sms.address}", style = MaterialTheme.typography.titleMedium)
                                    Text(sms.body)
                                    Button(onClick = { fill(sms.id) }, enabled = !busy) { Text("Share code ${MessageRules.otp(sms.body)}") }
                                }
                            }
                        }
                        item { TextButton(onClick = { finish() }) { Text("Cancel") } }
                    }
                }
            }
        }
    }
    override fun onResume() {
        super.onResume()
        if (FillTickets.get(token) == null || !Preferences(this).autofill || !Access.canRead(this)) { finish(); return }
        if (getSystemService(KeyguardManager::class.java).isDeviceLocked) { rows = emptyList(); status = "Unlock your phone to see codes."; return }
        lifecycleScope.launch {
            rows = withContext(Dispatchers.IO) {
                val now = System.currentTimeMillis()
                runCatching { SmsRepository(this@OtpConsentActivity).messages(since = now - 300_000).filter { MessageRules.recent(it.date, now) && MessageRules.otp(it.body) != null }.take(8) }.getOrDefault(emptyList())
            }
            status = if (rows.isEmpty()) "No detected codes from the last 5 minutes. Cancel and request autofill again after the SMS arrives." else "Codes expire here after 5 minutes. Select the correct sender."
        }
    }
    @Suppress("DEPRECATION")
    private fun fill(messageId: Long) {
        if (busy || getSystemService(KeyguardManager::class.java).isDeviceLocked) return
        busy = true
        lifecycleScope.launch {
            val sms = withContext(Dispatchers.IO) { runCatching { SmsRepository(this@OtpConsentActivity).message(messageId) }.getOrNull() }
            val ticket = FillTickets.get(token)
            val code = sms?.takeIf { it.incoming && MessageRules.recent(it.date, System.currentTimeMillis()) }?.let { MessageRules.otp(it.body) }
            if (ticket == null || code == null || !Preferences(this@OtpConsentActivity).autofill || !Access.canRead(this@OtpConsentActivity) || getSystemService(KeyguardManager::class.java).isDeviceLocked) {
                rows = emptyList(); status = "This request or code expired. Cancel and try again."; busy = false
                return@launch
            }
            val view = RemoteViews(packageName, android.R.layout.simple_list_item_1).apply { setTextViewText(android.R.id.text1, "Selected SMS code") }
            val dataset = Dataset.Builder(view).setValue(ticket.id, AutofillValue.forText(code)).build()
            FillTickets.remove(token)
            setResult(Activity.RESULT_OK, Intent().putExtra(AutofillManager.EXTRA_AUTHENTICATION_RESULT, dataset))
            finish()
        }
    }
    override fun onDestroy() { if (isFinishing) FillTickets.remove(token); super.onDestroy() }
}
