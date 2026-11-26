package dev.localsms

import android.app.KeyguardManager
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Bundle
import android.os.PersistableBundle
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Text
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

object PrivateClipboard {
    fun copy(context: Context, value: String) {
        check(!context.getSystemService(KeyguardManager::class.java).isDeviceLocked)
        val clip = ClipData.newPlainText("Private SMS", value).apply {
            // Same value as ClipDescription.EXTRA_IS_SENSITIVE; safe on pre-33 devices.
            description.extras = PersistableBundle().apply { putBoolean("android.content.extra.IS_SENSITIVE", true) }
        }
        context.getSystemService(ClipboardManager::class.java).setPrimaryClip(clip)
    }
}

class CopyActivity : ComponentActivity() {
    private var copied = false
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        setContent {
            LocalTheme {
                androidx.compose.material3.Surface(androidx.compose.ui.Modifier.fillMaxSize()) {
                    Text("Unlock your phone to copy this message.")
                }
            }
        }
    }
    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (!hasFocus || copied || getSystemService(KeyguardManager::class.java).isDeviceLocked) return
        copied = true
        lifecycleScope.launch {
            try {
                val sms = withContext(Dispatchers.IO) { SmsRepository(this@CopyActivity).message(intent.getLongExtra("id", -1)) }
                val text = sms?.let { if (intent.getBooleanExtra("otp", false)) MessageRules.otp(it.body) else it.body }
                if (text != null && !getSystemService(KeyguardManager::class.java).isDeviceLocked) {
                    PrivateClipboard.copy(this@CopyActivity, text)
                    Toast.makeText(this@CopyActivity, "Copied", Toast.LENGTH_SHORT).show()
                } else Toast.makeText(this@CopyActivity, "Message unavailable. Open Foldnote to check access.", Toast.LENGTH_LONG).show()
            } catch (_: Exception) {
                Toast.makeText(this@CopyActivity, "Could not copy message", Toast.LENGTH_SHORT).show()
            } finally { finish() }
        }
    }
}
