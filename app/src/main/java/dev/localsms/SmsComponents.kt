package dev.localsms

import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.IBinder
import android.provider.Telephony
import kotlinx.coroutines.launch

class IncomingSmsReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Telephony.Sms.Intents.SMS_DELIVER_ACTION || !Access.isDefault(context)) return
        val pending = goAsync()
        val app = context.applicationContext
        AppWork.scope.launch {
            try {
                val parts = Telephony.Sms.Intents.getMessagesFromIntent(intent)?.filterNotNull().orEmpty()
                val first = parts.firstOrNull() ?: return@launch
                val row = SmsRepository(app).insertIncoming(first.originatingAddress?.takeIf { it.isNotBlank() } ?: "Unknown",
                    parts.joinToString("") { it.messageBody.orEmpty() }, first.timestampMillis,
                    intent.getIntExtra("android.telephony.extra.SUBSCRIPTION_INDEX", intent.getIntExtra("subscription", -1)))
                runCatching { AutoOtpCopy.onIncoming(app, row) }
                runCatching { Notices.message(app, row) }
            } catch (_: Exception) {
                runCatching { Notices.problem(app, "SMS storage error", "An incoming SMS could not be saved. Check storage and default SMS settings.") }
            } finally { pending.finish() }
        }
    }
}

class SentReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val status = resultCode
        val pending = goAsync()
        AppWork.scope.launch {
            try { SmsRepository(context).sentResult(intent.getLongExtra("id", -1), intent.getIntExtra("part", -1), intent.getIntExtra("count", 0), status) }
            catch (_: Exception) { Notices.problem(context, "SMS status unavailable", "A send result could not be saved. Check the conversation before sending again.") }
            finally { pending.finish() }
        }
    }
}

class RoleChangedReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Telephony.Sms.Intents.ACTION_DEFAULT_SMS_PACKAGE_CHANGED) return
        if (!Access.isDefault(context)) { Notices.clear(context); FillTickets.clear() }
    }
}

class MmsReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == Telephony.Sms.Intents.WAP_PUSH_DELIVER_ACTION && Access.isDefault(context))
            Notices.problem(context, "MMS is unsupported", "An MMS arrived. Switch to an MMS-capable default app and ask the sender to resend it.")
    }
}

class RespondViaMessageService : Service() {
    override fun onBind(intent: Intent?): IBinder? = null
    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action != TelephonyManagerAction || !Access.canSend(this)) { stopSelf(startId); return START_NOT_STICKY }
        val address = intent.data?.schemeSpecificPart?.substringBefore('?').orEmpty()
        val body = intent.getStringExtra(Intent.EXTRA_TEXT).orEmpty()
        AppWork.scope.launch {
            try { SmsRepository(this@RespondViaMessageService).send(address, body) }
            catch (_: Exception) { Notices.problem(this@RespondViaMessageService, "Quick response failed", "Open Foldnote and check the recipient and default SIM.") }
            finally { stopSelf(startId) }
        }
        return START_NOT_STICKY
    }
    companion object { private const val TelephonyManagerAction = "android.intent.action.RESPOND_VIA_MESSAGE" }
}
