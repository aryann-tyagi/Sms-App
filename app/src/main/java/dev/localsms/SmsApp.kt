package dev.localsms

import android.Manifest
import android.app.Application
import android.app.role.RoleManager
import android.content.Context
import android.content.pm.PackageManager
import android.provider.Telephony
import android.os.Build
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

class SmsApp : Application() {
    private val appearance by lazy { getSharedPreferences("appearance", MODE_PRIVATE) }
    val lightTheme = androidx.compose.runtime.mutableStateOf(true)
    fun selectLightTheme(enabled: Boolean) {
        lightTheme.value = enabled
        appearance.edit().putBoolean("light_theme", enabled).apply()
    }
    override fun onCreate() { super.onCreate(); lightTheme.value = appearance.getBoolean("light_theme", true); Notices.channels(this) }
}

object AppWork { val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO) }

object Access {
    fun isDefault(context: Context): Boolean {
        // Query our own role directly on modern Android. Package visibility must not
        // make an already-selected app loop back to the setup screen.
        return if (Build.VERSION.SDK_INT >= 29) {
            context.getSystemService(RoleManager::class.java)?.isRoleHeld(RoleManager.ROLE_SMS) == true
        } else Telephony.Sms.getDefaultSmsPackage(context) == context.packageName
    }
    fun granted(context: Context, permission: String) = ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED
    fun canRead(context: Context) = isDefault(context) && granted(context, Manifest.permission.READ_SMS)
    fun canSend(context: Context) = isDefault(context) && granted(context, Manifest.permission.SEND_SMS)
}

class Preferences(context: Context) {
    private val prefs = context.getSharedPreferences("preferences", Context.MODE_PRIVATE)
    // This build enables the automatic copying explicitly requested by the user.
    var autoCopy: Boolean
        get() = prefs.getBoolean("auto_copy_otp", true)
        set(value) { prefs.edit().putBoolean("auto_copy_otp", value).apply() }
    var categories: Boolean
        get() = prefs.getBoolean("categories", false)
        set(value) { prefs.edit().putBoolean("categories", value).apply() }
    var autofill: Boolean
        get() = prefs.getBoolean("autofill", false)
        set(value) { prefs.edit().putBoolean("autofill", value).apply() }
    var previews: Boolean
        get() = prefs.getBoolean("previews", false)
        set(value) { prefs.edit().putBoolean("previews", value).apply() }
}
