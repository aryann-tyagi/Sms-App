package dev.localsms

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.*

/** Debug-only visual fixture. Never reads/writes the user's inbox or sends SMS. */
class DesignPreviewActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val now = System.currentTimeMillis()
        val samples = listOf(
            Sms(1, 1, "ACME-ID", "Your verification code is 482916. It expires in 5 minutes. Never share this code.", now - 60_000, 1, false),
            Sms(2, 2, "555 0142", "Sounds good! See you at the coffee shop around 6?", now - 600_000, 1, false),
            Sms(3, 3, "PINE-BANK", "Payment of ₹850 received. Your account has been credited.", now - 3_600_000, 1, true),
            Sms(4, 4, "555 0185", "Made it home. Thanks for a lovely evening!", now - 5_400_000, 1, true),
            Sms(5, 5, "NORTH-STORE", "Your order is on its way. We’ll let you know when it arrives.", now - 7_200_000, 1, true),
            Sms(6, 6, "555 0173", "Don’t forget the photos from our trip 📷", now - 86_400_000, 1, true)
        )
        val thread = listOf(samples.first(), Sms(11, 1, "ACME-ID", "Your verification code is 730125. It expires in 5 minutes.", now - 3_600_000, 1, true))
        val start = intent.getStringExtra("screen")
        setContent {
            var state by remember { mutableStateOf(InboxState(ready = start != "setup", isDefault = true, categories = true, autoCopy = true,
                conversations = samples.map { Conversation(it.thread, it, if (it.read) 0 else 1) },
                thread = if (start == "conversation") 1 else null, messages = if (start == "conversation") thread else emptyList(), settings = start == "settings",
                error = "Design preview · sample messages only")) }
            LocalTheme(dark = intent.getBooleanExtra("dark", false)) {
                SmsUi(state, SmsActions(
                    back = { state = state.copy(thread = null, messages = emptyList(), settings = false, composing = false) },
                    settings = { state = state.copy(settings = true) },
                    compose = { state = state.copy(composing = true, thread = null, messages = emptyList()) },
                    open = { id -> state = state.copy(thread = id, messages = if (id == 1L) thread else samples.filter { it.thread == id }) },
                    categories = { state = state.copy(categories = it) }, previews = { state = state.copy(previews = it) },
                    autoCopy = { state = state.copy(autoCopy = it) }, recipient = { state = state.copy(recipient = it) },
                    draft = { state = state.copy(draft = it) },
                    send = { state = state.copy(error = "Design preview uses sample messages. Sending is disabled.") },
                    clearError = { state = state.copy(error = null) },
                    copy = { state = state.copy(error = "Sample message preview — clipboard unchanged."); false }
                ))
            }
        }
    }
}
